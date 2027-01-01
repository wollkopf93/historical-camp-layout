package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.Notice
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.features.planner.state.CampSession
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.newId
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.sameIgnoringZoom
import de.voculupo.historicalcamplayout.features.planner.state.changeSettings
import de.voculupo.historicalcamplayout.features.planner.state.tell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the overview and the groups dialog show about syncing. */
data class SyncState(
    val account: CloudAccount? = null,
    /** Null until the server has answered. */
    val groups: List<CloudGroup>? = null,
    /** The shared camps by the id they have here. */
    val shared: Map<String, SyncedCamp> = emptyMap(),
    /** All camps are kept the same on the user's own devices. */
    val syncOwn: Boolean = false,
) {
    /** The groups with others. */
    val teams: List<CloudGroup> get() = groups.orEmpty().filterNot { it.personal }

    fun teamOf(campId: String): CloudGroup? = shared[campId]?.let { camp -> teams.firstOrNull { it.id == camp.groupId } }
}

/**
 * Keeps camps the same on all devices, through any [CampCloud]: the user's own ones, if they want that, and those
 * shared with a group. For the server the user's devices are just a group without anybody else. A camp is in one
 * group at a time and keeps its [SyncedCamp.cloudId] when it moves to another, so every device knows it again.
 * Everything in here runs on the thread of the scope that calls [run]; the plan itself stays in [CampSession].
 *
 * Every shared camp has a [SyncedCamp.base], the last known state of the server. Own changes are what the camp has
 * beyond it. They are sent when the user pauses, and put on top of whatever the server has by then.
 */
internal class CampSync(
    private val session: CampSession,
    private val storage: ProjectStorage,
    private val cloud: CampCloud,
) {
    private val _state =
        MutableStateFlow(
            SyncState(
                shared = storage.loadSyncedCamps().associateBy { it.campId },
                syncOwn = storage.loadSettings()?.syncOwnCamps == true,
            ),
        )
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private val planner get() = session.state
    private val workers = mutableMapOf<String, Worker>()

    /** The server's list may not have these yet, or still have them: this device just added or left them. */
    private val adding = mutableSetOf<CloudCamp>()
    private val leaving = mutableSetOf<CloudCamp>()
    private val leavingGroups = mutableSetOf<String>()

    /** What camps were called on the server that are in no group any more. */
    private val formerIds = mutableMapOf<String, String>()
    private val checkOwn = Channel<Unit>(Channel.CONFLATED)
    private var pushes = 0L

    /** The group lists heard last, and where the workers run; both only while signed in. */
    private val lists = mutableMapOf<String, List<CloudCamp>>()
    private var running: CoroutineScope? = null

    /** Syncs until cancelled; without an account it only waits for one. */
    suspend fun run() {
        publishRoles()
        combine(cloud.account, _state.map { it.syncOwn }, ::Pair).distinctUntilChanged().collectLatest { (account, _) ->
            _state.update { it.copy(account = account, groups = null) }
            if (account == null) return@collectLatest
            try {
                coroutineScope {
                    running = this
                    launch { cloud.groups().keepTrying().collect { onGroups(it, account) } }
                    launch { planner.map { it.camps.map(PlannerProject::id) }.distinctUntilChanged().collect { checkOwn.send(Unit) } }
                    launch { addOwnCamps() }
                    val ids = _state.map { it.activeGroups()?.map(CloudGroup::id)?.toSet() }.distinctUntilChanged().filterNotNull()
                    ids.collectLatest { groupIds ->
                        coroutineScope {
                            groupIds.forEach { id -> launch { cloud.camps(id).keepTrying().collect { onCamps(id, it) } } }
                        }
                    }
                }
            } finally {
                running = null
                lists.clear()
                workers.values.forEach { it.stop() }
                workers.clear()
            }
        }
    }

    /** Without the user's own devices while those are switched off. */
    private fun SyncState.activeGroups() = groups?.filter { syncOwn || !it.personal }

    // --- What the user does

    /** Switched off, the camps stay where they are and only stop following each other. */
    fun syncOwnCamps(on: Boolean) {
        storage.changeSettings { copy(syncOwnCamps = on) }
        _state.update { it.copy(syncOwn = on) }
    }

    /** Sends the camp to the group; from then on it is the same for everybody in there. */
    suspend fun share(
        campId: String,
        groupId: String,
    ) {
        session.camps.saveOpen()
        val account = _state.value.account ?: throw CloudException(CloudProblem.DENIED)
        val role =
            _state.value.groups
                ?.firstOrNull { it.id == groupId }
                ?.roleOf(account.id)
        if (role?.canPlan != true || _state.value.teamOf(campId) != null) throw CloudException(CloudProblem.DENIED)
        move(campId, groupId, role)
    }

    /** Adds the camp to a group and takes it out of the one it was in. */
    private suspend fun move(
        campId: String,
        groupId: String,
        role: GroupRole,
    ) {
        val camp = planner.value.camp(campId) ?: return
        val before = _state.value.shared[campId]
        val parts = camp.toParts(planner.value.presets)
        val target = CloudCamp(groupId, before?.cloudId ?: formerIds[campId] ?: newId())
        adding += target
        leaving -= target
        try {
            cloud.addCamp(target, parts)
        } catch (e: CloudException) {
            adding -= target
            throw e
        }
        workers.remove(campId)?.stop()
        link(SyncedCamp(campId, groupId, target.id, role, SyncedCamp.NEW, parts))
        if (before != null) {
            val old = CloudCamp(before.groupId, before.cloudId)
            leaving += old
            cloud.removeCamp(old)
        }
        // The list may have had it before the answer came.
        lists[groupId]?.takeIf { list -> list.any { it.id == target.id } }?.let { onCamps(groupId, it) }
        startWorkers()
    }

    /** Camps of the user's own that no group has yet go to their other devices. */
    @OptIn(FlowPreview::class)
    private suspend fun addOwnCamps() {
        checkOwn.receiveAsFlow().debounce(EDIT_PAUSE_MS).collect {
            val state = _state.value
            if (!state.syncOwn) return@collect
            val own = state.groups?.firstOrNull { it.personal }
            runCatchingCloud {
                when {
                    state.groups == null -> {
                        Unit
                    }

                    own == null -> {
                        cloud.createOwnGroup()
                    }

                    // First what the other devices have, or the same camp would be there twice.
                    own.id in lists && adding.isEmpty() -> {
                        planner.value.camps
                            .filter {
                                it.id !in _state.value.shared
                            }.forEach { move(it.id, own.id, GroupRole.LEAD) }
                    }
                }
            }.onFailure {
                delay(RETRY_MS)
                checkOwn.send(Unit)
            }
        }
    }

    /** Takes the camp away from the group; everybody keeps a copy of their own. */
    suspend fun unshare(campId: String) {
        val camp = _state.value.shared[campId] ?: return
        val remote = CloudCamp(camp.groupId, camp.cloudId)
        leaving += remote
        try {
            cloud.removeCamp(remote)
        } catch (e: CloudException) {
            leaving -= remote
            throw e
        }
        unlink(camp)
    }

    /** The user's copies of the group's camps stay. */
    suspend fun leave(group: CloudGroup) {
        val me = _state.value.account ?: return
        ending(group) { cloud.removeMember(group, me.id) }
    }

    suspend fun deleteGroup(group: CloudGroup) = ending(group) { cloud.deleteGroup(group.id) }

    private suspend fun ending(
        group: CloudGroup,
        end: suspend () -> Unit,
    ) {
        leavingGroups += group.id
        try {
            end()
        } catch (e: CloudException) {
            leavingGroups -= group.id
            throw e
        }
        _state.value.shared.values
            .filter { it.groupId == group.id }
            .forEach(::unlink)
    }

    /** Leaves all groups first, and ends those without anybody else. */
    suspend fun deleteAccount() {
        val me = _state.value.account ?: return
        val groups = _state.value.groups ?: throw CloudException(CloudProblem.OFFLINE)
        if (groups.any { it.members.size > 1 && it.isOnlyLead(me.id) }) throw CloudException(CloudProblem.LAST_LEAD)
        groups.forEach { if (it.members.size == 1) deleteGroup(it) else leave(it) }
        syncOwnCamps(false)
        cloud.deleteAccount()
    }

    // --- What the server says

    private fun onGroups(
        groups: List<CloudGroup>,
        account: CloudAccount,
    ) {
        _state.update { it.copy(groups = groups.sortedBy { group -> group.name.lowercase() }) }
        _state.value.shared.values.forEach { camp ->
            val role = groups.firstOrNull { it.id == camp.groupId }?.roleOf(account.id)
            when {
                role == null -> {
                    unlink(camp, tell = camp.groupId !in leavingGroups && camp.groupId != account.id)
                }

                role != camp.role -> {
                    link(camp.copy(role = role))
                    workers[camp.campId]?.roleChanged()
                }
            }
        }
        startWorkers()
    }

    private fun startWorkers() {
        checkOwn.trySend(Unit)
        val scope = running ?: return
        val groups =
            _state.value
                .activeGroups()
                .orEmpty()
                .map { it.id }
        _state.value.shared.values.forEach { camp ->
            val known = camp.groupId in groups
            if (known && camp.campId !in workers) workers[camp.campId] = Worker(camp.campId, scope).also { it.start() }
        }
    }

    private fun onCamps(
        groupId: String,
        camps: List<CloudCamp>,
    ) {
        lists[groupId] = camps
        startWorkers()
        val here =
            _state.value.shared.values
                .filter { it.groupId == groupId }
                .associateBy { it.cloudId }
        here.values.filter { camp -> camps.none { it.id == camp.cloudId } }.forEach { camp ->
            val remote = CloudCamp(groupId, camp.cloudId)
            when {
                // The list may be from before this device added it.
                remote in adding -> Unit

                _state.value.groups
                    .orEmpty()
                    .any { it.id == groupId && it.personal } -> running?.launch { goneFromOwn(camp) }

                else -> unlink(camp, tell = remote !in leaving && camp.rev != SyncedCamp.NEW)
            }
        }
        camps.forEach { remote ->
            val key = remote.copy(rev = 0)
            val camp = here[remote.id]
            when {
                camp != null -> {
                    adding -= key
                    workers[camp.campId]?.seen(remote.rev)
                }

                key !in adding && key !in leaving -> {
                    adding += key
                    running?.launch {
                        receive(remote)
                        adding -= key
                        startWorkers()
                    }
                }
            }
        }
    }

    /** Deleted on another device, or on its way to a group: the group's list may come a little later. */
    private suspend fun goneFromOwn(camp: SyncedCamp) {
        delay(MOVE_MS)
        val still = _state.value.shared[camp.campId]?.takeIf { it.groupId == camp.groupId } ?: return
        if (lists[camp.groupId].orEmpty().any { it.id == camp.cloudId }) return
        val local = planner.value.camp(camp.campId)
        val edited = local != null && changesSince(still.base, local, planner.value.presets).isNotEmpty()
        unlink(still)
        // What was planned here since is worth more than the deletion, and goes back to the other devices.
        if (local != null && !edited) session.camps.delete(camp.campId)
    }

    /** A camp somebody else shared gets its own id here, so it can't collide with one the user has already. */
    private suspend fun receive(remote: CloudCamp) {
        // The next change to the list tries again.
        val parts = runCatchingCloud { cloud.fetch(remote) }.getOrNull() ?: return
        val state = _state.value
        val group = state.groups?.firstOrNull { it.id == remote.groupId } ?: return
        val role = group.roleOf(state.account?.id.orEmpty()) ?: return
        if (CAMP_PART !in parts || remote.copy(rev = 0) in leaving) return
        val camp = parts.toProject(PlannerProject(id = newId()))
        val known = knownAs(remote, camp, group.personal)
        if (known != null) {
            workers.remove(known.campId)?.stop()
            return link(known.copy(groupId = remote.groupId, cloudId = remote.id, role = role, rev = SyncedCamp.OUTDATED))
        }
        takeTypes(camp, shared = emptySet())
        session.camps.put(camp.copy(customPresets = emptyList()))
        link(SyncedCamp(camp.id, remote.groupId, remote.id, role, remote.rev, parts))
    }

    /** The camp on this device that [remote] is: it came from another group, or the user took it along as a file. */
    private fun knownAs(
        remote: CloudCamp,
        content: PlannerProject,
        personal: Boolean,
    ): SyncedCamp? {
        val shared = _state.value.shared
        shared.values.firstOrNull { it.cloudId == remote.id }?.let { return it }
        val mine = planner.value.run { camps.map { camp(it.id) ?: it } }.filter { it.id !in shared }
        val same =
            mine.takeIf { personal }?.run {
                firstOrNull { formerIds[it.id] == remote.id } ?: firstOrNull { sameForGroup(it, content.copy(id = it.id)) }
            } ?: return null
        // Without a base all of it would count as the user's own changes; what the server has is the better start.
        return SyncedCamp(same.id, remote.groupId, remote.id, GroupRole.LEAD, SyncedCamp.OUTDATED, same.toParts(planner.value.presets))
    }

    // --- Bookkeeping

    private fun link(camp: SyncedCamp) {
        runCatching { storage.saveSyncedCamp(camp) }.onFailure { planner.tell(Notice.SAVE_FAILED) }
        _state.update { it.copy(shared = it.shared + (camp.campId to camp)) }
        publishRoles()
    }

    /** The camp stays as the user's own. */
    private fun unlink(
        camp: SyncedCamp,
        tell: Boolean = false,
    ) {
        workers.remove(camp.campId)?.stop()
        formerIds[camp.campId] = camp.cloudId
        runCatching { storage.deleteSyncedCamp(camp.campId) }.onFailure { planner.tell(Notice.SAVE_FAILED) }
        _state.update { it.copy(shared = it.shared - camp.campId) }
        publishRoles()
        checkOwn.trySend(Unit)
        if (tell) planner.tell(Notice.NO_LONGER_SHARED)
    }

    private fun publishRoles() {
        val viewOnly =
            _state.value.shared.values
                .filterNot { it.role.canPlan }
                .map { it.campId }
                .toSet()
        planner.update { it.copy(viewOnlyCampIds = viewOnly) }
    }

    private fun PlannerUiState.camp(id: String): PlannerProject? = if (project.id == id) project else camps.firstOrNull { it.id == id }

    /** Takes over the tent types that came with [camp]. */
    private fun takeTypes(
        camp: PlannerProject,
        shared: Set<String>,
    ) {
        val before = planner.value
        val others = (before.camps.filter { it.id != before.project.id } + before.project).filter { it.id != camp.id }
        val taken = takeTypes(before.presets, camp.customPresets, shared, others) { newId("custom_") }
        if (taken.presets.toSet() == before.presets.toSet()) return
        planner.update { it.copy(presets = taken.presets) }
        session.camps.saveInventory()
        if (taken.moved.isEmpty()) return
        others.forEach { other ->
            val moved = other.withTypeIds(taken.moved)
            if (moved == other) return@forEach
            if (other.id == before.project.id) session.takeIn { it.withTypeIds(taken.moved) } else session.camps.put(moved)
        }
    }

    private sealed interface Event {
        data object Edited : Event

        data object RoleChanged : Event

        data class Remote(
            val parts: CampParts,
            val rev: Long,
        ) : Event

        data class Pushed(
            val number: Long,
            val problem: CloudProblem?,
        ) : Event
    }

    /** One push that is on its way. */
    private class Push(
        val number: Long,
        val changes: List<PartChange>,
    )

    /** Syncs one camp, one event after the other. */
    private inner class Worker(
        private val campId: String,
        private val scope: CoroutineScope,
    ) {
        private val events = Channel<Event>(Channel.UNLIMITED)
        private val fetches = Channel<Unit>(Channel.CONFLATED)
        private var inFlight: Push? = null
        private var failures = 0
        private var listed = SyncedCamp.OUTDATED
        private var job: Job? = null

        private val camp get() = _state.value.shared[campId]
        private val isOpen get() = planner.value.project.id == campId

        fun start() {
            if (job != null) return
            job =
                scope.launch {
                    launch { sendEdits() }
                    launch { listen() }
                    for (event in events) {
                        when (event) {
                            Event.Edited -> push()
                            Event.RoleChanged -> camp?.let { if (!it.role.canPlan) takeIn(it.base, it.rev) }
                            is Event.Remote -> onRemote(event)
                            is Event.Pushed -> onPushed(event)
                        }
                    }
                }
        }

        fun stop() {
            job?.cancel()
        }

        fun roleChanged() {
            events.trySend(Event.RoleChanged)
        }

        /** The group's list has the camp at [rev]. */
        fun seen(rev: Long) {
            listed = rev
            val camp = camp ?: return
            if (isOpen || camp.rev == rev) return
            fetches.trySend(Unit)
        }

        @OptIn(FlowPreview::class)
        private suspend fun sendEdits() =
            planner
                .map { it.camp(campId) to it.presets }
                .distinctUntilChanged { old, new -> sameEdit(old.first, new.first) && old.second === new.second }
                // Also right at the start: changes from before a restart may still have to be sent.
                .debounce(EDIT_PAUSE_MS)
                .collect { events.send(Event.Edited) }

        private fun sameEdit(
            old: PlannerProject?,
            new: PlannerProject?,
        ) = if (old == null || new == null) old == new else sameIgnoringZoom(old, new)

        /** The open camp follows every change, which the others don't need: they are fetched when the list says so. */
        private suspend fun listen() =
            planner.map { it.project.id == campId }.distinctUntilChanged().collectLatest { open ->
                val cloudCamp = camp?.let { CloudCamp(it.groupId, it.cloudId) } ?: return@collectLatest
                if (open) {
                    cloud.watch(cloudCamp).keepTrying().collect { events.send(Event.Remote(it, SyncedCamp.OUTDATED)) }
                } else {
                    if (listed != SyncedCamp.OUTDATED && listed != camp?.rev) fetches.trySend(Unit)
                    for (fetch in fetches) {
                        val rev = listed
                        runCatchingCloud { cloud.fetch(cloudCamp) }
                            .onSuccess { events.send(Event.Remote(it, rev)) }
                            .onFailure {
                                delay(RETRY_MS)
                                fetches.trySend(Unit)
                            }
                    }
                }
            }

        private fun onRemote(event: Event.Remote) {
            // The server's news may be faster than its answer.
            if (inFlight?.changes?.onTopOf(event.parts) == Rebased(emptyList(), lostToRemoval = false)) inFlight = null
            takeIn(event.parts, event.rev)
            push()
        }

        /** Puts the server's [remote] state under the user's own changes. */
        private fun takeIn(
            remote: CampParts,
            rev: Long,
        ) {
            val camp = camp ?: return
            // Parts that vanish with the whole camp say nothing about the plan.
            if (CAMP_PART !in remote) return
            val state = planner.value
            val local = state.camp(campId) ?: return
            val mine = changesSince(camp.base, local, state.presets)
            val kept = if (camp.role.canPlan) mine.onTopOf(remote) else Rebased(emptyList(), lostToRemoval = false)
            val target = remote.with(kept.changes)
            val theirs = changesBetween(local.toParts(state.presets), target.readable())

            val changed = theirs.isNotEmpty() || camp.base != remote
            if (theirs.isNotEmpty()) {
                fun merged(version: PlannerProject): PlannerProject =
                    version
                        .toParts(state.presets)
                        .with(theirs)
                        .orderedLike(target)
                        .toProject(version)

                val next = merged(local)
                takeTypes(
                    next,
                    shared =
                        camp.base.keys
                            .mapNotNull { it.removePrefix("type:").takeIf { id -> id != it } }
                            .toSet(),
                )
                // The camp before its base: the other way round, a crash in between would send the old plan back.
                if (isOpen) {
                    session.takeIn { merged(it).copy(customPresets = it.customPresets) }
                    session.camps.writeOpen()
                } else {
                    session.camps.put(next.copy(customPresets = local.customPresets))
                }
            }
            if (changed || camp.rev != rev) link(camp.copy(base = remote, rev = rev))
            if (kept.lostToRemoval) planner.tell(Notice.CHANGED_PART_REMOVED)
        }

        private fun push() {
            val camp = camp ?: return
            if (inFlight != null || !camp.role.canPlan) return
            val state = planner.value
            val local = state.camp(campId) ?: return deleted(camp)
            val changes = changesSince(camp.base, local, state.presets)
            if (changes.isEmpty()) return
            if (isOpen) session.camps.writeOpen()
            val push = Push(++pushes, changes)
            inFlight = push
            scope.launch {
                val problem =
                    runCatchingCloud { cloud.push(CloudCamp(camp.groupId, camp.cloudId), changes) }
                        .exceptionOrNull()
                        ?.let { (it as CloudException).problem }
                events.send(Event.Pushed(push.number, problem))
            }
        }

        /** The user deleted the camp here; that goes for their other devices, but not for other people. */
        private fun deleted(camp: SyncedCamp) {
            if (camp.groupId ==
                _state.value.groups
                    ?.firstOrNull { it.personal }
                    ?.id
            ) {
                running?.launch { runCatchingCloud { unshare(campId) } }
            }
        }

        private suspend fun onPushed(event: Event.Pushed) {
            // A snapshot may have confirmed it before.
            val push = inFlight?.takeIf { it.number == event.number } ?: return push()
            if (event.problem == null) {
                confirm(push)
                push()
                return
            }
            inFlight = null
            // Not allowed any more: the list of groups brings the new role. Trying again changes nothing.
            if (event.problem == CloudProblem.DENIED) return
            // At first somebody was just a little faster.
            delay(RETRY_MS * failures++)
            val camp = camp ?: return
            runCatchingCloud { cloud.fetch(CloudCamp(camp.groupId, camp.cloudId)) }
                .onSuccess { events.send(Event.Remote(it, SyncedCamp.OUTDATED)) }
                .onFailure { events.send(Event.Edited) }
        }

        private fun confirm(push: Push) {
            inFlight = null
            failures = 0
            val camp = camp ?: return
            // If nobody else sent anything in between, the list will have the next number.
            val rev = if (camp.rev > 0) camp.rev + 1 else camp.rev
            link(camp.copy(base = camp.base.with(push.changes), rev = rev))
        }
    }

    private companion object {
        const val EDIT_PAUSE_MS = 400L
        const val RETRY_MS = 3_000L
        const val MOVE_MS = 5_000L

        /** A listener that ends with an error, for example after a long time offline, is started again. */
        fun <T> Flow<T>.keepTrying(): Flow<T> =
            retryWhen { cause, attempt ->
                if (cause !is CloudException) return@retryWhen false
                delay(minOf(RETRY_MS * (attempt + 1), 60_000L))
                true
            }

        suspend fun <T> runCatchingCloud(block: suspend () -> T): Result<T> =
            try {
                Result.success(block())
            } catch (e: CloudException) {
                Result.failure(e)
            }
    }
}

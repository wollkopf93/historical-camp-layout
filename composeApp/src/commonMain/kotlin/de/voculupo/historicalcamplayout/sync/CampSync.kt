package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.Notice
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.state.CampSession
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.newId
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.sameIgnoringZoom
import de.voculupo.historicalcamplayout.features.planner.state.changeSettings
import de.voculupo.historicalcamplayout.features.planner.state.tell
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitAll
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock

/** What the overview and the groups dialog show about syncing. */
data class SyncState(
    val account: CloudAccount? = null,
    /** False for a moment after the start, when nobody can tell yet whether the user is signed in. */
    val accountKnown: Boolean = false,
    /** Null until the server has answered. */
    val groups: List<CloudGroup>? = null,
    /** The shared camps by the id they have here. */
    val shared: Map<String, SyncedCamp> = emptyMap(),
    /** All camps are kept the same on the user's own devices. */
    val syncOwn: Boolean = false,
    /** The names of the camps, by their id, that somebody in the group or another device of the user took away. They stay until the user has decided. */
    val deletedElsewhere: Map<String, String> = emptyMap(),
    /** Who joined the groups the user leads since they last looked, by group. */
    val newMembers: Map<String, List<GroupMember>> = emptyMap(),
    /** The camps with changes that the server doesn't have yet. */
    val unsent: Set<String> = emptySet(),
    /** The same for the camp people and their tents. */
    val crewUnsent: Boolean = false,
    /** The last attempt to send something found no connection. */
    val offline: Boolean = false,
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
 * beyond it, put on top of whatever the server has by the time they are sent.
 *
 * The server counts every access, so changes are collected: while nobody else has the camp open until the user
 * has stopped for a while, and only for seconds while somebody has ([CloudCamp.here]). [sendAll] doesn't wait, for when the user leaves the app.
 */
internal class CampSync(
    private val session: CampSession,
    private val storage: ProjectStorage,
    server: CampCloud,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    private val cloud = SealedCloud(server)

    /** This device, for as long as the app runs. */
    private val device = newId()
    private val inFront = MutableStateFlow(true)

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

    private val crew = CrewSync(session, storage, cloud, ::takeTypes)

    /** Syncs until cancelled; without an account it only waits for one. */
    suspend fun run() {
        publishRoles()
        combine(cloud.account, _state.map { it.syncOwn }, ::Pair).distinctUntilChanged().collectLatest { (account, _) ->
            _state.update {
                it.copy(
                    account = account,
                    accountKnown = true,
                    groups = null,
                    deletedElsewhere = emptyMap(),
                    newMembers = emptyMap(),
                )
            }
            if (account == null) return@collectLatest
            try {
                coroutineScope {
                    running = this
                    launch { cloud.groups().keepTrying().collect { onGroups(it, account) } }
                    launch { planner.map { it.camps.map(PlannerProject::id) }.distinctUntilChanged().collect { checkOwn.send(Unit) } }
                    launch { addOwnCamps() }
                    launch { syncCrew() }
                    launch { crew.sending.collect { unsent -> _state.update { it.copy(crewUnsent = unsent) } } }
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

    private suspend fun syncCrew() =
        _state
            .map { state -> if (state.syncOwn) state.groups?.firstOrNull { it.personal }?.id else null }
            .distinctUntilChanged()
            .collectLatest { if (it != null) crew.run(it) }

    /** Without the user's own devices while those are switched off. */
    private fun SyncState.activeGroups() = groups?.filter { syncOwn || !it.personal }

    /** Whether the user has the app in front of them. Behind others it sends what it has and counts as gone. */
    fun inFront(yes: Boolean) {
        inFront.value = yes
        crew.hurry(!yes)
        if (!yes) workers.values.forEach { it.sendNow() }
    }

    /** Sends what is still waiting, and gives up after a moment: without a connection it goes out next time. */
    suspend fun sendAll() {
        sendWithin(SEND_MS)
    }

    private suspend fun sendWithin(ms: Long) {
        crew.hurry(true)
        withTimeoutOrNull(ms) {
            workers.values.map { it.sendNow() }.awaitAll()
            crew.sent()
        }
        crew.hurry(!inFront.value)
    }

    /** Sends and fetches everything now, for somebody who is about to take another device. */
    suspend fun syncNow() {
        sendWithin(NOW_MS)
        withTimeoutOrNull(NOW_MS) { workers.values.forEach { it.fetchNow() } }
        if (_state.value.run { unsent.isEmpty() && !crewUnsent }) return
        _state.update { it.copy(offline = true) }
        throw CloudException(CloudProblem.OFFLINE)
    }

    /** Waits for a moment until the group's camps are here. */
    suspend fun awaitCamps(groupId: String) {
        withTimeoutOrNull(NOW_MS) {
            state.first { state -> state.groups.orEmpty().any { it.id == groupId } }
            while (!hasAll(groupId)) delay(EDIT_PAUSE_MS)
        }
    }

    private fun hasAll(groupId: String): Boolean {
        val here =
            _state.value.shared.values
                .map { it.cloudId }
        return lists[groupId]?.all { it.id in here } == true
    }

    // --- What the user does

    /** Switched off, the camps stay where they are and only stop following each other. */
    fun syncOwnCamps(on: Boolean) {
        storage.changeSettings { copy(syncOwnCamps = on, onlyHere = emptySet()) }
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

    /** Shares the camp with a group that doesn't exist yet, and returns the id of that. */
    suspend fun shareWithNew(
        campId: String,
        name: String,
    ): String {
        val id = cloud.createGroup(name)
        withTimeoutOrNull(SEND_MS) { state.first { state -> state.groups.orEmpty().any { it.id == id } } }
            ?: throw CloudException(CloudProblem.OFFLINE)
        share(campId, id)
        return id
    }

    /** Deletes the camp here and takes it away from the group, where everybody is asked whether to keep a copy. */
    suspend fun deleteShared(campId: String) {
        unshare(campId)
        session.camps.delete(campId)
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
        // Cut off, it may still get there: then the next try must not add it a second time.
        formerIds[campId] = target.id
        runCatching { cloud.addCamp(target, parts) }.onFailure { adding -= target }.getOrThrow()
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
                                it.id !in _state.value.shared && it.id !in storage.loadSettings()?.onlyHere.orEmpty()
                            }.forEach { move(it.id, own.id, GroupRole.LEAD) }
                    }
                }
            }.onFailure {
                delay(RETRY_MS)
                checkOwn.send(Unit)
            }
        }
    }

    /** Takes the camp away from the group; the others are asked whether to keep a copy. */
    suspend fun unshare(campId: String) {
        val camp = _state.value.shared[campId] ?: return
        val remote = CloudCamp(camp.groupId, camp.cloudId)
        sendAll()
        leaving += remote
        try {
            cloud.removeCamp(remote)
        } catch (e: CloudException) {
            leaving -= remote
            throw e
        }
        unlink(camp)
    }

    /** Without [sendAll], which would find the camp deleted and end up here again. */
    private suspend fun removeOwn(camp: SyncedCamp) {
        val remote = CloudCamp(camp.groupId, camp.cloudId)
        if (!leaving.add(remote)) return
        try {
            do {
                val problem = (runCatchingCloud { cloud.removeCamp(remote) }.exceptionOrNull() as? CloudException)?.problem
                if (problem == CloudProblem.OFFLINE) delay(RETRY_MS)
            } while (problem == CloudProblem.OFFLINE)
            unlink(camp)
        } catch (e: CancellationException) {
            // Signed out before it was done; the next start tries again.
            leaving -= remote
            throw e
        }
    }

    /** The user's copies of the group's camps stay. */
    suspend fun leave(group: CloudGroup) {
        val me = _state.value.account ?: return
        sendAll()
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
        val problem =
            when {
                groups.any { it.members.size > 1 && it.isOnlyLead(me.id) } -> CloudProblem.LAST_LEAD
                !cloud.canDeleteAccount() -> CloudProblem.SIGN_IN_AGAIN
                else -> null
            }
        if (problem != null) throw CloudException(problem)
        groups.forEach { if (it.members.size == 1) deleteGroup(it) else leave(it) }
        syncOwnCamps(false)
        cloud.deleteAccount()
    }

    /** Notes who joined a group that the user leads. Who was there before the user first led it is nobody new. */
    private fun noteMembers(
        groups: List<CloudGroup>,
        account: CloudAccount,
    ) {
        val known = storage.loadSettings()?.knownMembers.orEmpty()
        val led = groups.filter { !it.personal && it.roleOf(account.id) == GroupRole.LEAD }
        val new =
            led.associate { group ->
                val before = known[group.id]
                // With another role somebody else took care of them already.
                val viewers = group.members.filter { it.role == GroupRole.VIEWER }
                group.id to if (before == null) emptyList() else viewers.filter { it.id !in before }
            }
        _state.update { it.copy(newMembers = new.filterValues { members -> members.isNotEmpty() }) }
        val now = led.associate { group -> group.id to group.members.map { it.id }.toSet() - new.getValue(group.id).map { it.id }.toSet() }
        if (now != known) storage.changeSettings { copy(knownMembers = now) }
    }

    /** The user has seen that this person joined. */
    fun greet(
        groupId: String,
        memberId: String,
    ) {
        storage.changeSettings { copy(knownMembers = knownMembers + (groupId to knownMembers[groupId].orEmpty() + memberId)) }
        _state.update { state ->
            val rest = state.newMembers.mapValues { (id, members) -> if (id == groupId) members.filter { it.id != memberId } else members }
            state.copy(newMembers = rest.filterValues { it.isNotEmpty() })
        }
    }

    // --- What the server says

    private fun onGroups(
        groups: List<CloudGroup>,
        account: CloudAccount,
    ) {
        _state.update { it.copy(groups = groups.sortedBy { group -> group.name.lowercase() }) }
        noteMembers(groups, account)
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
            if (known && camp.campId !in workers &&
                camp.campId !in _state.value.deletedElsewhere
            ) {
                val worker = Worker(camp.campId, scope).also { it.start() }
                workers[camp.campId] = worker
                // The list may not change for long; until then nobody would know that this device has the camp open.
                lists[camp.groupId]?.firstOrNull { it.id == camp.cloudId }?.let(worker::seen)
            }
        }
    }

    private fun onCamps(
        groupId: String,
        all: List<CloudCamp>,
    ) {
        val camps = all.filter { it.id != CREW }
        lists[groupId] = camps
        // Back again, maybe from another group.
        val back = camps.map { it.id }.toSet()
        _state.update { it.copy(deletedElsewhere = it.deletedElsewhere.filterKeys { id -> it.shared[id]?.cloudId !in back }) }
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

                remote in leaving || camp.rev == SyncedCamp.NEW -> unlink(camp)

                else -> running?.launch { gone(camp) }
            }
        }
        camps.forEach { remote ->
            val key = remote.key
            val camp = here[remote.id]
            when {
                camp != null -> {
                    adding -= key
                    workers[camp.campId]?.seen(remote)
                }

                key !in adding && key !in leaving -> {
                    adding += key
                    running
                        ?.launch {
                            receive(remote)
                            startWorkers()
                        }
                        // Also when it was cancelled, even before it began.
                        ?.invokeOnCompletion { adding -= key }
                }
            }
        }
    }

    /** Deleted elsewhere, or on its way to another group, whose list may come a little later. */
    private suspend fun gone(camp: SyncedCamp) {
        delay(MOVE_MS)
        // It may have been in the other group for a while, see [mayMoveTo].
        lists.values
            .flatten()
            .firstOrNull { it.id == camp.cloudId && it.groupId != camp.groupId && it.key !in leaving }
            ?.let { receive(it) }
        startWorkers()
        val still = _state.value.shared[camp.campId]?.takeIf { it.groupId == camp.groupId } ?: return
        if (lists[camp.groupId].orEmpty().any { it.id == camp.cloudId }) return
        val local = planner.value.camp(camp.campId)
        if (local == null) return unlink(still)
        // Still linked, so the question comes again after a restart.
        workers.remove(camp.campId)?.stop()
        _state.update { it.copy(deletedElsewhere = it.deletedElsewhere + (camp.campId to local.name)) }
    }

    /** The user's answer for a camp in [SyncState.deletedElsewhere]. Kept, it is on this device only. */
    fun endDeleted(
        campId: String,
        keep: Boolean,
    ) {
        if (campId !in _state.value.deletedElsewhere) return
        if (keep) storage.changeSettings { copy(onlyHere = onlyHere + campId) }
        _state.value.shared[campId]?.let(::unlink)
        _state.update { it.copy(deletedElsewhere = it.deletedElsewhere - campId) }
        if (keep) return
        val wasOpen = planner.value.project.id == campId
        session.camps.delete(campId)
        // Rather than an empty plan that nobody asked for.
        if (wasOpen) session.camps.showOverview()
    }

    /** A camp somebody else shared gets its own id here, so it can't collide with one the user has already. */
    private suspend fun receive(remote: CloudCamp) {
        if (!mayMoveTo(remote)) return
        // The next change to the list tries again.
        val parts = runCatchingCloud { cloud.watch(remote).first() }.getOrNull()?.withNamesFrom(emptyMap()) ?: return
        val state = _state.value
        val group = state.groups?.firstOrNull { it.id == remote.groupId } ?: return
        val role = group.roleOf(state.account?.id.orEmpty()) ?: return
        if (CAMP_PART !in parts || remote.key in leaving) return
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

    /**
     * Any group can have a camp with the id of one from another group. It is the same camp only once it is gone from
     * where it was, which takes a lead there. Nobody else can put anything in the group of the user's own devices.
     */
    private suspend fun mayMoveTo(remote: CloudCamp): Boolean {
        val before =
            _state.value.shared.values
                .firstOrNull { it.cloudId == remote.id && it.groupId != remote.groupId }
        if (before == null || remote.groupId == _state.value.account?.id) return true
        // It is added to the new group first and then taken out of the old one.
        repeat(2) { attempt ->
            if (attempt > 0) delay(RETRY_MS)
            val there = runCatchingCloud { cloud.fetch(CloudCamp(before.groupId, before.cloudId)) }.getOrNull() ?: return false
            if (there.isEmpty()) return true
        }
        return false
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
        if (camp.campId in storage.loadSettings()?.deletedCamps.orEmpty()) {
            storage.changeSettings { copy(deletedCamps = deletedCamps - camp.campId) }
        }
        _state.update { it.copy(shared = it.shared - camp.campId, unsent = it.unsent - camp.campId) }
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
    ) = takeTypes(camp.customPresets, shared, exceptId = camp.id)

    private fun takeTypes(
        types: List<TentPreset>,
        shared: Set<String>,
    ) = takeTypes(types, shared, exceptId = null)

    /** The types that had to move away change in all camps but [exceptId]. */
    private fun takeTypes(
        types: List<TentPreset>,
        shared: Set<String>,
        exceptId: String?,
    ) {
        val before = planner.value
        val others = (before.camps.filter { it.id != before.project.id } + before.project).filter { it.id != exceptId }
        val taken = takeTypes(before.presets, types, shared, others, before.ownTents) { newId("custom_") }
        if (taken.presets.toSet() == before.presets.toSet()) return
        planner.update { it.copy(presets = taken.presets) }
        session.camps.saveInventory()
        if (taken.moved.isEmpty()) return
        val tents = before.ownTents.map { it.withTypeIds(taken.moved) }
        planner.update { it.copy(ownTents = tents) }
        storage.changeSettings { copy(tents = tents) }
        others.forEach { other ->
            val moved = other.withTypeIds(taken.moved)
            if (moved == other) return@forEach
            if (other.id == before.project.id) session.takeIn { it.withTypeIds(taken.moved) } else session.camps.put(moved)
        }
    }

    private sealed interface Event {
        data object Edited : Event

        /** The time to collect changes is over. */
        data object Due : Event

        class SendNow(
            val done: CompletableDeferred<Unit>,
        ) : Event

        data object RoleChanged : Event

        data class Remote(
            val parts: CampParts,
            val rev: Long,
            /** It was fetched to try a push again. */
            val again: Boolean = false,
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

        /** The server told something else while a push was on its way; nobody knows which of them came last. */
        private var overtaken = false
        private var failures = 0
        private var listed = SyncedCamp.OUTDATED
        private var job: Job? = null

        /** Who has the camp open; null until the group's list has told. */
        private val here = MutableStateFlow<Map<String, Long>?>(null)
        private var othersHere = false
        private var collecting: Job? = null
        private var checkedAtStart = false

        /** There was something to send while a push was on its way. */
        private var more = false
        private val waiting = mutableListOf<CompletableDeferred<Unit>>()

        private val camp get() = _state.value.shared[campId]
        private val isOpen get() = planner.value.project.id == campId

        fun start() {
            if (job != null) return
            job =
                scope.launch {
                    launch { sendEdits() }
                    launch { listen() }
                    launch { followOthers() }
                    for (event in events) {
                        when (event) {
                            Event.Edited -> collect()
                            Event.Due -> push()
                            is Event.SendNow -> push().also { waiting += event.done }
                            Event.RoleChanged -> camp?.let { if (!it.role.canPlan) takeIn(it.base, it.rev) }
                            is Event.Remote -> onRemote(event)
                            is Event.Pushed -> onPushed(event)
                        }
                        if (inFlight == null) {
                            waiting.forEach { it.complete(Unit) }
                            waiting.clear()
                        }
                    }
                }
        }

        fun stop() {
            job?.cancel()
            collecting?.cancel()
        }

        fun sendNow() = CompletableDeferred<Unit>().also { events.trySend(Event.SendNow(it)) }

        suspend fun fetchNow() {
            val rev = listed
            val camp = camp?.takeIf { !isOpen && rev != SyncedCamp.OUTDATED && it.rev != rev } ?: return
            runCatchingCloud { cloud.fetch(CloudCamp(camp.groupId, camp.cloudId)) }.onSuccess { events.send(Event.Remote(it, rev)) }
        }

        /** For [SyncState.unsent]. */
        private fun noteUnsent() {
            val camp = camp ?: return
            val local = planner.value.camp(campId)
            val yes = local != null && camp.role.canPlan && changesSince(camp.base, local, planner.value.presets).isNotEmpty()
            if (yes == campId in _state.value.unsent) return
            _state.update { it.copy(unsent = if (yes) it.unsent + campId else it.unsent - campId) }
        }

        fun roleChanged() {
            events.trySend(Event.RoleChanged)
        }

        /** What the group's list says about the camp. */
        fun seen(remote: CloudCamp) {
            listed = remote.rev
            here.value = remote.here
            val camp = camp ?: return
            if (isOpen || camp.rev == remote.rev) return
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

        /** Waits for more changes before they are sent together. */
        private fun collect() {
            // Changes from before a restart have waited long enough, and a deleted camp has nothing to collect.
            if (!checkedAtStart || planner.value.camp(campId) == null) {
                checkedAtStart = true
                return push()
            }
            noteUnsent()
            // Alone, every change starts the wait again.
            if (othersHere && collecting?.isActive == true) return
            collecting?.cancel()
            collecting =
                scope.launch {
                    delay(if (othersHere) TOGETHER_MS else ALONE_MS)
                    events.send(Event.Due)
                }
        }

        /**
         * Notices who else has the camp open, and tells them about this device. Alone, it says so only once; it repeats
         * it while others are there, as a device that lost its connection or crashed can't say that it went.
         */
        private suspend fun followOthers() {
            val isHere = combine(planner.map { it.project.id == campId }, inFront, Boolean::and).distinctUntilChanged()
            var arriving = false
            combine(isHere.onEach { arriving = it }, here.filterNotNull(), ::Pair).collectLatest { (isHere, devices) ->
                val remote = camp?.let { CloudCamp(it.groupId, it.cloudId) } ?: return@collectLatest
                while (true) {
                    val ages = devices.mapValues { now() - it.value }
                    val others = ages.filter { it.key != device && it.value < GONE_MS }
                    val mine = ages[device]
                    if (others.isNotEmpty() && !othersHere) sendNow()
                    othersHere = others.isNotEmpty()
                    if (!isHere) {
                        // Alone, nobody needs to know.
                        if (mine != null && othersHere) runCatchingCloud { cloud.depart(remote, device) }
                    } else if (mine == null || (mine >= REPEAT_MS && (othersHere || arriving))) {
                        val gone = ages.keys - others.keys - device
                        if (runCatchingCloud { cloud.arrive(remote, device, gone) }.isSuccess) arriving = false else delay(RETRY_MS)
                    } else {
                        arriving = false
                    }
                    if (!othersHere) return@collectLatest
                    val repeat = mine?.takeIf { isHere }?.let { REPEAT_MS - it }?.takeIf { it > 0 } ?: REPEAT_MS
                    delay(minOf(repeat, GONE_MS - others.values.max()).coerceAtLeast(1))
                }
            }
        }

        /** The open camp follows every change, which the others don't need: they are fetched now and then. */
        private suspend fun listen() =
            planner.map { it.project.id == campId }.distinctUntilChanged().collectLatest { open ->
                val cloudCamp = camp?.let { CloudCamp(it.groupId, it.cloudId) } ?: return@collectLatest
                if (open) {
                    cloud.watch(cloudCamp).keepTrying().collect { events.send(Event.Remote(it, SyncedCamp.OUTDATED)) }
                } else {
                    if (listed != SyncedCamp.OUTDATED && listed != camp?.rev) fetches.trySend(Unit)
                    for (fetch in fetches) {
                        val rev = listed
                        // The group's listener has it already; asking the server would count as another read.
                        runCatchingCloud { cloud.watch(cloudCamp).first() }
                            .onSuccess {
                                events.send(Event.Remote(it, rev))
                                // Not after every single change, nobody is looking.
                                delay(FETCH_MS)
                            }.onFailure {
                                delay(RETRY_MS)
                                fetches.trySend(Unit)
                            }
                    }
                }
            }

        private fun onRemote(event: Event.Remote) {
            // The server's news may be faster than its answer.
            if (inFlight?.changes?.onTopOf(event.parts) == Rebased(emptyList(), lostToRemoval = false)) inFlight = null
            if (inFlight != null) overtaken = true
            takeIn(event.parts, event.rev)
            noteUnsent()
            if (event.again || more) push()
        }

        /** Puts the state [fromServer] under the user's own changes. */
        private fun takeIn(
            fromServer: CampParts,
            rev: Long,
        ) {
            val camp = camp ?: return
            val remote = fromServer.withNamesFrom(camp.base)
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
            collecting?.cancel()
            collecting = null
            val camp = camp ?: return
            if (!camp.role.canPlan) return
            more = inFlight != null
            if (more) return
            val state = planner.value
            val local = state.camp(campId) ?: return deleted(camp)
            val changes = changesSince(camp.base, local, state.presets)
            noteUnsent()
            if (changes.isEmpty()) return
            if (isOpen) session.camps.writeOpen()
            val push = Push(++pushes, changes)
            inFlight = push
            // Without a connection some requests wait instead of failing.
            scope.launch {
                delay(NOW_MS)
                if (inFlight === push) _state.update { it.copy(offline = true) }
            }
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
            // Missing for another reason, for example because its row can't be read: the others keep it.
            if (camp.campId !in storage.loadSettings()?.deletedCamps.orEmpty()) return
            val own =
                _state.value.groups
                    ?.firstOrNull { it.personal }
                    ?.id
            if (camp.groupId == own) running?.launch { removeOwn(camp) }
        }

        private suspend fun onPushed(event: Event.Pushed) {
            // A snapshot may have confirmed it before.
            val push = inFlight?.takeIf { it.number == event.number } ?: return
            if (event.problem == null) {
                confirm(push)
                if (overtaken) fetchAgain()
                if (more) push()
                return
            }
            inFlight = null
            _state.update { it.copy(offline = event.problem == CloudProblem.OFFLINE) }
            // Not allowed any more: the list of groups brings the new role. Trying again changes nothing.
            if (event.problem == CloudProblem.DENIED) return
            // At first somebody was just a little faster.
            delay(minOf(RETRY_MS * failures++, MAX_RETRY_MS))
            val camp = camp ?: return
            runCatchingCloud { cloud.fetch(CloudCamp(camp.groupId, camp.cloudId)) }
                .onSuccess { events.send(Event.Remote(it, SyncedCamp.OUTDATED, again = true)) }
                .onFailure { events.send(Event.Due) }
        }

        private suspend fun fetchAgain() {
            val camp = camp ?: return
            runCatchingCloud { cloud.fetch(CloudCamp(camp.groupId, camp.cloudId)) }.onSuccess {
                overtaken = false
                takeIn(it, SyncedCamp.OUTDATED)
            }
        }

        private fun confirm(push: Push) {
            inFlight = null
            failures = 0
            _state.update { it.copy(offline = false) }
            val camp = camp ?: return
            // If nobody else sent anything in between, the list will have the next number.
            val rev = if (camp.rev > 0) camp.rev + 1 else camp.rev
            link(camp.copy(base = camp.base.with(push.changes), rev = rev))
            noteUnsent()
        }
    }

    private companion object {
        const val EDIT_PAUSE_MS = 400L
        const val RETRY_MS = 3_000L
        const val MAX_RETRY_MS = 60_000L

        /** How long the user has to stop before changes are sent while nobody else has the camp open. */
        const val ALONE_MS = 2 * 60_000L

        /** How long changes are collected while somebody else has it open. */
        const val TOGETHER_MS = 5_000L

        /** How often a camp that is not open is fetched at most. */
        const val FETCH_MS = 5 * 60_000L
        const val SEND_MS = 3_000L

        /** How long the user may have to wait when they ask for something and watch. */
        const val NOW_MS = 10_000L

        /** After this time a device says again that it is there, and without that it counts as gone. */
        const val REPEAT_MS = 20 * 60_000L
        const val GONE_MS = 30 * 60_000L
        const val MOVE_MS = 5_000L

        suspend fun <T> runCatchingCloud(block: suspend () -> T): Result<T> =
            try {
                Result.success(block())
            } catch (e: CloudException) {
                Result.failure(e)
            }
    }
}

private const val LISTEN_AGAIN_MS = 3_000L

/** A listener that ends with an error, for example after a long time offline, is started again. */
internal fun <T> Flow<T>.keepTrying(): Flow<T> =
    retryWhen { cause, attempt ->
        if (cause !is CloudException) return@retryWhen false
        delay(minOf(LISTEN_AGAIN_MS * (attempt + 1), 60_000L))
        true
    }

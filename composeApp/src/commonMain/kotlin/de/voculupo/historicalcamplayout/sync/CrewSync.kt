package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.AppSettings
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.state.CampSession
import de.voculupo.historicalcamplayout.features.planner.state.changeSettings
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps the camp people and their tents the same on the user's own devices, next to the camps ([CampSync]). They change
 * rarely and nobody else sees them, so they are one small document that is merged like a camp, without its workers.
 */
internal class CrewSync(
    private val session: CampSession,
    private val storage: ProjectStorage,
    private val cloud: CampCloud,
    /** Adds tent types to the ones on this device; the second list has the ids that only follow the server. */
    private val takeTypes: (List<TentPreset>, Set<String>) -> Unit,
) {
    /** Something is on its way to the server. */
    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    /** The user leaves the app or asks for it: nobody waits for more changes. */
    private val hurry = MutableStateFlow(false)

    private val planner get() = session.state

    fun hurry(yes: Boolean) {
        hurry.value = yes
    }

    /** Returns once nothing is waiting any more; without a connection that can take forever. */
    suspend fun sent() {
        sending.first { !it }
    }

    /** Syncs through the group for the user's own devices until cancelled. */
    @OptIn(FlowPreview::class)
    suspend fun run(groupId: String) {
        val doc = CloudCamp(groupId, CREW)
        val local =
            planner
                .map { Triple(it.crew, it.ownTents, it.presets) }
                .distinctUntilChanged()
                .debounce(EDIT_PAUSE_MS)
        try {
            combine(cloud.watch(doc).keepTrying(), local) { remote, _ -> remote }.collectLatest { remote ->
                if (remote.isEmpty()) begin(doc) else merge(doc, remote)
            }
        } finally {
            _sending.value = false
        }
    }

    private fun local(): Crew = planner.value.run { crewOf(crew, ownTents, presets) }

    /** The first device with any people or tents. */
    private suspend fun begin(doc: CloudCamp) {
        val crew = local()
        if (crew.people.isEmpty() && crew.tents.isEmpty()) return
        send { cloud.addCamp(doc, crew.toParts()) }
    }

    private suspend fun merge(
        doc: CloudCamp,
        fromServer: CampParts,
    ) {
        val saved =
            storage
                .loadSettings()
                ?.syncedCrew
                ?.takeIf { it.groupId == doc.groupId }
                ?.base
        val remote = fromServer.withNamesFrom(saved.orEmpty())
        val mine =
            if (saved == null) {
                // Without a common past nothing counts as removed or changed: both keep what they have.
                val there = remote.readable()
                val moved = local().sameAs(remote.toCrew())
                renumber(moved)
                changesBetween(there, local().withIds(moved).toParts(), remote).filterIsInstance<PartChange.Add>()
            } else {
                changesBetween(saved.readable(), local().toParts(), saved)
            }
        val kept = mine.onTopOf(remote).changes
        val followed =
            saved
                ?.keys
                .orEmpty()
                .map { it.removePrefix(TYPE) }
                .toSet()
        take(remote.with(kept).toCrew(), SyncedCrew(doc.groupId, remote), followed)
        if (kept.isEmpty()) {
            _sending.value = false
            return
        }
        _sending.value = true
        withTimeoutOrNull(COLLECT_MS) { hurry.first { it } }
        // The listener brings the new state, which ends this or starts it again.
        send { cloud.push(doc, kept) }
    }

    /** Only what this version of the app understands. */
    private fun CampParts.readable(): CampParts = toCrew().toParts()

    private suspend fun send(action: suspend () -> Unit) {
        _sending.value = true
        var tries = 0
        while (!isDone(action)) delay(minOf(RETRY_MS * ++tries, MAX_RETRY_MS))
        _sending.value = false
    }

    /** Also done when it is not allowed, as trying again changes nothing. */
    private suspend fun isDone(action: suspend () -> Unit): Boolean =
        try {
            action()
            true
        } catch (e: CloudException) {
            e.problem == CloudProblem.DENIED
        }

    private fun take(
        crew: Crew,
        synced: SyncedCrew,
        /** Tent types that came from the other devices before. */
        followed: Set<String>,
    ) {
        if (crew.types != local().types) takeTypes(crew.types, followed)
        planner.update {
            if (it.crew == crew.people &&
                it.ownTents == crew.tents
            ) {
                it
            } else {
                it.copy(crew = crew.people, ownTents = crew.tents)
            }
        }
        val settings = storage.loadSettings() ?: AppSettings()
        val next = settings.copy(crew = crew.people, tents = crew.tents, syncedCrew = synced)
        // All at once: a crash in between must not look like a change of the user's.
        if (next != settings) storage.changeSettings { next }
    }

    /** Puts people and tents under the ids that the other device gave them, at the camps too. */
    private fun renumber(moved: Map<String, String>) {
        if (moved.isEmpty()) return

        fun PlannerProject.renumbered(): PlannerProject =
            copy(
                // Somebody can't be at a camp twice.
                campers = campers.map { it.copy(id = moved[it.id] ?: it.id) }.distinctBy { it.id },
                assets = assets.map { asset -> asset.own?.let { asset.copy(own = it.withIds(moved)) } ?: asset },
            )
        if (!planner.value.viewOnly) {
            session.takeIn { it.renumbered() }
            if (planner.value.camps.any { it.id == planner.value.project.id }) session.camps.saveOpen()
        }
        session.camps.editOthers { renumbered() }
    }

    private companion object {
        const val EDIT_PAUSE_MS = 400L

        /** People are often entered one after the other. */
        const val COLLECT_MS = 5_000L
        const val RETRY_MS = 3_000L
        const val MAX_RETRY_MS = 60_000L
    }
}

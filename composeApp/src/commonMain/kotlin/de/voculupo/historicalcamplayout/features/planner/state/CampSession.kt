package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.Notice
import de.voculupo.historicalcamplayout.PlanChecker
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.sameIgnoringZoom
import de.voculupo.historicalcamplayout.sync.sameForGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The model behind both screens: the saved camps, the open one and its undo steps. [PlannerViewModel] and
 * [CampsViewModel] share one, so neither needs to know the other.
 *
 * Undo model:
 * - [mutateProject]: discrete edit, becomes its own undo step.
 * - [updateProjectLive]: continuous edit (slider, drag, pinch); no undo step yet.
 *   Pending live edits become one step on [commitHistory], before the next discrete edit, or before undo.
 * - Zoom ([PlannerProject.pixelsPerMeter]) is a view setting: never an undo step and never restored by undo.
 */
class CampSession internal constructor(
    storage: ProjectStorage,
) {
    internal val state = MutableStateFlow(PlannerUiState())
    private val history = UndoHistory()

    /** The saved camps, their templates and files. */
    val camps = CampLibrary(state, storage, show = ::show, editOpen = { mutateProject(transform = it) })

    /** The fixed group, and who is at the camps. */
    val campers = Campers(this, storage)

    internal val lastCommitted: PlannerProject? get() = history.lastCommitted

    /** Opens [project] with a clean slate: nothing selected, no undo steps. */
    internal fun show(project: PlannerProject) {
        state.update {
            it.copy(
                project = project,
                startCardDismissed = false,
                siteTooTight = false,
                selectedAssetIds = emptySet(),
                selectedRopeIndex = null,
                selectedZoneId = null,
                nightView = null,
                dragHints = null,
                currentTool = PlannerToolMode.Select,
                activePresetId = null,
                recentPresetIds = emptyList(),
                measurementStart = null,
                measurementEnd = null,
                pendingBlockZoneStart = null,
            )
        }
        resetHistory(state.value.project)
    }

    // --- Undo

    internal fun undo() {
        commitHistory()
        history.undo()?.let(::restoreFromHistory)
    }

    internal fun redo() {
        commitHistory()
        history.redo()?.let(::restoreFromHistory)
    }

    /**
     * Turns pending live edits into one undo step. Called when a slider is released, and implicitly
     * before every discrete edit and before undo/redo. No-op if nothing changed (zoom is ignored).
     */
    internal fun commitHistory() {
        val current = state.value.project
        val lastCommitted = history.lastCommitted
        if (lastCommitted != null && sameIgnoringZoom(lastCommitted, current)) return
        history.push(current)
        publishUndoFlags()
    }

    /** Drops pending live edits, as if they had never been made. The zoom stays. */
    internal fun cancelLiveEdit() {
        val committed = history.lastCommitted ?: return
        updateProjectLive { committed.copy(pixelsPerMeter = pixelsPerMeter) }
    }

    private fun restoreFromHistory(snapshot: PlannerProject) {
        state.update {
            it.copy(
                // Undo restores content, not the view: keep the current zoom.
                project = snapshot.copy(pixelsPerMeter = it.project.pixelsPerMeter),
                selectedAssetIds = emptySet(),
                selectedRopeIndex = null,
            )
        }
        publishUndoFlags()
        recomputeWarnings()
    }

    internal fun resetHistory(project: PlannerProject) {
        history.reset(project)
        publishUndoFlags()
        recomputeWarnings()
    }

    private fun publishUndoFlags() = state.update { it.copy(canUndo = history.canUndo, canRedo = history.canRedo) }

    // --- Edit plumbing

    /**
     * @param foldLiveEdits true when [transform] finishes the pending live edit (drag end + grid snap),
     * so both become one undo step. Otherwise pending live edits stay a separate step.
     */
    internal fun mutateProject(
        foldLiveEdits: Boolean = false,
        transform: PlannerProject.() -> PlannerProject,
    ) {
        if (!foldLiveEdits) commitHistory()
        updateProjectLive(transform)
        commitHistory()
    }

    /** Changes the plan and all its undo steps: undo would otherwise take back the tents but not their edited type. */
    internal fun changeWithHistory(transform: PlannerProject.() -> PlannerProject) {
        commitHistory()
        if (isViewOnly(state.value.project.transform())) return state.tell(Notice.VIEW_ONLY)
        updateProjectLive(transform)
        history.changeAll(transform)
    }

    internal fun updateProjectLive(transform: PlannerProject.() -> PlannerProject) {
        val current = state.value.project
        val next = current.transform()
        if (next == current) return
        if (isViewOnly(next)) return state.tell(Notice.VIEW_ONLY)
        state.update { it.copy(project = next) }
        recomputeWarnings()
    }

    private fun isViewOnly(next: PlannerProject) =
        state.value.let { it.project.id in it.viewOnlyCampIds && !sameForGroup(it.project, next) }

    /**
     * Takes in what somebody else changed in the open camp. All undo steps change with it, so undo takes back the
     * user's own edits only; an edit the user is in the middle of goes on. Changing a step takes a while on a phone,
     * so only the newest ones stay.
     */
    internal fun takeIn(transform: (PlannerProject) -> PlannerProject) {
        state.update { it.copy(project = transform(it.project)) }
        history.keepNewest(SHARED_UNDO_STEPS)
        history.changeAll(transform)
        recomputeWarnings()
    }

    internal fun recomputeWarnings() {
        val report = state.value.let { PlanChecker.evaluate(it.project, it.presets) }
        val people = state.value.let { CampPeople.issues(it.project, it.presets) }
        state.update {
            it.copy(
                warnings = report.issues + people,
                warningAssetIds = report.warningCollisions + people.flatMap { issue -> issue.assetIds },
                hardCollisionAssetIds = report.hardCollisions,
                hiddenRopeIndices = report.hiddenRopeIndices,
            )
        }
    }

    private companion object {
        const val SHARED_UNDO_STEPS = 20
    }
}

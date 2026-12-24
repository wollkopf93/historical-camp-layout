package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.CampPlans
import de.voculupo.historicalcamplayout.CampStatus
import de.voculupo.historicalcamplayout.Notice
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.Screen
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.newId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlin.concurrent.Volatile

/**
 * The camps around the open plan: saving, opening, creating, templates and project files. Shares [uiState] with
 * [CampSession], which owns the plan and its undo steps: [show] opens another project there and starts its
 * undo history over, [editOpen] changes the open one as one undo step.
 */
class CampLibrary internal constructor(
    private val uiState: MutableStateFlow<PlannerUiState>,
    private val storage: ProjectStorage,
    private val show: (PlannerProject) -> Unit,
    private val editOpen: (PlannerProject.() -> PlannerProject) -> Unit,
) {
    @Volatile private var lastDeletedId: String? = null

    /** Saves the open camp. False (and the user is told) when it could not be written. */
    fun saveOpen(): Boolean = writeOpen().also { if (!it) uiState.tell(Notice.SAVE_FAILED) }

    /** A new camp is written only once there is something in it. */
    internal fun writeOpen(): Boolean {
        val state = uiState.value
        val untouched = state.project.copy(id = "", pixelsPerMeter = PlannerDomainOps.DEFAULT_PIXELS_PER_METER) == PlannerProject()
        return (untouched && state.camps.none { it.id == state.project.id }) || write(state.project)
    }

    /** Writes the tent types; the user is told when that fails. */
    internal fun saveInventory() {
        runCatching { storage.saveInventory(uiState.value.presets) }.onFailure { uiState.tell(Notice.SAVE_FAILED) }
    }

    private fun store(camp: PlannerProject) {
        if (!write(camp)) uiState.tell(Notice.SAVE_FAILED)
    }

    /** Changes and saves the camps and templates that are not open. */
    internal fun editOthers(transform: PlannerProject.() -> PlannerProject) {
        val state = uiState.value
        state.camps.filter { it.id != state.project.id }.forEach { camp -> camp.transform().takeIf { it != camp }?.let(::store) }
    }

    /** When writing fails the camp still stays in the overview, so its edits last until the app closes. */
    private fun write(camp: PlannerProject): Boolean {
        val saved = runCatching { storage.saveProject(camp) }.isSuccess
        // An autosave that was already running must not bring a deleted camp back.
        if (camp.id == lastDeletedId) {
            runCatching { storage.deleteProject(camp.id) }.onFailure { uiState.tell(Notice.DELETE_FAILED) }
        } else {
            uiState.update { it.copy(camps = it.camps.filterNot { c -> c.id == camp.id } + camp) }
        }
        return saved
    }

    // --- Camps

    fun showOverview() {
        saveOpen()
        uiState.update { it.copy(backStack = Screen.CAMPS_ONLY, selectedAssetIds = emptySet(), selectedRopeIndex = null) }
    }

    fun open(id: String) {
        saveOpen()
        val state = uiState.value
        // The open camp keeps its undo steps.
        if (id != state.project.id) show(state.camps.firstOrNull { it.id == id } ?: return)
        uiState.update { it.copy(backStack = Screen.WITH_PLAN) }
    }

    /** Name, place, dates, status and notes of [details]; an empty id creates a camp, with the plan of [planFromId], and opens it. */
    fun saveDetails(
        details: PlannerProject,
        planFromId: String? = null,
    ) {
        val state = uiState.value
        val clean =
            details.copy(
                name =
                    details.name.trim().take(80).ifBlank {
                        PlannerProject().name
                    },
                place = details.place.trim(),
                notes = details.notes.trim(),
            )
        when (clean.id) {
            "" -> {
                saveOpen()
                val source = uiState.value.camps.firstOrNull { it.id == planFromId }
                val blank = PlannerProject(id = newId()).withDetails(clean)
                val camp = if (source == null) blank else CampPlans.withPlanOf(blank, source)
                store(camp)
                open(camp.id)
            }

            state.project.id -> {
                editOpen { withDetails(clean) }
                store(uiState.value.project)
            }

            else -> {
                state.camps.firstOrNull { it.id == clean.id }?.let { store(it.withDetails(clean)) }
            }
        }
    }

    /** Replaces the open camp's plan with a copy of another one's, as one undo step. */
    fun takePlan(fromId: String) {
        val source = uiState.value.camps.firstOrNull { it.id == fromId } ?: return
        editOpen { CampPlans.withPlanOf(this, source) }
        uiState.update { it.copy(selectedAssetIds = emptySet(), selectedRopeIndex = null) }
    }

    /** Keeps a copy of the camp's plan to start others from; later changes to either don't touch the other. */
    fun saveAsTemplate(
        id: String,
        name: String,
    ) {
        val camp = uiState.value.camps.firstOrNull { it.id == id } ?: return
        val clean = name.trim().take(80)
        if (clean.isBlank()) return
        store(CampPlans.withPlanOf(PlannerProject(id = newId(), name = clean, template = true), camp))
    }

    /** The copy is next year's camp: same plan and notes, no date yet. */
    fun duplicate(
        id: String,
        copySuffix: String,
    ) {
        val camp = uiState.value.camps.firstOrNull { it.id == id } ?: return
        store(
            camp
                .copy(id = newId(), name = "${camp.name} $copySuffix", startDate = null, endDate = null)
                .withStatus(CampStatus.DRAFT),
        )
    }

    fun delete(id: String) {
        lastDeletedId = id
        if (runCatching { storage.deleteProject(id) }.isFailure) {
            // Still on disk, so it stays in the overview and can be saved again.
            lastDeletedId = null
            return uiState.tell(Notice.DELETE_FAILED)
        }
        uiState.update { it.copy(camps = it.camps.filterNot { c -> c.id == id }) }
        if (id == uiState.value.project.id) show(PlannerProject(id = newId()))
    }

    private fun PlannerProject.withDetails(from: PlannerProject) =
        copy(
            name = from.name,
            place = from.place,
            startDate = from.startDate,
            endDate = from.endDate,
            draft = from.draft,
            application = from.application,
            notes = from.notes,
        )

    fun exportFile() {
        val state = uiState.value
        storage.exportProjectFile(PlannerDomainOps.withCustomPresets(state.project, state.presets)) { uiState.tell(Notice.EXPORT_FAILED) }
    }

    fun shareFile() {
        val state = uiState.value
        storage.shareProjectFile(PlannerDomainOps.withCustomPresets(state.project, state.presets)) { uiState.tell(Notice.EXPORT_FAILED) }
    }

    /** Adds the camp in a file the user picks and opens it, with the tent types the file brings along. */
    fun importFile() {
        storage.importProjectFile { imported ->
            if (imported == null) return@importProjectFile uiState.tell(Notice.IMPORT_FAILED)
            saveOpen()
            val (adopted, newTypes) = PlannerDomainOps.adoptCustomPresets(imported, uiState.value.presets) { newId("custom_") }
            if (newTypes.isNotEmpty()) {
                uiState.update { state -> state.copy(presets = (state.presets + newTypes).sortedBy { it.name }) }
                saveInventory()
            }
            val presets = uiState.value.presets.associateBy { it.id }
            // A new id: the file may be an export of a camp that is still here.
            val camp = PlannerDomainOps.sanitized(adopted, presets).copy(id = newId())
            store(camp)
            open(camp.id)
            // Files from before the types were exported along.
            if (adopted.assets.any { it.presetId !in presets }) uiState.tell(Notice.IMPORT_MISSING_TYPES)
        }
    }
}

/** The UI shows [notice] until the user dismisses it. */
internal fun MutableStateFlow<PlannerUiState>.tell(notice: Notice) = update { it.copy(notice = notice) }

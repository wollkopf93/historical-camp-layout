package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.CampPlans
import de.voculupo.historicalcamplayout.CampSetup
import de.voculupo.historicalcamplayout.CampStatus
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.Notice
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.PendingImport
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.Screen
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.newId
import de.voculupo.historicalcamplayout.fileName
import de.voculupo.historicalcamplayout.namesPeople
import de.voculupo.historicalcamplayout.readCampFile
import de.voculupo.historicalcamplayout.sync.sameForGroup
import de.voculupo.historicalcamplayout.toJson
import de.voculupo.historicalcamplayout.withoutPeople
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
        // A new camp starts with the group on its list, which alone is nothing to keep.
        val campers = if (state.project.campers == CampPeople.everybody(state.crew)) emptyList() else state.project.campers
        val blank = state.project.copy(id = "", pixelsPerMeter = PlannerDomainOps.DEFAULT_PIXELS_PER_METER, campers = campers)
        val untouched = blank == PlannerProject()
        return (untouched && state.camps.none { it.id == state.project.id }) || write(state.project)
    }

    /** Writes the tent types; the user is told when that fails. */
    internal fun saveInventory() {
        runCatching { storage.saveInventory(uiState.value.presets) }.onFailure { uiState.tell(Notice.SAVE_FAILED) }
    }

    private fun store(camp: PlannerProject) {
        if (mayStore(camp)) put(camp) else uiState.tell(Notice.VIEW_ONLY)
    }

    private fun mayStore(camp: PlannerProject): Boolean {
        val before = uiState.value.camps.firstOrNull { it.id == camp.id }
        return before == null || camp.id !in uiState.value.viewOnlyCampIds || sameForGroup(before, camp)
    }

    /** Saves a camp as it came from the group. */
    internal fun put(camp: PlannerProject) {
        if (!write(camp)) uiState.tell(Notice.SAVE_FAILED)
    }

    /** Changes and saves the camps and templates that are not open. */
    internal fun editOthers(transform: PlannerProject.() -> PlannerProject) {
        val state = uiState.value
        state.camps.filter { it.id != state.project.id }.forEach { camp ->
            camp.transform().takeIf { it != camp && mayStore(it) }?.let(::put)
        }
    }

    /** Changes one camp, as an undo step when it is the open one. */
    internal fun edit(
        id: String,
        transform: PlannerProject.() -> PlannerProject,
    ) {
        val state = uiState.value
        if (id == state.project.id) {
            editOpen(transform)
            store(uiState.value.project)
        } else {
            state.camps.firstOrNull { it.id == id }?.let { camp -> camp.transform().takeIf { it != camp }?.let(::store) }
        }
    }

    /** An empty camp with the whole group. */
    internal fun newCamp() = PlannerProject(id = newId(), campers = CampPeople.everybody(uiState.value.crew))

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
                val blank = newCamp().withDetails(clean)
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

    /** The copy is next year's camp: same plan and notes, no date yet. It opens, as the user wants to go on with it. */
    fun duplicate(
        id: String,
        copySuffix: String,
    ) {
        val camp = uiState.value.camps.firstOrNull { it.id == id } ?: return
        val copyId = newId()
        store(
            camp
                .copy(
                    id = copyId,
                    name = "${camp.name} $copySuffix",
                    startDate = null,
                    endDate = null,
                    campers = CampPeople.nextTime(camp, uiState.value.crew),
                ).withStatus(CampStatus.DRAFT),
        )
        open(copyId)
    }

    fun delete(id: String) {
        lastDeletedId = id
        if (runCatching { storage.deleteProject(id) }.isFailure) {
            // Still on disk, so it stays in the overview and can be saved again.
            lastDeletedId = null
            return uiState.tell(Notice.DELETE_FAILED)
        }
        // Syncing takes only these away from the user's other devices, not a camp that merely couldn't be read.
        if (storage.loadSyncedCamps().any { it.campId == id }) storage.changeSettings { copy(deletedCamps = deletedCamps + id) }
        uiState.update { it.copy(camps = it.camps.filterNot { c -> c.id == id }) }
        if (id == uiState.value.project.id) show(newCamp())
    }

    private fun PlannerProject.withDetails(from: PlannerProject) =
        CampPeople.withDates(this, from.startDate, from.endDate).copy(
            name = from.name,
            place = from.place,
            draft = from.draft,
            application = from.application,
            notes = from.notes,
        )

    private fun openCampFile(withNames: Boolean) =
        uiState.value
            .let { PlannerDomainOps.withCustomPresets(it.project, it.presets) }
            .let { if (withNames) it else it.withoutPeople() }

    /** Without names the list of people is left out. */
    fun exportFile(withNames: Boolean = false) = storage.exportProjectFile(CAMP_FILE, openCampFile(withNames).toJson(), ::exportFailed)

    fun shareFile(withNames: Boolean = false) =
        openCampFile(withNames).let { storage.shareProjectFile("${it.fileName()}.json", it.toJson(), ::exportFailed) }

    val canShare: Boolean get() = storage.canShare

    /** Every camp and template and the user's tent types, in one file for another device. */
    fun exportSetup(withNames: Boolean = true) = storage.exportProjectFile(SETUP_FILE, setupFile(withNames), ::exportFailed)

    fun shareSetup(withNames: Boolean = true) = storage.shareProjectFile(SETUP_FILE, setupFile(withNames), ::exportFailed)

    /** False when there are no names in it that could be kept back. */
    val setupNamesPeople: Boolean get() =
        uiState.value.let { it.crew.isNotEmpty() || it.ownTents.isNotEmpty() || (it.camps + it.project).any { camp -> camp.namesPeople } }

    private fun setupFile(withNames: Boolean): String {
        saveOpen()
        val state = uiState.value
        val types = state.presets.filter { it.userModified }
        return if (withNames) {
            CampSetup(state.camps, types, state.crew, state.ownTents).toJson()
        } else {
            CampSetup(state.camps.map { it.withoutPeople() }, types).toJson()
        }
    }

    private fun exportFailed() = uiState.tell(Notice.EXPORT_FAILED)

    /** Adds what is in a file the user picks: one camp, which then opens, or a whole setup. */
    fun importFile() {
        storage.importProjectFile { text ->
            val file = text?.let(::readCampFile) ?: return@importProjectFile uiState.tell(Notice.IMPORT_FAILED)
            saveOpen()
            val result = uiState.value.let { CampImport(file, it.camps, it.presets) }
            if (result.campConflicts.isEmpty() && result.typeConflicts.isEmpty()) {
                finishImport(file, result)
            } else {
                uiState.update { it.copy(pendingImport = PendingImport(file, result.campConflicts, result.typeConflicts)) }
            }
        }
    }

    /** The user's answer to [PlannerUiState.pendingImport]; without [replace] both versions stay. */
    fun resolveImport(
        replace: Boolean,
        copySuffix: String,
    ) {
        val file = uiState.value.pendingImport?.file ?: return
        cancelImport()
        saveOpen()
        finishImport(file, uiState.value.let { CampImport(file, it.camps, it.presets, replace, copySuffix) })
    }

    fun cancelImport() = uiState.update { it.copy(pendingImport = null) }

    private fun finishImport(
        file: CampSetup,
        result: CampImport,
    ) {
        val before = uiState.value
        val newTypes = result.presets != before.presets
        if (newTypes) {
            uiState.update { it.copy(presets = result.presets.sortedBy { type -> type.name }) }
            saveInventory()
        }
        takeCrew(file.crew, result.tents)
        // The open plan first, or saving it would undo its replacement.
        result.camps.firstOrNull { it.id == before.project.id }?.let { if (newTypes || it != before.project) show(it) }
        // A camp that was deleted here may come back from a file.
        if (result.camps.any { it.id == lastDeletedId }) lastDeletedId = null
        (result.camps - before.camps.toSet()).forEach(::store)
        if (file.isSetup) {
            showOverview()
            if (uiState.value.notice == null) uiState.tell(Notice.IMPORT_DONE)
        } else {
            open(result.importedIds.single())
        }
        // Files from before the types were exported along.
        if (result.missesTypes) uiState.tell(Notice.IMPORT_MISSING_TYPES)
    }

    /** Adds the people and tents the group here does not have yet. */
    private fun takeCrew(
        members: List<CrewMember>,
        tents: List<OwnTent>,
    ) {
        val state = uiState.value
        val crew = state.crew + members.filter { member -> state.crew.none { it.id == member.id } }
        val own = state.ownTents + tents.filter { tent -> state.ownTents.none { it.id == tent.id } }
        if (crew == state.crew && own == state.ownTents) return
        uiState.update { it.copy(crew = crew, ownTents = own) }
        storage.changeSettings { copy(crew = crew, tents = own) }
    }

    private companion object {
        const val CAMP_FILE = "historical_camp_project_exchange.json"
        const val SETUP_FILE = "lagerplaner_setup.json"
    }
}

/** The UI shows [notice] until the user dismisses it. */
internal fun MutableStateFlow<PlannerUiState>.tell(notice: Notice) = update { it.copy(notice = notice) }

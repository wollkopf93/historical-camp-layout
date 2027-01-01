package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap
import de.voculupo.historicalcamplayout.sync.SyncedCamp
import java.util.concurrent.ConcurrentHashMap

/** Test double for [ProjectStorage]: keeps the "saved" project in memory so a second ViewModel can reload it. */
class InMemoryStorage : ProjectStorage {
    val camps = ConcurrentHashMap<String, PlannerProject>()

    /** The camp saved last. */
    @Volatile var saved: PlannerProject? = null
        set(value) {
            field = value
            if (value != null) camps[value.id] = value
        }

    override fun saveProject(project: PlannerProject) {
        saved = project
    }

    override fun loadProjects(): List<PlannerProject> = camps.values.toList()

    override fun deleteProject(id: String) {
        camps.remove(id)
    }

    /** The text of the file exported last. */
    var exported = ""

    override fun exportProjectFile(
        fileName: String,
        text: String,
        onFailed: () -> Unit,
    ) {
        exported = text
    }

    /** The next import reads what [other] exported. */
    fun importFrom(other: InMemoryStorage) {
        importText = other.exported
    }

    var importText: String? = null

    /** What the next import "reads": a project, null for an unreadable file. Unset = the user cancels. */
    var importResult: Result<PlannerProject?>? = null

    override fun importProjectFile(onImported: (String?) -> Unit) {
        importText?.let(onImported) ?: importResult?.let { onImported(it.getOrNull()?.toJson()) }
    }

    /** The user's own tent types, as saved last. */
    var types: List<TentPreset> = emptyList()

    override fun saveInventory(presets: List<TentPreset>) {
        types = presets.filter { it.userModified }
    }

    override fun loadInventory(): List<TentPreset>? = null

    var seenHints: Set<String> = setOf(OnboardingHint.INTRO, OnboardingHint.WARNING_LEGEND)

    override fun saveSeenHints(hints: Set<String>) {
        seenHints = hints
    }

    override fun loadSeenHints(): Set<String> = seenHints

    var settings: AppSettings? = null

    override fun saveSettings(settings: AppSettings) {
        this.settings = settings
    }

    override fun loadSettings(): AppSettings? = settings

    /** As on Android, where the menus offer sharing. */
    override var canShare = false

    override fun exportProjectPng(
        image: ImageBitmap,
        onFailed: () -> Unit,
    ) = Unit

    /** Name and content of the application sheet exported last. */
    var exportedPdf: Pair<String, ByteArray>? = null

    override fun exportPdf(
        fileName: String,
        pdf: ByteArray,
        onFailed: () -> Unit,
    ) {
        exportedPdf = fileName to pdf
    }

    private val syncedCamps = ConcurrentHashMap<String, SyncedCamp>()

    override fun loadSyncedCamps(): List<SyncedCamp> = syncedCamps.values.toList()

    override fun saveSyncedCamp(camp: SyncedCamp) {
        syncedCamps[camp.campId] = camp
    }

    override fun deleteSyncedCamp(campId: String) {
        syncedCamps.remove(campId)
    }
}

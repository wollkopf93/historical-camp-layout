package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import de.voculupo.historicalcamplayout.sync.SyncedCamp
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.application_pdf
import lagerplaner.composeapp.generated.resources.export_file
import lagerplaner.composeapp.generated.resources.export_png
import lagerplaner.composeapp.generated.resources.import_file
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import javax.imageio.ImageIO

private const val PROJECT_EXCHANGE_FILE = "historical_camp_project_exchange.json"
private const val HINTS_FILE = "historical_camp_hints.json"
private const val SETTINGS_FILE = "historical_camp_settings.json"
private const val PNG_FILE = "historical_camp_project_export.png"

/** Built with LAGERPLANER_TEST=1: has its own camps next to the installed app, and syncs with the real server. */
internal val isTestVersion get() = System.getProperty("lagerplaner.test") == "true"

/** Where the camps are stored, and what [AppLock] guards. */
internal val campFolder = File(System.getProperty("user.home"), if (isTestVersion) "Lagerplaner Test" else "Lagerplaner")

internal class JvmProjectStorage(
    private val baseDir: File = campFolder,
) : ProjectStorage {
    private val store = CampStore(baseDir)

    override fun saveProject(project: PlannerProject) = store.saveCamp(project)

    override fun loadProjects(): List<PlannerProject> = store.loadCamps()

    override fun deleteProject(id: String) = store.deleteCamp(id)

    override fun exportProjectFile(
        fileName: String,
        text: String,
        onFailed: () -> Unit,
    ) {
        // A cancelled dialog means "don't export", not "write to a default location".
        val target = chooseFile(FileDialog.SAVE, title = Res.string.export_file, defaultName = fileName) ?: return
        runCatching { SafeFiles.write(target, text) }.onFailure { onFailed() }
    }

    override fun importProjectFile(onImported: (String?) -> Unit) {
        val file = chooseFile(FileDialog.LOAD, title = Res.string.import_file, defaultName = PROJECT_EXCHANGE_FILE) ?: return
        // Import must not move the user's chosen file aside, so it doesn't go through SafeFiles.read.
        onImported(runCatching { file.readText() }.getOrNull())
    }

    override fun loadSyncedCamps() = store.loadSyncedCamps()

    override fun saveSyncedCamp(camp: SyncedCamp) = store.saveSyncedCamp(camp)

    override fun deleteSyncedCamp(campId: String) = store.deleteSyncedCamp(campId)

    override fun saveInventory(presets: List<TentPreset>) = store.saveTentTypes(presets)

    override fun loadInventory(): List<TentPreset>? = store.loadTentTypes()

    override fun saveSeenHints(hints: Set<String>) {
        SafeFiles.write(File(baseDir, HINTS_FILE), PlannerJson.json.encodeToString(hints))
    }

    override fun loadSeenHints(): Set<String>? =
        SafeFiles.read(File(baseDir, HINTS_FILE)) { PlannerJson.json.decodeFromString<Set<String>>(it) }

    override fun saveSettings(settings: AppSettings) {
        SafeFiles.write(File(baseDir, SETTINGS_FILE), PlannerJson.json.encodeToString(settings))
    }

    override fun loadSettings(): AppSettings? =
        SafeFiles.read(File(baseDir, SETTINGS_FILE)) { PlannerJson.json.decodeFromString<AppSettings>(it) }

    override fun exportProjectPng(
        image: ImageBitmap,
        onFailed: () -> Unit,
    ) {
        val target = chooseFile(FileDialog.SAVE, title = Res.string.export_png, defaultName = PNG_FILE) ?: return
        runCatching { check(ImageIO.write(image.toAwtImage(), "png", target)) }.onFailure { onFailed() }
    }

    override fun exportPdf(
        fileName: String,
        pdf: ByteArray,
        onFailed: () -> Unit,
    ) {
        val target = chooseFile(FileDialog.SAVE, title = Res.string.application_pdf, defaultName = fileName) ?: return
        runCatching { target.writeBytes(pdf) }.onFailure { onFailed() }
    }
}

/** [mode] is [FileDialog.SAVE] or [FileDialog.LOAD]; null when the user cancels. */
private fun chooseFile(
    mode: Int,
    title: StringResource,
    defaultName: String,
): File? {
    val dialog =
        FileDialog(null as Frame?, runBlocking { getString(title) }, mode).apply {
            directory = campFolder.absolutePath
            file = defaultName
            isVisible = true
        }
    val chosen = dialog.file ?: return null
    return File(dialog.directory ?: "", chosen)
}

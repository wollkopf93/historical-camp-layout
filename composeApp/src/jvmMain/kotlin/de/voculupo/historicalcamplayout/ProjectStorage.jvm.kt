package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import lagerplaner.composeapp.generated.resources.Res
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

internal class JvmProjectStorage(
    private val baseDir: File = File(System.getProperty("user.home"), "Lagerplaner"),
) : ProjectStorage {
    private val store = CampStore(baseDir)

    override fun saveProject(project: PlannerProject) = store.saveCamp(project)

    override fun loadProjects(): List<PlannerProject> = store.loadCamps()

    override fun deleteProject(id: String) = store.deleteCamp(id)

    override fun exportProjectFile(
        project: PlannerProject,
        onFailed: () -> Unit,
    ) {
        // A cancelled dialog means "don't export", not "write to a default location".
        val target = chooseSaveFile(title = Res.string.export_file, defaultName = PROJECT_EXCHANGE_FILE) ?: return
        runCatching { SafeFiles.write(target, PlannerJson.json.encodeToString(project)) }.onFailure { onFailed() }
    }

    override fun importProjectFile(onImported: (PlannerProject?) -> Unit) {
        val file = chooseOpenFile(title = Res.string.import_file, defaultName = PROJECT_EXCHANGE_FILE) ?: return
        // Import must not move the user's chosen file aside, so it doesn't go through SafeFiles.read.
        onImported(runCatching { PlannerJson.json.decodeFromString<PlannerProject>(file.readText()) }.getOrNull())
    }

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
        val target = chooseSaveFile(title = Res.string.export_png, defaultName = PNG_FILE) ?: return
        runCatching { check(ImageIO.write(image.toAwtImage(), "png", target)) }.onFailure { onFailed() }
    }
}

private fun chooseSaveFile(
    title: StringResource,
    defaultName: String,
): File? {
    val dialog =
        FileDialog(null as Frame?, runBlocking { getString(title) }, FileDialog.SAVE).apply {
            directory = File(System.getProperty("user.home"), "Lagerplaner").absolutePath
            file = defaultName
            isVisible = true
        }
    val chosen = dialog.file ?: return null
    return File(dialog.directory ?: "", chosen)
}

private fun chooseOpenFile(
    title: StringResource,
    defaultName: String,
): File? {
    val dialog =
        FileDialog(null as Frame?, runBlocking { getString(title) }, FileDialog.LOAD).apply {
            directory = File(System.getProperty("user.home"), "Lagerplaner").absolutePath
            file = defaultName
            isVisible = true
        }
    val chosen = dialog.file ?: return null
    return File(dialog.directory ?: "", chosen)
}

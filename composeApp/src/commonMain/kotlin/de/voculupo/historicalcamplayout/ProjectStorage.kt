package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Keys stored by [ProjectStorage.saveSeenHints]. */
object OnboardingHint {
    const val INTRO = "intro"
    const val WARNING_LEGEND = "warning_legend"
}

/** Choices about the app itself, not about a camp. */
@Serializable
data class AppSettings(
    /** Null follows the system. */
    val darkTheme: Boolean? = null,
)

interface ProjectStorage {
    /** Creates or replaces the camp with this [PlannerProject.id]. */
    fun saveProject(project: PlannerProject)

    /** Every saved camp, in no particular order. */
    fun loadProjects(): List<PlannerProject>

    fun deleteProject(id: String)

    /** Lets the user pick a target. [onFailed] is called when writing fails, not when the user cancels. */
    fun exportProjectFile(
        project: PlannerProject,
        onFailed: () -> Unit,
    )

    /**
     * Lets the user pick a project file. [onImported] gets the project, or null when the file can't be read;
     * it is not called when the user cancels. Android's picker answers later, so this is a callback.
     */
    fun importProjectFile(onImported: (PlannerProject?) -> Unit)

    fun saveInventory(presets: List<TentPreset>)

    fun loadInventory(): List<TentPreset>?

    /** One-time onboarding pieces the user has already closed (see [OnboardingHint]). */
    fun saveSeenHints(hints: Set<String>)

    fun loadSeenHints(): Set<String>?

    fun saveSettings(settings: AppSettings)

    fun loadSettings(): AppSettings?

    /** Saves an image the planner canvas already rendered (see renderCampPng); [onFailed] as for the project file. */
    fun exportProjectPng(
        image: ImageBitmap,
        onFailed: () -> Unit,
    )

    /** True where the system can hand a file to another app (Android's share sheet). */
    val canShare: Boolean get() = false

    /** Offers the project file to other apps; only where [canShare]. */
    fun shareProjectFile(
        project: PlannerProject,
        onFailed: () -> Unit,
    ) = Unit

    /** Offers the image to other apps under [name], without ending; only where [canShare]. */
    fun shareProjectPng(
        name: String,
        image: ImageBitmap,
        onFailed: () -> Unit,
    ) = Unit
}

/** The camp's name as a file name every system accepts, without ending. */
fun PlannerProject.fileName(): String =
    name
        .map { if (it.isLetterOrDigit() || it in " -_") it else '_' }
        .joinToString("")
        .trim()
        .take(60)
        .trim()
        .ifBlank { "Lagerplaner" }

expect object ProjectStorageProvider {
    fun create(): ProjectStorage
}

object PlannerJson {
    val json =
        Json {
            prettyPrint = true
            ignoreUnknownKeys = true
        }
}

fun PlannerProject.toJson(): String = PlannerJson.json.encodeToString(this)

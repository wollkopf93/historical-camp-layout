package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Keys stored by [ProjectStorage.saveSeenHints]. */
object OnboardingHint {
    const val INTRO = "intro"
    const val WARNING_LEGEND = "warning_legend"
}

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

    /** Saves an image the planner canvas already rendered (see renderCampPng); [onFailed] as for the project file. */
    fun exportProjectPng(
        image: ImageBitmap,
        onFailed: () -> Unit,
    )
}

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

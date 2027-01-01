package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap
import de.voculupo.historicalcamplayout.sync.SyncedCamp
import de.voculupo.historicalcamplayout.sync.SyncedCrew
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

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
    val contact: Contact = Contact(),
    /** The fixed group; every new camp starts with all of them. */
    val crew: List<CrewMember> = emptyList(),
    /** Keep all camps the same on every device the user is signed in on. */
    val syncOwnCamps: Boolean = false,
    /** Camps whose copy the user kept here when another device deleted them; the own devices leave them out. */
    val onlyHere: Set<String> = emptySet(),
    /** Camps the user deleted here that the own devices still have to hear about. */
    val deletedCamps: Set<String> = emptySet(),
    /** The tents the group has, and whose they are. */
    val tents: List<OwnTent> = emptyList(),
    /** Who was in the groups the user leads when they last looked, by group; whoever is not in here is new. */
    val knownMembers: Map<String, Set<String>> = emptyMap(),
    /** What the user's other devices know of [crew] and [tents]; null before the first time. */
    val syncedCrew: SyncedCrew? = null,
)

/** Whom an organizer can ask. Belongs to the user, not to a camp, so it is never in an exported camp file. */
@Serializable
data class Contact(
    /** A person or a group. */
    val name: String = "",
    val email: String = "",
    val phone: String = "",
)

interface ProjectStorage {
    /** Creates or replaces the camp with this [PlannerProject.id]. */
    fun saveProject(project: PlannerProject)

    /** Every saved camp, in no particular order. */
    fun loadProjects(): List<PlannerProject>

    fun deleteProject(id: String)

    /** Lets the user pick a target. [onFailed] is called when writing fails, not when the user cancels. */
    fun exportProjectFile(
        fileName: String,
        text: String,
        onFailed: () -> Unit,
    )

    /**
     * Lets the user pick a project file. [onImported] gets its text, or null when the file can't be read;
     * it is not called when the user cancels. Android's picker answers later, so this is a callback.
     */
    fun importProjectFile(onImported: (String?) -> Unit)

    fun saveInventory(presets: List<TentPreset>)

    fun loadInventory(): List<TentPreset>?

    /** One-time onboarding pieces the user has already closed (see [OnboardingHint]). */
    fun saveSeenHints(hints: Set<String>)

    fun loadSeenHints(): Set<String>?

    fun saveSettings(settings: AppSettings)

    fun loadSettings(): AppSettings?

    /** What this device last knew of the camps it shares with a group. */
    fun loadSyncedCamps(): List<SyncedCamp> = emptyList()

    fun saveSyncedCamp(camp: SyncedCamp) = Unit

    /** The camp itself stays. */
    fun deleteSyncedCamp(campId: String) = Unit

    /** Saves an image the planner canvas already rendered (see renderCampPng); [onFailed] as for the project file. */
    fun exportProjectPng(
        image: ImageBitmap,
        onFailed: () -> Unit,
    )

    /** Saves the application sheet; [fileName] with its ending. */
    fun exportPdf(
        fileName: String,
        pdf: ByteArray,
        onFailed: () -> Unit,
    )

    /** True where the system can hand a file to another app (Android's share sheet). */
    val canShare: Boolean get() = false

    /** Offers the project file to other apps; only where [canShare]. */
    fun shareProjectFile(
        fileName: String,
        text: String,
        onFailed: () -> Unit,
    ) = Unit

    /** Offers the image to other apps under [name], without ending; only where [canShare]. */
    fun shareProjectPng(
        name: String,
        image: ImageBitmap,
        onFailed: () -> Unit,
    ) = Unit

    /** Offers the application sheet to other apps; only where [canShare]. */
    fun sharePdf(
        fileName: String,
        pdf: ByteArray,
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

object PlannerJson {
    val json =
        Json {
            prettyPrint = true
            ignoreUnknownKeys = true
        }
}

fun PlannerProject.toJson(): String = PlannerJson.json.encodeToString(this)

/** What an exported file holds: a whole setup, or one camp when it [isSetup] not. */
@Serializable
data class CampSetup(
    /** Without a default, so it is always in the file: [readCampFile] tells the two kinds of files apart by it. */
    val camps: List<PlannerProject>,
    /** The user's own and edited tent types. */
    val customPresets: List<TentPreset> = emptyList(),
    val crew: List<CrewMember> = emptyList(),
    val tents: List<OwnTent> = emptyList(),
    @Transient val isSetup: Boolean = true,
)

fun CampSetup.toJson(): String = PlannerJson.json.encodeToString(this)

/** Null when [text] is neither a setup nor a camp. */
fun readCampFile(text: String): CampSetup? =
    runCatching {
        val file = PlannerJson.json.parseToJsonElement(text).jsonObject
        if ("camps" in file) {
            PlannerJson.json.decodeFromJsonElement<CampSetup>(file)
        } else {
            CampSetup(listOf(PlannerJson.json.decodeFromJsonElement<PlannerProject>(file)), isSetup = false)
        }
    }.getOrNull()

package de.voculupo.historicalcamplayout

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import de.voculupo.historicalcamplayout.sync.SyncedCamp
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import java.io.File
import java.io.OutputStream

/** In the cache; the only folder other apps get to read, see share_paths.xml. */
private const val SHARE_DIR = "share"
private const val HINTS_FILE = "historical_camp_hints.json"
private const val SETTINGS_FILE = "historical_camp_settings.json"
private const val PNG_FILE = "historical_camp_project_export.png"

private const val DAY_MS = 24 * 60 * 60 * 1000L

/**
 * The system file picker. Pickers must be registered before the activity starts, so MainActivity calls
 * [register] in onCreate (again after every rotation). The picker can open any file the user can reach,
 * also ones other apps saved, which a MediaStore lookup of Downloads can't since Android 10.
 */
object AndroidFilePicker {
    private var open: ActivityResultLauncher<Array<String>>? = null
    private var createJson: ActivityResultLauncher<String>? = null
    private var createPng: ActivityResultLauncher<String>? = null
    private var createPdf: ActivityResultLauncher<String>? = null

    // shortcut: kept in memory, so a pick is lost if Android kills the app while the picker is open; rare, the user picks again.
    private var onPicked: ((Uri) -> Unit)? = null

    fun register(activity: ComponentActivity) {
        val handle = { uri: Uri? ->
            uri?.let { onPicked?.invoke(it) }
            onPicked = null
        }
        open = activity.registerForActivityResult(ActivityResultContracts.OpenDocument(), handle)
        createJson = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json"), handle)
        createPng = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("image/png"), handle)
        createPdf = activity.registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf"), handle)
    }

    // Any type: chat apps often send JSON as text/plain or octet-stream; a wrong file only fails to parse.
    fun open(onPicked: (Uri) -> Unit) = launch(onPicked) { open?.launch(arrayOf("*/*")) }

    fun createJson(
        name: String,
        onPicked: (Uri) -> Unit,
    ) = launch(onPicked) { createJson?.launch(name) }

    fun createPng(
        name: String,
        onPicked: (Uri) -> Unit,
    ) = launch(onPicked) { createPng?.launch(name) }

    fun createPdf(
        name: String,
        onPicked: (Uri) -> Unit,
    ) = launch(onPicked) { createPdf?.launch(name) }

    private fun launch(
        callback: (Uri) -> Unit,
        start: () -> Unit,
    ) {
        onPicked = callback
        start()
    }
}

class AndroidProjectStorage(
    private val context: Context,
) : ProjectStorage {
    private val store = CampStore(context.filesDir)

    override fun saveProject(project: PlannerProject) = store.saveCamp(project)

    override fun loadProjects(): List<PlannerProject> = store.loadCamps()

    override fun deleteProject(id: String) = store.deleteCamp(id)

    override fun exportProjectFile(
        fileName: String,
        text: String,
        onFailed: () -> Unit,
    ) {
        AndroidFilePicker.createJson(fileName) { uri ->
            write(uri, onFailed) { it.bufferedWriter().use { w -> w.write(text) } }
        }
    }

    override fun importProjectFile(onImported: (String?) -> Unit) {
        AndroidFilePicker.open { uri ->
            val text =
                runCatching {
                    context.contentResolver
                        .openInputStream(uri)!!
                        .bufferedReader()
                        .use { it.readText() }
                }.getOrNull()
            onImported(text)
        }
    }

    override fun loadSyncedCamps() = store.loadSyncedCamps()

    override fun saveSyncedCamp(camp: SyncedCamp) = store.saveSyncedCamp(camp)

    override fun deleteSyncedCamp(campId: String) = store.deleteSyncedCamp(campId)

    override fun saveInventory(presets: List<TentPreset>) = store.saveTentTypes(presets)

    override fun loadInventory(): List<TentPreset>? = store.loadTentTypes()

    override fun saveSeenHints(hints: Set<String>) = SafeFiles.write(hintsFile(), PlannerJson.json.encodeToString(hints))

    override fun loadSeenHints(): Set<String>? = SafeFiles.read(hintsFile()) { PlannerJson.json.decodeFromString<Set<String>>(it) }

    private fun hintsFile() = File(context.filesDir, HINTS_FILE)

    override fun saveSettings(settings: AppSettings) = SafeFiles.write(settingsFile(), PlannerJson.json.encodeToString(settings))

    override fun loadSettings(): AppSettings? = SafeFiles.read(settingsFile()) { PlannerJson.json.decodeFromString<AppSettings>(it) }

    private fun settingsFile() = File(context.filesDir, SETTINGS_FILE)

    override val canShare: Boolean get() = true

    override fun shareProjectFile(
        fileName: String,
        text: String,
        onFailed: () -> Unit,
    ) = share(fileName, "application/json", onFailed) { it.write(text.encodeToByteArray()) }

    override fun shareProjectPng(
        name: String,
        image: ImageBitmap,
        onFailed: () -> Unit,
    ) = share("$name.png", "image/png", onFailed) {
        check(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
    }

    override fun sharePdf(
        fileName: String,
        pdf: ByteArray,
        onFailed: () -> Unit,
    ) = share(fileName, "application/pdf", onFailed) { it.write(pdf) }

    /** Writes the file to the cache and opens the system's share sheet, which lets the chosen app read just that file. */
    private fun share(
        fileName: String,
        mimeType: String,
        onFailed: () -> Unit,
        body: (OutputStream) -> Unit,
    ) {
        runCatching {
            val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
            // Files of earlier shares are done with after a day; a slow app may still read a newer one.
            dir.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - DAY_MS }?.forEach { it.delete() }
            val file = File(dir, fileName)
            file.outputStream().use(body)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)
            val send =
                Intent(Intent.ACTION_SEND)
                    .setType(mimeType)
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            // The share sheet reads the clip data for its preview.
            send.clipData = ClipData.newRawUri(fileName, uri)
            context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { onFailed() }
    }

    override fun exportProjectPng(
        image: ImageBitmap,
        onFailed: () -> Unit,
    ) {
        val bitmap = image.asAndroidBitmap()
        AndroidFilePicker.createPng(PNG_FILE) { uri -> write(uri, onFailed) { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
    }

    override fun exportPdf(
        fileName: String,
        pdf: ByteArray,
        onFailed: () -> Unit,
    ) = AndroidFilePicker.createPdf(fileName) { uri -> write(uri, onFailed) { it.write(pdf) } }

    /** Writes into the file the user just created; "wt" truncates it if the picker reused an existing one. */
    private fun write(
        uri: Uri,
        onFailed: () -> Unit,
        body: (OutputStream) -> Unit,
    ) {
        // A failed write (storage full, provider gone) must not crash the app; the user is told and can export again.
        runCatching {
            context.contentResolver
                .openOutputStream(uri, "wt")!!
                .use(body)
        }.onFailure { onFailed() }
    }
}

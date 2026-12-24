package de.voculupo.historicalcamplayout

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Saving, import and export with the real Android storage. Only the system file picker is replaced: it answers
 * at once with [picked]. The files are in a folder of their own, never among the camps saved on the device.
 * Run with: ./gradlew :androidApp:connectedDebugAndroidTest (this uninstalls the app afterwards, camps included).
 */
@RunWith(AndroidJUnit4::class)
class ProjectStorageDeviceTest {
    @get:Rule
    val rule = ActivityScenarioRule(MainActivity::class.java)

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private lateinit var dir: File
    private lateinit var storage: ProjectStorage

    /** What the user picks; null cancels the picker. */
    private var picked: File? = null
    private var pickerIntent: Intent? = null

    private val picker =
        object : Instrumentation.ActivityMonitor() {
            override fun onStartActivity(intent: Intent): Instrumentation.ActivityResult? {
                if (intent.action != Intent.ACTION_OPEN_DOCUMENT && intent.action != Intent.ACTION_CREATE_DOCUMENT) return null
                pickerIntent = intent
                val file = picked ?: return Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
                return Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(file)))
            }
        }

    private val camp =
        PlannerProject(
            id = "camp-1",
            name = "Frühlingslager",
            parcel = Parcel(30f, 22f),
            place = "Ronneburg",
            notes = "Holz mitbringen",
        )

    @Before
    fun setUp() {
        dir = File(instrumentation.targetContext.cacheDir, "storage-test").apply { deleteRecursively() }
        dir.mkdirs()
        rule.scenario.onActivity { activity ->
            activity.setContent { }
        }
        storage = newStorage()
        instrumentation.addMonitor(picker)
    }

    @After
    fun tearDown() {
        instrumentation.removeMonitor(picker)
        dir.deleteRecursively()
    }

    /** What the app has after a start: the same folder, read again. */
    private fun newStorage(): ProjectStorage = AndroidProjectStorage(FilesIn(dir, instrumentation.targetContext.applicationContext))

    /** Runs [action] on the UI thread and waits until the picker's answer has been handled. */
    private fun pick(
        file: File?,
        action: () -> Unit,
    ) {
        picked = file
        pickerIntent = null
        rule.scenario.onActivity { action() }
        // The result arrives as a message after the activity resumes again.
        instrumentation.waitForIdleSync()
        rule.scenario.onActivity { }
        assertNotNull("the picker was opened", pickerIntent)
    }

    @Test
    fun savedCamps_areThereAfterARestart_andDeletedOnesAreNot() {
        storage.saveProject(camp)
        storage.saveProject(camp.copy(id = "camp-2", name = "Herbstlager"))
        storage.saveProject(camp.copy(name = "Sommerlager"))
        assertEquals(
            setOf("Sommerlager", "Herbstlager"),
            newStorage()
                .loadProjects()
                .map { it.name }
                .toSet(),
        )

        storage.deleteProject("camp-1")
        assertEquals(listOf("camp-2"), newStorage().loadProjects().map { it.id })
    }

    @Test
    fun projectOfAnOlderAppVersion_isTakenOver() {
        File(dir, "historical_camp_project.json")
            .writeText("""{"name":"Altes Lager","parcel":{"widthMeters":30.0,"heightMeters":22.0}}""")
        val old = storage.loadProjects().single()
        assertEquals("Altes Lager", old.name)
        assertEquals(Parcel(30f, 22f), old.parcel)
    }

    @Test
    fun tentTypesAndSeenHints_areThereAfterARestart() {
        assertNull(storage.loadInventory())
        assertNull(storage.loadSeenHints())
        val types =
            PlannerViewModel(storage)
                .uiState.value.presets
                .take(2)
        storage.saveInventory(types)
        storage.saveSeenHints(setOf(OnboardingHint.INTRO))

        val restarted = newStorage()
        assertEquals(types, restarted.loadInventory())
        assertEquals(setOf(OnboardingHint.INTRO), restarted.loadSeenHints())
    }

    @Test
    fun exportedProject_canBeImportedAgain() {
        val file = File(dir, "export.json")
        // The picker may hand back an existing, longer file; nothing of it may remain.
        file.writeText("x".repeat(100_000))
        var failed = false
        pick(file) { storage.exportProjectFile("export.json", camp.toJson()) { failed = true } }
        assertFalse(failed)
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, pickerIntent?.action)
        assertEquals("application/json", pickerIntent?.type)

        val imported = mutableListOf<PlannerProject?>()
        pick(file) { storage.importProjectFile { imported += it?.let(::readCampFile)?.camps?.single() } }
        assertEquals(listOf(camp), imported)
        // Chat apps send JSON under other types, so the picker must offer every file.
        assertEquals("*/*", pickerIntent?.type)
    }

    @Test
    fun importOfAnUnreadableFile_reportsNull() {
        val imported = mutableListOf<PlannerProject?>()
        pick(File(dir, "photo.jpg").apply { writeText("not a project") }) { storage.importProjectFile { imported += it?.let(::readCampFile)?.camps?.single() } }
        pick(File(dir, "gone.json")) { storage.importProjectFile { imported += it?.let(::readCampFile)?.camps?.single() } }
        assertEquals(listOf(null, null), imported)
    }

    @Test
    fun exportedImage_isAReadablePng() {
        val file = File(dir, "export.png")
        val bitmap = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        var failed = false
        pick(file) { storage.exportProjectPng(bitmap.asImageBitmap()) { failed = true } }
        assertFalse(failed)
        assertEquals("image/png", pickerIntent?.type)

        val options = BitmapFactory.Options()
        val written = BitmapFactory.decodeFile(file.path, options)
        assertEquals("image/png", options.outMimeType)
        assertEquals(40 to 30, written.width to written.height)
        assertEquals(Color.RED, written.getPixel(20, 15))
    }

    @Test
    fun failedExport_tellsTheUser_insteadOfCrashing() {
        val unwritable = File(dir, "missing-folder/export")
        var failures = 0
        pick(unwritable) { storage.exportProjectFile("export.json", camp.toJson()) { failures++ } }
        assertEquals(1, failures)
        val image = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).asImageBitmap()
        pick(unwritable) { storage.exportProjectPng(image) { failures++ } }
        assertEquals(2, failures)
    }

    @Test
    fun cancelledPicker_isNeitherAFailureNorAnImport() {
        var calls = 0
        pick(null) { storage.exportProjectFile("export.json", camp.toJson()) { calls++ } }
        pick(null) { storage.importProjectFile { calls++ } }
        assertEquals(0, calls)
    }

    @Test
    fun picker_stillWorksAfterRotation() {
        val file = File(dir, "export.json")
        rule.scenario.recreate()
        rule.scenario.onActivity { activity ->
            activity.setContent { }
        }
        pick(file) { storage.exportProjectFile("export.json", camp.toJson()) { } }
        assertTrue(file.exists())
    }
}

/** The app's context, but with its files in [dir]. */
private class FilesIn(
    private val dir: File,
    base: Context,
) : ContextWrapper(base) {
    override fun getFilesDir(): File = dir
}

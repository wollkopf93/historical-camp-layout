package de.voculupo.historicalcamplayout

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewmodel.compose.viewModel
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.app.CampsScreen
import de.voculupo.historicalcamplayout.app.CompactLayout
import de.voculupo.historicalcamplayout.app.FeldbuchDarkColorScheme
import de.voculupo.historicalcamplayout.app.FeldbuchLightColorScheme
import de.voculupo.historicalcamplayout.app.FeldbuchShapes
import de.voculupo.historicalcamplayout.app.ShellActions
import de.voculupo.historicalcamplayout.app.feldbuchTypography
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.state.CampsUiState
import de.voculupo.historicalcamplayout.features.planner.state.CampsViewModel
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.properties.AutoSetupDialog
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.auto_setup_short
import lagerplaner.composeapp.generated.resources.camps_calendar
import lagerplaner.composeapp.generated.resources.people
import org.jetbrains.compose.resources.getString
import org.junit.Assume.assumeTrue
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * Renders the README screenshots and writes the sample camp as JSON.
 * The "android" ones are the phone shell on the desktop test host, so they need no emulator.
 * Skipped unless SCREENSHOT_DIR is set: `SCREENSHOT_DIR=docs/screenshots ./gradlew :composeApp:jvmTest --tests '*ReadmeScreenshots*'`
 */
@OptIn(ExperimentalTestApi::class)
class ReadmeScreenshots {
    private val outDir = System.getenv("SCREENSHOT_DIR")?.let(::File)

    private fun sampleCamp(): PlannerViewModel =
        PlannerViewModel(InMemoryStorage()).apply {
            setProjectName("Summer camp")
            autoSetup(SAMPLE_REQUEST)
            setZoomLive(ZOOM)
        }

    private fun DesktopComposeUiTest.save(name: String) {
        waitForIdle()
        ImageIO.write(captureToImage().toAwtImage(), "png", File(outDir, "$name.png"))
    }

    private fun shoot(
        name: String,
        width: Int = 1600,
        height: Int = 1000,
        action: DesktopComposeUiTest.(PlannerViewModel) -> Unit = {},
    ) {
        assumeTrue("SCREENSHOT_DIR not set", outDir != null)
        outDir!!.mkdirs()
        // README is in English, so render the English strings whatever the machine's locale.
        val systemLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            runDesktopComposeUiTest(width = width, height = height) {
                val vm = sampleCamp()
                setContent { App(viewModel = vm) }
                waitForIdle()
                action(vm)
                save(name)
            }
        } finally {
            Locale.setDefault(systemLocale)
        }
    }

    @Test
    fun desktopSelection() =
        shoot("desktop-selection") { vm ->
            vm.setSelection(
                setOf(
                    vm.uiState.value.project.assets
                        .first()
                        .id,
                ),
            )
        }

    @Test
    fun desktopAutoSetup() =
        shoot("desktop-auto-setup") {
            onNodeWithText(runBlocking { getString(Res.string.auto_setup_short) }).performClick()
            waitForIdle()
            // The preview is computed off the main thread.
            Thread.sleep(PREVIEW_WAIT_MS)
            mainClock.advanceTimeBy(1000)
        }

    private fun shootPhone(
        name: String,
        autoSetup: Boolean = false,
        select: Boolean = false,
    ) {
        assumeTrue("SCREENSHOT_DIR not set", outDir != null)
        outDir!!.mkdirs()
        val systemLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            // A 411 x 915 dp phone.
            runDesktopComposeUiTest(width = 1080, height = 2404) {
                val vm = sampleCamp()
                if (select) {
                    vm.setSelection(
                        setOf(
                            vm.uiState.value.project.assets
                                .first()
                                .id,
                        ),
                    )
                }
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(PHONE_DENSITY)) {
                        MaterialTheme(colorScheme = FeldbuchDarkColorScheme, shapes = FeldbuchShapes, typography = feldbuchTypography()) {
                            val state by vm.uiState.collectAsState()
                            var showAutoSetup by remember { mutableStateOf(autoSetup) }
                            CompactLayout(state, vm, remember { PresetDrag() }, ShellActions({}, {}, {}, {}, {}))
                            if (showAutoSetup) {
                                AutoSetupDialog(state.presets, state.project, onConfirm = {}, onDismiss = { showAutoSetup = false })
                            }
                        }
                    }
                }
                waitForIdle()
                // After the first layout, which fits the camp with desktop margins.
                vm.setZoomLive(PHONE_ZOOM)
                // The auto setup preview is computed off the main thread.
                Thread.sleep(PREVIEW_WAIT_MS)
                mainClock.advanceTimeBy(1000)
                save(name)
            }
        } finally {
            Locale.setDefault(systemLocale)
        }
    }

    @Test
    fun androidSelection() = shootPhone("android-selection", select = true)

    @Test
    fun androidAutoSetup() = shootPhone("android-auto-setup", autoSetup = true)

    /** The whole app, signed in to a group. */
    private fun shootApp(
        name: String,
        camps: List<PlannerProject>,
        action: DesktopComposeUiTest.(PlannerViewModel, settle: () -> Unit) -> Unit,
    ) {
        assumeTrue("SCREENSHOT_DIR not set", outDir != null)
        outDir!!.mkdirs()
        val systemLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            runDesktopComposeUiTest(width = 1080, height = 2404) {
                val vm = PlannerViewModel(InMemoryStorage().apply { this.camps.putAll(camps.associateBy { it.id }) })
                vm.setDarkTheme(true)
                val cloud = sampleGroup(GROUP, HOUSEHOLDS)
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(PHONE_DENSITY)) {
                        App(viewModel = vm, sync = { viewModel { it.syncWith(cloud) } }, today = LocalDate(2027, 4, 22), isAndroid = true)
                    }
                }
                val settle = {
                    waitForIdle()
                    mainClock.advanceTimeBy(1000)
                    waitForIdle()
                }
                settle()
                action(vm, settle)
                settle()
                save(name)
            }
        } finally {
            Locale.setDefault(systemLocale)
        }
    }

    @Test
    fun androidPeople() =
        shootApp("android-people", listOf(sampleSeason().first().withHouseholds(HOUSEHOLDS))) { _, _ ->
            onNodeWithText(runBlocking { getString(Res.string.people) }).performClick()
        }

    @Test
    fun androidGroup() =
        shootApp("android-group", sampleSeason()) { vm, settle ->
            vm.camps.showOverview()
            settle()
            openSharedGroup(vm, GROUP, settle)
        }

    /** The camp overview over a made-up season, seen from a fixed day so the countdown never changes. */
    private fun shootCamps(
        name: String,
        phone: Boolean,
        action: DesktopComposeUiTest.() -> Unit = {},
    ) {
        assumeTrue("SCREENSHOT_DIR not set", outDir != null)
        outDir!!.mkdirs()
        val systemLocale = Locale.getDefault()
        Locale.setDefault(Locale.ENGLISH)
        try {
            runDesktopComposeUiTest(width = if (phone) 1080 else 1600, height = if (phone) 2404 else 1000) {
                val vm = PlannerViewModel(InMemoryStorage().apply { camps.putAll(sampleSeason().associateBy { it.id }) })
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(if (phone) PHONE_DENSITY else 1f)) {
                        MaterialTheme(
                            colorScheme = if (phone) FeldbuchDarkColorScheme else FeldbuchLightColorScheme,
                            shapes = FeldbuchShapes,
                            typography = feldbuchTypography(),
                        ) {
                            val state by vm.uiState.collectAsState()
                            CampsScreen(CampsUiState(state.camps, state.presets), CampsViewModel(vm.session), LocalDate(2027, 4, 22), {})
                        }
                    }
                }
                waitForIdle()
                action()
                waitForIdle()
                mainClock.advanceTimeBy(1000)
                save(name)
            }
        } finally {
            Locale.setDefault(systemLocale)
        }
    }

    private fun sampleSeason(): List<PlannerProject> {
        val plan = sampleCamp().uiState.value.project

        fun camp(
            name: String,
            place: String,
            start: LocalDate,
            end: LocalDate,
            draft: Boolean = false,
            notes: String = "",
        ) = plan.copy(id = name, name = name, place = place, startDate = start, endDate = end, draft = draft, notes = notes)
        return listOf(
            camp("Spring fair", "Meadow", LocalDate(2027, 5, 6), LocalDate(2027, 5, 9), notes = "Arrive from Thursday, 2 pm"),
            camp("Forest camp", "Clearing", LocalDate(2027, 5, 14), LocalDate(2027, 5, 17)),
            camp("Castle fair", "Outer ward", LocalDate(2027, 5, 28), LocalDate(2027, 5, 30), draft = true),
            camp("Midsummer", "Lakeside", LocalDate(2027, 6, 18), LocalDate(2027, 6, 20)),
            camp("Summer camp", "By the brook", LocalDate(2027, 7, 23), LocalDate(2027, 8, 1)),
            camp("Autumn fair", "Meadow", LocalDate(2027, 10, 1), LocalDate(2027, 10, 3)),
        )
    }

    @Test
    fun desktopCamps() =
        shootCamps("desktop-camps", phone = false) {
            // Wide windows may show list and calendar side by side, without the switch.
            val calendar = onAllNodesWithText(runBlocking { getString(Res.string.camps_calendar) })
            if (calendar.fetchSemanticsNodes().isNotEmpty()) calendar[0].performClick()
        }

    @Test
    fun androidCamps() = shootCamps("android-camps", phone = true)

    @Test
    fun sampleProjectJson() {
        assumeTrue("SCREENSHOT_DIR not set", outDir != null)
        outDir!!.mkdirs()
        val project = sampleCamp().uiState.value.project
        File(outDir, "sample-project.json").writeText(PlannerJson.json.encodeToString(project))
    }

    private companion object {
        // Pixels per meter that fit the whole sample parcel into the desktop canvas.
        const val ZOOM = 30f
        const val PHONE_ZOOM = 32f
        const val GROUP = "Oak Grove Camp"
        val HOUSEHOLDS = listOf("Julian,Mara,Finn*", "Rowan,Hazel", "Falk,Edith,Ida*", "Sven,Olive", "Greta", "Arne")
        const val PHONE_DENSITY = 2.625f
        const val PREVIEW_WAIT_MS = 3000L

        val SAMPLE_REQUEST =
            AutoSetupRequest(
                parcel = Parcel(30f, 22f),
                tentPresetIds = listOf("saxon_4x6", "round_5", "saxon_3x5", "a_tent_3x4_frame", "round_4", "saxon_2x4"),
                sailPresetIds = listOf("sun_sail_6x6_flat"),
                visitorSide = VisitorSide.BOTTOM,
                freeAreas = listOf(FreeArea(FreeAreaKind.FIRE, "Fire", 2f, 2f)),
            )
    }
}

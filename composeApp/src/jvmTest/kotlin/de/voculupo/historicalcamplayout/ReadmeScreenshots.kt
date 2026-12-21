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
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.app.CompactLayout
import de.voculupo.historicalcamplayout.app.FeldbuchDarkColorScheme
import de.voculupo.historicalcamplayout.app.FeldbuchShapes
import de.voculupo.historicalcamplayout.app.ShellActions
import de.voculupo.historicalcamplayout.app.feldbuchTypography
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.properties.AutoSetupDialog
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlinx.coroutines.runBlocking
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.auto_setup_short
import org.jetbrains.compose.resources.getString
import org.junit.Assume.assumeTrue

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
                Thread.sleep(3000)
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
        const val PHONE_DENSITY = 2.625f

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

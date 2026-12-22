package de.voculupo.historicalcamplayout

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import de.voculupo.historicalcamplayout.app.CompactLayout
import de.voculupo.historicalcamplayout.app.FeldbuchDarkColorScheme
import de.voculupo.historicalcamplayout.app.FeldbuchShapes
import de.voculupo.historicalcamplayout.app.ShellActions
import de.voculupo.historicalcamplayout.app.feldbuchTypography
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.coroutines.runBlocking
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.inventory
import lagerplaner.composeapp.generated.resources.more
import org.jetbrains.compose.resources.getString
import org.junit.Assume.assumeTrue
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * The phone shell rendered on the desktop test host (the app only picks it on Android), for checking its layout.
 * Skipped unless SCREENSHOT_DIR is set, like [ReadmeScreenshots].
 */
@OptIn(ExperimentalTestApi::class)
class PhoneScreenshots {
    private val outDir = System.getenv("SCREENSHOT_DIR")?.let(::File)

    private fun shoot(
        name: String,
        action: DesktopComposeUiTest.(PlannerViewModel) -> Unit = {},
    ) {
        assumeTrue("SCREENSHOT_DIR not set", outDir != null)
        outDir!!.mkdirs()
        runDesktopComposeUiTest(width = 1080, height = 1920) {
            val vm =
                PlannerViewModel(InMemoryStorage()).apply {
                    autoSetup(
                        AutoSetupRequest(
                            parcel = Parcel(30f, 22f),
                            tentPresetIds = listOf("saxon_4x6", "round_5", "saxon_3x5", "a_tent_3x4_frame", "round_4", "saxon_2x4"),
                            sailPresetIds = listOf("sun_sail_6x6_flat"),
                            visitorSide = VisitorSide.BOTTOM,
                        ),
                    )
                    setZoomLive(12f)
                }
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(3f)) {
                    MaterialTheme(colorScheme = FeldbuchDarkColorScheme, shapes = FeldbuchShapes, typography = feldbuchTypography()) {
                        val drag = remember { PresetDrag() }
                        val state by vm.uiState.collectAsState()
                        CompactLayout(state, vm, drag, ShellActions({}, {}, {}, {}, {}))
                    }
                }
            }
            waitForIdle()
            action(vm)
            waitForIdle()
            mainClock.advanceTimeBy(1000)
            ImageIO.write(captureToImage().toAwtImage(), "png", File(outDir, "$name.png"))
        }
    }

    @Test
    fun phonePlan() = shoot("phone-plan")

    @Test
    fun phoneSelection() =
        shoot("phone-selection") { vm ->
            vm.setSelection(
                setOf(
                    vm.uiState.value.project.assets
                        .first()
                        .id,
                ),
            )
        }

    @Test
    fun phoneTents() =
        shoot("phone-tents") {
            onNodeWithText(runBlocking { getString(Res.string.inventory) }).performClick()
        }

    @Test
    fun phoneMore() =
        shoot("phone-more") {
            onNodeWithText(runBlocking { getString(Res.string.more) }).performClick()
        }
}

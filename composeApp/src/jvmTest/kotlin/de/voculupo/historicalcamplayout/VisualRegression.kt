package de.voculupo.historicalcamplayout

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.canvas.LocalScenerySeed
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import org.junit.AfterClass
import org.junit.Assume.assumeTrue
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest

/** Animations jump to their end. The software renderer would need minutes to draw all their frames. */
private object NoAnimations : MotionDurationScale {
    override val scaleFactor = 0f
}

/** The overview counts the days to the next camp. */
private val TODAY = LocalDate(2027, 4, 22)

/** Drafts of the auto setup are made off the main thread, in real time. */
private const val DRAFT_TIMEOUT_MS = 60_000L

/**
 * Shows every screen and dialog once and compares it with its reference image in src/jvmTest/golden. A layout that
 * differs between phone and desktop is there for both; the phone is dark and the desktop light, so both themes are seen.
 * Several classes, because Gradle runs classes side by side.
 *
 * There is one set of images for all systems; they draw the edges of text a little differently, which the comparison
 * has to tolerate. In CI only visual.yml runs this, so that such a difference never stops the checks or a release.
 * All screens of a run are on one page: build/visual-gallery/all-screens.html.
 *
 * After a wanted change: `UPDATE_GOLDEN=1 ./gradlew :composeApp:jvmTest --rerun --tests '*VisualRegressionTest*'`,
 * then look at the changed images before committing them.
 */
@OptIn(ExperimentalTestApi::class)
abstract class VisualRegression {
    companion object {
        /** Every class writes the page with all pictures so far, so the last one completes it. */
        @AfterClass
        @JvmStatic
        fun writeGallery() = GoldenImages.writeGallery()
    }

    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        assumeTrue("in CI only visual.yml compares the screens", System.getenv("CI") == null || System.getenv("COMPARE_SCREENS") == "1")
        Locale.setDefault(Locale.GERMANY)
    }

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    // --- What the screens show

    protected fun planner(storage: InMemoryStorage.() -> Unit = {}) = PlannerViewModel(InMemoryStorage().apply(storage))

    protected fun camp(): PlannerViewModel =
        planner().apply {
            setProjectName("Burgfest")
            autoSetup(
                AutoSetupRequest(
                    parcel = Parcel(30f, 22f),
                    tentPresetIds = listOf("saxon_4x6", "round_5", "saxon_3x5", "a_tent_3x4_frame", "round_4", "saxon_2x4"),
                    sailPresetIds = listOf("sun_sail_6x6_flat"),
                    visitorSide = VisitorSide.BOTTOM,
                    freeAreas = listOf(FreeArea(FreeAreaKind.FIRE, "Feuer", 2f, 2f)),
                ),
            )
        }

    protected fun planned(
        name: String,
        start: LocalDate?,
        end: LocalDate? = null,
        status: CampStatus = CampStatus.DRAFT,
    ) = camp()
        .uiState.value.project
        .copy(id = name, name = name, place = "Festwiese", startDate = start, endDate = end)
        .withStatus(status)

    protected fun saved(
        vararg camps: PlannerProject,
        storage: InMemoryStorage.() -> Unit = {},
    ) = planner {
        this.camps.putAll(camps.associateBy { it.id })
        storage()
    }

    /** One camp of every kind the overview knows. */
    protected fun season() =
        saved(
            planned("Frühlingsmarkt", LocalDate(2027, 5, 7), LocalDate(2027, 5, 9), CampStatus.SETTLED)
                .copy(notes = "Anreise ab Donnerstag, 14 Uhr"),
            planned("Burgfest", LocalDate(2027, 5, 28), LocalDate(2027, 5, 30), CampStatus.APPLIED),
            planned("Erntefest", LocalDate(2027, 9, 10), LocalDate(2027, 9, 12), CampStatus.DECLINED),
            planned("Herbstlager", null),
            planned("Typisches Lager", null).copy(template = true),
            planned("Hafenfest", LocalDate(2026, 8, 14), LocalDate(2026, 8, 16), CampStatus.SETTLED),
        )

    /** An empty camp is open, and there are plans it can take. */
    protected fun newCampWithEarlierPlans() =
        saved(
            PlannerProject(id = "new", name = "Herbstlager"),
            planned("Typisches Lager", null).copy(template = true),
            planned("Burgfest", LocalDate(2026, 5, 28), LocalDate(2026, 5, 30)).let { it.copy(assets = it.assets.drop(2)) },
        ).apply { camps.open("new") }

    protected fun PlannerViewModel.selectFirst() =
        setSelection(
            setOf(
                uiState.value.project.assets
                    .first()
                    .id,
            ),
        )

    protected fun PlannerViewModel.addTreeZone() {
        addBlockZone(Vec2(1f, 9f), Vec2(6f, 13f))
        editSelectedZone { it.copy(label = "Alte Eiche") }
    }

    protected fun PlannerViewModel.causeWarning() {
        placePresetAt("round_4", Vec2(15f, 5f))
        setSelection(emptySet())
    }

    // --- Taking the pictures

    protected fun DesktopComposeUiTest.press(
        text: String,
        substring: Boolean = false,
    ) {
        onNodeWithText(text, substring = substring).performClick()
        settle()
    }

    protected fun DesktopComposeUiTest.pressIcon(description: String) {
        onNodeWithContentDescription(description).performClick()
        settle()
    }

    /** Lets delays end; the animations are off, see [NoAnimations]. */
    protected fun DesktopComposeUiTest.settle() {
        waitForIdle()
        repeat(2) {
            mainClock.advanceTimeBy(1000, ignoreFrameDuration = true)
            waitForIdle()
        }
    }

    protected fun DesktopComposeUiTest.waitForText(
        text: String,
        substring: Boolean = false,
    ) {
        waitUntil("\"$text\" is shown", DRAFT_TIMEOUT_MS) {
            onAllNodesWithText(text, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun shoot(
        name: String,
        vm: PlannerViewModel,
        phone: Boolean,
        dark: Boolean,
        overlay: @Composable BoxScope.() -> Unit,
        action: DesktopComposeUiTest.(PlannerViewModel) -> Unit,
    ) = runDesktopComposeUiTest(
        width = if (phone) 822 else 1440,
        height = if (phone) 1830 else 900,
        effectContext = NoAnimations,
    ) {
        vm.setDarkTheme(dark)
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(if (phone) 2f else 1f), LocalScenerySeed provides name) {
                App(viewModel = vm, today = TODAY, isAndroid = phone, overlay = overlay)
            }
        }
        settle()
        action(vm)
        settle()
        // The picture of the whole scene: a dialog is a root of its own.
        GoldenImages.check(name, captureToImage().toAwtImage())
    }

    protected fun desktop(
        name: String,
        vm: PlannerViewModel = camp(),
        dark: Boolean = false,
        overlay: @Composable BoxScope.() -> Unit = {},
        action: DesktopComposeUiTest.(PlannerViewModel) -> Unit = {},
    ) = shoot("desktop-$name", vm, phone = false, dark, overlay, action)

    /** 411 x 915 dp. */
    protected fun phone(
        name: String,
        vm: PlannerViewModel = camp(),
        dark: Boolean = true,
        action: DesktopComposeUiTest.(PlannerViewModel) -> Unit = {},
    ) = shoot("phone-$name", vm, phone = true, dark, {}, action)
}

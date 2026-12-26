package de.voculupo.historicalcamplayout

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import de.voculupo.historicalcamplayout.app.ApplicationActions
import de.voculupo.historicalcamplayout.app.ApplicationDialog
import de.voculupo.historicalcamplayout.app.CampDetailsDialog
import de.voculupo.historicalcamplayout.app.CampsScreen
import de.voculupo.historicalcamplayout.app.CompactLayout
import de.voculupo.historicalcamplayout.app.ExpandedLayout
import de.voculupo.historicalcamplayout.app.FeldbuchDarkColorScheme
import de.voculupo.historicalcamplayout.app.FeldbuchLightColorScheme
import de.voculupo.historicalcamplayout.app.FeldbuchShapes
import de.voculupo.historicalcamplayout.app.IntroScreen
import de.voculupo.historicalcamplayout.app.PlanPickerDialog
import de.voculupo.historicalcamplayout.app.ShellActions
import de.voculupo.historicalcamplayout.app.feldbuchTypography
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.state.CampsUiState
import de.voculupo.historicalcamplayout.features.planner.state.CampsViewModel
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import org.junit.Assume.assumeTrue
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test

/** The camp overview with a full season, for checking its layout. Skipped unless SCREENSHOT_DIR is set. */
@OptIn(ExperimentalTestApi::class)
class CampsScreenshots {
    private val outDir = System.getenv("SCREENSHOT_DIR")?.let(::File)

    private val plan =
        PlannerViewModel(InMemoryStorage())
            .apply {
                autoSetup(
                    AutoSetupRequest(
                        parcel = Parcel(30f, 22f),
                        tentPresetIds = listOf("saxon_4x6", "round_5", "saxon_3x5", "a_tent_3x4_frame", "round_4", "saxon_2x4"),
                        sailPresetIds = listOf("sun_sail_6x6_flat"),
                        visitorSide = VisitorSide.BOTTOM,
                    ),
                )
            }.uiState.value.project

    private fun camp(
        name: String,
        place: String,
        start: String?,
        end: String?,
        draft: Boolean = false,
        notes: String = "",
    ) = plan.copy(
        id = name,
        name = name,
        place = place,
        startDate = start?.let(LocalDate::parse),
        endDate = end?.let(LocalDate::parse),
        draft = draft,
        notes = notes,
        pixelsPerMeter = 12f,
    )

    private val camps =
        listOf(
            camp(
                "Frühlingsmarkt",
                "Festwiese",
                "2027-05-06",
                "2027-05-09",
                notes = "Anreise ab Donnerstag, 14 Uhr\nFeuerholz selbst mitbringen",
            ),
            camp("Pfingstlager", "Waldlichtung", "2027-05-14", "2027-05-17"),
            camp("Burgfest", "Vorburg", "2027-05-28", "2027-05-30", draft = true, notes = "Zusage fehlt"),
            camp("Mittsommer", "Seeufer", "2027-06-18", "2027-06-20"),
            camp("Sommerlager", "Wiese am Bach", "2027-07-23", "2027-08-01"),
            camp("Hafenfest", "Alter Hafen", "2027-08-13", "2027-08-15").withStatus(CampStatus.APPLIED),
            camp("Erntefest", "Gutshof", "2027-09-10", "2027-09-12").withStatus(CampStatus.DECLINED),
            camp("Herbstmarkt", "Festwiese", "2027-10-01", "2027-10-03"),
            camp("Herbstlager", "", null, null),
            camp("Herbstmarkt", "Festwiese", "2026-10-02", "2026-10-04").copy(id = "old"),
        )

    private fun shoot(
        name: String,
        phone: Boolean,
        dark: Boolean = true,
        open: String? = null,
        form: String? = null,
        camps: List<PlannerProject> = this.camps,
        intro: Boolean = false,
        overlay: @Composable () -> Unit = {},
        action: DesktopComposeUiTest.() -> Unit = {},
    ) {
        assumeTrue("SCREENSHOT_DIR not set", outDir != null)
        outDir!!.mkdirs()
        Locale.setDefault(Locale.GERMAN)
        runDesktopComposeUiTest(width = if (phone) 780 else 1440, height = if (phone) 1688 else 1000) {
            val vm = PlannerViewModel(InMemoryStorage().apply { this.camps.putAll(camps.associateBy { it.id }) })
            if (camps.isEmpty()) vm.camps.showOverview()
            open?.let(vm.camps::open)
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(if (phone) 2f else 1f)) {
                    MaterialTheme(
                        colorScheme = if (dark) FeldbuchDarkColorScheme else FeldbuchLightColorScheme,
                        shapes = FeldbuchShapes,
                        typography = feldbuchTypography(),
                    ) {
                        val drag = remember { PresetDrag() }
                        val state by vm.uiState.collectAsState()
                        val actions = ShellActions({}, {}, {}, {}, {}, onTakePlan = if (camps.size > 1) ({}) else null)
                        when {
                            state.showCamps -> {
                                CampsScreen(
                                    CampsUiState(state.camps, state.presets),
                                    CampsViewModel(vm.session),
                                    LocalDate(2026, 12, 21),
                                    {},
                                )
                            }

                            phone -> {
                                CompactLayout(state, vm, drag, actions)
                            }

                            else -> {
                                ExpandedLayout(state, vm, drag, actions, false, dark)
                            }
                        }
                        if (intro) IntroScreen {}
                        overlay()
                        form?.let { id -> CampDetailsDialog(camps.firstOrNull { it.id == id }, {}, {}) }
                    }
                }
            }
            waitForIdle()
            action()
            waitForIdle()
            mainClock.advanceTimeBy(1000)
            // A dialog is a root of its own; the scene image holds all of them.
            ImageIO.write(captureToImage().toAwtImage(), "png", File(outDir, "$name.png"))
        }
    }

    private val systemLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    @Test
    fun phoneList() = shoot("camps-phone-list", phone = true)

    @Test
    fun phoneLight() = shoot("camps-phone-light", phone = true, dark = false)

    @Test
    fun phoneCalendar() = shoot("camps-phone-calendar", phone = true) { onNodeWithText("Kalender").performClick() }

    @Test
    fun phonePlan() = shoot("camps-phone-plan", phone = true, open = "Frühlingsmarkt")

    @Test
    fun phoneForm() = shoot("camps-phone-form", phone = true, form = "Burgfest")

    @Test
    fun phoneDates() = shoot("camps-phone-dates", phone = true, form = "Burgfest") { onNodeWithText("28.–30. Mai 2027").performClick() }

    private val newCamp = PlannerProject(id = "new", name = "Herbstlager", notes = "Zusage fehlt")

    private val withTemplates =
        listOf(
            newCamp,
            camp("Typisches Lager", "", null, null).copy(template = true),
            camp("Kleine Besetzung", "", null, null).let { it.copy(template = true, assets = it.assets.take(3)) },
            camp("Burgfest", "Vorburg", "2025-05-28", "2025-05-30").let { it.copy(assets = it.assets.drop(1)) },
        )

    @Test
    fun phoneTemplates() =
        shoot("camps-phone-templates", phone = true, camps = withTemplates) {
            onNodeWithContentDescription("Mehr zu Typisches Lager").performClick()
        }

    @Test
    fun phoneTakePlan() = shoot("camps-phone-take-plan", phone = true, camps = withTemplates, open = "new")

    @Test
    fun desktopTakePlan() = shoot("camps-desktop-take-plan", phone = false, camps = withTemplates, open = "new")

    private val picker = @Composable { PlanPickerDialog(withTemplates.drop(1), defaultPresets(), {}, {}) }

    @Test
    fun phonePicker() =
        shoot(
            "camps-phone-picker",
            phone = true,
            overlay = picker,
        ) { onNodeWithContentDescription("Mindestens ein Zelt mehr").performClick() }

    @Test
    fun desktopPicker() = shoot("camps-desktop-picker", phone = false, overlay = picker)

    private val application = @Composable {
        ApplicationDialog(
            plan,
            defaultPresets(),
            savedContact = Contact(),
            actions = ApplicationActions(onExportPdf = { _, _ -> }, onExportPng = {}),
            render = { _, _ -> error("nothing is exported") },
            onDismiss = {},
        )
    }

    @Test
    fun phoneApplication() = shoot("camps-phone-application", phone = true, overlay = application)

    @Test
    fun desktopApplication() = shoot("camps-desktop-application", phone = false, dark = false, overlay = application)

    @Test
    fun phoneEmpty() = shoot("camps-phone-empty", phone = true, camps = emptyList())

    @Test
    fun desktopEmpty() = shoot("camps-desktop-empty", phone = false, camps = emptyList())

    @Test
    fun phoneIntro() = shoot("camps-phone-intro", phone = true, intro = true)

    @Test
    fun phoneStart() = shoot("camps-phone-start", phone = true, camps = listOf(newCamp))

    @Test
    fun desktopStart() = shoot("camps-desktop-start", phone = false, camps = listOf(newCamp))

    @Test
    fun desktop() = shoot("camps-desktop", phone = false)

    @Test
    fun desktopPlan() = shoot("camps-desktop-plan", phone = false, open = "Frühlingsmarkt")
}

package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.finishSiteShape
import de.voculupo.historicalcamplayout.features.planner.state.shapeSiteLive
import kotlin.test.Test

/** The auto setup: its steps and pages on phones, all at once on desktops. See [VisualRegression]. */
@OptIn(ExperimentalTestApi::class)
class AutoSetupVisualRegressionTest : VisualRegression() {
    private fun DesktopComposeUiTest.toPlace() {
        press("Aufbau")
        press("Weiter mit", substring = true)
        waitForText("Vorschläge ansehen")
    }

    private fun DesktopComposeUiTest.toResult() {
        toPlace()
        press("Vorschläge ansehen")
        waitForText("Vorschläge für deinen Platz")
        waitForText("Alles passt.")
    }

    /** By the row's heading; it is below the fold on phones. */
    private fun DesktopComposeUiTest.open(row: String) {
        press("Aufbau")
        onNodeWithText(row).performScrollTo()
        press(row)
    }

    /** Two pairs that fit and one diamond, which stands alone. */
    private fun manySails(): PlannerViewModel =
        camp().apply {
            val request = uiState.value.project.autoSetup!!
            val sails = listOf("sun_sail_6x6_flat", "sun_sail_4x6", "sun_sail_4x4_flat", "sun_sail_4x4_diamond")
            autoSetup(request.copy(parcel = Parcel(45f, 40f), sailPresetIds = sails, joinSails = true))
        }

    @Test
    fun desktopAutoSetup() =
        desktop("auto-setup") {
            press("Aufbau")
            waitForText("Vorschläge für deinen Platz")
            waitForText("Alles passt.")
        }

    /** On a site that is no rectangle, as shaped on the plan after the last setup. */
    @Test
    fun desktopAutoSetupBentSite() =
        desktop(
            "auto-setup-bent-site",
            camp().apply {
                updateParcel(36f, 28f)
                shapeSiteLive(listOf(Vec2(0f, 6f), Vec2(16f, 0f), Vec2(36f, 8f), Vec2(32f, 28f), Vec2(0f, 28f)))
                finishSiteShape()
            },
        ) {
            press("Aufbau")
            waitForText("Vorschläge für deinen Platz")
            waitForText("Alles passt.")
        }

    @Test
    fun desktopAutoSetupEmpty() = desktop("auto-setup-empty", planner()) { press("Aufbau") }

    @Test
    fun desktopAutoSetupSails() =
        desktop("auto-setup-sails", manySails()) {
            press("Aufbau")
            press("Segel · 4")
            press("Segel kombinieren")
            waitForText("Vorschläge für deinen Platz")
        }

    @Test
    fun phoneAutoSetupTents() = phone("auto-setup-1-tents") { press("Aufbau") }

    @Test
    fun phoneAutoSetupPlace() =
        phone("auto-setup-2-place") {
            toPlace()
            waitForDraft()
        }

    @Test
    fun phoneAutoSetupUnknownSize() =
        phone("auto-setup-2-place-unknown") {
            toPlace()
            press("Noch unbekannt")
            waitForText("Mindestens nötig")
            waitForDraft()
        }

    @Test
    fun phoneAutoSetupResult() = phone("auto-setup-3-result") { toResult() }

    @Test
    fun phoneAutoSetupDetails() =
        phone("auto-setup-details") {
            toResult()
            press("Feinheiten")
        }

    @Test
    fun phoneAutoSetupAllTents() =
        phone("auto-setup-all-tents") {
            open("Alle Zelttypen")
        }

    @Test
    fun phoneAutoSetupAreas() = phone("auto-setup-areas") { open("Weitere Flächen") }

    @Test
    fun phoneAutoSetupAllSails() = phone("auto-setup-all-sails", manySails()) { open("Alle Sonnensegel") }

    @Test
    fun phoneAutoSetupSails() =
        phone("auto-setup-sails", manySails()) {
            open("Segel kombinieren")
        }

    @Test
    fun phoneAutoSetupSailsApart() =
        phone("auto-setup-sails-apart", manySails()) {
            open("Segel kombinieren")
            pressIcon("Segel 2 und 3 trennen")
        }

    /** The plan in the place step has no text of its own to wait for. */
    private fun DesktopComposeUiTest.waitForDraft() {
        Thread.sleep(3000)
        settle()
    }
}

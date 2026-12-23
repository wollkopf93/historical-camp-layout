package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import kotlin.test.Test

/** The four steps of the auto setup. See [VisualRegression]. */
@OptIn(ExperimentalTestApi::class)
class AutoSetupVisualRegressionTest : VisualRegression() {
    private fun DesktopComposeUiTest.openAutoSetup(step: Int) {
        press("Aufbau")
        repeat(step) { press("Weiter") }
        waitForText("Alles passt.")
        if (step == 3) waitForText("Vorschläge für deinen Platz")
    }

    @Test
    fun desktopAutoSetupPlace() = desktop("auto-setup-1-place") { openAutoSetup(0) }

    @Test
    fun desktopAutoSetupSails() = desktop("auto-setup-2-sails") { openAutoSetup(1) }

    @Test
    fun desktopAutoSetupTents() = desktop("auto-setup-3-tents") { openAutoSetup(2) }

    @Test
    fun desktopAutoSetupArrange() = desktop("auto-setup-4-arrange") { openAutoSetup(3) }

    @Test
    fun phoneAutoSetupPlace() = phone("auto-setup-1-place") { openAutoSetup(0) }

    @Test
    fun phoneAutoSetupSails() = phone("auto-setup-2-sails") { openAutoSetup(1) }

    @Test
    fun phoneAutoSetupTents() = phone("auto-setup-3-tents") { openAutoSetup(2) }

    @Test
    fun phoneAutoSetupArrange() = phone("auto-setup-4-arrange") { openAutoSetup(3) }
}

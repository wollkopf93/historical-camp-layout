package de.voculupo.historicalcamplayout.app

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppUiLogicTest {
    @Test
    fun compactShell_onlyOnAndroidBelowExpandedWidth() {
        assertTrue(AppUiLogic.shouldUseCompactShell(isAndroid = true, widthDp = 411f))
        assertTrue(AppUiLogic.shouldUseCompactShell(isAndroid = true, widthDp = 839f))
        assertFalse(AppUiLogic.shouldUseCompactShell(isAndroid = true, widthDp = 1280f))
        assertFalse(AppUiLogic.shouldUseCompactShell(isAndroid = false, widthDp = 411f))
    }

    @Test
    fun statusBarIcons_followTheThemeExceptOnThePlan() {
        fun dark(
            darkTheme: Boolean,
            planOnTop: Boolean,
            planDimmed: Boolean = false,
        ) = AppUiLogic.darkStatusBarIcons(darkTheme, planOnTop, planDimmed)
        assertFalse(dark(darkTheme = true, planOnTop = false))
        assertTrue(dark(darkTheme = false, planOnTop = false))
        assertTrue(dark(darkTheme = true, planOnTop = true))
        assertTrue(dark(darkTheme = false, planOnTop = true))
        assertFalse(dark(darkTheme = false, planOnTop = true, planDimmed = true))
        // Left behind by a sheet of the plan, it must not reach the overview.
        assertTrue(dark(darkTheme = false, planOnTop = false, planDimmed = true))
    }
}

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
}

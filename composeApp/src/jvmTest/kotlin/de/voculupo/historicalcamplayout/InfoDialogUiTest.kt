package de.voculupo.historicalcamplayout

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.COMPONENTS
import de.voculupo.historicalcamplayout.app.InfoDialog
import de.voculupo.historicalcamplayout.app.unwrap
import kotlinx.coroutines.runBlocking
import lagerplaner.composeapp.generated.resources.Res
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class InfoDialogUiTest {
    @Test
    fun linksOpenAndClosingALicenseLeadsBack() {
        val opened = mutableListOf<String>()
        val uriHandler =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
        runDesktopComposeUiTest(width = 1280, height = 800) {
            setContent {
                CompositionLocalProvider(LocalUriHandler provides uriHandler) { InfoDialog(desktop = false, onDismiss = {}) }
            }
            onNodeWithText("Feedback geben").performClick()
            onNodeWithText("Datenschutz").performClick()
            // Not in the Android app.
            onNodeWithText("Ktor").assertDoesNotExist()
            onNodeWithText("Inter").performScrollTo().performClick()
            waitUntil { onAllNodesWithText("SIL OPEN FONT LICENSE", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithContentDescription("Schließen").performClick()
            onNodeWithText("Feedback geben").assertIsDisplayed()
        }
        assertEquals(
            listOf(
                "https://github.com/wollkopf93/historical-camp-layout/issues/new",
                "https://wollkopf93.github.io/historical-camp-layout/de/privacy.html",
            ),
            opened,
        )
    }

    @Test
    fun everyLicenseHasItsText() =
        runBlocking {
            COMPONENTS.mapNotNull { it.file }.forEach { assertTrue(Res.readBytes("files/licenses/$it").size > 1000, it) }
        }

    @Test
    fun wrappedLinesAreJoinedAndHeadingsStay() {
        val long = "The goals of the license are to stimulate worldwide development"
        assertEquals("PREAMBLE\n$long of fonts.\n\nDEFINITIONS", unwrap("PREAMBLE\n$long\nof fonts.\n\nDEFINITIONS\n"))
    }
}

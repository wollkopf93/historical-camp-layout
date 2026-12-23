package de.voculupo.historicalcamplayout

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.AnimatedRows
import de.voculupo.historicalcamplayout.app.AnimatedValue
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MotionUiTest {
    @Test
    fun aValueStaysReadableUntilItHasFadedOut() =
        runDesktopComposeUiTest {
            var value by mutableStateOf<String?>("Hint")
            setContent { AnimatedValue(value) { Text(it) } }
            onNodeWithText("Hint").assertExists()

            mainClock.autoAdvance = false
            value = null
            mainClock.advanceTimeBy(60)
            onNodeWithText("Hint").assertExists()

            mainClock.autoAdvance = true
            waitForIdle()
            onNodeWithText("Hint").assertDoesNotExist()
        }

    @Test
    fun aRemovedRowFoldsAwayAndCanComeBackWhileItDoes() =
        runDesktopComposeUiTest {
            var rows by mutableStateOf(listOf("A", "B", "C"))
            setContent { AnimatedRows(rows, key = { it }) { _, name -> Text(name) } }

            mainClock.autoAdvance = false
            rows = listOf("A", "C")
            mainClock.advanceTimeBy(60)
            onNodeWithText("B").assertExists()
            rows = listOf("A", "B", "C")
            mainClock.autoAdvance = true
            waitForIdle()
            onNodeWithText("B").assertExists()

            rows = listOf("C", "D")
            waitForIdle()
            onNodeWithText("A").assertDoesNotExist()
            onNodeWithText("B").assertDoesNotExist()
            assertTrue(onNodeWithText("C").getUnclippedBoundsInRoot().top < onNodeWithText("D").getUnclippedBoundsInRoot().top)
        }
}

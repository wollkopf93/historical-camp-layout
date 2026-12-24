package de.voculupo.historicalcamplayout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.features.planner.canvas.Backdrop
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BackdropTest {
    @Test
    fun theGroundIsDrawnAgain_onlyWhenItHasTo() =
        runDesktopComposeUiTest(width = 400, height = 400) {
            var view by mutableStateOf(Triple("camp", 20f, Offset(100f, 100f)))
            var drawn = 0
            setContent {
                val layer = rememberGraphicsLayer()
                val backdrop = remember { Backdrop(layer) }
                Canvas(Modifier.fillMaxSize()) {
                    val (key, ppm, origin) = view
                    with(backdrop) { draw(key, ppm, origin) { _, _ -> drawn++ } }
                }
            }

            fun drawnAfter(next: Triple<String, Float, Offset>): Int {
                waitForIdle()
                val before = drawn
                view = next
                waitForIdle()
                return drawn - before
            }
            assertEquals(0, drawnAfter(Triple("camp", 20f, Offset(120f, 90f))), "a short way")
            assertEquals(1, drawnAfter(Triple("camp", 20f, Offset(500f, 90f))), "beyond the edge of the picture")
            assertEquals(1, drawnAfter(Triple("camp", 40f, Offset(500f, 90f))), "zoomed in")
            assertEquals(1, drawnAfter(Triple("other camp", 40f, Offset(500f, 90f))), "other surroundings")
        }
}

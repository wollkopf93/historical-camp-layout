package de.voculupo.historicalcamplayout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.features.planner.canvas.Backdrop
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BackdropTest {
    /** Paints on the thread of the test, so that waitForIdle waits for the pictures. */
    @Composable
    private fun testBackdrop(): Backdrop {
        val layer = rememberGraphicsLayer()
        val backdrop = remember { Backdrop(layer) }
        LaunchedEffect(backdrop) { backdrop.paintPictures(EmptyCoroutineContext) }
        return backdrop
    }

    @Test
    fun theGroundIsDrawnAgain_onlyWhenItHasTo() =
        runDesktopComposeUiTest(width = 400, height = 400) {
            var view by mutableStateOf(Triple("camp", 20f, Offset(100f, 100f)))
            var drawn = 0
            setContent {
                val backdrop = testBackdrop()
                Canvas(Modifier.fillMaxSize()) {
                    val (key, ppm, origin) = view
                    with(backdrop) { draw(key, ppm, origin, ground = { _, _ -> }) { _, _ -> drawn++ } }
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

    /** Skia crashes the whole app when a picture is recorded on one thread while another one draws it. */
    @Test
    fun paintingInTheBackground_doesNotDisturbTheDrawing() =
        runDesktopComposeUiTest(width = 400, height = 400) {
            var origin by mutableStateOf(Offset.Zero)
            setContent {
                val layer = rememberGraphicsLayer()
                val backdrop = remember { Backdrop(layer) }
                LaunchedEffect(backdrop) { backdrop.paintPictures(Dispatchers.Default) }
                Canvas(Modifier.fillMaxSize()) {
                    with(backdrop) { draw("camp", 20f, origin, ground = { _, _ -> }) { _, _ -> drawRect(Color.Red) } }
                }
            }
            repeat(1500) {
                origin = Offset(it * 90f, 0f)
                waitForIdle()
                captureToImage()
            }
        }

    /** A screen this wide needs more than the largest picture, so it gets a coarser one that still fills it. */
    @Test
    fun aVeryLargeScreen_keepsThePictureToo() =
        runDesktopComposeUiTest(width = 3840, height = 1000) {
            var origin by mutableStateOf(Offset(100f, 100f))
            var drawn = 0
            setContent {
                val backdrop = testBackdrop()
                Canvas(Modifier.fillMaxSize()) {
                    with(backdrop) {
                        draw("camp", 20f, origin, ground = { _, _ -> }) { _, _ ->
                            drawn++
                            drawRect(Color.Red)
                        }
                    }
                }
            }
            waitForIdle()
            val before = drawn
            origin = Offset(200f, 60f)
            waitForIdle()
            assertEquals(before, drawn)
            val pixels = onRoot().captureToImage().toPixelMap()
            listOf(0 to 0, 3839 to 0, 0 to 999, 3839 to 999).forEach { (x, y) -> assertEquals(Color.Red, pixels[x, y], "$x, $y") }
        }
}

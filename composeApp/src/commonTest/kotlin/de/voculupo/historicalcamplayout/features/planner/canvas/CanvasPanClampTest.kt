package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.Vec2
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CanvasPanClampTest {
    private val canvas = Size(1000f, 800f)

    private fun visibleWidth(
        pan: Offset,
        parcel: Size,
    ): Float {
        val left = centeredParcelOriginPx(canvas, parcel).x + pan.x
        return minOf(left + parcel.width, canvas.width) - maxOf(left, 0f)
    }

    @Test
    fun smallPan_isKept() {
        val pan = Offset(30f, -20f)
        assertEquals(pan, clampCanvasPan(pan, canvas, Size(400f, 300f), Offset.Zero, 1000f))
    }

    @Test
    fun hugePan_keepsHalfTheParcelOnScreen() {
        listOf(Size(200f, 150f), Size(3000f, 2500f)).forEach { parcel ->
            listOf(Offset(1e6f, 1e6f), Offset(-1e6f, -1e6f)).forEach { pan ->
                val clamped = clampCanvasPan(pan, canvas, parcel, Offset.Zero, 1e4f)
                val keep = minOf(parcel.width, canvas.width) / 2f
                assertTrue(visibleWidth(clamped, parcel) >= keep - 0.5f, "parcel $parcel pan $pan -> $clamped")
            }
        }
    }

    @Test
    fun zeroSizes_doNotThrow() {
        clampCanvasPan(Offset(5f, 5f), Size.Zero, Size.Zero, Offset.Zero, 0f) // coerceIn throws if the range were inverted
    }

    private val sites =
        listOf(
            Parcel(3f, 3f),
            Parcel(24f, 18f),
            Parcel(200f, 20f),
            Parcel(20f, 200f),
            Parcel(500f, 500f),
            Parcel(500f, 5f),
            Parcel(60f, 40f, listOf(Vec2(0f, 0f), Vec2(60f, 10f), Vec2(20f, 40f))),
        )

    /** Phone upright and on its side, desktop with panels on both sides, a very wide screen. */
    private val screens =
        listOf(
            Size(1080f, 2400f) to Pair(0f, 0f),
            Size(2400f, 1080f) to Pair(0f, 0f),
            Size(1600f, 1000f) to Pair(340f, 320f),
            Size(3440f, 1440f) to Pair(340f, 0f),
        )

    @Test
    fun farthestOut_theWholeSiteAndItsSurroundingsFillTheScreen_whereverItIsPanned() {
        for (site in sites) {
            for ((screen, panels) in screens) {
                val (left, right) = panels
                val shift = Offset((left - right) / 2f, 0f)
                val ppm = farthestZoom(site, screen, left + right, shift.x)
                assertTrue(ppm <= maxOf(fittingZoom(site, screen, left + right), 4f), "$site does not fit $screen")
                val size = Size(site.widthMeters, site.heightMeters) * ppm
                val scenery = sceneryReach(site) * ppm
                listOf(Offset.Zero, Offset(1e6f, 1e6f), Offset(-1e6f, -1e6f)).forEach { pan ->
                    val at = centeredParcelOriginPx(screen, size) + shift + clampCanvasPan(pan, screen, size, shift, scenery)
                    val where = "$site on $screen, pan $pan"
                    assertTrue(at.x - scenery <= 0.5f && at.y - scenery <= 0.5f, where)
                    assertTrue(at.x + size.width + scenery >= screen.width - 0.5f, where)
                    assertTrue(at.y + size.height + scenery >= screen.height - 0.5f, where)
                }
            }
        }
    }
}

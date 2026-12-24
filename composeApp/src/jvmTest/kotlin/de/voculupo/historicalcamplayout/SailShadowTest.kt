package de.voculupo.historicalcamplayout

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import de.voculupo.historicalcamplayout.features.planner.canvas.drawAsset
import de.voculupo.historicalcamplayout.features.planner.canvas.sailOutlines
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SailShadowTest {
    private val presets = defaultPresets().associateBy { it.id }

    private fun sail(
        id: String,
        at: Vec2,
        turned: Float = 0f,
    ) = PlacedAsset(
        id,
        "sun_sail_4x4_flat",
        position = at,
        rotationDeg = turned,
        heightRange = HeightRange(2f, 2.5f),
        showRopes = false,
        safetyMarginMeters = 0f,
    )

    /** 12 x 12 m of white ground at 20 px per meter. */
    private fun colourAt(
        spot: Vec2,
        vararg assets: PlacedAsset,
    ): Color {
        val image = ImageBitmap(240, 240)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(240f, 240f)) {
            drawRect(Color.White)
            val sails = sailOutlines(assets.toList(), presets)
            assets.forEach { a ->
                drawAsset(
                    a,
                    presets.getValue(a.presetId),
                    20f,
                    highlighted = false,
                    warning = false,
                    hardCollision = false,
                    Offset.Zero,
                    selectedRopeIndex = null,
                    hiddenRopeIndices = emptySet(),
                    otherSails = (sails - a.id).values.toList(),
                )
            }
        }
        return image.toPixelMap()[(spot.x * 20).toInt(), (spot.y * 20).toInt()]
    }

    /** The upper sail covers the top left of the lower one; its shadow falls to the bottom right. */
    @Test
    fun overlappingSails_leaveNoShadowOnEachOther() {
        val lower = sail("lower", Vec2(6f, 6f))
        val besideUpper = Vec2(6.25f, 6.25f)
        listOf(0f, 90f).forEach { turned ->
            val upper = sail("upper", Vec2(4f, 4f), turned)
            assertEquals(colourAt(besideUpper, lower), colourAt(besideUpper, lower, upper), "turned $turned")
        }
    }

    @Test
    fun aSailStillShadesTheGround() = assertNotEquals(Color.White, colourAt(Vec2(8.25f, 7f), sail("a", Vec2(6f, 6f))))
}

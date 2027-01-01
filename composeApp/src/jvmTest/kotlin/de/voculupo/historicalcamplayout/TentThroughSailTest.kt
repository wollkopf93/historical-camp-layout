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
import de.voculupo.historicalcamplayout.features.planner.canvas.inDrawingOrder
import de.voculupo.historicalcamplayout.features.planner.canvas.sailCovers
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.setSelectedHeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class TentThroughSailTest {
    private val presets = defaultPresets().associateBy { it.id }

    /** From x = 4 to 10 and y = 4 to 10. */
    private val sail =
        PlacedAsset("sail", "sun_sail_6x6_flat", position = Vec2(7f, 7f), heightRange = HeightRange(2f, 2.5f), showRopes = false)

    /** Its middle, 3.5 m high, is at [x]; the walls are 2.5 m away. */
    private fun tent(
        x: Float,
        top: Float = 3.5f,
    ) = PlacedAsset("tent", "round_5", position = Vec2(x, 7f), heightRange = HeightRange(0f, top), showRopes = false)

    private fun colourAt(
        spot: Vec2,
        vararg assets: PlacedAsset,
    ): Color {
        val image = ImageBitmap(480, 480)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(480f, 480f)) {
            drawRect(Color.White)
            val sails = sailCovers(assets.toList(), presets)
            inDrawingOrder(assets.toList(), sails).forEach { a ->
                drawAsset(a, presets.getValue(a.presetId), 40f, false, false, false, Offset.Zero, null, emptySet(), sails)
            }
        }
        return image.toPixelMap()[(spot.x * 40).toInt(), (spot.y * 40).toInt()]
    }

    @Test
    fun theLowEdgeOfAHighTent_isUnderTheSail() {
        // The tent reaches 1 m under the sail, where its roof is about 2.5 m high at most.
        val under = Vec2(4.8f, 7f)
        assertEquals(colourAt(under, sail), colourAt(under, sail, tent(2.5f)))
        assertNotEquals(colourAt(Vec2(3f, 7f), sail), colourAt(Vec2(3f, 7f), sail, tent(2.5f)), "beside the sail it shows")
    }

    @Test
    fun theTopLooksOut_withAShortShadow() {
        val high = tent(7f)
        assertNotEquals(colourAt(Vec2(6.9f, 6.5f), sail), colourAt(Vec2(6.9f, 6.5f), sail, high))
        // 1.5 m from the middle the roof is at 2.5 m; the shadow reaches 0.3 m further, not 1 m.
        assertNotEquals(colourAt(Vec2(7.95f, 8.3f), sail), colourAt(Vec2(7.95f, 8.3f), sail, high))
        assertEquals(colourAt(Vec2(8.3f, 8.75f), sail), colourAt(Vec2(8.3f, 8.75f), sail, high))
    }

    @Test
    fun aTentAsHighAsTheSail_isUnderIt() {
        val spot = Vec2(7f, 6.5f)
        val cloth = colourAt(spot, sail)
        // The cloth lets a little of what is under it shine through.
        assertEquals(cloth.red, colourAt(spot, sail, tent(7f, top = 2.5f)).red, 0.03f)
    }

    @Test
    fun olderCampsGetTheHeightOfTheType_unlessItWasSet() {
        val old = PlacedAsset("old", "saxon_3x5", position = Vec2(5f, 5f), heightRange = HeightRange(0f, 2.2f))
        val own = old.copy(id = "own", ownHeight = true)
        val tops = PlannerDomainOps.sanitized(PlannerProject(assets = listOf(old, own)), presets).assets.map { it.heightRange.maxMeters }
        assertEquals(listOf(2.5f, 2.2f), tops)
    }

    private fun PlannerViewModel.topAndEdge() =
        uiState.value.project.assets
            .single()
            .heightRange

    @Test
    fun aHeightSetByHand_staysAfterReopening() {
        val storage = InMemoryStorage()
        val vm = PlannerViewModel(storage)
        vm.placePresetAt("sun_sail_4x4_flat", Vec2(5f, 5f))
        vm.setSelectedHeight(lowestMeters = 3f)
        vm.commitHistory()
        assertEquals(HeightRange(3f, 3f), vm.topAndEdge())
        vm.setSelectedHeight(highestMeters = 2.4f)
        vm.commitHistory()
        assertEquals(HeightRange(2.4f, 2.4f), vm.topAndEdge())
        vm.undo()
        assertEquals(HeightRange(3f, 3f), vm.topAndEdge())
    }
}

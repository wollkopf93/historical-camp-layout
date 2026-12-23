package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.defaultPresets
import de.voculupo.historicalcamplayout.fileName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlanEditingTest {
    private val presets = defaultPresets().associateBy { it.id }
    private val zone = BlockZone("z", ZoneOps.rectangle(Vec2(6f, 5f), Vec2(2f, 3f)))

    private fun tent(
        id: String,
        x: Float,
        y: Float,
    ) = PlacedAsset(id, "round_4", position = Vec2(x, y))

    @Test
    fun resizingAZone_keepsTheOppositeCorner_andNeverTurnsItOver() {
        assertEquals(ZoneOps.rectangle(Vec2(2f, 3f), Vec2(8f, 9f)), ZoneOps.resized(zone, 2, Vec2(8f, 9f)).points)
        // Dragging the top left corner past the bottom right one.
        assertEquals(ZoneOps.rectangle(Vec2(5.5f, 4.5f), Vec2(6f, 5f)), ZoneOps.resized(zone, 0, Vec2(20f, 20f)).points)
    }

    @Test
    fun movingAZone_keepsItsMiddleOnTheSite() {
        val moved = ZoneOps.moved(zone, Vec2(100f, 1f), Parcel(20f, 10f))
        assertEquals(ZoneOps.rectangle(Vec2(18f, 4f), Vec2(22f, 6f)), moved.points)
    }

    @Test
    fun onlyUprightRectanglesHaveCorners() {
        assertEquals(4, ZoneOps.corners(zone).size)
        assertTrue(ZoneOps.corners(zone.copy(kind = FreeAreaKind.FIRE)).isEmpty())
        val diamond = zone.copy(points = listOf(Vec2(2f, 0f), Vec2(4f, 2f), Vec2(2f, 4f), Vec2(0f, 2f)))
        assertTrue(ZoneOps.corners(diamond).isEmpty())
        assertEquals(diamond, ZoneOps.resized(diamond, 0, Vec2(1f, 1f)))
    }

    @Test
    fun hints_showTheLineAndTheGapToTheNeighbour() {
        val project = PlannerProject(parcel = Parcel(40f, 30f), assets = listOf(tent("a", 10f, 8f), tent("b", 16f, 8.15f)))
        val hints = DragAssist.hints(project, presets, setOf("b"))
        assertEquals(8f, hints.guideY)
        assertEquals(-0.15f, hints.shiftY, 0.001f)
        assertNull(hints.guideX)
        // Two round tents of 4 m, 6 m apart.
        assertEquals(2f, hints.gaps.single().meters, 0.05f)
    }

    @Test
    fun hints_haveNoGapToWhatATentOverlaps() {
        val project = PlannerProject(parcel = Parcel(40f, 30f), assets = listOf(tent("a", 10f, 8f), tent("b", 11f, 8f)))
        assertTrue(DragAssist.hints(project, presets, setOf("b")).gaps.isEmpty())
    }

    @Test
    fun aFramePicksTheTentsItTouches() {
        val project = PlannerProject(assets = listOf(tent("a", 4f, 4f), tent("b", 12f, 4f), tent("c", 20f, 4f)))
        assertEquals(setOf("a", "b"), PlannerDomainOps.assetsInFrame(project, presets, Vec2(11f, 5f), Vec2(1f, 1f)))
    }

    @Test
    fun fileNames_areSafeAndNeverEmpty() {
        assertEquals("Burg_Fest _24_ Süd", PlannerProject(name = "Burg/Fest \"24\" Süd").fileName())
        assertEquals("Lagerplaner", PlannerProject(name = "  ").fileName())
        assertNotNull(PlannerProject(name = "x".repeat(200)).fileName().takeIf { it.length == 60 })
    }
}

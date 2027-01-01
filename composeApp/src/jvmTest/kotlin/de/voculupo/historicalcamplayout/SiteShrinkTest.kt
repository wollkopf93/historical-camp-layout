package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.ZoneOps
import de.voculupo.historicalcamplayout.features.planner.state.finishSiteShape
import de.voculupo.historicalcamplayout.features.planner.state.shapeSiteLive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A smaller site gives up free ground first; the tents keep their places among each other. */
class SiteShrinkTest {
    private val lane = BlockZone("lane", ZoneOps.rectangle(Vec2(12f, 14f), Vec2(14f, 28f)), kind = FreeAreaKind.LANE)

    private fun tent(
        id: String,
        x: Float,
        y: Float,
    ) = PlacedAsset(id = id, presetId = "round_3x3", position = Vec2(x, y), showRopes = false)

    /** Two rows at the bottom of 30 x 30 m, with 13.5 m of free ground above. */
    private val rows = listOf(tent("a", 5f, 15f), tent("b", 10f, 15f), tent("c", 5f, 25f), tent("d", 10f, 25f))

    private fun planner(
        assets: List<PlacedAsset> = rows,
        zones: List<BlockZone> = listOf(lane),
    ) = PlannerViewModel(
        InMemoryStorage().apply { saved = PlannerProject(parcel = Parcel(30f, 30f), assets = assets, blockZones = zones) },
    )

    private val PlannerViewModel.project get() = uiState.value.project
    private val PlannerViewModel.zone get() = project.blockZones.single()
    private val PlannerViewModel.places get() = project.assets.map { it.position }

    private fun rowsMovedBy(
        dx: Float,
        dy: Float,
    ) = rows.map { Vec2(it.position.x + dx, it.position.y + dy) }

    @Test
    fun freeGroundAbove_goesFirst() {
        val vm = planner()
        vm.updateParcel(30f, 18f)
        assertEquals(rowsMovedBy(0f, -8.5f), vm.places)
        assertEquals(ZoneOps.rectangle(Vec2(12f, 5.5f), Vec2(14f, 19.5f)), vm.zone.points, "zones move along")
        vm.undo()
        assertEquals(rowsMovedBy(0f, 0f), vm.places)
        assertEquals(lane, vm.zone)
    }

    @Test
    fun freeGroundOnTheLeft_goesFirst() {
        val right = rows.map { it.copy(position = Vec2(it.position.x + 18f, it.position.y)) }
        val vm = planner(right)
        vm.updateParcel(15f, 30f)
        assertEquals(rowsMovedBy(3.5f, 0f), vm.places)
    }

    @Test
    fun freeGroundBelow_leavesTheTentsAlone() {
        val vm = planner()
        vm.updateParcel(20f, 27f)
        assertEquals(rowsMovedBy(0f, 0f), vm.places)
        vm.updateParcel(40f, 40f)
        assertEquals(rowsMovedBy(0f, 0f), vm.places, "a larger site moves nothing")
    }

    @Test
    fun ropesGetFreeGroundToo() {
        val rope = AssetRope(0f, 1.5f, lengthMeters = 2f, outwardAngleDeg = 90f)
        val roped = tent("a", 15f, 20f).copy(showRopes = true, ropes = listOf(rope))
        val peg =
            GeometryEngine
                .ropeSegments(roped)
                .first()
                .end.y
        val vm = planner(listOf(roped))
        vm.updateParcel(30f, 22f)
        assertEquals(20f - (peg - 22f), vm.places[0].y, 0.001f)
        // No room for the rope any more, but still for the cloth.
        vm.updateParcel(30f, 3.2f)
        assertEquals(1.7f, vm.places[0].y, 0.201f)
    }

    @Test
    fun whenNothingIsFreeAnyMore_everyTentStaysOnTheSite() {
        val vm = planner()
        vm.updateParcel(30f, 8f)
        assertEquals(listOf(1.5f, 1.5f, 6.5f, 6.5f), vm.places.map { it.y })
    }

    @Test
    fun aLineDraggedOverTheLowerRow_doesNotPushItIntoTheUpperOne() {
        val vm = planner()
        vm.shapeSiteLive(listOf(Vec2(0f, 0f), Vec2(30f, 0f), Vec2(30f, 17f), Vec2(0f, 17f)))
        vm.finishSiteShape()
        assertEquals(Parcel(30f, 17f), vm.project.parcel)
        assertEquals(rowsMovedBy(0f, -9.5f), vm.places)
        val warnings = vm.uiState.value.warnings
        assertTrue(warnings.none { it.isError })
    }

    @Test
    fun aLineDraggedOverTents_leavesGroundAndLockedTentsInPlace() {
        val tree = BlockZone("tree", ZoneOps.rectangle(Vec2(20f, 10f), Vec2(21f, 11f)))
        val corners = listOf(Vec2(0f, 0f), Vec2(30f, 0f), Vec2(30f, 17f), Vec2(0f, 17f))
        val vm = planner(zones = listOf(tree))
        vm.shapeSiteLive(corners)
        vm.finishSiteShape()
        assertEquals(tree, vm.zone)
        assertEquals(rowsMovedBy(0f, -9.5f), vm.places)

        val locked = planner(rows.mapIndexed { i, tent -> tent.copy(isLocked = i == 0) })
        locked.shapeSiteLive(corners)
        locked.finishSiteShape()
        assertEquals(rows[0].position, locked.places[0])
        locked.undo()
        locked.updateParcel(30f, 18f)
        assertEquals(rows[0].position, locked.places[0], "a typed size leaves it too")
    }
}

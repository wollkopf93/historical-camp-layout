package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.OutlineOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.features.planner.state.ZoneOps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SiteShapeTest {
    private val presets = defaultPresets()
    private val cutOff = listOf(Vec2(0f, 0f), Vec2(10f, 0f), Vec2(20f, 10f), Vec2(20f, 20f), Vec2(0f, 20f))
    private val site = Parcel(20f, 20f, cutOff)

    private fun tent(
        x: Float,
        y: Float,
    ) = PlacedAsset(id = "a", presetId = "round_3x3", position = Vec2(x, y), showRopes = false)

    private fun kinds(
        tent: PlacedAsset,
        parcel: Parcel = site,
    ) = PlanChecker.evaluate(PlannerProject(parcel = parcel, assets = listOf(tent)), presets).issues.map { it.kind }

    @Test
    fun campsSavedBefore_openAsTheyWere() {
        val old =
            """{"name":"Alt","parcel":{"widthMeters":30.0,"heightMeters":22.0},
            "blockZones":[{"id":"z","points":[{"x":1,"y":1},{"x":3,"y":1},{"x":3,"y":4},{"x":1,"y":4}]}],
            "spacing":{"tentToTent":1.0}}"""
        val camp = PlannerDomainOps.sanitized(PlannerJson.json.decodeFromString<PlannerProject>(old), emptyMap())
        assertEquals(Parcel(30f, 22f), camp.parcel)
        assertTrue(camp.parcel.isRectangle)
        assertEquals(4, ZoneOps.corners(camp.blockZones.single()).size)
        assertEquals(2f, camp.spacing.fireToTent)
    }

    @Test
    fun shapes_surviveSaving() {
        val zone = BlockZone("z", listOf(Vec2(2f, 12f), Vec2(6f, 13f), Vec2(3f, 17f)), freeForm = true)
        val camp = PlannerProject(parcel = site, blockZones = listOf(zone))
        val read = PlannerDomainOps.sanitized(PlannerJson.json.decodeFromString<PlannerProject>(camp.toJson()), emptyMap())
        assertEquals(site, read.parcel)
        assertEquals(zone, read.blockZones.single())
    }

    @Test
    fun brokenCorners_leaveARectangle() {
        val crossed = listOf(Vec2(0f, 0f), Vec2(20f, 20f), Vec2(20f, 0f), Vec2(0f, 20f))
        val flat = listOf(Vec2(0f, 0f), Vec2(10f, 0f), Vec2(20f, 0f))
        listOf(crossed, flat, crossed.take(2), listOf(Vec2(Float.NaN, 0f), Vec2(1f, 9f), Vec2(9f, 9f))).forEach {
            assertEquals(Parcel(20f, 20f), PlannerDomainOps.sanitized(PlannerProject(parcel = Parcel(20f, 20f, it)), emptyMap()).parcel)
        }
    }

    @Test
    fun aTentBeyondASlantedLine_isOutside() {
        assertEquals(listOf(IssueKind.OUTSIDE_PARCEL), kinds(tent(16f, 4f)))
        assertEquals(emptyList(), kinds(tent(16f, 4f), Parcel(20f, 20f)))
        assertEquals(emptyList(), kinds(tent(5f, 5f)))
        assertEquals(emptyList(), kinds(tent(1.5f, 18.5f)), "touching two sides is fine")
    }

    @Test
    fun aNotchReachingIntoATent_putsItOutside() {
        val notched = listOf(Vec2(0f, 0f), Vec2(9.9f, 0f), Vec2(10f, 10f), Vec2(10.1f, 0f), Vec2(20f, 0f), Vec2(20f, 20f), Vec2(0f, 20f))
        assertEquals(listOf(IssueKind.OUTSIDE_PARCEL), kinds(tent(10f, 5f), Parcel(20f, 20f, notched)))
    }

    @Test
    fun aPegBeyondASlantedLine_isReported() {
        val rope = AssetRope(1.5f, 0f, 4f, 0f)
        val near = tent(10f, 5f).copy(showRopes = true, ropes = listOf(rope))
        assertEquals(listOf(IssueKind.ROPE_OUTSIDE_PARCEL), kinds(near))
        assertEquals(emptyList(), kinds(near, Parcel(20f, 20f)))
    }

    @Test
    fun aCornerDraggedBeyondTheZeroPoint_movesThePlanAlong() {
        val dragged = Parcel(20f, 20f, listOf(Vec2(-5f, -2f), Vec2(20f, 0f), Vec2(20f, 20f), Vec2(0f, 20f)))
        val zone = BlockZone("z", ZoneOps.rectangle(Vec2(1f, 1f), Vec2(2f, 2f)))
        val settled = PlannerProject(parcel = dragged, assets = listOf(tent(10f, 10f)), blockZones = listOf(zone)).withSettledSite()
        assertEquals(Parcel(25f, 22f, listOf(Vec2(0f, 0f), Vec2(25f, 2f), Vec2(25f, 22f), Vec2(5f, 22f))), settled.parcel)
        assertEquals(Vec2(15f, 12f), settled.assets.single().position)
        assertEquals(
            Vec2(6f, 3f),
            settled.blockZones
                .single()
                .points
                .first(),
        )
        assertEquals(settled, settled.withSettledSite())
    }

    @Test
    fun cornersOfAPlainRectangle_areNotKept() {
        val corners = Parcel(12f, 8f).outline
        assertEquals(Parcel(12f, 8f), PlannerProject(parcel = Parcel(20f, 20f, corners)).withSettledSite().parcel)
    }

    @Test
    fun anotherSize_stretchesTheShape() {
        val wide = site.resized(40f, 10f)
        assertEquals(listOf(Vec2(0f, 0f), Vec2(20f, 0f), Vec2(40f, 5f), Vec2(40f, 10f), Vec2(0f, 10f)), wide.corners)
    }

    @Test
    fun aCorner_isAddedMovedAndTakenBack() {
        val square = Parcel(20f, 20f).outline
        val five = OutlineOps.withCorner(square, 3)
        assertEquals(Vec2(0f, 10f), five[4])
        val bent = OutlineOps.moved(five, 4, Vec2(4.02f, 10f))!!
        assertEquals(4f, bent[4].x, 0.001f)
        assertEquals(bent, OutlineOps.tidied(bent, 4, 0.2f))
        assertEquals(square, OutlineOps.tidied(OutlineOps.moved(five, 4, Vec2(0.1f, 12f))!!, 4, 0.2f))
        assertNull(OutlineOps.moved(five, 4, Vec2(25f, 10f)), "through the opposite side")
        val triangle = square.take(3)
        assertEquals(triangle, OutlineOps.tidied(triangle, 0, 100f), "three corners are the least")
    }

    @Test
    fun aFreeFormZone_becomesARectangleAgain() {
        val zone = BlockZone("z", listOf(Vec2(2f, 2f), Vec2(6f, 3f), Vec2(3f, 7f)), freeForm = true)
        assertTrue(ZoneOps.corners(zone).isEmpty())
        val back = ZoneOps.withFreeForm(zone, false)
        assertEquals(ZoneOps.rectangle(Vec2(2f, 2f), Vec2(6f, 7f)), back.points)
        assertFalse(back.freeForm)
    }

    @Test
    fun aLane_endsAtTheLineOfTheSite() {
        val cut = Polygons.clippedTo(cutOff, Polygons.boundsOf(ZoneOps.rectangle(Vec2(12f, 0f), Vec2(16f, 20f))))
        assertEquals(setOf(Vec2(12f, 2f), Vec2(16f, 6f), Vec2(16f, 20f), Vec2(12f, 20f)), cut.toSet())
    }
}

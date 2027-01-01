package de.voculupo.historicalcamplayout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A tent may stand half under a sun sail; only one that the sails cover completely and that is higher collides. */
class TentUnderSailTest {
    private val sailType = defaultPresets().first { it.id == "sun_sail_6x6_flat" }
    private val tentType = defaultPresets().first { it.id == "saxon_3x5" }

    /** Its edge hangs at 2 m. */
    private fun sail(
        id: String,
        x: Float,
        ropes: List<AssetRope> = emptyList(),
    ) = PlacedAsset(id, sailType.id, position = Vec2(x, 10f), heightRange = HeightRange(2f, 2.6f), ropes = ropes)

    private fun tent(
        x: Float,
        height: Float,
    ) = PlacedAsset("tent", tentType.id, position = Vec2(x, 10f), heightRange = HeightRange(0f, height))

    private fun check(
        vararg assets: PlacedAsset,
        drafting: Boolean = false,
    ) = PlanChecker.evaluate(PlannerProject(parcel = Parcel(40f, 20f), assets = assets.toList()), listOf(sailType, tentType), drafting)

    private val CollisionReport.kinds get() = issues.map { it.kind }

    @Test
    fun lowerThanTheSail_isFineAnywhere() {
        assertTrue(check(sail("s", 10f), tent(13f, 1.8f)).issues.isEmpty())
        assertTrue(check(sail("s", 10f), tent(10f, 1.8f)).issues.isEmpty())
    }

    @Test
    fun higherAndHalfUnder_isAHintWithBothHeights() {
        val report = check(sail("s", 10f), tent(13f, 2.5f))
        val issue = report.issues.single()
        assertEquals(IssueKind.UNDER_SAIL, issue.kind)
        assertEquals(listOf("tent", "s"), issue.assetIds)
        assertEquals(listOf(2.5f, 2f), listOf(issue.walkwayMeters, issue.gapMeters))
        assertTrue(!issue.isError && report.hardCollisions.isEmpty())
    }

    @Test
    fun higherAndCompletelyUnder_collides() {
        val report = check(sail("s", 10f), tent(10f, 2.5f))
        assertEquals(listOf(IssueKind.COLLISION), report.kinds)
        assertEquals(setOf("s", "tent"), report.hardCollisions)
    }

    /** Half under each of two sails that are joined above it. */
    @Test
    fun underTheSeamOfTwoSails_collides() {
        val report = check(sail("a", 7f), sail("b", 13.1f), tent(10.05f, 2.5f))
        assertEquals(setOf("a", "b", "tent"), report.hardCollisions)
        assertTrue(IssueKind.UNDER_SAIL !in report.kinds)
    }

    @Test
    fun aSailRopeOnAHalfCoveredTent_isAHint() {
        val ropes = listOf(AssetRope(localX = 3f, localY = 0f, lengthMeters = 2f, outwardAngleDeg = 0f))
        val report = check(sail("s", 10f, ropes), tent(13f, 1.9f))
        assertEquals(listOf(IssueKind.ROPE_COLLISION), report.kinds)
        assertTrue(report.hardCollisions.isEmpty())
    }

    @Test
    fun theAutoSetupStaysAwayFromIt() {
        assertEquals(setOf("s", "tent"), check(sail("s", 10f), tent(13f, 2.5f), drafting = true).hardCollisions)
    }
}

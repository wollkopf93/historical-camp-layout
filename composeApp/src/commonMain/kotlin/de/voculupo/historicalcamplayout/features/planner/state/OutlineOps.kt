package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.isUsableOutline

/** Dragging single corners of the site or of a free-form zone. */
internal object OutlineOps {
    /** Corners settle on tenths of a metre: sites are measured with a tape. */
    private const val STEP_METERS = 0.1f

    /** Middle of each side; the side [i] starts at corner i. */
    fun middles(points: List<Vec2>): List<Vec2> =
        points.indices.map { i -> points[(i + 1) % points.size].let { Vec2((points[i].x + it.x) / 2f, (points[i].y + it.y) / 2f) } }

    /** A new corner in the middle of [side]; its index is [side] + 1. */
    fun withCorner(
        points: List<Vec2>,
        side: Int,
    ): List<Vec2> = points.toMutableList().apply { add(side + 1, middles(points)[side]) }

    /** Corner [index] at [target], or null where the outline would cross itself, vanish or get too large. */
    fun moved(
        points: List<Vec2>,
        index: Int,
        target: Vec2,
    ): List<Vec2>? {
        val next = points.toMutableList().also { it[index] = GeometryEngine.snapToGrid(target, STEP_METERS) }
        if (!isUsableOutline(next)) return null
        val box = Polygons.boundsOf(next)
        return next.takeIf { maxOf(box.width, box.height) <= Parcel.MAX_METERS }
    }

    /** Without corner [index] when it was let go on the line between its neighbours, or on one of them. */
    fun tidied(
        points: List<Vec2>,
        index: Int,
        toleranceMeters: Float,
    ): List<Vec2> {
        if (points.size <= 3) return points
        val before = points[(index - 1 + points.size) % points.size]
        val after = points[(index + 1) % points.size]
        if (Polygons.pointToSegmentDistance(points[index], before, after) > toleranceMeters) return points
        return points.filterIndexed { i, _ -> i != index }.takeIf(::isUsableOutline) ?: points
    }
}

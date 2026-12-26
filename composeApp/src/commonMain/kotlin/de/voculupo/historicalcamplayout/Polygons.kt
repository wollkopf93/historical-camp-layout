package de.voculupo.historicalcamplayout

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Plain 2D math on points, segments, polygons and boxes (metres, no tents involved). */
internal object Polygons {
    /** 2D footprint overlap with real shared area; edges that only touch do not count. */
    fun pathsIntersect(
        pathA: Path,
        pathB: Path,
    ): Boolean = !Path.combine(PathOperation.Intersect, pathA, pathB).isEmpty

    /**
     * Touching counts as intersecting (zones, doors). Tent-vs-tent bodies use [pathsIntersect]
     * instead, which needs real shared area, so cloth-to-cloth tents are not a collision.
     */
    fun polygonsIntersect(
        a: List<Vec2>,
        b: List<Vec2>,
    ): Boolean {
        if (a.size < 3 || b.size < 3) return false
        for (i in a.indices) {
            for (j in b.indices) {
                if (segmentsIntersect(a[i], a[(i + 1) % a.size], b[j], b[(j + 1) % b.size])) return true
            }
        }
        return pointInPolygon(a.first(), b) || pointInPolygon(b.first(), a)
    }

    fun lineIntersectsPolygon(
        seg: RopeSegment,
        polygon: List<Vec2>,
    ): Boolean {
        if (polygon.size < 3) return false
        if (pointInPolygon(seg.start, polygon) || pointInPolygon(seg.end, polygon)) return true
        return polygon.indices.any { i -> segmentsIntersect(seg.start, seg.end, polygon[i], polygon[(i + 1) % polygon.size]) }
    }

    /** [inner] lies within [outer]; lying on its edge is fine, whatever float rounding makes of it. */
    fun covers(
        outer: List<Vec2>,
        inner: List<Vec2>,
    ): Boolean {
        if (outer.size < 3 || inner.isEmpty()) return false
        val centre = boundsOf(inner).center
        val shrunk =
            inner.map { p ->
                val length = max(sqrt((centre.x - p.x) * (centre.x - p.x) + (centre.y - p.y) * (centre.y - p.y)), 0.0001f)
                val share = min(1f, EDGE_SLACK_METERS / length)
                Vec2(p.x + (centre.x - p.x) * share, p.y + (centre.y - p.y) * share)
            }
        return pointInPolygon(shrunk.first(), outer) && !edgesCross(shrunk, outer)
    }

    private const val EDGE_SLACK_METERS = 0.01f

    private fun edgesCross(
        a: List<Vec2>,
        b: List<Vec2>,
    ) = a.indices.any { i -> b.indices.any { j -> segmentsIntersect(a[i], a[(i + 1) % a.size], b[j], b[(j + 1) % b.size]) } }

    /** No side of [polygon] runs into another one; sides next to each other share a corner and don't count. */
    fun isSimple(polygon: List<Vec2>): Boolean {
        val n = polygon.size
        return (0 until n).none { i ->
            (i + 2 until n).any { j ->
                (i != 0 || j != n - 1) && segmentsIntersect(polygon[i], polygon[i + 1], polygon[j], polygon[(j + 1) % n])
            }
        }
    }

    /** In square metres. */
    fun area(polygon: List<Vec2>): Float =
        abs(
            polygon.indices.sumOf { i ->
                polygon[i].let { p -> polygon[(i + 1) % polygon.size].let { (p.x * it.y - it.x * p.y).toDouble() } }
            },
        ).toFloat() / 2f

    /** The part of [polygon] inside [box] (Sutherland-Hodgman). */
    fun clippedTo(
        polygon: List<Vec2>,
        box: Rect,
    ): List<Vec2> {
        fun List<Vec2>.cut(
            limit: Float,
            along: (Vec2) -> Float,
            keepAbove: Boolean,
        ): List<Vec2> {
            fun inside(p: Vec2) = if (keepAbove) along(p) >= limit else along(p) <= limit
            return flatMapIndexed { i, p ->
                val next = this[(i + 1) % size]
                val crossing =
                    if (inside(p) == inside(next)) {
                        null
                    } else {
                        val t = (limit - along(p)) / (along(next) - along(p))
                        Vec2(p.x + (next.x - p.x) * t, p.y + (next.y - p.y) * t)
                    }
                listOfNotNull(p.takeIf(::inside), crossing)
            }
        }
        return polygon
            .cut(box.left, { it.x }, keepAbove = true)
            .cut(box.right, { it.x }, keepAbove = false)
            .cut(box.top, { it.y }, keepAbove = true)
            .cut(box.bottom, { it.y }, keepAbove = false)
    }

    /** Shortest distance between two polygon outlines; 0 when they touch or overlap. */
    fun outlineDistance(
        a: List<Vec2>,
        b: List<Vec2>,
    ): Float {
        if (polygonsIntersect(a, b)) return 0f
        return edgeDistance(a, b)
    }

    /** Shortest distance between the edges of two polygons that don't cross; one may lie inside the other. */
    fun edgeDistance(
        a: List<Vec2>,
        b: List<Vec2>,
    ): Float = minOf(a.minOf { pointToEdges(it, b) }, b.minOf { pointToEdges(it, a) })

    fun pointToEdges(
        point: Vec2,
        polygon: List<Vec2>,
    ): Float = polygon.indices.minOf { k -> pointToSegmentDistance(point, polygon[k], polygon[(k + 1) % polygon.size]) }

    /** The points of [a] and [b] nearest to each other; null when the polygons touch or overlap. */
    fun closestPoints(
        a: List<Vec2>,
        b: List<Vec2>,
    ): Pair<Vec2, Vec2>? {
        if (a.size < 3 || b.size < 3 || polygonsIntersect(a, b)) return null

        fun fromCorners(
            corners: List<Vec2>,
            poly: List<Vec2>,
        ) = corners.flatMap { p -> poly.indices.map { k -> p to nearestOnSegment(p, poly[k], poly[(k + 1) % poly.size]) } }
        val pairs = fromCorners(a, b) + fromCorners(b, a).map { (onB, onA) -> onA to onB }
        return pairs.minBy { (p, q) -> (p.x - q.x) * (p.x - q.x) + (p.y - q.y) * (p.y - q.y) }
    }

    private fun nearestOnSegment(
        point: Vec2,
        segStart: Vec2,
        segEnd: Vec2,
    ): Vec2 {
        val vx = segEnd.x - segStart.x
        val vy = segEnd.y - segStart.y
        val vv = (vx * vx + vy * vy).coerceAtLeast(0.0001f)
        val t = (((point.x - segStart.x) * vx + (point.y - segStart.y) * vy) / vv).coerceIn(0f, 1f)
        return Vec2(segStart.x + t * vx, segStart.y + t * vy)
    }

    fun pointInPolygon(
        point: Vec2,
        polygon: List<Vec2>,
    ): Boolean {
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val pi = polygon[i]
            val pj = polygon[j]
            val crosses =
                (pi.y > point.y) != (pj.y > point.y) &&
                    point.x < (pj.x - pi.x) * (point.y - pi.y) / (pj.y - pi.y) + pi.x
            if (crosses) inside = !inside
            j = i
        }
        return inside
    }

    fun pointToSegmentDistance(
        point: Vec2,
        segStart: Vec2,
        segEnd: Vec2,
    ): Float {
        val vx = segEnd.x - segStart.x
        val vy = segEnd.y - segStart.y
        val wx = point.x - segStart.x
        val wy = point.y - segStart.y
        val vv = (vx * vx + vy * vy).coerceAtLeast(0.0001f)
        val t = ((wx * vx + wy * vy) / vv).coerceIn(0f, 1f)
        val dx = point.x - (segStart.x + t * vx)
        val dy = point.y - (segStart.y + t * vy)
        return sqrt(dx * dx + dy * dy)
    }

    /** Shortest distance between the segments a1-a2 and b1-b2; 0 when they cross. */
    fun segmentDistance(
        a1: Vec2,
        a2: Vec2,
        b1: Vec2,
        b2: Vec2,
    ): Float =
        if (segmentsIntersect(a1, a2, b1, b2)) {
            0f
        } else {
            minOf(
                minOf(pointToSegmentDistance(a1, b1, b2), pointToSegmentDistance(a2, b1, b2)),
                minOf(pointToSegmentDistance(b1, a1, a2), pointToSegmentDistance(b2, a1, a2)),
            )
        }

    /** Unit vector along [v]; straight up (-y) for a zero vector. */
    fun normalize(v: Vec2): Vec2 {
        val len = sqrt(v.x * v.x + v.y * v.y)
        if (len < 0.0001f) return Vec2(0f, -1f)
        return Vec2(v.x / len, v.y / len)
    }

    fun boundsOf(points: List<Vec2>) =
        Rect(
            left = points.minOf { it.x },
            top = points.minOf { it.y },
            right = points.maxOf { it.x },
            bottom = points.maxOf { it.y },
        )

    fun boxesOverlap(
        a: Rect,
        b: Rect,
    ): Boolean = a.left < b.right && a.right > b.left && a.top < b.bottom && a.bottom > b.top

    fun boxDistance(
        a: Rect,
        b: Rect,
    ): Float {
        val dx = max(0f, max(a.left - b.right, b.left - a.right))
        val dy = max(0f, max(a.top - b.bottom, b.top - a.bottom))
        return sqrt(dx * dx + dy * dy)
    }

    /** Segment a1-a2 crosses or touches b1-b2 (with a small tolerance). */
    private fun segmentsIntersect(
        a1: Vec2,
        a2: Vec2,
        b1: Vec2,
        b2: Vec2,
    ): Boolean {
        val eps = 0.0001f

        fun orient(
            p: Vec2,
            q: Vec2,
            r: Vec2,
        ): Float = (q.y - p.y) * (r.x - q.x) - (q.x - p.x) * (r.y - q.y)

        fun onSegment(
            p: Vec2,
            q: Vec2,
            r: Vec2,
        ): Boolean =
            q.x <= max(p.x, r.x) + eps &&
                q.x + eps >= min(p.x, r.x) &&
                q.y <= max(p.y, r.y) + eps &&
                q.y + eps >= min(p.y, r.y)

        fun opposite(
            u: Float,
            v: Float,
        ) = (u > eps && v < -eps) || (u < -eps && v > eps)

        val o1 = orient(a1, a2, b1)
        val o2 = orient(a1, a2, b2)
        val o3 = orient(b1, b2, a1)
        val o4 = orient(b1, b2, a2)
        if (opposite(o1, o2) && opposite(o3, o4)) return true
        return (abs(o1) <= eps && onSegment(a1, b1, a2)) ||
            (abs(o2) <= eps && onSegment(a1, b2, a2)) ||
            (abs(o3) <= eps && onSegment(b1, a1, b2)) ||
            (abs(o4) <= eps && onSegment(b1, a2, b2))
    }
}

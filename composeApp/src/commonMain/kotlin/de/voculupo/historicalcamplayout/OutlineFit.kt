package de.voculupo.historicalcamplayout

import kotlin.math.hypot

/** Brings tents back within the lines of a site that is no rectangle, by the shortest way. */
internal object OutlineFit {
    /** More lines than this are not tried; only reached when there is hardly any room for what shall fit. */
    private const val MAX_LINES = 500
    private const val SAME = 0.0001f

    /** A way the bodies can go while one of them slides along the outline. */
    private class Slide(
        val from: Vec2,
        val to: Vec2,
    ) {
        val nearest: Vec2
        val distance: Float

        init {
            val dx = to.x - from.x
            val dy = to.y - from.y
            val length2 = (dx * dx + dy * dy).coerceAtLeast(SAME * SAME)
            val t = (-(from.x * dx + from.y * dy) / length2).coerceIn(0f, 1f)
            nearest = Vec2(from.x + dx * t, from.y + dy * t)
            distance = length(nearest)
        }

        fun crossing(other: Slide): Vec2? {
            val ax = to.x - from.x
            val ay = to.y - from.y
            val bx = other.to.x - other.from.x
            val by = other.to.y - other.from.y
            val cross = ax * by - ay * bx
            if (cross in -SAME..SAME) return null
            val t = ((other.from.x - from.x) * by - (other.from.y - from.y) * bx) / cross
            val u = ((other.from.x - from.x) * ay - (other.from.y - from.y) * ax) / cross
            if (t !in -SAME..1f + SAME || u !in -SAME..1f + SAME) return null
            return Vec2(from.x + ax * t, from.y + ay * t)
        }
    }

    /**
     * The shortest move that brings all [bodies] within [site] without changing their places among each other;
     * null when there is no such place.
     *
     * At the end of that move a body touches the outline, so it lies on a [Slide] or where two of them cross. They are
     * taken from near to far, which ends the search as soon as no other one can be nearer than the best place so far.
     */
    fun shiftInside(
        site: List<Vec2>,
        bodies: List<List<Vec2>>,
    ): Vec2? {
        fun fits(by: Vec2) = bodies.all { body -> Polygons.covers(site, body.map { Vec2(it.x + by.x, it.y + by.y) }) }

        val none = Vec2(0f, 0f)
        if (fits(none)) return none
        val slides = bodies.flatMap { slides(site, it) }.sortedBy { it.distance }.take(MAX_LINES)
        var best: Vec2? = null
        var bestDistance = Float.MAX_VALUE
        slides.forEachIndexed { i, slide ->
            if (slide.distance >= bestDistance) return best
            val ways = listOf(slide.nearest, slide.from, slide.to) + (0 until i).mapNotNull { slide.crossing(slides[it]) }
            ways.filter { length(it) < bestDistance }.sortedBy(::length).firstOrNull(::fits)?.let {
                best = it
                bestDistance = length(it)
            }
        }
        return best
    }

    /** [body] with its outermost point on a side of [site], or with a side of its own on a corner that points inwards. */
    private fun slides(
        site: List<Vec2>,
        body: List<Vec2>,
    ): List<Slide> {
        val turn = if (signedArea(site) > 0f) 1f else -1f
        return site.indices.flatMap { i ->
            val before = site[(i + site.size - 1) % site.size]
            val corner = site[i]
            val next = site[(i + 1) % site.size]
            val outX = (next.y - corner.y) * turn
            val outY = (corner.x - next.x) * turn
            val tip = body.maxBy { it.x * outX + it.y * outY }
            val inwards = ((corner.x - before.x) * (next.y - corner.y) - (corner.y - before.y) * (next.x - corner.x)) * turn < 0f
            val alongCorner =
                if (inwards) {
                    body.indices.map {
                        Slide(
                            corner - body[it],
                            corner - body[(it + 1) % body.size],
                        )
                    }
                } else {
                    emptyList()
                }
            alongCorner + Slide(corner - tip, next - tip)
        }
    }

    private fun signedArea(polygon: List<Vec2>): Float {
        var sum = 0f
        polygon.forEachIndexed { i, p ->
            val next = polygon[(i + 1) % polygon.size]
            sum += p.x * next.y - next.x * p.y
        }
        return sum
    }

    private fun length(v: Vec2) = hypot(v.x, v.y)

    private operator fun Vec2.minus(other: Vec2) = Vec2(x - other.x, y - other.y)
}

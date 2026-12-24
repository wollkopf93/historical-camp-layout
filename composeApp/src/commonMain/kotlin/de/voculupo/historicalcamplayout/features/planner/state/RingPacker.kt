package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.RopeSegment
import de.voculupo.historicalcamplayout.SpacingRules
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.between
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.TOUCH
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.bounds
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.place
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.squareUp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Packs tents along an oval around the centre (canonical frame, visitors at -y): the first at the back, the next
 * ones left and right of it, each as close to its neighbour as the rules allow. The oval is as small as possible
 * and gets wider or deeper when the round one does not fit the ground there is.
 */
internal class RingPacker(
    sails: List<Pair<PlacedAsset, TentPreset>>,
    private val firePit: List<Vec2>?,
    private val tents: List<Pair<Int, TentPreset>>,
    private val rules: SpacingRules,
    private val ground: Ground,
) {
    /** One asset in one place, with every shape the checks need. */
    private class Spot(
        val asset: PlacedAsset,
        val preset: TentPreset,
        val outline: List<Vec2>,
        val ropes: List<RopeSegment>,
        val door: List<Vec2>?,
    ) {
        val isSail = GeometryEngine.isSunSailPreset(preset)
        val body = bounds(outline)
        val reach = bounds(outline + ropes.map { it.end })

        fun moved(by: Vec2): Spot {
            fun Vec2.plus() = Vec2(x + by.x, y + by.y)
            return Spot(
                asset.copy(position = asset.position.plus()),
                preset,
                outline.map { it.plus() },
                ropes.map { RopeSegment(it.start.plus(), it.end.plus()) },
                door?.map { it.plus() },
            )
        }
    }

    /** Tents with their angle from the back; negative = left. */
    private class Packing(
        val spots: List<Spot>,
        val offsets: List<Float>,
    )

    private class Oval(
        val halfWidth: Float,
        val halfDepth: Float,
    ) {
        /** Distance of the curve from the centre in direction ([c], [s]). */
        fun radius(
            c: Float,
            s: Float,
        ) = halfWidth * halfDepth / sqrt((halfDepth * c) * (halfDepth * c) + (halfWidth * s) * (halfWidth * s))
    }

    private val cloth = rules.tentToTent <= 0f

    /** Cloth to cloth, but some ropes have nowhere to swing (a round tent has them on all sides): keep them all clear instead. */
    private var ropesStay = false
    private val fireClear = SpotFinder.fireClear(rules.tentToTent)
    private val sailSpots = sails.map { (a, p) -> spot(a, p) }
    private val turned = mutableMapOf<Pair<String, Float>, Spot>()

    private fun spot(
        a: PlacedAsset,
        p: TentPreset,
    ) = Spot(a, p, GeometryEngine.assetWorldOutline(a, p), GeometryEngine.ropeSegments(a), GeometryEngine.entryZone(a, p))

    /** The tents around the centre in [shape], as (priority, tent). */
    fun pack(shape: RingShape): List<RingTent> {
        val arcs = if (shape == RingShape.HORSESHOE) listOf(shape.arcDeg, WIDE_HORSESHOE_DEG) else listOf(shape.arcDeg)
        var best: Pair<Packing, Float>? = null
        for (arc in arcs) {
            for (stretch in STRETCHES) {
                val limit = arc / 360f * PI.toFloat()
                val closed = shape == RingShape.FULL_CIRCLE
                var packing = smallest(limit, stretch, closed)
                if (packing == null && cloth) {
                    // Walls that touch leave a rope no room, however wide the ring gets.
                    ropesStay = true
                    packing = smallest(limit, stretch, closed)
                    // Another form may have room for them again.
                    ropesStay = false
                }
                if (packing == null) continue
                val box = footprint(packing)
                val over = ground.overflow(box)
                if (best == null || over < best.second - 0.05f) best = packing to over
                if (over <= 0f) return finish(packing)
                // Another form needs about as much ground; hopeless ones only cost time.
                if (box.width * box.height > ground.area * HOPELESS) return finish(best.first)
            }
        }
        return finish(best?.first ?: Packing(emptyList(), emptyList()))
    }

    private fun finish(packing: Packing) = packing.spots.mapIndexed { i, s -> tents[i].first to (s.asset to s.preset) }

    private fun footprint(packing: Packing) =
        bounds(
            (packing.spots + sailSpots).flatMap { listOf(it.reach.topLeft, it.reach.bottomRight) }.map { Vec2(it.x, it.y) } +
                firePit.orEmpty(),
        )

    /** The smallest oval of this [stretch] (width to depth) that takes every tent, opened to its full arc where possible. */
    private fun smallest(
        limit: Float,
        stretch: Float,
        closed: Boolean,
    ): Packing? {
        val k = sqrt(stretch)

        fun oval(size: Float) = Oval(size * k, size / k)
        var hi = max(rules.tentToTent, 1f)
        var found = around(oval(hi), limit, closed)
        var lo = hi
        while (found == null) {
            lo = hi
            hi *= 1.5f
            if (hi > MAX_SIZE) return null
            found = around(oval(hi), limit, closed)
        }
        while (hi - lo > SIZE_STEP) {
            val mid = (lo + hi) / 2f
            val packing = around(oval(mid), limit, closed)
            if (packing == null) {
                lo = mid
            } else {
                hi = mid
                found = packing
            }
        }
        val tight = found ?: return null
        val spread =
            SPREADS.firstNotNullOfOrNull { share ->
                spread(tight, oval(hi), limit, closed, share)?.takeIf {
                    ground.overflow(footprint(it)) <=
                        0f
                }
            }
        return spread ?: tight
    }

    private fun around(
        oval: Oval,
        limit: Float,
        closed: Boolean,
    ): Packing? {
        val spots = mutableListOf<Spot>()
        val offsets = mutableListOf<Float>()
        var left = 0f
        var right = 0f
        tents.indices.forEach { i ->
            if (i == 0) {
                spots += at(0, 0f, oval).takeIf(::clearOfCentre) ?: return null
                offsets += 0f
                return@forEach
            }

            // Outward from the last tent on that side to the first angle where this one is clear of everything.
            fun next(side: Int): Pair<Float, Spot>? {
                val step = SCAN_STEP / max(1f, max(oval.halfWidth, oval.halfDepth))
                var off = (if (side < 0) left else right) + step
                while (off <= limit) {
                    val spot = at(i, side * off, oval)
                    if (!closed && off + halfAngle(spot) > limit) return null
                    if (clearOfCentre(spot) && spots.all { clear(spot, it) }) return off to spot
                    off += step
                }
                return null
            }
            // The shorter side first, so the opening stays centred on the visitors.
            val first = if (left <= right) -1 else 1
            var side = first
            val (off, spot) = next(first) ?: next(-first)?.also { side = -first } ?: return null
            if (side < 0) left = off else right = off
            spots += spot
            offsets += side * off
        }
        return swung(spots)?.let { Packing(it, offsets) }
    }

    /** [share] of the arc that is left over, divided evenly between the tents. Null when that brings any too close. */
    private fun spread(
        tight: Packing,
        oval: Oval,
        limit: Float,
        closed: Boolean,
        share: Float,
    ): Packing? {
        fun factor(side: Int): Float {
            val own = tight.offsets.indices.filter { tight.offsets[it] * side > 0f }
            val last = own.maxByOrNull { tight.offsets[it] * side } ?: return 1f
            val end = if (closed) 2f * PI.toFloat() * own.size / tents.size else limit - halfAngle(tight.spots[last])
            return max(1f, 1f + (end / (tight.offsets[last] * side) - 1f) * share)
        }
        val l = factor(-1)
        val r = factor(1)
        val offsets = tight.offsets.map { if (it < 0f) it * l else it * r }
        val spots = offsets.mapIndexed { i, off -> at(i, off, oval) }
        val ok = spots.indices.all { i -> clearOfCentre(spots[i]) && (i + 1 until spots.size).all { j -> clear(spots[i], spots[j]) } }
        return if (ok) swung(spots)?.let { Packing(it, offsets) } else null
    }

    /** Tent [i] with its front on the oval, [offset] away from the back, its entry toward the centre. */
    private fun at(
        i: Int,
        offset: Float,
        oval: Oval,
    ): Spot {
        val angle = PI.toFloat() / 2f + offset
        val c = cos(angle)
        val s = sin(angle)
        val preset = tents[i].second
        val rotation = squareUp(angle * 180f / PI.toFloat() - 90f)
        val base = turned.getOrPut(preset.id to rotation) { spot(place(preset, Vec2(0f, 0f), rotation), preset) }
        val front = max(0f, base.outline.maxOf { -(it.x * c + it.y * s) })
        val r = oval.radius(c, s) + front
        return base.moved(Vec2(r * c, r * s))
    }

    /** Half the angle the tent covers, seen from the centre. */
    private fun halfAngle(spot: Spot): Float {
        val p = spot.asset.position
        val own = atan2(p.y, p.x)
        return spot.outline.maxOf { q ->
            val d = atan2(q.y, q.x) - own
            kotlin.math.abs(atan2(sin(d), cos(d)))
        }
    }

    private fun clearOfCentre(spot: Spot): Boolean {
        if (!sailSpots.all { clear(spot, it) }) return false
        val fire = firePit ?: return true
        return Polygons.outlineDistance(spot.outline, fire) >= fireClear + TOUCH &&
            spot.ropes.none { Polygons.lineIntersectsPolygon(it, fire) } &&
            (spot.door == null || !Polygons.polygonsIntersect(spot.door, fire))
    }

    private fun clear(
        a: Spot,
        b: Spot,
    ): Boolean {
        val walkway = rules.between(a.preset, b.preset)
        // Cloth to cloth counts from the walls, a walkway from the safety margins, like the app's warning.
        val need = (if (walkway > 0f) walkway + a.asset.safetyMarginMeters + b.asset.safetyMarginMeters else 0f) + TOUCH
        if (Polygons.boxDistance(a.body, b.body) < need && Polygons.outlineDistance(a.outline, b.outline) < need) return false
        if (Polygons.boxDistance(a.reach, b.reach) <= 0f && (ropesHit(a, b) || ropesHit(b, a))) return false
        return !blocks(a, b) && !blocks(b, a)
    }

    private fun ropesHit(
        owner: Spot,
        other: Spot,
    ): Boolean {
        // Cloth to cloth: tent ropes get staked behind the neighbour afterwards; sail ropes can't.
        if (cloth && !ropesStay && !owner.isSail) return false
        val under = !owner.isSail && owner.asset.heightRange.maxMeters <= other.asset.heightRange.minMeters
        return !under && owner.ropes.any { Polygons.lineIntersectsPolygon(it, other.outline) }
    }

    /** [other] stands in front of the entry of [tent]. */
    private fun blocks(
        tent: Spot,
        other: Spot,
    ) = tent.door != null && !other.isSail && Polygons.boxDistance(bounds(tent.door), other.body) <= 0f &&
        Polygons.polygonsIntersect(tent.door, other.outline)

    /** Cloth to cloth: every tent's ropes behind its neighbours. Null when one still ends in a wall. */
    private fun swung(spots: List<Spot>): List<Spot>? {
        if (!cloth) return spots
        val all = spots + sailSpots
        return spots.map { s ->
            val others = all.filter { it !== s && Polygons.boxDistance(it.body, s.reach) <= 0f }.map { it.outline }
            if (others.isEmpty()) return@map s
            val asset = SpotFinder.swingRopes(s.asset, others)
            if (GeometryEngine.ropeSegments(asset).any { seg -> others.any { Polygons.lineIntersectsPolygon(seg, it) } }) return null
            spot(asset, s.preset)
        }
    }

    private companion object {
        /** Width to depth of the ovals, tried in this order until one fits. */
        val STRETCHES = listOf(1f, 1.3f, 0.77f, 1.7f, 0.6f, 2.2f)
        val SPREADS = listOf(1f, 0.6f, 0.3f)

        /** A horseshoe may close a little further when the ground is short. */
        const val WIDE_HORSESHOE_DEG = 280f
        const val MAX_SIZE = 1000f

        /** How much more than the ground the box around a ring may cover before bending it is not tried. */
        const val HOPELESS = 1.3f
        const val SIZE_STEP = 0.25f
        const val SCAN_STEP = 0.25f
    }
}

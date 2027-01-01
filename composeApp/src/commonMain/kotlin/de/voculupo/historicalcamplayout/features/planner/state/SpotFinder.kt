package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.MIN_ZONE_CLEAR
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlanChecker
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.SpacingRules
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.between
import de.voculupo.historicalcamplayout.contains
import de.voculupo.historicalcamplayout.covers
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.TOUCH
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.bounds
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.box
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.footprint
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.gap
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.place
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.squareUp
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.swingsRopes
import de.voculupo.historicalcamplayout.toPath
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Finding a free spot for one tent (or fire pit) among the [Obstacle]s placed so far. */
internal object SpotFinder {
    const val SEARCH_STEP = 0.5f
    private const val SWING_STEP_DEG = 15f

    /** Nobody should trip over a guy rope into the fire. */
    const val FIRE_TO_ROPE = 0.5f

    /** A tent type turned to one angle: its body box anywhere without turning the outline again. */
    private class Turned(
        preset: TentPreset,
        rotationDeg: Float,
    ) {
        private val points = GeometryEngine.rotatePoints(GeometryEngine.localOutlinePoints(preset), rotationDeg)
        private val box = bounds(points)

        /** The body reaches at most this far from its position, whatever the angle. */
        val radius = points.maxOf { hypot(it.x, it.y) }

        fun outlineAt(p: Vec2) = points.map { Vec2(p.x + it.x, p.y + it.y) }

        fun bodyAt(p: Vec2) = Rect(p.x + box.left, p.y + box.top, p.x + box.right, p.y + box.bottom)
    }

    /**
     * Inside the parcel, at least [SpacingRules.tentToTent] (body to body) from everything placed so far, and no rope
     * reaching into a body (checked exactly with [PlanChecker.evaluate] when the rope boxes touch).
     * Tents at their ideal ring spot skip their own ring: the ring construction already spaced those.
     */
    fun fits(
        asset: PlacedAsset,
        preset: TentPreset,
        block: Block,
        ideal: Boolean,
        obstacles: List<Obstacle>,
        parcel: Parcel,
        rules: SpacingRules,
        ropesInside: Boolean,
    ): PlacedAsset? = fits(asset, preset, Turned(preset, asset.rotationDeg), block, ideal, obstacles, parcel, rules, ropesInside)

    /** Most spots of a search fail, so the checks that only need boxes come first; ropes and outlines are for the rest. */
    private fun fits(
        asset: PlacedAsset,
        preset: TentPreset,
        turned: Turned,
        block: Block,
        ideal: Boolean,
        obstacles: List<Obstacle>,
        parcel: Parcel,
        rules: SpacingRules,
        ropesInside: Boolean,
    ): PlacedAsset? {
        val clear = rules.tentToTent
        val body = turned.bodyAt(asset.position)
        if (!body.isFinite) return null
        val eps = 0.001f
        if (body.left < -eps || body.top < -eps || body.right > parcel.widthMeters + eps || body.bottom > parcel.heightMeters + eps) {
            return null
        }
        val swing = swingsRopes(preset, clear)
        // Same box as LayoutGeometry.spacingBox.
        val spacing = if (clear > 0f) body.inflate(asset.safetyMarginMeters) else body
        val spaced = obstacles.filterNot { it.entryZone != null || it.isFire || (ideal && it.ringSpaced && it.owner === block) }
        val overlapping = mutableListOf<Obstacle>()
        for (o in spaced) {
            val needed =
                when {
                    o.isPath -> rules.toPath(preset)
                    o.asset == null || o.noEntryZone != null -> max(clear, MIN_ZONE_CLEAR)
                    else -> rules.between(preset, o.asset.second)
                }
            // +1 cm for freely searched spots: the app's walkway warning counts exactly 1.50 m as "under 1.5 m".
            if (gap(spacing, o.body) < needed + if (needed > 0f && !ideal) 0.01f else 0f) {
                // Cloth to cloth: boxes of rotated tents overlap long before the walls touch; check the real outlines.
                if (o.asset == null || !swing) return null
                overlapping += o
            }
        }
        val outline = turned.outlineAt(asset.position)
        if (!parcel.covers(outline)) return null
        if (overlapping.any { Polygons.polygonsIntersect(outline, it.outline) }) return null
        if (ropesInside && PlanChecker.ropeLeaves(asset, parcel)) return null
        val ownEntry = GeometryEngine.entryZone(asset, preset)
        // Entries are checked for every tent, also within a ring: nobody stands in front of a door.
        if (obstacles.any { o ->
                blocksAnEntry(outline, body, ownEntry, o) || tooCloseToFire(asset, body, o, rules.fireToTent)
            }
        ) {
            return null
        }
        val reach = box(asset, preset, withRopes = true)
        val close = spaced.filter { gap(reach, it.reach) < TOUCH }.mapNotNull { it.asset }
        if (close.isEmpty()) return asset
        if (!swing) {
            val candidate = asset.copy(id = "candidate")
            val project = PlannerProject(parcel = parcel, assets = close.mapIndexed { i, (a, _) -> a.copy(id = "o$i") } + candidate)
            val hard =
                PlanChecker
                    .evaluate(
                        project,
                        (close.map { it.second } + preset).distinctBy { it.id },
                        drafting = true,
                    ).hardCollisions
            return asset.takeIf { candidate.id !in hard }
        }
        return swungIntoPlace(asset, outline, close, obstacles)
    }

    /** Walls keep the fire distance, and no rope crosses the pit. */
    private fun tooCloseToFire(
        asset: PlacedAsset,
        body: Rect,
        o: Obstacle,
        distance: Float,
    ): Boolean {
        val pit = o.noEntryZone.takeIf { o.isFire } ?: return false
        return gap(body, o.body) < distance || GeometryEngine.ropeSegments(asset).any { Polygons.lineIntersectsPolygon(it, pit) }
    }

    /**
     * Cloth to cloth: own ropes go behind the neighbours; neighbour tents swing theirs in the final pass,
     * sails can't. Null when a rope still ends up in a wall.
     */
    private fun swungIntoPlace(
        asset: PlacedAsset,
        outline: List<Vec2>,
        close: List<Pair<PlacedAsset, TentPreset>>,
        obstacles: List<Obstacle>,
    ): PlacedAsset? {
        val bodies = close.map { (a, p) -> GeometryEngine.assetWorldOutline(a, p) }
        val swung = swingRopes(asset, bodies)
        if (ropesHit(swung, bodies)) return null
        val sailRopeIntoUs =
            close.any { (a, p) ->
                GeometryEngine.isSunSailPreset(p) && GeometryEngine.ropeSegments(a).any { Polygons.lineIntersectsPolygon(it, outline) }
            }
        if (sailRopeIntoUs) return null
        // Each neighbour tent must still be able to swing its ropes clear of us and of its other neighbours,
        // or the final pass leaves a rope in a wall (and the tent gets dropped later anyway).
        val stuck =
            close.any { (n, p) ->
                if (GeometryEngine.isSunSailPreset(p) ||
                    GeometryEngine.ropeSegments(n).none { Polygons.lineIntersectsPolygon(it, outline) }
                ) {
                    return@any false
                }
                val nReach = box(n, p, withRopes = true)
                val around =
                    obstacles
                        .filter { o -> o.asset != null && o.asset.first !== n && gap(o.reach, nReach) < TOUCH }
                        .map { it.outline } + listOf(outline)
                ropesHit(swingRopes(n, around), around)
            }
        return swung.takeUnless { stuck }
    }

    /** This tent stands in [o]'s entry zone, or [o] (a tent) stands in this tent's entry zone. */
    private fun blocksAnEntry(
        outline: List<Vec2>,
        body: Rect,
        ownEntry: List<Vec2>?,
        o: Obstacle,
    ): Boolean {
        if (o.entryZone != null) return gap(body, o.body) < TOUCH && Polygons.polygonsIntersect(outline, o.entryZone)
        if (o.noEntryZone != null) {
            return ownEntry != null && gap(bounds(ownEntry), o.body) < TOUCH && Polygons.polygonsIntersect(ownEntry, o.noEntryZone)
        }
        val other = o.asset ?: return false
        if (ownEntry == null || GeometryEngine.isSunSailPreset(other.second) || gap(bounds(ownEntry), o.body) >= TOUCH) return false
        return Polygons.polygonsIntersect(ownEntry, o.outline)
    }

    private fun ropesHit(
        asset: PlacedAsset,
        bodies: List<List<Vec2>>,
    ) = GeometryEngine.ropeSegments(asset).any { seg -> bodies.any { Polygons.lineIntersectsPolygon(seg, it) } }

    /**
     * Turns each guy rope that runs into one of [bodies] toward the tent's back (local +y, away from the
     * ring centre) in small steps, like staking it behind the neighbour. Ropes that can't be freed stay.
     */
    fun swingRopes(
        asset: PlacedAsset,
        bodies: List<List<Vec2>>,
    ): PlacedAsset {
        var current = asset
        asset.ropes.indices.forEach { k ->
            fun hits(a: PlacedAsset) =
                GeometryEngine.ropeSegments(a).getOrNull(k)?.let { seg -> bodies.any { Polygons.lineIntersectsPolygon(seg, it) } } == true
            if (!hits(current)) return@forEach
            val start = current.ropes[k].outwardAngleDeg
            val toBack = ((90f - start) % 360f + 540f) % 360f - 180f
            var turned = SWING_STEP_DEG
            while (turned <= abs(toBack) + 0.01f) {
                val angle = start + if (toBack < 0f) -turned else turned
                val candidate = current.copy(ropes = current.ropes.toMutableList().also { it[k] = it[k].copy(outwardAngleDeg = angle) })
                if (!hits(candidate)) {
                    current = candidate
                    break
                }
                turned += SWING_STEP_DEG
            }
        }
        return current
    }

    /** Spiral search around the ideal spot, entry still facing the ring centre. */
    fun search(
        ideal: PlacedAsset,
        preset: TentPreset,
        block: Block,
        anchor: Vec2,
        obstacles: List<Obstacle>,
        parcel: Parcel,
        rules: SpacingRules,
        maxRadius: Float,
        ropesInside: Boolean,
    ): PlacedAsset? {
        // squareUp only gives multiples of 45 degrees.
        val turned = List(8) { Turned(preset, it * 45f) }
        val margin = turned.first().radius + 0.01f
        val xs = -margin..parcel.widthMeters + margin
        val ys = -margin..parcel.heightMeters + margin
        var s = SEARCH_STEP
        while (s <= maxRadius) {
            val count = max(8, ceil(2 * PI * s / SEARCH_STEP).toInt())
            for (k in 0 until count) {
                val a = 2 * PI * k / count
                val p = Vec2(ideal.position.x + s * cos(a).toFloat(), ideal.position.y + s * sin(a).toFloat())
                // Much of the spiral lies off the parcel.
                if (p.x !in xs || p.y !in ys) continue
                val facing = atan2(p.y - anchor.y, p.x - anchor.x) * 180f / PI.toFloat() - 90f
                val rotation = squareUp(facing)
                val shape = turned[(rotation / 45f).roundToInt()]
                val candidate = ideal.copy(position = p, rotationDeg = rotation)
                fits(candidate, preset, shape, block, false, obstacles, parcel, rules, ropesInside)?.let { return it }
            }
            s += SEARCH_STEP
        }
        return null
    }

    /**
     * Along the back edge (opposite the visitors) from the middle outward, then down both side edges
     * from the back toward the visitors. The tent's back (with [ropesInside] its rearmost peg) touches the edge, its entry faces inward.
     */
    fun edgeSpot(
        preset: TentPreset,
        loose: Block,
        side: VisitorSide,
        obstacles: List<Obstacle>,
        parcel: Parcel,
        rules: SpacingRules,
        ropesInside: Boolean,
    ): PlacedAsset? {
        val w = parcel.widthMeters
        val h = parcel.heightMeters

        // Each edge: rotation that turns the entry inward, and where along it to try first.
        data class Edge(
            val rotation: Float,
            val point: (Float, Rect) -> Vec2,
            val length: Float,
            val fromMiddle: Boolean,
            val fromStart: Boolean,
        )
        val top = Edge(180f, { t, b -> Vec2(t, -b.top) }, w, true, true)
        val bottom = Edge(0f, { t, b -> Vec2(t, h - b.bottom) }, w, true, true)
        val left = Edge(90f, { t, b -> Vec2(-b.left, t) }, h, false, true)
        val right = Edge(270f, { t, b -> Vec2(w - b.right, t) }, h, false, true)
        val (back, sides) =
            when (side) {
                VisitorSide.TOP -> {
                    bottom to listOf(left.copy(fromStart = false), right.copy(fromStart = false))
                }

                VisitorSide.BOTTOM -> {
                    top to listOf(left, right)
                }

                VisitorSide.LEFT -> {
                    right.copy(fromMiddle = true) to
                        listOf(top.copy(fromMiddle = false, fromStart = false), bottom.copy(fromMiddle = false, fromStart = false))
                }

                VisitorSide.RIGHT -> {
                    left.copy(fromMiddle = true) to listOf(top.copy(fromMiddle = false), bottom.copy(fromMiddle = false))
                }
            }

        fun stops(edge: Edge): List<Float> {
            val all = generateSequence(0f) { it + SEARCH_STEP }.takeWhile { it <= edge.length }.toList()
            return when {
                edge.fromMiddle -> all.sortedBy { abs(it - edge.length / 2f) }
                edge.fromStart -> all
                else -> all.reversed()
            }
        }

        fun tryEdge(
            edge: Edge,
            t: Float,
        ): PlacedAsset? {
            val probe = place(preset, Vec2(0f, 0f), edge.rotation)
            val b = bounds(footprint(probe, preset, withRopes = ropesInside))
            val atEdge = probe.copy(position = edge.point(t, b))
            val spot = if (parcel.isRectangle) atEdge else insideLines(atEdge, preset, parcel, ropesInside) ?: return null
            return fits(spot, preset, loose, false, obstacles, parcel, rules, ropesInside)
        }
        stops(back).forEach { t -> tryEdge(back, t)?.let { return it } }
        // Side edges alternately, so both sides grow evenly from the back.
        val sideStops = sides.map { edge -> stops(edge).map { edge to it } }
        val interleaved = (0 until sideStops.maxOf { it.size }).flatMap { i -> sideStops.mapNotNull { it.getOrNull(i) } }
        interleaved.forEach { (edge, t) -> tryEdge(edge, t)?.let { return it } }
        return null
    }

    /** [asset] pushed forward from the edge of the site's box until it stands within the lines of a site that is no rectangle. */
    private fun insideLines(
        asset: PlacedAsset,
        preset: TentPreset,
        parcel: Parcel,
        ropesInside: Boolean,
    ): PlacedAsset? {
        val forward = GeometryEngine.rotatePoint(Vec2(0f, -1f), asset.rotationDeg)
        return generateSequence(0f) { it + SEARCH_STEP / 2f }
            .takeWhile { it < max(parcel.widthMeters, parcel.heightMeters) }
            .map { asset.copy(position = Vec2(asset.position.x + forward.x * it, asset.position.y + forward.y * it)) }
            .firstOrNull {
                parcel.covers(GeometryEngine.assetWorldOutline(it, preset)) && !(ropesInside && PlanChecker.ropeLeaves(it, parcel))
            }
    }

    /**
     * The free spot farthest from everything already there (tents, entries, sails, open areas and the
     * parcel edges), entry turned toward the nearest centre.
     */
    fun spreadSpot(
        preset: TentPreset,
        loose: Block,
        centres: List<Vec2>,
        obstacles: List<Obstacle>,
        parcel: Parcel,
        rules: SpacingRules,
        ropesInside: Boolean,
    ): PlacedAsset? {
        val step = 1f
        val candidates =
            generateSequence(step / 2f) { it + step }
                .takeWhile { it < parcel.widthMeters }
                .flatMap { x ->
                    generateSequence(step / 2f) { it + step }.takeWhile { it < parcel.heightMeters }.map { y -> Vec2(x, y) }
                }.map { p ->
                    val centre = centres.minBy { hypot(it.x - p.x, it.y - p.y) }
                    val facing = atan2(p.y - centre.y, p.x - centre.x) * 180f / PI.toFloat() - 90f
                    val asset = place(preset, p, squareUp(facing))
                    val outline = GeometryEngine.assetWorldOutline(asset, preset)
                    val body = bounds(outline)
                    val edgeGap =
                        when {
                            parcel.isRectangle -> {
                                minOf(body.left, body.top, parcel.widthMeters - body.right, parcel.heightMeters - body.bottom)
                            }

                            parcel.covers(outline) -> {
                                Polygons.edgeDistance(outline, parcel.corners)
                            }

                            else -> {
                                -1f
                            }
                        }
                    val nearest = obstacles.minOfOrNull { gap(body, it.body) } ?: Float.MAX_VALUE
                    asset to minOf(edgeGap, nearest)
                }.filter { (_, score) -> score >= 0f }
                .sortedByDescending { it.second }
        return candidates.firstNotNullOfOrNull { (asset, _) -> fits(asset, preset, loose, false, obstacles, parcel, rules, ropesInside) }
    }

    /**
     * Free spot for a fire pit of radius [r] closest to [near]: [distance] from every tent and sail (less when the camp is full),
     * and clear of guy ropes, doors and other open areas. Null when the camp leaves no room for it.
     */
    fun fireSpot(
        r: Float,
        near: Vec2,
        distance: Float,
        obstacles: List<Obstacle>,
        parcel: Parcel,
    ): Vec2? {
        val candidates =
            generateSequence(r) { it + SEARCH_STEP }
                .takeWhile { it <= parcel.widthMeters - r }
                .flatMap { x ->
                    generateSequence(r) { it + SEARCH_STEP }.takeWhile { it <= parcel.heightMeters - r }.map { y -> Vec2(x, y) }
                }.filter { parcel.contains(it) && (parcel.isRectangle || Polygons.pointToEdges(it, parcel.corners) >= r) }
                .sortedBy { hypot(it.x - near.x, it.y - near.y) }
                .toList()
        val ropes = obstacles.mapNotNull { it.asset }.flatMap { (a, _) -> GeometryEngine.ropeSegments(a) }
        return listOf(distance, min(distance, MIN_ZONE_CLEAR)).distinct().firstNotNullOfOrNull { assetGap ->
            candidates.firstOrNull { p ->
                val box = Rect(p.x - r, p.y - r, p.x + r, p.y + r)
                obstacles.all { o -> gap(box, o.body) >= if (o.asset != null) assetGap else MIN_ZONE_CLEAR } &&
                    ropes.none { Polygons.pointToSegmentDistance(p, it.start, it.end) < r + FIRE_TO_ROPE }
            }
        }
    }
}

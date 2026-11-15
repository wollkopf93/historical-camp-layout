package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlanChecker
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.SpacingRules
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.between
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.TOUCH
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.bounds
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.box
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.footprint
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.place
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.squareUp
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.swingsRopes
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/** A tent at its ideal spot in a ring, with its priority (index in the request). */
internal typealias RingTent = Pair<Int, Pair<PlacedAsset, TentPreset>>

/**
 * Builds one ring in the canonical frame (visitors at -y, centre at the origin): the sails in the
 * middle, the tents around them with their entries facing the centre.
 */
internal object RingBuilder {
    private const val MAX_WIDEN_STEPS = 80

    /** Far away from everything, so a ring can be checked on its own without parcel borders. */
    private const val HUGE = 1000f

    /** Tents with a fixed ring go there; the rest join the ring with the fewest tents, in priority order. */
    fun assignRings(
        tents: List<Pair<Int, TentPreset>>,
        tentRings: List<Int?>,
        ringCount: Int,
    ): List<List<Pair<Int, TentPreset>>> {
        val rings = List(ringCount) { mutableListOf<Pair<Int, TentPreset>>() }
        val (fixed, auto) = tents.partition { (i, _) -> tentRings.getOrNull(i)?.let { it in 0 until ringCount } == true }
        fixed.forEach { rings[tentRings[it.first]!!] += it }
        auto.forEach { tent -> rings.minBy { it.size } += tent }
        return rings.map { ring -> ring.sortedBy { it.first } }
    }

    fun buildRing(
        key: BlockKey,
        pin: Vec2?,
        sails: List<TentPreset>,
        tents: List<Pair<Int, TentPreset>>,
        shape: RingShape,
        rules: SpacingRules,
        strict: Boolean,
    ): Block {
        val clear = rules.tentToTent
        val placedSails = placeSailsInRow(sails)
        if (tents.isEmpty()) return Block(key, pin, placedSails, emptyList(), emptyList())
        if (shape == RingShape.U_SHAPE) return Block(key, pin, placedSails, buildU(placedSails, tents, rules), emptyList())

        val centreRadius = placedSails.flatMap { (a, p) -> footprint(a, p) }.maxOfOrNull { hypot(it.x, it.y) } ?: 0f
        // Footprint of each tent at rotation 0: x runs along the ring, -y points at the centre.
        val shapes = tents.map { (_, p) -> footprint(place(p, Vec2(0f, 0f)), p, withRopes = !swingsRopes(p, clear)) }
        val inward = shapes.map { points -> (-points.minOf { it.y }).coerceAtLeast(0f) }
        val n = tents.size
        val arc = shape.arcDeg / 180f * PI.toFloat()
        val gapCount = if (shape == RingShape.FULL_CIRCLE) n else n - 1

        // r is the inner circle every tent's closest point sits on, so small tents stay close to the centre.
        // A tent's wedge is the widest angle any of its points (outline or rope end) reaches from the centre.
        fun wedges(r: Float) = shapes.mapIndexed { i, points -> 2f * points.maxOf { atan2(abs(it.x), r + inward[i] + it.y) } }

        // Tent types may want more room than the camp's walkway: the ring uses the widest pair.
        val ringClear = tents.flatMap { (_, a) -> tents.map { (_, b) -> rules.between(a, b) } }.maxOrNull() ?: clear

        // Points on either side of this angle, both at least r out, are at least `ringClear` apart.
        fun gap(r: Float) = asin((ringClear / r).coerceAtMost(1f))

        fun needed(r: Float) = wedges(r).sum() + gapCount * gap(r)

        fun ring(radius: Float): List<RingTent> {
            val wedges = wedges(radius)
            // Spread leftover arc evenly so a horseshoe really opens to its full width.
            val step = gap(radius) + if (gapCount > 0) (arc - needed(radius)) / gapCount else 0f
            // First tent exactly at the back centre (pi/2 = away from the visitors), the next ones
            // packed outward alternating left and right of it.
            val back = (PI / 2).toFloat()
            var left = back - wedges[0] / 2f
            var right = back + wedges[0] / 2f
            // Each next tent goes to the shorter side, so the opening stays centred on the visitors.
            val centers =
                wedges.mapIndexed { i, w ->
                    when {
                        i == 0 -> back
                        back - left <= right - back -> (left - step - w / 2f).also { left = it - w / 2f }
                        else -> (right + step + w / 2f).also { right = it + w / 2f }
                    }
                }
            val placed =
                tents.indices.map { i ->
                    val center = centers[i]
                    val (priority, preset) = tents[i]
                    val r = radius + inward[i]
                    // theta - 90 turns local -y toward the ring centre; squared up to the parcel edges.
                    priority to
                        (place(preset, Vec2(r * cos(center), r * sin(center)), squareUp(center * 180f / PI.toFloat() - 90f)) to preset)
                }
            return swingWithin(placedSails, placed, clear)
        }

        // At least 1 m: an empty centre with cloth-to-cloth spacing would otherwise start at r = 0 (0/0 in gap()).
        val toSail = placedSails.flatMap { (_, s) -> tents.map { (_, t) -> rules.between(s, t) } }.maxOrNull()
        var radius = max(centreRadius + (toSail ?: ringClear), 1f)
        while (needed(radius) > arc) radius += 0.25f
        // The spacing above is exact; the app's walkway warning measures axis-aligned boxes, which grow
        // when tents are rotated. Widen until the real checker is quiet (bounded). Compressed drafts
        // accept those warnings and only avoid hard collisions.
        var placed = ring(radius)
        repeat(MAX_WIDEN_STEPS) {
            if (isClean(placedSails + placed.map { it.second }, strict, rules)) return Block(key, pin, placedSails, placed, emptyList())
            radius += 0.25f
            placed = ring(radius)
        }
        return Block(key, pin, placedSails, placed, emptyList())
    }

    /** Sails edge to edge in a row so joined sails lace together (shared edges hide their ropes). */
    private fun placeSailsInRow(sails: List<TentPreset>): List<Pair<PlacedAsset, TentPreset>> {
        val sailBoxes = sails.map { bounds(GeometryEngine.assetWorldOutline(place(it, Vec2(0f, 0f)), it)) }
        var x = -sailBoxes.sumOf { it.width.toDouble() }.toFloat() / 2f
        return sails.mapIndexed { i, preset ->
            val b = sailBoxes[i]
            val asset = place(preset, Vec2(x - b.left, -(b.top + b.bottom) / 2f))
            x += b.width
            asset to preset
        }
    }

    /** Cloth to cloth: each tent's ropes swing behind its neighbours in the same ring. */
    private fun swingWithin(
        placedSails: List<Pair<PlacedAsset, TentPreset>>,
        placed: List<RingTent>,
        clear: Float,
    ): List<RingTent> {
        if (clear > 0f) return placed
        val outlines = (placedSails + placed.map { it.second }).map { (a, p) -> GeometryEngine.assetWorldOutline(a, p) }
        return placed.mapIndexed { i, (priority, tent) ->
            val others = outlines.filterIndexed { j, _ -> j != placedSails.size + i }
            priority to (SpotFinder.swingRopes(tent.first, others) to tent.second)
        }
    }

    /**
     * U-shape around the centre (canonical frame, visitors at -y): the first tent in the middle of a
     * straight back row, the back row filled outward, the rest in two side rows running toward the
     * visitors. Entries face inward, everything is square to the parcel. Spacing uses the tents' full
     * boxes (outline, ropes, safety margin), so rows never touch each other or the centre.
     */
    private fun buildU(
        placedSails: List<Pair<PlacedAsset, TentPreset>>,
        tents: List<Pair<Int, TentPreset>>,
        rules: SpacingRules,
    ): List<RingTent> {
        val clear = rules.tentToTent
        // Sail outline, ropes and safety margin: a lean-to's margin reaches past its short ropes.
        val centre =
            placedSails
                .flatMap { (a, p) -> box(a, p, withRopes = true).let { listOf(Vec2(it.left, it.top), Vec2(it.right, it.bottom)) } }
                .ifEmpty { listOf(Vec2(0f, 0f)) }
                .let(::bounds)

        fun boxAt(
            preset: TentPreset,
            rotationDeg: Float,
        ) = box(place(preset, Vec2(0f, 0f), rotationDeg), preset, withRopes = !swingsRopes(preset, clear))

        // +1 cm: the app's walkway warning counts exactly 1.50 m as "under 1.5 m".
        fun padded(gap: Float) = if (gap > 0f) gap + TOUCH else 0f

        fun space(
            a: TentPreset,
            b: TentPreset,
        ) = padded(rules.between(a, b))
        val rowSpace = tents.flatMap { (_, a) -> tents.map { (_, b) -> space(a, b) } }.maxOrNull() ?: padded(clear)
        val toCentre = placedSails.flatMap { (_, s) -> tents.map { (_, t) -> rules.between(s, t) } }.maxOrNull() ?: clear
        val centreSpace = padded(toCentre)

        // Back row takes about half, small camps are just a row.
        val backCount = if (tents.size <= 3) tents.size else (tents.size + 1) / 2
        val placed = mutableListOf<RingTent>()
        val backY = centre.bottom + centreSpace
        var left = 0f
        var right = 0f
        var leftEnd: TentPreset? = null
        var rightEnd: TentPreset? = null
        tents.take(backCount).forEachIndexed { i, (priority, preset) ->
            val b = boxAt(preset, 0f)
            // First tent centred behind the sail, each next one on the shorter end of the row.
            val x =
                when {
                    i == 0 -> {
                        (-(b.left + b.right) / 2f).also {
                            left = it + b.left
                            right = it + b.right
                            leftEnd = preset
                            rightEnd = preset
                        }
                    }

                    -left <= right -> {
                        (left - space(leftEnd!!, preset) - b.right).also {
                            left = it + b.left
                            leftEnd = preset
                        }
                    }

                    else -> {
                        (right + space(rightEnd!!, preset) - b.left).also {
                            right = it + b.right
                            rightEnd = preset
                        }
                    }
                }
            placed += priority to (place(preset, Vec2(x, backY - b.top), 0f) to preset)
        }

        // Side rows start just in front of the back row and run toward the visitors.
        val innerHalf = max(-centre.left, centre.right) + centreSpace
        var leftTop = backY
        var rightTop = backY
        var leftLast: TentPreset? = null
        var rightLast: TentPreset? = null
        tents.drop(backCount).forEach { (priority, preset) ->
            val toLeft = leftTop >= rightTop
            // 90 turns the entry toward +x (the centre) for the left row, 270 toward -x for the right row.
            val rotation = if (toLeft) 90f else 270f
            val b = boxAt(preset, rotation)
            val x = if (toLeft) -innerHalf - b.right else innerHalf - b.left
            // The first side tent faces the back row's corner: keep the widest gap of the camp to it.
            val gapY = (if (toLeft) leftLast else rightLast)?.let { space(it, preset) } ?: rowSpace
            val y = (if (toLeft) leftTop else rightTop) - gapY - b.bottom
            if (toLeft) {
                leftTop = y + b.top
                leftLast = preset
            } else {
                rightTop = y + b.top
                rightLast = preset
            }
            placed += priority to (place(preset, Vec2(x, y), rotation) to preset)
        }
        return swingWithin(placedSails, placed, clear)
    }

    /**
     * No hard collision between the ring's own assets (parcel border ignored); with [strict] also no
     * app warning. Every pair keeps the chosen walkway between their safety margins, so a wider
     * walkway really widens the ring.
     */
    private fun isClean(
        assets: List<Pair<PlacedAsset, TentPreset>>,
        strict: Boolean,
        rules: SpacingRules,
    ): Boolean {
        val clear = rules.tentToTent
        val project =
            PlannerProject(
                parcel = Parcel(2 * HUGE, 2 * HUGE),
                assets = assets.mapIndexed { i, (a, _) -> a.copy(id = "$i", position = Vec2(a.position.x + HUGE, a.position.y + HUGE)) },
                spacing = rules,
            )
        val report = PlanChecker.evaluate(project, assets.map { it.second }.distinctBy { it.id })
        if (report.hardCollisions.isNotEmpty() || (strict && clear > 0f && report.warningCollisions.isNotEmpty())) return false
        if (clear <= 0f) return true
        val outlines = assets.map { (a, p) -> GeometryEngine.assetWorldOutline(a, p) }
        return assets.indices.all { i ->
            (i + 1 until assets.size).all { j ->
                // Joined sails lace together edge to edge.
                (GeometryEngine.isSunSailPreset(assets[i].second) && GeometryEngine.isSunSailPreset(assets[j].second)) ||
                    Polygons.outlineDistance(outlines[i], outlines[j]) -
                    assets[i].first.safetyMarginMeters -
                    assets[j].first.safetyMarginMeters >= rules.between(assets[i].second, assets[j].second)
            }
        }
    }
}

package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.SailCloth
import de.voculupo.historicalcamplayout.SailLayout
import de.voculupo.historicalcamplayout.SpacingRules
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.between
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.TOUCH
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.bounds
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.box
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.footprint
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.place
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.swingsRopes
import kotlin.math.max

/** A tent at its ideal spot in a ring, with its priority (index in the request). */
internal typealias RingTent = Pair<Int, Pair<PlacedAsset, TentPreset>>

/**
 * Builds one ring in the canonical frame (visitors at -y, centre at the origin): the sails in the
 * middle, the tents around them with their entries facing the centre.
 */
internal object RingBuilder {
    /** Longer and shorter back rows of a U, nearest to the usual one first. */
    private val BACK_ROW_STEPS = listOf(0, 1, -1, 2, -2, 3, -3, 5, -5, 8, -8)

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

    /**
     * @param lockedSail a sail that stays where it is (locked by the user) and is the centre of this ring.
     * @param fire a fire pit (index of its free area, radius) that belongs to this ring: the centre itself when
     * there is no sail, else in front of the sail, toward the visitors.
     * @param ground the room for this ring; it bends to it.
     */
    fun buildRing(
        key: BlockKey,
        pin: Vec2?,
        sails: List<TentPreset>,
        tents: List<Pair<Int, TentPreset>>,
        shape: RingShape,
        rules: SpacingRules,
        lockedSail: Pair<PlacedAsset, TentPreset>? = null,
        fire: Pair<Int, Float>? = null,
        ground: Ground = Ground.ENDLESS,
        sailLayout: SailLayout = SailLayout.DEEP,
    ): Block {
        val sailRow = lockedSail?.let(::listOf) ?: placeSails(sails, sailLayout)
        val fireSpot = fire?.let { (area, radius) -> BlockFire(area, fireInFront(sailRow, radius, rules.fireToTent), radius) }
        // A closed ring goes around sail and fire together; everything else opens toward the fire.
        val shift =
            if (shape == RingShape.FULL_CIRCLE && fireSpot != null && lockedSail == null && sailRow.isNotEmpty()) {
                -bounds(sailRow.flatMap { (a, p) -> footprint(a, p) } + fireSpot.outline()).center.y
            } else {
                0f
            }
        val placedSails = sailRow.map { (a, p) -> a.copy(position = Vec2(a.position.x, a.position.y + shift)) to p }
        val fires = listOfNotNull(fireSpot?.let { it.copy(centre = Vec2(it.centre.x, it.centre.y + shift)) })
        val placed =
            when {
                tents.isEmpty() || shape == RingShape.EDGE || shape == RingShape.SPREAD -> {
                    emptyList()
                }

                shape == RingShape.U_SHAPE -> {
                    bestU(placedSails, fires.firstOrNull(), tents, rules, ground)
                }

                else -> {
                    RingPacker(placedSails, fires.firstOrNull()?.outline(), tents, rules, ground).pack(shape)
                }
            }
        return Block(key, pin, placedSails, placed, emptyList(), fires = fires, locked = lockedSail != null)
    }

    private fun fireInFront(
        sailRow: List<Pair<PlacedAsset, TentPreset>>,
        radius: Float,
        distance: Float,
    ): Vec2 {
        if (sailRow.isEmpty()) return Vec2(0f, 0f)
        val front = sailRow.minOf { (a, p) -> GeometryEngine.assetAabb(a, p).top } - distance
        val pegs = sailRow.minOf { (a, p) -> footprint(a, p).minOf { it.y } } - SpotFinder.FIRE_TO_ROPE
        return Vec2(0f, minOf(front, pegs) - radius - TOUCH)
    }

    /** The U whose back row is as long as the ground allows: usually half the tents, fewer or more when that does not fit. */
    private fun bestU(
        placedSails: List<Pair<PlacedAsset, TentPreset>>,
        fire: BlockFire?,
        tents: List<Pair<Int, TentPreset>>,
        rules: SpacingRules,
        ground: Ground,
    ): List<RingTent> {
        // Back row takes about half, small camps are just a row.
        val usual = if (tents.size <= 3) tents.size else (tents.size + 1) / 2
        val solid = placedSails.flatMap { (a, p) -> footprint(a, p) } + fire?.outline().orEmpty()
        var best: Pair<List<RingTent>, Float>? = null
        for (backCount in BACK_ROW_STEPS.map { usual + it }.filter { it in 1..tents.size }) {
            val u = buildU(placedSails, fire, tents, rules, backCount)
            val over = ground.overflow(bounds(solid + u.flatMap { (_, t) -> footprint(t.first, t.second) }))
            if (best == null || over < best.second - 0.05f) best = u to over
            if (over <= 0f) break
        }
        return best?.first.orEmpty()
    }

    /** Sails edge to edge, so joined ones lace together (shared edges hide their ropes). */
    private fun placeSails(
        sails: List<TentPreset>,
        layout: SailLayout,
    ): List<Pair<PlacedAsset, TentPreset>> {
        if (sails.size == 1) {
            val b = bounds(GeometryEngine.assetWorldOutline(place(sails[0], Vec2(0f, 0f)), sails[0]))
            return listOf(place(sails[0], Vec2(-(b.left + b.right) / 2f, -(b.top + b.bottom) / 2f)) to sails[0])
        }
        return SailCloth.arrange(sails, layout).map { piece ->
            val rotation = if (piece.turned) 90f else 0f
            val b = bounds(GeometryEngine.assetWorldOutline(place(piece.preset, Vec2(0f, 0f), rotation), piece.preset))
            place(piece.preset, Vec2(piece.box.left - b.left, piece.box.top - b.top), rotation) to piece.preset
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
        fire: BlockFire?,
        tents: List<Pair<Int, TentPreset>>,
        rules: SpacingRules,
        backCount: Int,
    ): List<RingTent> {
        val clear = rules.tentToTent
        // Sail outline, ropes and safety margin: a lean-to's margin reaches past its short ropes.
        val centre =
            placedSails
                .flatMap { (a, p) -> box(a, p, withRopes = true).let { listOf(Vec2(it.left, it.top), Vec2(it.right, it.bottom)) } }
                .ifEmpty { fire?.outline() ?: listOf(Vec2(0f, 0f)) }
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
        val fireSpace = rules.fireToTent + TOUCH
        val centreSpace = if (placedSails.isEmpty() && fire != null) max(padded(toCentre), fireSpace) else padded(toCentre)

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
        val innerHalf = max(max(-centre.left, centre.right) + centreSpace, (fire?.radius ?: 0f) + fireSpace)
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
}

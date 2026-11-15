package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.MIN_ZONE_CLEAR
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.SpacingRules
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.TOUCH
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.bounds
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.circle
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.gap
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.rect
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.shiftInto
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.sideAngle
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.toRealFrame
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.transform
import de.voculupo.historicalcamplayout.features.planner.state.SpotFinder.SEARCH_STEP
import kotlin.math.hypot
import kotlin.math.max

/**
 * One draft with fixed [rules]: rings and free areas lined up along the visitor edge, then the tents
 * in priority order, loose tents (edge / spread) and fire pits last. Use once: call [build].
 */
internal class DraftBuilder(
    private val req: AutoSetupRequest,
    private val presetsById: Map<String, TentPreset>,
    private val obstacleZones: List<BlockZone>,
    private val obstacleAssets: List<PlacedAsset>,
    private val rules: SpacingRules,
    /** The user's own gaps: the draft must not cause walkway warnings. Squeezed drafts may. */
    private val strict: Boolean,
    private val newId: (prefix: String) -> String,
) {
    private val clear = rules.tentToTent
    private val parcel = req.parcel
    private val side = req.visitorSide
    private val angle = sideAngle(side)

    // Edge / spread place tents against the whole parcel; the rings then only carry the sails.
    private val parcelWide = req.shape == RingShape.EDGE || req.shape == RingShape.SPREAD

    private val anchors = mutableMapOf<Block, Vec2>()
    private val obstacles = mutableListOf<Obstacle>()
    private val zonesOut = mutableListOf<BlockZone>()
    private val zoneOwner = mutableMapOf<String, Block>()
    private val fixedOut = mutableListOf<Pair<PlacedAsset, Block>>()
    private val tentsOut = mutableListOf<Pair<PlacedAsset, Block>>()
    private val skipped = mutableListOf<String>()
    private val movable = mutableSetOf<String>()
    private var displaced = 0

    fun build(): AutoLayoutResult {
        val tents =
            req.tentPresetIds.mapIndexedNotNull { i, id ->
                presetsById[id]?.takeUnless(GeometryEngine::isSunSailPreset)?.let { i to it }
            }
        val rings = buildRings(tents)
        val areas =
            req.freeAreas.withIndex().filter { it.value.kind != FreeAreaKind.FIRE }.map { (i, area) ->
                val lane = area.kind == FreeAreaKind.LANE
                val depth = if (lane) canonicalDepth() else area.depthMeters
                Block(
                    BlockKey(false, i),
                    area.position,
                    emptyList(),
                    emptyList(),
                    listOf(rect(area.widthMeters, depth) to area.label),
                    lane,
                )
            }
        val lanes = areas.filter { it.isLane }
        // Lanes run between the rings; arenas and other areas go beside the camp.
        val row =
            (0 until max(rings.size, lanes.size)).flatMap { listOfNotNull(rings.getOrNull(it), lanes.getOrNull(it)) } +
                areas.filterNot { it.isLane }

        lineUp(row)
        pushSolidsInside(row)
        val dropped = moveApart(row)
        skipped += dropped.flatMap { block -> block.fixed.map { it.second.name } + block.zones.map { it.second } }

        obstacleZones.filter { it.points.size >= 3 }.forEach { obstacles += Obstacle.zone(it.points, null) }
        obstacleAssets.forEach { a -> presetsById[a.presetId]?.let { obstacles += Obstacle.asset(a, it, null, false, clear) } }
        row.filterNot { it in dropped }.forEach(::placeSolids)
        placeRingTents(row)
        if (parcelWide) placeLooseTents(tents, rings, dropped)
        if (clear <= 0f) swingRopesBehindNeighbours()
        val fireBlocks = placeFires(rings, dropped)
        return result(row + fireBlocks)
    }

    private fun canonicalWidth() = if (side == VisitorSide.LEFT || side == VisitorSide.RIGHT) parcel.heightMeters else parcel.widthMeters

    private fun canonicalDepth() = if (side == VisitorSide.LEFT || side == VisitorSide.RIGHT) parcel.widthMeters else parcel.heightMeters

    /** One ring per sail group; without sails, one ring around an empty centre. */
    private fun buildRings(tents: List<Pair<Int, TentPreset>>): List<Block> {
        val sails = req.sailPresetIds.mapNotNull { presetsById[it] }.filter(GeometryEngine::isSunSailPreset)
        val sailGroups =
            when {
                sails.isEmpty() -> emptyList()
                req.joinSails -> listOf(sails)
                else -> sails.map { listOf(it) }
            }
        val ringCount = max(1, sailGroups.size)
        val members = if (parcelWide) List(ringCount) { emptyList() } else RingBuilder.assignRings(tents, req.tentRings, ringCount)
        return (0 until ringCount).map { r ->
            RingBuilder.buildRing(
                key = BlockKey(true, r),
                pin = req.clusterPins.getOrNull(r),
                sails = sailGroups.getOrNull(r).orEmpty(),
                tents = members[r],
                shape = req.shape,
                rules = rules,
                strict = strict,
            )
        }
    }

    /** Unpinned blocks side by side, centred along the visitor edge; pinned ones where the user put them. */
    private fun lineUp(row: List<Block>) {
        val unpinned = row.filter { it.pin == null }
        val localBounds = unpinned.associateWith { it.localBounds() }

        fun rowGap(
            a: Block,
            b: Block,
        ) = (if (a.isLane || b.isLane) rules.tentToPath else clear) + TOUCH
        val rowWidth =
            unpinned.sumOf { localBounds.getValue(it).width.toDouble() }.toFloat() +
                unpinned.zipWithNext { a, b -> rowGap(a, b) }.sum()
        var cursor = (canonicalWidth() - rowWidth) / 2f
        unpinned.forEachIndexed { i, block ->
            val b = localBounds.getValue(block)
            val top = if (block.isLane) 0f else clear
            anchors[block] = toRealFrame(Vec2(cursor - b.left, top - b.top), side, parcel)
            cursor += b.width + (unpinned.getOrNull(i + 1)?.let { rowGap(block, it) } ?: 0f)
        }
        row.forEach { block -> block.pin?.let { anchors[block] = it } }
    }

    /** Sails and zones are solid: push each block so they sit inside the parcel. */
    private fun pushSolidsInside(row: List<Block>) {
        row.forEach { block ->
            val anchor = anchors.getValue(block)
            val solid = block.solidPoints(anchor, angle)
            if (solid.isNotEmpty()) {
                val b = bounds(solid)
                anchors[block] =
                    Vec2(
                        anchor.x + shiftInto(b.left, b.right, parcel.widthMeters),
                        anchor.y + shiftInto(b.top, b.bottom, parcel.heightMeters),
                    )
            }
        }
    }

    /**
     * A row wider than the parcel would stack sails and areas on top of each other: moves each block
     * to the nearest spot where its whole ring (tents included) stays clear of the blocks before it,
     * else where at least its sails/area do. Returns the blocks that fit nowhere.
     */
    private fun moveApart(row: List<Block>): Set<Block> {
        val zoneBoxes = obstacleZones.filter { it.points.size >= 3 }.map { bounds(it.points) }
        val takenSolid = zoneBoxes.toMutableList()
        val takenWhole = zoneBoxes.toMutableList()
        val dropped = mutableSetOf<Block>()
        row.forEach { block ->
            val anchor = anchors.getValue(block)
            val solid = block.solidPoints(anchor, angle).ifEmpty { return@forEach }
            // Sails keep their safety margin like the app's walkway check; areas have none.
            val margin = block.fixed.maxOfOrNull { it.first.safetyMarginMeters } ?: 0f
            val b = bounds(solid)
            val local = block.localBounds()
            val whole =
                bounds(
                    listOf(
                        Vec2(local.left, local.top),
                        Vec2(local.right, local.top),
                        Vec2(local.right, local.bottom),
                        Vec2(local.left, local.bottom),
                    ).map { transform(it, anchor, angle) } + solid,
                )
            val pathGap = if (block.fixed.isNotEmpty() || block.isLane) rules.sailToPath else 0f
            val apart = maxOf(clear, MIN_ZONE_CLEAR, pathGap) + TOUCH

            fun freeAt(
                d: Vec2,
                ringClear: Boolean,
            ): Boolean {
                val moved = b.shifted(d)
                // Strict: the app flags a sail 1 µm over the edge. Lanes span the full depth by design.
                val depthOk = block.isLane || (moved.top >= 0f && moved.bottom <= parcel.heightMeters)
                return moved.left >= 0f && moved.right <= parcel.widthMeters && depthOk &&
                    takenSolid.all { gap(moved.inflate(margin), it) >= apart } &&
                    (!ringClear || takenWhole.all { gap(whole.shifted(d), it) >= apart })
            }
            // Lanes run the full depth, so they only slide sideways. Spots stay 1 mm inside against float rounding.
            val mm = 0.001f
            val shift =
                if (block.pin != null || freeAt(Vec2(0f, 0f), ringClear = true)) {
                    Vec2(0f, 0f)
                } else {
                    val xs =
                        generateSequence(
                            mm - b.left,
                        ) { it + SEARCH_STEP }.takeWhile { it <= parcel.widthMeters - b.right - mm }.toList()
                    val ys =
                        if (block.isLane) {
                            listOf(0f)
                        } else {
                            generateSequence(
                                mm - b.top,
                            ) { it + SEARCH_STEP }.takeWhile { it <= parcel.heightMeters - b.bottom - mm }.toList()
                        }
                    val spots = xs.flatMap { x -> ys.map { y -> Vec2(x, y) } }.sortedBy { hypot(it.x, it.y) }
                    spots.firstOrNull { freeAt(it, ringClear = true) } ?: spots.firstOrNull { freeAt(it, ringClear = false) }
                }
            if (shift == null) {
                dropped += block
            } else {
                anchors[block] = Vec2(anchor.x + shift.x, anchor.y + shift.y)
                takenSolid += b.shifted(shift).inflate(margin)
                takenWhole += whole.shifted(shift)
            }
        }
        return dropped
    }

    /** The block's sails and zones at its anchor, as output and as obstacles for the tents. */
    private fun placeSolids(block: Block) {
        val anchor = anchors.getValue(block)
        block.fixed.forEach { (a, p) ->
            val placed = transform(a, anchor, angle).copy(id = newId(""))
            fixedOut += placed to block
            obstacles += Obstacle.asset(placed, p, block, true, clear)
        }
        block.zones.forEach { (poly, label) ->
            val kind = if (block.isLane) FreeAreaKind.LANE else null
            addZone(BlockZone(BlockZone.AUTO_ZONE_PREFIX + newId(""), poly.map { transform(it, anchor, angle) }, label, kind), block)
        }
    }

    private fun addZone(
        zone: BlockZone,
        block: Block,
    ) {
        zonesOut += zone
        zoneOwner[zone.id] = block
        obstacles += Obstacle.zone(zone.points, block, entryAllowed = zone.kind == FreeAreaKind.LANE)
    }

    /** Ring tents in priority order: their ideal ring spot, else the nearest free spot. */
    private fun placeRingTents(row: List<Block>) {
        val searchRadius = hypot(parcel.widthMeters, parcel.heightMeters)
        row
            .flatMap { block -> block.tents.map { Triple(it.first, block, it.second) } }
            .sortedBy { it.first }
            .forEach { (_, block, tent) ->
                val (local, preset) = tent
                val anchor = anchors.getValue(block)
                val ideal = transform(local, anchor, angle)
                val placed =
                    SpotFinder.fits(ideal, preset, block, true, obstacles, parcel, rules)
                        ?: SpotFinder.search(ideal, preset, block, anchor, obstacles, parcel, rules, searchRadius)
                if (placed == null) {
                    skipped += preset.name
                    return@forEach
                }
                val atIdealSpot = placed.position == ideal.position
                val withId = addTent(placed, preset, block, ringSpaced = atIdealSpot)
                if (!atIdealSpot) {
                    displaced++
                    movable += withId.id
                }
            }
    }

    /** Edge / spread: tents not part of any ring, entries facing the nearest sail, else the parcel centre. */
    private fun placeLooseTents(
        tents: List<Pair<Int, TentPreset>>,
        rings: List<Block>,
        dropped: Set<Block>,
    ) {
        val loose = Block(BlockKey(true, -1), null, emptyList(), emptyList(), emptyList())
        val centres =
            rings
                .filter { (it.fixed.isNotEmpty() || it.zones.isNotEmpty()) && it !in dropped }
                .map { anchors.getValue(it) }
                .ifEmpty { listOf(parcelCentre()) }
        tents.forEach { (_, preset) ->
            val placed =
                if (req.shape == RingShape.EDGE) {
                    SpotFinder.edgeSpot(preset, loose, side, obstacles, parcel, rules)
                } else {
                    SpotFinder.spreadSpot(preset, loose, centres, obstacles, parcel, rules)
                }
            if (placed == null) skipped += preset.name else movable += addTent(placed, preset, loose, ringSpaced = false).id
        }
    }

    private fun addTent(
        placed: PlacedAsset,
        preset: TentPreset,
        block: Block,
        ringSpaced: Boolean,
    ): PlacedAsset {
        val withId = placed.copy(id = newId(""))
        tentsOut += withId to block
        obstacles += Obstacle.asset(withId, preset, block, ringSpaced, clear)
        Obstacle.entry(withId, preset, block)?.let { obstacles += it }
        return withId
    }

    /** Cloth to cloth: every tent's ropes swing behind all neighbours, now that all are placed. */
    private fun swingRopesBehindNeighbours() {
        val outlines = (fixedOut + tentsOut).map { (a, _) -> a.id to GeometryEngine.assetWorldOutline(a, presetsById.getValue(a.presetId)) }
        tentsOut.replaceAll { (a, block) -> SpotFinder.swingRopes(a, outlines.filter { it.first != a.id }.map { it.second }) to block }
    }

    /** Fire pits last: they go into the open ground the tents left, close to the camp's centre. */
    private fun placeFires(
        rings: List<Block>,
        dropped: Set<Block>,
    ): List<Block> {
        val campCentre = rings.firstOrNull { it.fixed.isNotEmpty() && it !in dropped }?.let { anchors.getValue(it) } ?: parcelCentre()
        return req.freeAreas.withIndex().filter { it.value.kind == FreeAreaKind.FIRE }.mapNotNull { (i, area) ->
            val r = area.widthMeters / 2f
            val centre = area.position ?: SpotFinder.fireSpot(r, campCentre, obstacles, parcel)
            if (centre == null) {
                skipped += area.label
                return@mapNotNull null
            }
            val block = Block(BlockKey(false, i), area.position, emptyList(), emptyList(), emptyList())
            anchors[block] = centre
            addZone(
                BlockZone(
                    BlockZone.AUTO_ZONE_PREFIX + newId(""),
                    circle(r).map {
                        Vec2(centre.x + it.x, centre.y + it.y)
                    },
                    area.label,
                    FreeAreaKind.FIRE,
                ),
                block,
            )
            block
        }
    }

    private fun parcelCentre() = Vec2(parcel.widthMeters / 2f, parcel.heightMeters / 2f)

    private fun result(blocks: List<Block>): AutoLayoutResult {
        val all = fixedOut + tentsOut
        // Loose tents (edge / spread) are not grouped: they don't belong together.
        val groups = blocks.associateWith { block -> if (all.count { it.second === block } > 1) newId("group-") else null }
        val assets = all.map { (a, block) -> a.copy(groupId = groups[block]) }

        fun outlines(of: List<Pair<PlacedAsset, Block>>) =
            of.flatMap { (a, _) -> GeometryEngine.assetWorldOutline(a, presetsById.getValue(a.presetId)) }
        val layoutBlocks =
            blocks.map { block ->
                val ids = all.filter { it.second === block }.map { it.first.id }.toSet()
                val zoneIds = zonesOut.filter { zoneOwner[it.id] === block }.map { it.id }.toSet()
                // What you grab in the preview: the sails/free area, or the tents of a ring without a centre.
                val grab = outlines(fixedOut.filter { it.second === block }) + zonesOut.filter { it.id in zoneIds }.flatMap { it.points }
                val fallback = outlines(tentsOut.filter { it.second === block })
                val b = (grab.ifEmpty { fallback }).ifEmpty { listOf(anchors.getValue(block)) }.let(::bounds)
                LayoutBlock(block.key, anchors.getValue(block), b, ids, zoneIds)
            }
        return AutoLayoutResult(assets, zonesOut, skipped, clear, layoutBlocks, displaced, movable)
    }
}

private fun Rect.shifted(d: Vec2) = Rect(left + d.x, top + d.y, right + d.x, bottom + d.y)

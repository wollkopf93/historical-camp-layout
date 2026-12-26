package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeArea
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.MIN_ZONE_CLEAR
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.SailCloth
import de.voculupo.historicalcamplayout.SpacingRules
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.centre
import de.voculupo.historicalcamplayout.contains
import de.voculupo.historicalcamplayout.covers
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.TOUCH
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.bounds
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.footprint
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.gap
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.rect
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.shiftInto
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.sideAngle
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.toRealFrame
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.transform
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.wrapDegrees
import de.voculupo.historicalcamplayout.features.planner.state.SpotFinder.SEARCH_STEP
import kotlin.math.hypot
import kotlin.math.max

/**
 * One draft with fixed [rules]: rings and free areas lined up along the visitor edge, then the tents
 * in priority order, loose tents (edge / spread) last. Use once: call [build].
 */
internal class DraftBuilder(
    private val req: AutoSetupRequest,
    private val presetsById: Map<String, TentPreset>,
    private val obstacleZones: List<BlockZone>,
    private val obstacleAssets: List<PlacedAsset>,
    private val rules: SpacingRules,
    /** Guy ropes must be pegged inside the parcel; only drafts that would leave tents out give that up. */
    private val ropesInside: Boolean,
    /** Fire pits get their place with the sails, before the tents; else they take what the tents leave. */
    private val fireFirst: Boolean,
    /** Rings bend and shift to the ground there is; else they keep their usual form and overflowing tents move elsewhere. */
    private val bend: Boolean,
    /** Per entry of the request's sails: the locked sail standing for it, which stays where it is. */
    private val lockedSails: List<PlacedAsset?>,
    /** Rings of earlier drafts of the same request; they don't depend on [ropesInside]. */
    private val ringCache: MutableMap<Triple<SpacingRules, Boolean, Boolean>, List<Block>>,
    /** More left out than this and the draft is given up: a better one exists already. */
    private val maxSkipped: Int,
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

    private fun hopeless() = skipped.size > maxSkipped

    /** The draft, or null when it leaves out more than [maxSkipped]. */
    fun build(): AutoLayoutResult? {
        val tents =
            req.tentPresetIds.mapIndexedNotNull { i, id ->
                presetsById[id]?.takeUnless(GeometryEngine::isSunSailPreset)?.let { i to it }
            }
        val rings = ringCache.getOrPut(Triple(rules, fireFirst, bend)) { buildRings(tents) }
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
        pushInside(row)
        val dropped = moveApart(row)
        skipped +=
            dropped.flatMap { block ->
                block.fixed.map { it.second.name } + block.zones.map { it.second } + block.fires.map { req.freeAreas[it.area].label }
            }

        obstacleZones.filter { it.points.size >= 3 }.forEach { obstacles += Obstacle.zone(it.points, null) }
        val lockedIds = lockedSails.mapNotNull { it?.id }
        obstacleAssets.filterNot { it.id in lockedIds }.forEach { a ->
            presetsById[a.presetId]?.let {
                obstacles +=
                    Obstacle.asset(a, it, null, false, clear)
            }
        }
        val fireBlocks =
            req.freeAreas
                .withIndex()
                .filter { isFire(it.value) }
                .mapNotNull { (i, area) ->
                    area.position?.let { placeFire(i, it) }
                }.toMutableList()
        row.filterNot { it in dropped }.forEach { fireBlocks += placeSolids(it) }
        placeRingTents(row)
        if (parcelWide) placeLooseTents(tents, rings, dropped)
        if (hopeless()) return null
        if (clear <= 0f) swingRopesBehindNeighbours()
        val planned = rings.flatMap { it.fires }.map { it.area }
        fireBlocks += placeOtherFires(rings, dropped, planned)
        return result(row + fireBlocks)
    }

    private fun canonicalWidth() = if (side == VisitorSide.LEFT || side == VisitorSide.RIGHT) parcel.heightMeters else parcel.widthMeters

    private fun canonicalDepth() = if (side == VisitorSide.LEFT || side == VisitorSide.RIGHT) parcel.widthMeters else parcel.heightMeters

    private fun isFire(area: FreeArea) = area.kind == FreeAreaKind.FIRE

    private class SailGroup(
        val sails: List<TentPreset>,
        val locked: Pair<PlacedAsset, TentPreset>? = null,
    )

    /** One ring per sail group; without sails, one ring around an empty centre (or the fire). */
    private fun buildRings(tents: List<Pair<Int, TentPreset>>): List<Block> {
        val wanted =
            req.sailPresetIds
                .mapIndexedNotNull { i, id -> presetsById[id]?.let { it to lockedSails.getOrNull(i) } }
                .filter { (preset, _) -> GeometryEngine.isSunSailPreset(preset) }
        val groups =
            SailCloth
                .groups(wanted.map { it.first }, req.joinSails, req.sailCuts)
                .flatMap { group ->
                    // A locked sail stays where it is, so it cannot be laced to the others.
                    val (free, locked) = group.map(wanted::get).partition { it.second == null }
                    listOfNotNull(free.takeIf { it.isNotEmpty() }?.let { sails -> SailGroup(sails.map { it.first }) }) +
                        locked.map { (p, asset) -> SailGroup(emptyList(), asset!! to p) }
                }.ifEmpty { listOf(SailGroup(emptyList())) }
        val members = if (parcelWide) List(groups.size) { emptyList() } else RingBuilder.assignRings(tents, req.tentRings, groups.size)
        val fires = if (fireFirst) req.freeAreas.withIndex().filter { isFire(it.value) && it.value.position == null } else emptyList()
        return groups.mapIndexed { r, group ->
            val locked =
                group.locked?.let { (a, p) ->
                    a.copy(position = Vec2(0f, 0f), rotationDeg = wrapDegrees(a.rotationDeg - angle)) to
                        p
                }
            val pin = group.locked?.first?.position ?: req.clusterPins.getOrNull(r)
            RingBuilder.buildRing(
                key = BlockKey(true, r),
                pin = pin,
                sails = group.sails,
                tents = members[r],
                shape = req.shape,
                rules = rules,
                lockedSail = locked,
                fire = fires.getOrNull(r)?.let { (i, area) -> i to area.widthMeters / 2f },
                ground =
                    when {
                        !bend -> Ground.ENDLESS
                        pin == null -> roomBeside(groups.size)
                        else -> groundAround(pin)
                    },
                sailLayout = req.sailLayout,
            )
        }
    }

    /** What a ring lacks in its share of the parcel: the width next to lanes and areas, over the full depth. */
    private fun roomBeside(rings: Int): Ground {
        val others = req.freeAreas.filterNot(::isFire)
        val left = canonicalWidth() - others.sumOf { (it.widthMeters + clear).toDouble() }.toFloat()
        // An area that takes most of the width ends up somewhere else (see moveApart).
        val width = (if (left < canonicalWidth() / 2f) canonicalWidth() else left) / rings - if (rings > 1) clear else 0f
        val depth = canonicalDepth()
        return Ground(width * depth) { b -> max(0f, b.width - width) + max(0f, b.height - depth) }
    }

    /** What a ring lacks around its fixed centre [pin]. */
    private fun groundAround(pin: Vec2): Ground {
        val corners = listOf(Vec2(0f, 0f), Vec2(parcel.widthMeters, parcel.heightMeters))
        val ground = bounds(corners.map { GeometryEngine.rotatePoint(Vec2(it.x - pin.x, it.y - pin.y), -angle) })
        return Ground(ground.width * ground.height) { b ->
            max(0f, ground.left - b.left) + max(0f, ground.top - b.top) + max(0f, b.right - ground.right) +
                max(0f, b.bottom - ground.bottom)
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
            val top =
                when {
                    block.isLane -> 0f

                    // Tents along the edges or all over: a fire without a sail is the middle of the camp.
                    parcelWide && block.key.isRing && block.fixed.isEmpty() -> (canonicalDepth() - b.height) / 2f

                    else -> clear
                }
            anchors[block] = toRealFrame(Vec2(cursor - b.left, top - b.top), side, parcel)
            cursor += b.width + (unpinned.getOrNull(i + 1)?.let { rowGap(block, it) } ?: 0f)
        }
        row.forEach { block -> block.pin?.let { anchors[block] = it } }
    }

    /** Pushes each block inside the parcel: with all its tents and ropes if there is room, at least its sails and zones. */
    private fun pushInside(row: List<Block>) {
        fun push(
            block: Block,
            points: List<Vec2>,
            onlyIfItFits: Boolean,
        ) {
            if (points.isEmpty()) return
            val b = bounds(points)
            val anchor = anchors.getValue(block)

            fun shift(
                lo: Float,
                hi: Float,
                limit: Float,
            ) = if (onlyIfItFits && hi - lo > limit) 0f else shiftInto(lo, hi, limit)
            anchors[block] =
                Vec2(anchor.x + shift(b.left, b.right, parcel.widthMeters), anchor.y + shift(b.top, b.bottom, parcel.heightMeters))
        }
        row.filterNot { it.locked }.forEach { block ->
            fun sailsWithRopes() = block.fixed.flatMap { (a, p) -> footprint(transform(a, anchors.getValue(block), angle), p, ropesInside) }
            if (bend && block.pin == null &&
                !block.isLane
            ) {
                push(block, block.footprintAt(anchors.getValue(block), angle, ropesInside), onlyIfItFits = true)
            }
            push(block, sailsWithRopes(), onlyIfItFits = true)
            push(block, block.solidPoints(anchors.getValue(block), angle), onlyIfItFits = false)
        }
    }

    /**
     * A row wider than the parcel would stack sails and areas on top of each other: moves each block
     * to the nearest spot where its whole ring (tents included) stays clear of the blocks before it,
     * else where at least its sails/area do. Returns the blocks that fit nowhere.
     */
    private fun moveApart(row: List<Block>): Set<Block> {
        val pinnedFires =
            req.freeAreas.filter(::isFire).mapNotNull { area ->
                area.position?.let { Rect(Offset(it.x, it.y), area.widthMeters / 2f) }
            }
        val zoneBoxes = obstacleZones.filter { it.points.size >= 3 }.map { bounds(it.points) } + pinnedFires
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

            /** Within the lines of a site that is no rectangle: with [everything] also the tents and all pegs. */
            fun withinLines(
                d: Vec2,
                everything: Boolean,
            ): Boolean {
                if (parcel.isRectangle || block.isLane) return true
                val at = Vec2(anchor.x + d.x, anchor.y + d.y)
                return block.bodiesAt(at, angle, withTents = everything).all(parcel::covers) &&
                    (!everything || block.footprintAt(at, angle, ropesInside).all { parcel.contains(it, TOUCH) })
            }
            // Lanes run the full depth, so they only slide sideways. Spots stay 1 mm inside against float rounding.
            val mm = 0.001f
            val shift =
                if (block.pin != null || (freeAt(Vec2(0f, 0f), ringClear = true) && withinLines(Vec2(0f, 0f), everything = true))) {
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
                    spots.firstOrNull { freeAt(it, ringClear = true) && withinLines(it, everything = true) }
                        ?: spots.firstOrNull { freeAt(it, ringClear = false) && withinLines(it, everything = false) }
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

    /** The block's sails and zones at its anchor, as output and as obstacles for the tents. Returns its fire pits. */
    private fun placeSolids(block: Block): List<Block> {
        val anchor = anchors.getValue(block)
        block.fixed.forEach { (a, p) ->
            val placed = transform(a, anchor, angle).let { if (block.locked) it else it.copy(id = newId("")) }
            if (!block.locked) fixedOut += placed to block
            obstacles += Obstacle.asset(placed, p, block, true, clear)
        }
        block.zones.forEach { (poly, label) ->
            val kind = if (block.isLane) FreeAreaKind.LANE else null
            val placed = poly.map { transform(it, anchor, angle) }
            // A lane ends where the site does.
            val cut = if (block.isLane && !parcel.isRectangle) Polygons.clippedTo(parcel.corners, bounds(placed)) else placed
            addZone(BlockZone(BlockZone.AUTO_ZONE_PREFIX + newId(""), cut.takeIf { it.size >= 3 } ?: placed, label, kind), block)
        }
        return block.fires.map { placeFire(it.area, transform(it.centre, anchor, angle)) }
    }

    private fun addZone(
        zone: BlockZone,
        block: Block,
    ) {
        zonesOut += zone
        zoneOwner[zone.id] = block
        obstacles +=
            Obstacle.zone(zone.points, block, entryAllowed = zone.kind == FreeAreaKind.LANE, isFire = zone.kind == FreeAreaKind.FIRE)
    }

    /** Ring tents in priority order: their ideal ring spot, else the nearest free spot. */
    private fun placeRingTents(row: List<Block>) {
        val searchRadius = hypot(parcel.widthMeters, parcel.heightMeters)
        row
            .flatMap { block -> block.tents.map { Triple(it.first, block, it.second) } }
            .sortedBy { it.first }
            .forEach { (_, block, tent) ->
                if (hopeless()) return
                val (local, preset) = tent
                val anchor = anchors.getValue(block)
                val ideal = transform(local, anchor, angle)
                val placed =
                    SpotFinder.fits(ideal, preset, block, true, obstacles, parcel, rules, ropesInside)
                        ?: SpotFinder.search(ideal, preset, block, anchor, obstacles, parcel, rules, searchRadius, ropesInside)
                if (placed == null) {
                    skipped += preset.name
                    return@forEach
                }
                val atIdealSpot = placed.position == ideal.position
                val withId = addTent(placed, preset, block, ringSpaced = atIdealSpot)
                if (!atIdealSpot) {
                    // A step aside still reads as the shape.
                    if (GeometryEngine.distance(placed.position, ideal.position) > OFF_SHAPE_METERS) displaced++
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
                .ifEmpty { listOf(parcel.centre) }
        tents.forEach { (_, preset) ->
            if (hopeless()) return
            val placed =
                if (req.shape == RingShape.EDGE) {
                    SpotFinder.edgeSpot(preset, loose, side, obstacles, parcel, rules, ropesInside)
                } else {
                    SpotFinder.spreadSpot(preset, loose, centres, obstacles, parcel, rules, ropesInside)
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
        val existing = obstacleAssets.filter { it.presetId in presetsById }
        val outlines =
            (fixedOut.map { it.first } + tentsOut.map { it.first } + existing).map { a ->
                a.id to
                    GeometryEngine.assetWorldOutline(a, presetsById.getValue(a.presetId))
            }
        tentsOut.replaceAll { (a, block) -> SpotFinder.swingRopes(a, outlines.filter { it.first != a.id }.map { it.second }) to block }
    }

    /** Fire pits without a place of their own yet: into the open ground the tents left, close to the camp's centre. */
    private fun placeOtherFires(
        rings: List<Block>,
        dropped: Set<Block>,
        planned: List<Int>,
    ): List<Block> {
        val campCentre = rings.firstOrNull { it.fixed.isNotEmpty() && it !in dropped }?.let { anchors.getValue(it) } ?: ringCentre(rings)
        return req.freeAreas.withIndex().filter { (i, a) -> isFire(a) && a.position == null && i !in planned }.mapNotNull { (i, area) ->
            val centre = SpotFinder.fireSpot(area.widthMeters / 2f, campCentre, rules.fireToTent, obstacles, parcel)
            if (centre == null) skipped += area.label
            centre?.let { placeFire(i, it) }
        }
    }

    /** The middle the tents of the first ring look at; without ring tents the middle of the parcel. */
    private fun ringCentre(rings: List<Block>) = rings.firstOrNull { it.tents.isNotEmpty() }?.let { anchors.getValue(it) } ?: parcel.centre

    private fun placeFire(
        index: Int,
        centre: Vec2,
    ): Block {
        val area = req.freeAreas[index]
        val block = Block(BlockKey(false, index), area.position, emptyList(), emptyList(), emptyList())
        anchors[block] = centre
        val pit = BlockFire(index, centre, area.widthMeters / 2f)
        addZone(BlockZone(BlockZone.AUTO_ZONE_PREFIX + newId(""), pit.outline(), area.label, FreeAreaKind.FIRE), block)
        return block
    }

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
        return AutoLayoutResult(
            assets,
            zonesOut,
            skipped,
            clear,
            layoutBlocks,
            displaced,
            movable,
            ropesInside = ropesInside,
            fireMeters = rules.fireToTent,
        )
    }
}

/** From this far off its spot a tent no longer looks like part of the ring. */
private const val OFF_SHAPE_METERS = 2f

private fun Rect.shifted(d: Vec2) = Rect(left + d.x, top + d.y, right + d.x, bottom + d.y)

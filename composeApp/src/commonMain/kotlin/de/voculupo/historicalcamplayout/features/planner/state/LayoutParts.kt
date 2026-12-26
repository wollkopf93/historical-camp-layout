package de.voculupo.historicalcamplayout.features.planner.state

import androidx.compose.ui.geometry.Rect
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.bounds
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.box
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.footprint
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.spacingBox
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.swingsRopes
import de.voculupo.historicalcamplayout.features.planner.state.LayoutGeometry.transform

/** The ground a ring may take: its size, and how far a footprint reaches beyond it (0 = it fits). */
internal class Ground(
    val area: Float,
    val overflow: (Rect) -> Float,
) {
    companion object {
        /** No limits: the ring keeps its usual form. */
        val ENDLESS = Ground(Float.MAX_VALUE) { 0f }
    }
}

/** A fire pit that belongs to a ring; [area] is its index in the request's free areas. */
internal data class BlockFire(
    val area: Int,
    val centre: Vec2,
    val radius: Float,
) {
    fun outline() = LayoutGeometry.circle(radius).map { Vec2(centre.x + it.x, centre.y + it.y) }
}

/** One draggable unit of the draft, built in the canonical frame (visitors at -y) around its anchor. */
internal class Block(
    val key: BlockKey,
    val pin: Vec2?,
    /** Sails at the centre; they never move relative to the anchor. */
    val fixed: List<Pair<PlacedAsset, TentPreset>>,
    /** Priority index (position in the request) to tent at its ideal ring spot. */
    val tents: List<Pair<Int, Pair<PlacedAsset, TentPreset>>>,
    val zones: List<Pair<List<Vec2>, String>>,
    val isLane: Boolean = false,
    /** Fire pits around which (or beside whose sail) the ring was built; each becomes a block of its own. */
    val fires: List<BlockFire> = emptyList(),
    /** [fixed] is a sail the user locked: it stays exactly where it is and is not part of the draft. */
    val locked: Boolean = false,
) {
    /** The solid part (sail outlines, area polygons) with the block's anchor at [anchor]. */
    fun solidPoints(
        anchor: Vec2,
        angle: Float,
    ) = fixed.flatMap { (a, p) -> GeometryEngine.assetWorldOutline(transform(a, anchor, angle), p) } +
        (zones.map { it.first } + fires.map { it.outline() }).flatMap { poly -> poly.map { transform(it, anchor, angle) } }

    /** Every wall and area with the block's anchor at [anchor]; with [withTents] also the tents around them. */
    fun bodiesAt(
        anchor: Vec2,
        angle: Float,
        withTents: Boolean,
    ): List<List<Vec2>> =
        (fixed + if (withTents) tents.map { it.second } else emptyList()).map { (a, p) ->
            GeometryEngine.assetWorldOutline(transform(a, anchor, angle), p)
        } + (zones.map { it.first } + fires.map { it.outline() }).map { poly -> poly.map { transform(it, anchor, angle) } }

    /** Walls, areas and (with [withRopes]) rope ends of the whole block with its anchor at [anchor]. */
    fun footprintAt(
        anchor: Vec2,
        angle: Float,
        withRopes: Boolean,
    ) = solidPoints(anchor, angle) +
        (fixed + tents.map { it.second }).flatMap { (a, p) -> footprint(transform(a, anchor, angle), p, withRopes) }

    /** Everything the block covers around its anchor, ropes and safety margins included. An empty block is a point. */
    fun localBounds(): Rect =
        bounds(
            (
                (fixed + tents.map { it.second }).flatMap { (a, p) ->
                    val padded = GeometryEngine.assetAabb(a, p)
                    footprint(a, p) + Vec2(padded.left, padded.top) + Vec2(padded.right, padded.bottom)
                } + zones.flatMap { it.first } + fires.flatMap { it.outline() }
            ).ifEmpty { listOf(Vec2(0f, 0f)) },
        )
}

/**
 * Something a tent must keep clear of. [body] is the solid part (walkway is measured to it), [reach]
 * adds guy ropes; [asset] is set for tents and sails so rope overlaps can be checked exactly.
 * [ringSpaced]: the ring construction already spaced it from its ring's ideally placed tents.
 */
internal class Obstacle(
    val body: Rect,
    val reach: Rect,
    val asset: Pair<PlacedAsset, TentPreset>?,
    val owner: Block?,
    val ringSpaced: Boolean = false,
    /** Free ground in front of a placed tent's entry: no other tent may stand on it. */
    val entryZone: List<Vec2>? = null,
    /** An open area (fire, arena, ...) no entry may face; lanes are fine to step out onto. */
    val noEntryZone: List<Vec2>? = null,
    /** A lane: tents keep the path gap from it. */
    val isPath: Boolean = false,
    /** A fire pit: tents keep the fire distance and no rope crosses it. */
    val isFire: Boolean = false,
) {
    /** World outline of [asset]; kept, because a spot search asks for it at every candidate. */
    val outline: List<Vec2> by lazy(LazyThreadSafetyMode.NONE) {
        asset?.let { (a, p) -> GeometryEngine.assetWorldOutline(a, p) }.orEmpty()
    }

    companion object {
        fun zone(
            points: List<Vec2>,
            owner: Block?,
            entryAllowed: Boolean = false,
            isFire: Boolean = false,
        ) = bounds(points).let {
            Obstacle(
                it,
                it,
                null,
                owner,
                ringSpaced = owner != null,
                noEntryZone = points.takeUnless { entryAllowed },
                isPath = entryAllowed,
                isFire = isFire,
            )
        }

        fun asset(
            asset: PlacedAsset,
            preset: TentPreset,
            owner: Block?,
            ringSpaced: Boolean,
            clear: Float,
        ) = Obstacle(
            spacingBox(asset, preset, clear),
            box(asset, preset, withRopes = !swingsRopes(preset, clear)),
            asset to preset,
            owner,
            ringSpaced,
        )

        /** The free ground in front of [asset]'s entry, if it has one. */
        fun entry(
            asset: PlacedAsset,
            preset: TentPreset,
            owner: Block?,
        ) = GeometryEngine.entryZone(asset, preset)?.let { zone -> Obstacle(bounds(zone), bounds(zone), null, owner, entryZone = zone) }
    }
}

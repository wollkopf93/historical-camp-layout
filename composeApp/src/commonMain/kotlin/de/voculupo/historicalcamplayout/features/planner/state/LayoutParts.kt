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
) {
    /** The solid part (sail outlines, area polygons) with the block's anchor at [anchor]. */
    fun solidPoints(
        anchor: Vec2,
        angle: Float,
    ) = fixed.flatMap { (a, p) -> GeometryEngine.assetWorldOutline(transform(a, anchor, angle), p) } +
        zones.flatMap { (poly, _) -> poly.map { transform(it, anchor, angle) } }

    /** Everything the block covers around its anchor, ropes and safety margins included. An empty block is a point. */
    fun localBounds(): Rect =
        bounds(
            (
                (fixed + tents.map { it.second }).flatMap { (a, p) ->
                    val padded = GeometryEngine.assetAabb(a, p)
                    footprint(a, p) + Vec2(padded.left, padded.top) + Vec2(padded.right, padded.bottom)
                } + zones.flatMap { it.first }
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
) {
    companion object {
        fun zone(
            points: List<Vec2>,
            owner: Block?,
            entryAllowed: Boolean = false,
        ) = bounds(points).let {
            Obstacle(
                it,
                it,
                null,
                owner,
                ringSpaced = owner != null,
                noEntryZone = points.takeUnless { entryAllowed },
                isPath = entryAllowed,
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

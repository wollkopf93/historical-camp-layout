package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import kotlin.math.abs

/** Lets UI tests find the canvas to click and drag on it. */
internal const val PLANNER_CANVAS_TAG = "planner-canvas"

internal enum class RopeDragPart {
    Anchor,
    Stake,
}

internal data class RopeHandleHit(
    val ropeIndex: Int,
    val part: RopeDragPart,
    val pointPx: Offset,
)

internal fun parcelSizePx(project: PlannerProject): Size =
    Size(
        width = project.parcel.widthMeters * project.pixelsPerMeter,
        height = project.parcel.heightMeters * project.pixelsPerMeter,
    )

internal fun centeredParcelOriginPx(
    canvasSizePx: Size,
    parcelSizePx: Size,
): Offset {
    val x = ((canvasSizePx.width - parcelSizePx.width) / 2f).coerceAtLeast(16f)
    val y = ((canvasSizePx.height - parcelSizePx.height) / 2f).coerceAtLeast(16f)
    return Offset(x, y)
}

/**
 * Limits the map pan so at least half the parcel (or half the screen, for a big parcel) stays visible and the screen
 * never leaves the surroundings, which reach [sceneryPx] beyond the parcel. [shift] is where the plan rests without a pan.
 */
internal fun clampCanvasPan(
    pan: Offset,
    canvasSizePx: Size,
    parcelSizePx: Size,
    shift: Offset,
    sceneryPx: Float,
): Offset {
    val centered = centeredParcelOriginPx(canvasSizePx, parcelSizePx) + shift
    val keepX = minOf(parcelSizePx.width, canvasSizePx.width) / 2f
    val keepY = minOf(parcelSizePx.height, canvasSizePx.height) / 2f
    // Parcel spans [centered + pan, centered + pan + parcelSize]; keep keepX/keepY of it inside the canvas.
    return Offset(
        clampPan(
            pan.x,
            maxOf(keepX - parcelSizePx.width, canvasSizePx.width - parcelSizePx.width - sceneryPx) - centered.x,
            minOf(canvasSizePx.width - keepX, sceneryPx) - centered.x,
        ),
        clampPan(
            pan.y,
            maxOf(keepY - parcelSizePx.height, canvasSizePx.height - parcelSizePx.height - sceneryPx) - centered.y,
            minOf(canvasSizePx.height - keepY, sceneryPx) - centered.y,
        ),
    )
}

/** Without any room, for a moment while the window or the site changes, the plan rests where it is without a pan. */
private fun clampPan(
    pan: Float,
    min: Float,
    max: Float,
) = if (min <= max) pan.coerceIn(min, max) else 0f

/** Pixels per metre at which the whole site fits beside panels of [coveredPx] in total. */
internal fun fittingZoom(
    parcel: Parcel,
    canvas: Size,
    coveredPx: Float,
): Float {
    // A window hardly wider than its panels: better a plan partly under them than a tiny one.
    val freeWidth = maxOf(canvas.width - coveredPx, canvas.width * 0.4f)
    return minOf(freeWidth / parcel.widthMeters, canvas.height / parcel.heightMeters) * FIT_MARGIN
}

/**
 * Pixels per metre at which zooming out ends: the whole site with a little of its surroundings, but never more than the
 * surroundings there are. [shiftPx] is how far panels move the plan sideways.
 */
internal fun farthestZoom(
    parcel: Parcel,
    canvas: Size,
    coveredPx: Float,
    shiftPx: Float,
): Float {
    val scenery = 2f * sceneryReach(parcel)
    val filled = maxOf((canvas.width + 2f * abs(shiftPx)) / (parcel.widthMeters + scenery), canvas.height / (parcel.heightMeters + scenery))
    // Tiny sites never fill the screen; they keep some room to zoom.
    val withSurroundings = minOf(fittingZoom(parcel, canvas, coveredPx) * FARTHEST_SHARE_OF_FIT, PlannerDomainOps.MAX_PIXELS_PER_METER / 2f)
    return maxOf(withSurroundings, filled).coerceIn(PlannerDomainOps.MIN_PIXELS_PER_METER, PlannerDomainOps.MAX_PIXELS_PER_METER)
}

/** Share of the screen a zoomed-to-fit site takes, leaving room for the dimension labels. */
private const val FIT_MARGIN = 0.88f

/** How much smaller than zoomed-to-fit the site can get. */
private const val FARTHEST_SHARE_OF_FIT = 0.65f

internal fun Vec2.toOffsetPx(
    pixelsPerMeter: Float = 1f,
    originPx: Offset = Offset.Zero,
): Offset = Offset(originPx.x + x * pixelsPerMeter, originPx.y + y * pixelsPerMeter)

internal fun ropeHandleHits(
    asset: PlacedAsset,
    pixelsPerMeter: Float,
    parcelOriginPx: Offset,
    hiddenRopeIndices: Set<Int> = emptySet(),
): List<RopeHandleHit> =
    GeometryEngine.visibleRopeSegments(asset, hiddenRopeIndices).flatMap { (index, seg) ->
        listOf(
            RopeHandleHit(index, RopeDragPart.Anchor, seg.start.toOffsetPx(pixelsPerMeter, parcelOriginPx)),
            RopeHandleHit(index, RopeDragPart.Stake, seg.end.toOffsetPx(pixelsPerMeter, parcelOriginPx)),
        )
    }

/** Nearest handle within [grabRadiusPx]; a stake wins over an anchor at the same spot. */
internal fun pickRopeHandleHit(
    handles: List<RopeHandleHit>,
    pointer: Offset,
    grabRadiusPx: Float,
): RopeHandleHit? =
    handles
        .filter { (it.pointPx - pointer).getDistance() <= grabRadiusPx }
        .minWithOrNull(compareBy<RopeHandleHit> { it.part != RopeDragPart.Stake }.thenBy { (it.pointPx - pointer).getDistance() })

/** Index of the visible rope of [asset] whose line passes within [radiusPx] of [tapPx]. */
internal fun pickRopeByLineHit(
    asset: PlacedAsset,
    tapPx: Offset,
    pixelsPerMeter: Float,
    parcelOriginPx: Offset,
    radiusPx: Float,
    hiddenRopeIndices: Set<Int> = emptySet(),
): Int? {
    val (index, distance) =
        GeometryEngine
            .visibleRopeSegments(asset, hiddenRopeIndices)
            .map { (index, seg) ->
                val start = seg.start.toOffsetPx(pixelsPerMeter, parcelOriginPx)
                val end = seg.end.toOffsetPx(pixelsPerMeter, parcelOriginPx)
                index to distanceToSegmentPx(tapPx, start, end)
            }.minByOrNull { it.second } ?: return null
    return index.takeIf { distance <= radiusPx }
}

private fun distanceToSegmentPx(
    point: Offset,
    a: Offset,
    b: Offset,
): Float {
    val ab = b - a
    val ap = point - a
    val abLen2 = ab.x * ab.x + ab.y * ab.y
    if (abLen2 <= 0.001f) return ap.getDistance()
    val t = ((ap.x * ab.x + ap.y * ab.y) / abLen2).coerceIn(0f, 1f)
    return (point - Offset(a.x + ab.x * t, a.y + ab.y * t)).getDistance()
}

/**
 * Asset at [pointMeters]: the topmost one under the point itself, else the nearest whose box is within
 * [slopPx] (fingers are wide). The slop never takes a tap away from the tent that was really hit.
 */
internal fun hitAssetAtMeters(
    pointMeters: Vec2,
    state: PlannerUiState,
    slopPx: Float,
): PlacedAsset? {
    val marginMeters = slopPx / state.project.pixelsPerMeter
    val presetsById = state.presets.associateBy { it.id }
    val known = state.project.assets.mapNotNull { asset -> presetsById[asset.presetId]?.let { asset to it } }
    known.lastOrNull { (asset, preset) -> GeometryEngine.isPointInAsset(pointMeters, asset, preset) }?.let { return it.first }
    val point = Rect(pointMeters.x, pointMeters.y, pointMeters.x, pointMeters.y)
    return known
        .map { (asset, preset) -> asset to Polygons.boxDistance(GeometryEngine.assetBodyAabb(asset, preset), point) }
        .filter { (_, distance) -> distance <= marginMeters }
        .minByOrNull { (_, distance) -> distance }
        ?.first
}

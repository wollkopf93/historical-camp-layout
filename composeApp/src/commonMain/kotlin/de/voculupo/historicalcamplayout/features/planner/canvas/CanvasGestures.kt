package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.features.planner.state.OutlineOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.ZoneOps
import de.voculupo.historicalcamplayout.features.planner.state.finishSiteShape
import de.voculupo.historicalcamplayout.features.planner.state.shapeSiteLive
import kotlin.math.abs
import kotlin.math.atan2

/** What the canvas remembers between gestures: map pan, live pinch zoom and who owns the current touch. */
@Stable
internal class CanvasViewState(
    initialPixelsPerMeter: Float,
) {
    var panPx by mutableStateOf(Offset.Zero)
    var pinchZoomPpm by mutableStateOf(initialPixelsPerMeter)
    var lastCommittedZoomPpm by mutableStateOf(initialPixelsPerMeter)

    /** Two fingers were down: rotate/pinch owns the touch until the last finger is up, so the one left over moves nothing. */
    var multiTouchActive by mutableStateOf(false)

    /** What the running one-finger drag holds; null once a second finger took over. */
    var drag: PlanDrag? = null

    /** detectDragGestures starts after the touch slop; moves are measured from here so the tent stays under the finger. */
    var fingerDownPx by mutableStateOf<Offset?>(null)

    /** Where and when the last tap ended. */
    var lastTap: Pair<Offset, Long>? = null

    /** The tap right before the finger that is down now; as it may become a double tap, it has not been acted on yet. */
    var waitingTapPx: Offset? = null

    /** A drag has acted on [waitingTapPx], so it must not count again. */
    var tapDone = false

    /** A finger or mouse button is down. */
    var pressed by mutableStateOf(false)

    /** Opposite corners (metres) of what is being dragged out: a zone, a measurement or a selection frame. */
    var stretch by mutableStateOf<Pair<Vec2, Vec2>?>(null)

    /** The mouse over the plan; previews the second corner after the first click. */
    var hoverPx by mutableStateOf<Offset?>(null)

    /** The canvas in root coordinates, for preset drops. */
    var rootRect by mutableStateOf(Rect.Zero)

    /** Moves the resting centre, e.g. right of panels that float over the left side of the plan. */
    var centerShiftPx by mutableStateOf(Offset.Zero)

    fun parcelOriginPx(
        canvasSize: Size,
        project: PlannerProject,
    ): Offset = centeredParcelOriginPx(canvasSize, parcelSizePx(project)) + centerShiftPx + panPx

    /** [pan], or the nearest one that stays by the site and its surroundings. */
    fun clampedPan(
        pan: Offset,
        canvasSize: Size,
        project: PlannerProject,
    ): Offset = clampCanvasPan(pan, canvasSize, parcelSizePx(project), centerShiftPx, sceneryReach(project.parcel) * project.pixelsPerMeter)
}

private fun PointerInputScope.canvasSize() = Size(size.width.toFloat(), size.height.toFloat())

private fun PointerInputScope.metersAt(
    point: Offset,
    view: CanvasViewState,
    state: PlannerUiState,
): Vec2 = GeometryEngine.offsetToMeters(point - view.parcelOriginPx(canvasSize(), state.project), state.project.pixelsPerMeter)

private fun PointerInputScope.touchAssetSlopPx() = 36f * density

/** What two fingers do; [Undecided] until they have moved far enough to tell. */
private enum class TwoFingerMode { Undecided, Rotate, Zoom }

/** How far two fingers on the selected tent move before it is clear whether they twist or pinch. */
private const val TWO_FINGER_SLOP_DP = 10f

/** Twisting [from] (two fingers) to [to] outweighs pinching and panning; null while they have hardly moved. */
internal fun twistsMoreThanPinches(
    from: Pair<Offset, Offset>,
    to: Pair<Offset, Offset>,
    slopPx: Float,
): Boolean? {
    val before = from.second - from.first
    val after = to.second - to.first
    val turn = atan2(before.x * after.y - before.y * after.x, before.x * after.x + before.y * after.y)
    val twist = abs(turn) * after.getDistance() / 2f
    val pinch = abs(after.getDistance() - before.getDistance()) / 2f
    val pan = ((to.first + to.second) / 2f - (from.first + from.second) / 2f).getDistance()
    return if (maxOf(twist, pinch, pan) < slopPx) null else twist > maxOf(pinch, pan)
}

/** Two fingers pinch-zoom and pan the map; twisted on the selected tent they rotate it. Never both at once. */
internal suspend fun PointerInputScope.detectTwoFingerGestures(
    view: CanvasViewState,
    current: () -> PlannerUiState,
    viewModel: PlannerViewModel,
    onPress: () -> Unit,
    onTouchEnd: () -> Unit,
) = awaitPointerEventScope {
    var prevDistance: Float? = null
    var prevCentroid: Offset? = null
    var prevAngleDeg: Float? = null
    var mode = TwoFingerMode.Undecided
    var landed = Offset.Zero to Offset.Zero
    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        if (pressed.isNotEmpty() && !view.pressed) onPress()
        view.pressed = pressed.isNotEmpty()
        if (pressed.isEmpty()) {
            view.hoverPx =
                event.changes
                    .first()
                    .position
                    .takeIf { event.type != PointerEventType.Exit }
        }
        if (pressed.size == 1 && pressed[0].changedToDownIgnoreConsumed()) {
            view.fingerDownPx = pressed[0].position
            view.waitingTapPx =
                view.lastTap?.takeIf { (_, time) -> pressed[0].uptimeMillis - time < viewConfiguration.doubleTapTimeoutMillis }?.first
            view.tapDone = false
        }
        if (pressed.isEmpty() && event.changes.first().changedToUpIgnoreConsumed()) {
            val up = event.changes.first()
            val moved = view.fingerDownPx?.let { (up.position - it).getDistance() } ?: Float.MAX_VALUE
            // The second tap of a double tap is done with and waits for nothing.
            val isTap = !view.multiTouchActive && view.waitingTapPx == null && moved <= viewConfiguration.touchSlop
            view.lastTap = if (isTap) up.position to up.uptimeMillis else null
            // A single tap has its effect only after the wait for a second one, see [detectCanvasTaps].
            if (!isTap) onTouchEnd()
        }
        if (pressed.size < 2) {
            if (mode == TwoFingerMode.Rotate) viewModel.finishInteractionWithGridSnap()
            if (pressed.isEmpty()) view.multiTouchActive = false
            mode = TwoFingerMode.Undecided
            prevDistance = null
            prevCentroid = null
            prevAngleDeg = null
            continue
        }
        val live = current()
        val canvasSize = canvasSize()
        val p1 = pressed[0].position
        val p2 = pressed[1].position
        val centroid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
        if (prevDistance == null) {
            cancelDrag(view, viewModel)
            landed = p1 to p2
            val origin = view.parcelOriginPx(canvasSize, live.project)
            val onSelection =
                live.currentTool == PlannerToolMode.Select &&
                    listOf(p1, p2, centroid).any { point ->
                        val meters = GeometryEngine.offsetToMeters(point - origin, live.project.pixelsPerMeter)
                        hitAssetAtMeters(meters, live, touchAssetSlopPx())?.let { it.id in live.selectedAssetIds } == true
                    }
            mode = if (onSelection) TwoFingerMode.Undecided else TwoFingerMode.Zoom
        }
        if (mode == TwoFingerMode.Undecided) {
            twistsMoreThanPinches(landed, p1 to p2, TWO_FINGER_SLOP_DP * density)?.let { twists ->
                mode = if (twists) TwoFingerMode.Rotate else TwoFingerMode.Zoom
            }
        }
        view.multiTouchActive = true

        val distance = (p1 - p2).getDistance().coerceAtLeast(0.001f)
        val angleDeg = GeometryEngine.radToDeg(atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble()))
        val lastDistance = prevDistance
        val lastCentroid = prevCentroid
        val lastAngleDeg = prevAngleDeg
        if (lastDistance != null && lastCentroid != null && lastAngleDeg != null) {
            when (mode) {
                TwoFingerMode.Rotate -> {
                    val delta = ((angleDeg - lastAngleDeg + 540f) % 360f) - 180f
                    if (abs(delta) > 0.05f) viewModel.rotateSelected(delta)
                }

                TwoFingerMode.Zoom -> {
                    pinchZoomAndPan(view, live, canvasSize, centroid, centroid - lastCentroid, distance / lastDistance, viewModel)
                }

                TwoFingerMode.Undecided -> {}
            }
        }
        event.changes.forEach { it.consume() }
        prevDistance = distance
        prevCentroid = centroid
        prevAngleDeg = angleDeg
    }
}

/** A second finger landed: whatever the first one had begun to move goes back to where it was. */
private fun cancelDrag(
    view: CanvasViewState,
    viewModel: PlannerViewModel,
) {
    if (view.drag?.edits == true) viewModel.cancelLiveEdit()
    view.stretch = null
    view.drag = null
}

/** Zooms by [zoomFactor] around [centroid] (the world point under the fingers stays put) and pans by [pan]. */
private fun pinchZoomAndPan(
    view: CanvasViewState,
    live: PlannerUiState,
    canvasSize: Size,
    centroid: Offset,
    pan: Offset,
    zoomFactor: Float,
    viewModel: PlannerViewModel,
) {
    val parcel = live.project.parcel
    val zoom = zoomFactor.coerceIn(0.9f, 1.1f)
    val oldPpm = view.pinchZoomPpm
    val newPpm = live.zoomWithinLimits(oldPpm * zoom)
    val oldParcelSize = Size(parcel.widthMeters * oldPpm, parcel.heightMeters * oldPpm)
    val oldOrigin = centeredParcelOriginPx(canvasSize, oldParcelSize) + view.centerShiftPx + view.panPx
    val worldAtCentroid = GeometryEngine.offsetToMeters(centroid - oldOrigin, oldPpm)
    val newParcelSize = Size(parcel.widthMeters * newPpm, parcel.heightMeters * newPpm)
    val anchoredPan =
        centroid - GeometryEngine.metersToOffset(worldAtCentroid, newPpm) - centeredParcelOriginPx(canvasSize, newParcelSize) -
            view.centerShiftPx
    view.panPx = view.clampedPan(anchoredPan + pan, canvasSize, live.project.copy(pixelsPerMeter = newPpm))
    if (abs(zoom - 1f) > 0.001f) {
        view.pinchZoomPpm = newPpm
        if (abs(newPpm - view.lastCommittedZoomPpm) > newPpm * 0.002f) {
            viewModel.setZoomLive(newPpm)
            view.lastCommittedZoomPpm = newPpm
        }
    }
}

/** Taps: place, select (a rope of the selected tent first), measure or draw a block zone, by tool. */
internal suspend fun PointerInputScope.detectCanvasTaps(
    view: CanvasViewState,
    current: () -> PlannerUiState,
    viewModel: PlannerViewModel,
    shiftPressed: () -> Boolean,
    suppressTap: () -> Boolean,
    onTouchEnd: () -> Unit,
) = detectTapGestures(
    onTap = { tap ->
        if (suppressTap() || view.tapDone) return@detectTapGestures
        val state = current()
        val tapMeters = metersAt(tap, view, state)
        when (state.currentTool) {
            PlannerToolMode.PlaceTent -> {
                viewModel.placeAssetAt(tapMeters)
            }

            PlannerToolMode.Measure -> {
                viewModel.onMeasureTap(tapMeters)
            }

            PlannerToolMode.BlockZone -> {
                viewModel.onBlockZoneTap(tapMeters)
            }

            PlannerToolMode.SiteShape -> {}

            PlannerToolMode.MultiSelect -> {
                // A tap beside the tents keeps what is picked so far.
                hitAssetAtMeters(tapMeters, state, touchAssetSlopPx())?.let { viewModel.toggleSelection(it.id) }
            }

            PlannerToolMode.Select -> {
                selectAt(tap, view, state, viewModel, shiftPressed())
            }
        }
        onTouchEnd()
    },
    onDoubleTap = { tap ->
        val state = current()
        if (state.currentTool == PlannerToolMode.Select) {
            viewModel.toggleSelection(hitAssetAtMeters(metersAt(tap, view, state), state, touchAssetSlopPx())?.id)
        }
    },
)

/** What a tap at [tap] selects: a rope of the selected tent first, then a zone or a tent; nothing clears the selection. */
private fun PointerInputScope.selectAt(
    tap: Offset,
    view: CanvasViewState,
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    shiftPressed: Boolean,
) {
    val ropeIndex = tappedRope(tap, view, state)
    if (ropeIndex != null) return viewModel.selectRopeIndex(ropeIndex)
    val tapMeters = metersAt(tap, view, state)
    // A zone counts only where no tent stands, but before the slop around the tents.
    val zone = if (hitAssetAtMeters(tapMeters, state, 0f) == null) ZoneOps.zoneAt(state.project.blockZones, tapMeters) else null
    val hit = if (zone == null) hitAssetAtMeters(tapMeters, state, touchAssetSlopPx()) else null
    when {
        shiftPressed -> viewModel.toggleSelection(hit?.id)
        zone != null -> viewModel.selectZone(zone.id)
        else -> viewModel.setSelection(setOfNotNull(hit?.id))
    }
}

/** How close to a rope counts. The same at every zoom: growing with it, the ropes would claim the whole screen. */
private const val ROPE_HANDLE_REACH_DP = 24f
private const val ROPE_LINE_REACH_DP = 14f

/** Rope of the selected tent under [tap]: its handles first, then anywhere along the line. */
private fun PointerInputScope.tappedRope(
    tap: Offset,
    view: CanvasViewState,
    state: PlannerUiState,
): Int? {
    val selected = state.project.assets.firstOrNull { it.id in state.selectedAssetIds } ?: return null
    if (!selected.showRopes || state.presets.none { it.id == selected.presetId }) return null
    val origin = view.parcelOriginPx(canvasSize(), state.project)
    val ppm = state.project.pixelsPerMeter
    val hidden = state.hiddenRopeIndices[selected.id].orEmpty()
    return pickRopeHandleHit(ropeHandleHits(selected, ppm, origin, hidden), tap, ROPE_HANDLE_REACH_DP * density)?.ropeIndex
        ?: pickRopeByLineHit(selected, tap, ppm, origin, ROPE_LINE_REACH_DP * density, hidden)
}

/** What a one-finger drag does, decided where it starts. */
internal sealed interface PlanDrag {
    /** Whether it changes the plan, not only the view. */
    val edits: Boolean get() = true

    data class Rope(
        val handle: RopeHandleHit,
    ) : PlanDrag

    data class ZoneCorner(
        val index: Int,
    ) : PlanDrag

    /** Corner [index] of the outline [base] as it was when the drag began, of the site or of the selected zone. */
    data class OutlineCorner(
        val base: List<Vec2>,
        val index: Int,
        val ofSite: Boolean,
    ) : PlanDrag

    data object Zone : PlanDrag

    data object Assets : PlanDrag

    data object Map : PlanDrag {
        override val edits = false
    }

    /** Pulls up a rectangle or a line: a zone, a measurement or a selection frame. */
    data object Stretch : PlanDrag {
        override val edits = false
    }
}

/** One-finger drags: the selected rope, the selected tents (with their groups) or zone, a new rectangle, or else the map. */
internal suspend fun PointerInputScope.detectCanvasDrags(
    view: CanvasViewState,
    current: () -> PlannerUiState,
    viewModel: PlannerViewModel,
    shiftPressed: () -> Boolean,
) {
    var lastDragPx = Offset.Zero

    detectDragGestures(
        onDragStart = { slopPosition ->
            val start = view.fingerDownPx ?: slopPosition
            lastDragPx = start
            // Tapped and dragged right away: the tap selects now, not after the time for a double tap.
            view.waitingTapPx?.takeIf { !view.multiTouchActive && current().currentTool == PlannerToolMode.Select }?.let { tap ->
                view.tapDone = true
                selectAt(tap, view, current(), viewModel, shiftPressed())
            }
            // Not the composed state, which does not know of a selection made just now.
            view.drag = if (view.multiTouchActive) null else dragAt(start, view, viewModel.uiState.value, shiftPressed())
            // What is still pending is a step of its own, so taking back this drag takes back nothing else.
            if (view.drag?.edits == true) viewModel.commitHistory()
            view.stretch = if (view.drag == PlanDrag.Stretch) metersAt(start, view, current()).let { it to it } else null
        },
        onDrag = { change, dragAmount ->
            val state = current()
            val moving = view.drag
            if (view.multiTouchActive || moving == null) return@detectDragGestures
            val meters = metersAt(change.position, view, state)
            val delta = GeometryEngine.offsetToMeters(change.position - lastDragPx, state.project.pixelsPerMeter)
            when (moving) {
                is PlanDrag.Rope -> {
                    if (moving.handle.part == RopeDragPart.Stake) {
                        viewModel.updateRopeStakeWorld(moving.handle.ropeIndex, meters)
                    } else {
                        viewModel.updateRopeAnchorWorld(moving.handle.ropeIndex, meters)
                    }
                }

                is PlanDrag.ZoneCorner -> {
                    viewModel.editSelectedZone { ZoneOps.resized(it, moving.index, meters) }
                }

                is PlanDrag.OutlineCorner -> {
                    // Where the outline would cross itself the corner waits for the finger to come back.
                    OutlineOps.moved(moving.base, moving.index, meters)?.let { viewModel.shapeLive(it, moving.ofSite) }
                }

                PlanDrag.Zone -> {
                    viewModel.editSelectedZone { ZoneOps.moved(it, delta, parcel) }
                }

                PlanDrag.Assets -> {
                    viewModel.dragSelection(delta)
                }

                PlanDrag.Map -> {
                    view.panPx = view.clampedPan(view.panPx + dragAmount, canvasSize(), state.project)
                }

                PlanDrag.Stretch -> {
                    view.stretch = view.stretch?.copy(second = meters)
                }
            }
            lastDragPx = change.position
            change.consume()
        },
        onDragEnd = {
            val stretch = view.stretch
            when (val done = view.drag) {
                // A map pan must not snap or commit the selection.
                PlanDrag.Map, null -> Unit

                PlanDrag.Assets, is PlanDrag.Rope -> viewModel.finishInteractionWithGridSnap()

                PlanDrag.Zone, is PlanDrag.ZoneCorner -> viewModel.commitHistory()

                is PlanDrag.OutlineCorner -> finishOutlineCorner(done, view, viewModel)

                PlanDrag.Stretch -> stretch?.let { (a, b) -> finishStretch(a, b, current().currentTool, viewModel) }
            }
            view.stretch = null
            view.drag = null
        },
        onDragCancel = {
            view.stretch = null
            viewModel.clearDragHints()
            view.drag = null
        },
    )
}

private fun PlannerViewModel.shapeLive(
    points: List<Vec2>,
    ofSite: Boolean,
) = if (ofSite) shapeSiteLive(points) else editSelectedZone { it.copy(points = points) }

private fun PointerInputScope.finishOutlineCorner(
    drag: PlanDrag.OutlineCorner,
    view: CanvasViewState,
    viewModel: PlannerViewModel,
) {
    val state = viewModel.uiState.value
    val ppm = state.project.pixelsPerMeter
    val points = (if (drag.ofSite) state.project.parcel.outline else state.selectedZone?.points) ?: return
    // Let go before it moved: nothing to finish.
    if (points.size != drag.base.size) return
    val tidied = OutlineOps.tidied(points, drag.index, (8f * density / ppm).coerceIn(0.05f, 0.5f))
    if (tidied != points) viewModel.shapeLive(tidied, drag.ofSite)
    if (!drag.ofSite) return viewModel.commitHistory()
    // The site may start further left or up now and be of another size; on the screen it stays where it is.
    val box = Polygons.boundsOf(tidied)
    val topLeft = Vec2(box.left, box.top).toOffsetPx(ppm, view.parcelOriginPx(canvasSize(), state.project))
    viewModel.finishSiteShape()
    view.panPx += topLeft - view.parcelOriginPx(canvasSize(), viewModel.uiState.value.project)
}

/** The corner of [points] under [start], or a new one when a side is taken by its middle. */
private fun PointerInputScope.outlineCornerAt(
    start: Offset,
    points: List<Vec2>,
    ofSite: Boolean,
    view: CanvasViewState,
    state: PlannerUiState,
): PlanDrag.OutlineCorner? {
    val origin = view.parcelOriginPx(canvasSize(), state.project)
    val ppm = state.project.pixelsPerMeter

    fun reach(p: Vec2) = (p.toOffsetPx(ppm, origin) - start).getDistance()
    val corner = points.indices.minBy { reach(points[it]) }
    if (reach(points[corner]) <= HANDLE_REACH_DP * density) return PlanDrag.OutlineCorner(points, corner, ofSite)
    val middles = OutlineOps.middles(points)
    val side =
        points.indices
            .filter { GeometryEngine.distance(points[it], points[(it + 1) % points.size]) * ppm >= MIN_SIDE_FOR_HANDLE_DP * density }
            .minByOrNull { reach(middles[it]) }
            ?.takeIf { reach(middles[it]) <= HANDLE_REACH_DP * density } ?: return null
    return PlanDrag.OutlineCorner(OutlineOps.withCorner(points, side), side + 1, ofSite)
}

private const val HANDLE_REACH_DP = 24f

private fun finishStretch(
    a: Vec2,
    b: Vec2,
    tool: PlannerToolMode,
    viewModel: PlannerViewModel,
) = when (tool) {
    PlannerToolMode.Measure -> viewModel.setMeasurement(a, b)
    PlannerToolMode.BlockZone -> viewModel.addBlockZone(a, b)
    else -> viewModel.selectInFrame(a, b)
}

/**
 * What a drag from [start] takes hold of. Only what a tap selected before can be moved; everything else pans the map,
 * so looking around a dense camp never shifts a tent.
 */
private fun PointerInputScope.dragAt(
    start: Offset,
    view: CanvasViewState,
    state: PlannerUiState,
    shiftPressed: Boolean,
): PlanDrag {
    val startMeters = metersAt(start, view, state)
    val exactHit = hitAssetAtMeters(startMeters, state, 0f)
    when (state.currentTool) {
        PlannerToolMode.PlaceTent -> return PlanDrag.Map
        PlannerToolMode.Measure, PlannerToolMode.BlockZone -> return PlanDrag.Stretch
        PlannerToolMode.SiteShape -> return outlineCornerAt(start, state.project.parcel.outline, true, view, state) ?: PlanDrag.Map
        PlannerToolMode.MultiSelect -> return if (exactHit?.id in state.selectedAssetIds) PlanDrag.Assets else PlanDrag.Stretch
        PlannerToolMode.Select -> Unit
    }
    ropeHandleAt(start, view, state)?.let { return PlanDrag.Rope(it) }
    state.selectedZone?.let { zone ->
        if (zone.freeForm) outlineCornerAt(start, zone.points, false, view, state)?.let { return it }
        val origin = view.parcelOriginPx(canvasSize(), state.project)
        val corners = ZoneOps.corners(zone).map { (it.toOffsetPx(state.project.pixelsPerMeter, origin) - start).getDistance() }
        val nearest = corners.indices.minByOrNull { corners[it] }
        if (nearest != null && corners[nearest] <= HANDLE_REACH_DP * density) return PlanDrag.ZoneCorner(nearest)
        if (exactHit == null && ZoneOps.zoneAt(listOf(zone), startMeters) != null) return PlanDrag.Zone
    }
    val hit = exactHit ?: hitAssetAtMeters(startMeters, state, grabSlopPx(state))
    return when {
        hit != null && hit in heldAssets(state) -> PlanDrag.Assets
        shiftPressed -> PlanDrag.Stretch
        else -> PlanDrag.Map
    }
}

/** The selected tents and the rest of their groups, which look selected and move along. */
private fun heldAssets(state: PlannerUiState): List<PlacedAsset> {
    val groups = state.selectedAssets.mapNotNull { it.groupId }.toSet()
    return state.project.assets.filter { it.id in state.selectedAssetIds || it.groupId in groups }
}

/** Around a selected tent that is small on the screen, so that a finger still gets hold of it; none around a big one. */
private fun PointerInputScope.grabSlopPx(state: PlannerUiState): Float {
    val presetsById = state.presets.associateBy { it.id }
    val smallest =
        heldAssets(state)
            .mapNotNull { asset -> presetsById[asset.presetId] }
            .minOfOrNull { minOf(it.widthMeters, it.heightMeters) } ?: return 0f
    return (24f * density - smallest * state.project.pixelsPerMeter / 2f).coerceAtLeast(0f)
}

/** Handle of the selected rope under [start], unless the finger means the tent itself. */
private fun PointerInputScope.ropeHandleAt(
    start: Offset,
    view: CanvasViewState,
    state: PlannerUiState,
): RopeHandleHit? {
    val selected = state.project.assets.firstOrNull { it.id in state.selectedAssetIds } ?: return null
    if (!selected.showRopes || state.presets.none { it.id == selected.presetId }) return null
    val ropeIndex = state.selectedRopeIndex ?: return null
    val ppm = state.project.pixelsPerMeter
    val origin = view.parcelOriginPx(canvasSize(), state.project)
    val handles =
        ropeHandleHits(selected, ppm, origin, state.hiddenRopeIndices[selected.id].orEmpty()).filter { it.ropeIndex == ropeIndex }
    // Zoomed out the handles reach the middle of the tent; there the finger means the tent.
    val toCenter = (GeometryEngine.metersToOffset(selected.position, ppm) + origin - start).getDistance()
    return pickRopeHandleHit(handles.filter { (it.pointPx - start).getDistance() < toCenter }, start, ROPE_HANDLE_REACH_DP * density)
}

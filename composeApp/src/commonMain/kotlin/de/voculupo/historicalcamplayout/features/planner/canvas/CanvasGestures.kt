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
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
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

    /** Two fingers down: rotate/pinch owns the touch, one-finger drags must not also move things. */
    var multiTouchActive by mutableStateOf(false)

    /** detectDragGestures starts after the touch slop; moves are measured from here so the tent stays under the finger. */
    var fingerDownPx by mutableStateOf<Offset?>(null)

    /** The canvas in root coordinates, for preset drops. */
    var rootRect by mutableStateOf(Rect.Zero)

    /** Moves the resting centre, e.g. right of panels that float over the left side of the plan. */
    var centerShiftPx by mutableStateOf(Offset.Zero)

    fun parcelOriginPx(
        canvasSize: Size,
        project: PlannerProject,
    ): Offset = centeredParcelOriginPx(canvasSize, parcelSizePx(project)) + centerShiftPx + panPx
}

private fun PointerInputScope.canvasSize() = Size(size.width.toFloat(), size.height.toFloat())

private fun PointerInputScope.metersAt(
    point: Offset,
    view: CanvasViewState,
    state: PlannerUiState,
): Vec2 = GeometryEngine.offsetToMeters(point - view.parcelOriginPx(canvasSize(), state.project), state.project.pixelsPerMeter)

/** Rope handles grow with the zoom, like they are drawn. */
private fun PointerInputScope.ropeUiScalePx(state: PlannerUiState) = (state.project.pixelsPerMeter / 50f).coerceIn(1f, 2.4f) * density

private fun PointerInputScope.touchAssetSlopPx() = 36f * density

/** Two fingers: on the selected tent they rotate it, anywhere else they pinch-zoom and pan the map. Never both at once. */
internal suspend fun PointerInputScope.detectTwoFingerGestures(
    view: CanvasViewState,
    current: () -> PlannerUiState,
    viewModel: PlannerViewModel,
) = awaitPointerEventScope {
    var prevDistance: Float? = null
    var prevCentroid: Offset? = null
    var prevAngleDeg: Float? = null
    // Decided when the second finger lands.
    var rotateMode = false
    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        if (pressed.size == 1 && pressed[0].changedToDownIgnoreConsumed()) view.fingerDownPx = pressed[0].position
        if (pressed.size < 2) {
            if (view.multiTouchActive && rotateMode) viewModel.finishInteractionWithGridSnap()
            view.multiTouchActive = false
            rotateMode = false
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
        if (!view.multiTouchActive) {
            val origin = view.parcelOriginPx(canvasSize, live.project)
            rotateMode = live.currentTool == PlannerToolMode.Select &&
                listOf(p1, p2, centroid).any { point ->
                    val meters = GeometryEngine.offsetToMeters(point - origin, live.project.pixelsPerMeter)
                    hitAssetAtMeters(meters, live, touchAssetSlopPx())?.let { it.id in live.selectedAssetIds } == true
                }
        }
        view.multiTouchActive = true

        val distance = (p1 - p2).getDistance().coerceAtLeast(0.001f)
        val angleDeg = GeometryEngine.radToDeg(atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble()))
        val lastDistance = prevDistance
        val lastCentroid = prevCentroid
        val lastAngleDeg = prevAngleDeg
        if (lastDistance != null && lastCentroid != null && lastAngleDeg != null) {
            if (rotateMode) {
                val delta = ((angleDeg - lastAngleDeg + 540f) % 360f) - 180f
                if (abs(delta) > 0.05f) viewModel.rotateSelected(delta)
            } else {
                pinchZoomAndPan(view, live, canvasSize, centroid, centroid - lastCentroid, distance / lastDistance, viewModel)
            }
            event.changes.forEach { it.consume() }
        }
        prevDistance = distance
        prevCentroid = centroid
        prevAngleDeg = angleDeg
    }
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
    val newPpm = (oldPpm * zoom).coerceIn(PlannerDomainOps.MIN_PIXELS_PER_METER, PlannerDomainOps.MAX_PIXELS_PER_METER)
    val oldParcelSize = Size(parcel.widthMeters * oldPpm, parcel.heightMeters * oldPpm)
    val oldOrigin = centeredParcelOriginPx(canvasSize, oldParcelSize) + view.centerShiftPx + view.panPx
    val worldAtCentroid = GeometryEngine.offsetToMeters(centroid - oldOrigin, oldPpm)
    val newParcelSize = Size(parcel.widthMeters * newPpm, parcel.heightMeters * newPpm)
    val anchoredPan =
        centroid - GeometryEngine.metersToOffset(worldAtCentroid, newPpm) - centeredParcelOriginPx(canvasSize, newParcelSize) -
            view.centerShiftPx
    view.panPx = clampCanvasPan(anchoredPan + pan, canvasSize, newParcelSize)
    if (abs(zoom - 1f) > 0.001f) {
        view.pinchZoomPpm = newPpm
        if (abs(newPpm - view.lastCommittedZoomPpm) > 0.08f) {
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
) = detectTapGestures(
    onTap = { tap ->
        if (suppressTap()) return@detectTapGestures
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

            PlannerToolMode.Select -> {
                val ropeIndex = tappedRope(tap, view, state)
                if (ropeIndex != null) return@detectTapGestures viewModel.selectRopeIndex(ropeIndex)
                val hit = hitAssetAtMeters(tapMeters, state, touchAssetSlopPx())
                if (shiftPressed()) viewModel.toggleSelection(hit?.id) else viewModel.setSelection(setOfNotNull(hit?.id))
            }
        }
    },
    onDoubleTap = { tap ->
        val state = current()
        if (state.currentTool == PlannerToolMode.Select) {
            viewModel.toggleSelection(hitAssetAtMeters(metersAt(tap, view, state), state, touchAssetSlopPx())?.id)
        }
    },
)

/** Rope of the selected tent under [tap]: its handles first, then anywhere along the line. */
private fun PointerInputScope.tappedRope(
    tap: Offset,
    view: CanvasViewState,
    state: PlannerUiState,
): Int? {
    val selected = state.project.assets.firstOrNull { it.id in state.selectedAssetIds } ?: return null
    if (state.presets.none { it.id == selected.presetId }) return null
    val origin = view.parcelOriginPx(canvasSize(), state.project)
    val ppm = state.project.pixelsPerMeter
    // Tap selection is more forgiving than a drag grab, otherwise near-misses clear the selection on desktop.
    val guardRadius = 40f * ropeUiScalePx(state)
    val handles = ropeHandleHits(selected, ppm, origin, state.hiddenRopeIndices[selected.id].orEmpty())
    return pickRopeHandleHit(handles, tap, guardRadius)?.ropeIndex
        ?: pickRopeByLineHit(selected, tap, ppm, origin, guardRadius.coerceAtLeast(30f))
}

/** One-finger drags in the select tool: a rope handle, the selection (with its groups), or else the map. */
internal suspend fun PointerInputScope.detectCanvasDrags(
    view: CanvasViewState,
    current: () -> PlannerUiState,
    viewModel: PlannerViewModel,
) {
    var ropeDrag: RopeHandleHit? = null
    var assetDrag = false
    var mapPan = false
    var lastDragPx = Offset.Zero

    fun reset() {
        ropeDrag = null
        assetDrag = false
        mapPan = false
    }
    detectDragGestures(
        onDragStart = { slopPosition ->
            val state = current()
            if (state.currentTool != PlannerToolMode.Select || view.multiTouchActive) return@detectDragGestures
            val start = view.fingerDownPx ?: slopPosition
            lastDragPx = start
            reset()
            val selected = state.project.assets.firstOrNull { it.id in state.selectedAssetIds }
            if (selected != null && state.presets.any { it.id == selected.presetId }) {
                val origin = view.parcelOriginPx(canvasSize(), state.project)
                val handles = ropeHandleHits(selected, state.project.pixelsPerMeter, origin, state.hiddenRopeIndices[selected.id].orEmpty())
                // Zoomed out the handles reach the middle of the tent; there the finger means the tent.
                val toCenter =
                    (
                        GeometryEngine.metersToOffset(
                            selected.position,
                            state.project.pixelsPerMeter,
                        ) + origin - start
                    ).getDistance()
                val closer = handles.filter { (it.pointPx - start).getDistance() < toCenter }
                ropeDrag = pickRopeHandleHit(closer, start, 28f * ropeUiScalePx(state))
                ropeDrag?.let { return@detectDragGestures viewModel.selectRopeIndex(it.ropeIndex) }
            }
            // Grab slop only around the selection; in a dense camp it would otherwise turn every pan into a move.
            val startMeters = metersAt(start, view, state)
            val hit =
                hitAssetAtMeters(startMeters, state, 0f)
                    ?: hitAssetAtMeters(startMeters, state, touchAssetSlopPx())?.takeIf { it.id in state.selectedAssetIds }
            if (hit != null) {
                if (hit.id !in state.selectedAssetIds) viewModel.setSelection(setOf(hit.id))
                assetDrag = true
            } else {
                mapPan = true
            }
        },
        onDrag = { change, dragAmount ->
            val state = current()
            if (view.multiTouchActive || state.currentTool != PlannerToolMode.Select) return@detectDragGestures
            val rope = ropeDrag
            when {
                rope != null -> {
                    val meters = metersAt(change.position, view, state)
                    if (rope.part == RopeDragPart.Stake) {
                        viewModel.updateRopeStakeWorld(rope.ropeIndex, meters)
                    } else {
                        viewModel.updateRopeAnchorWorld(rope.ropeIndex, meters)
                    }
                }

                assetDrag -> {
                    viewModel.dragSelection(GeometryEngine.offsetToMeters(change.position - lastDragPx, state.project.pixelsPerMeter))
                    lastDragPx = change.position
                }

                mapPan -> {
                    view.panPx = clampCanvasPan(view.panPx + dragAmount, canvasSize(), parcelSizePx(state.project))
                }

                else -> {
                    return@detectDragGestures
                }
            }
            change.consume()
        },
        onDragEnd = {
            // A map pan must not snap or commit the selection.
            val movedSomething = assetDrag || ropeDrag != null
            reset()
            if (movedSomething) viewModel.finishInteractionWithGridSnap()
        },
        onDragCancel = ::reset,
    )
}

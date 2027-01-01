package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.animation.core.animate
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.zoomIn
import de.voculupo.historicalcamplayout.features.planner.state.zoomOut
import de.voculupo.historicalcamplayout.platform.platformScrollZoom
import de.voculupo.historicalcamplayout.rememberPresetNames
import de.voculupo.historicalcamplayout.rememberTentNames
import kotlinx.coroutines.flow.first
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.people_of
import lagerplaner.composeapp.generated.resources.tent_empty
import org.jetbrains.compose.resources.stringResource

/** The plan: draws the camp and turns taps, drags, pinches and preset drops into view model calls. */
@Composable
internal fun PlannerCanvas(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    presetDrag: PresetDrag,
    shiftPressed: Boolean,
    modifier: Modifier = Modifier,
    /** What panels cover on either side; the plan rests in the middle of what is left. */
    leftInset: Dp = 0.dp,
    rightInset: Dp = 0.dp,
    /** Width of the panel that opens on the right with a selection. */
    selectionPanel: Dp = 0.dp,
    onPress: () -> Unit = {},
    /** A tap, drag or pinch on the plan is over and has had its effect, so the plan may move now. */
    onTouchEnd: () -> Unit = {},
) {
    val presetsById = remember(state.presets) { state.presets.associateBy { it.id } }
    val presetNames = rememberPresetNames(state.presets)
    val tentNames = rememberTentNames(state.project, state.presets)
    val occupancy = occupancyOf(state)
    val grassBrush = remember { newGrassBrush() }
    val planText = rememberPlanText()
    val backdrop = rememberBackdrop()
    val visitorSide = state.project.visitorSide
    val scenerySeed = LocalScenerySeed.current ?: state.project.id
    val landmarks = remember(state.project.name, state.project.place) { landmarksFor(state.project.name, state.project.place) }
    val scenery =
        // The corners don't count: the surroundings begin where width and depth end.
        remember(scenerySeed, state.project.parcel.copy(corners = emptyList()), landmarks, visitorSide) {
            sceneryFor(scenerySeed, state.project.parcel, landmarks, visitorSide)
        }
    val view = remember { CanvasViewState(state.project.pixelsPerMeter) }
    // While a finger drags something the paths stay as they are: finding them for every step is too slow on phones.
    val walked = remember { arrayOf(state.project) }
    if (!view.pressed || walked[0].id != state.project.id) walked[0] = state.project
    val paths =
        walked[0].let { camp ->
            remember(camp.visitorSide, camp.assets, camp.blockZones, camp.parcel, presetsById) { campPaths(camp, presetsById) }
        }
    val density = LocalDensity.current
    val leftPx = with(density) { leftInset.toPx() }
    val rightPx = with(density) { rightInset.toPx() }
    val selectionPanelPx = with(density) { selectionPanel.toPx() }
    SideEffect { view.centerShiftPx = Offset((leftPx - rightPx) / 2f, 0f) }
    val currentOnTouchEnd by rememberUpdatedState(onTouchEnd)
    val currentOnPress by rememberUpdatedState(onPress)
    // Gesture coroutines outlive recompositions; they read everything through these so hit tests use the current plan and zoom.
    val currentState by rememberUpdatedState(state)
    val currentShiftPressed by rememberUpdatedState(shiftPressed)
    val currentSuppressTap by rememberUpdatedState(presetDrag.suppressTap)

    // New parcel (auto setup, import, reset): re-centre instead of keeping a pan that may point at empty grass.
    // While its corners are dragged the site stays where it is under the finger.
    LaunchedEffect(state.project.parcel) {
        if (currentState.currentTool != PlannerToolMode.SiteShape) view.panPx = Offset.Zero
    }
    // Another camp, a smaller site or a larger window: a plan that is now too small comes closer.
    val farthest = { farthestZoom(state.project.parcel, view.rootRect.size, leftPx + rightPx, (leftPx - rightPx) / 2f) }
    LaunchedEffect(state.project.parcel, view.rootRect.size, leftPx, rightPx) {
        if (!view.rootRect.isEmpty) viewModel.setMinZoom(farthest())
    }
    LaunchedEffect(state.project.id, state.project.parcel, view.rootRect.size) {
        if (view.rootRect.isEmpty || currentState.currentTool == PlannerToolMode.SiteShape) return@LaunchedEffect
        if (viewModel.uiState.value.project.pixelsPerMeter < farthest()) viewModel.setZoomLive(farthest())
    }
    // A site wider or taller than the screen (phones, auto setup) zooms out once so all of it is in view.
    LaunchedEffect(state.project.parcel, view.rootRect.isEmpty) {
        if (view.rootRect.isEmpty || currentState.currentTool == PlannerToolMode.SiteShape) return@LaunchedEffect
        val fit = fittingZoom(state.project.parcel, view.rootRect.size, leftPx + rightPx)
        if (fit < state.project.pixelsPerMeter) viewModel.setZoomLive(fit)
    }
    // Requests from before this canvas was there are done with.
    var handledFits by remember { mutableIntStateOf(state.fitRequests) }
    LaunchedEffect(state.fitRequests) {
        if (state.fitRequests == handledFits || view.rootRect.isEmpty) return@LaunchedEffect
        handledFits = state.fitRequests
        view.panPx = Offset.Zero
        viewModel.setZoomLive(fittingZoom(state.project.parcel, view.rootRect.size, leftPx + rightPx))
    }
    // What was just selected must not end up under the panel that opens for it.
    LaunchedEffect(state.selectedAssetIds, state.selectedZone?.id, view.rootRect.isEmpty) {
        if (selectionPanelPx == 0f || view.rootRect.isEmpty) return@LaunchedEffect
        snapshotFlow { view.pressed }.first { !it }
        // Not the composed state: the zoom may just have been fitted above.
        val live = viewModel.uiState.value
        val box = selectionBounds(live) ?: return@LaunchedEffect
        val canvasSize = view.rootRect.size
        val origin = view.parcelOriginPx(canvasSize, live.project)
        val ppm = live.project.pixelsPerMeter
        val limit = canvasSize.width - selectionPanelPx - with(density) { 24.dp.toPx() }
        // Never further than the left panels allow, for selections wider than the gap between them.
        val hidden = minOf(origin.x + box.right * ppm - limit, origin.x + box.left * ppm - leftPx)
        if (hidden <= 0f) return@LaunchedEffect
        val from = view.panPx
        animate(0f, hidden) { moved, _ ->
            view.panPx = view.clampedPan(from - Offset(moved, 0f), canvasSize, live.project)
        }
    }
    // Zoomed out or in a larger window, the pan may point beyond the surroundings.
    LaunchedEffect(state.project.pixelsPerMeter, view.rootRect.size) {
        if (view.rootRect.isEmpty || currentState.currentTool == PlannerToolMode.SiteShape) return@LaunchedEffect
        view.panPx = view.clampedPan(view.panPx, view.rootRect.size, viewModel.uiState.value.project)
    }
    // Zoom changed elsewhere (buttons, wheel): the pinch continues from there.
    LaunchedEffect(state.project.pixelsPerMeter) {
        // Not the composed state: a running pinch may be ahead of it.
        val live = viewModel.uiState.value.project.pixelsPerMeter
        if (live != view.lastCommittedZoomPpm) {
            view.pinchZoomPpm = live
            view.lastCommittedZoomPpm = live
        }
    }
    LaunchedEffect(presetDrag.drop, view.rootRect, state.project.parcel, state.project.pixelsPerMeter) {
        val request = presetDrag.drop ?: return@LaunchedEffect
        if (view.rootRect.contains(request.rootPosition)) {
            val local = request.rootPosition - view.rootRect.topLeft
            val origin = view.parcelOriginPx(view.rootRect.size, state.project)
            viewModel.placePresetAt(request.presetId, GeometryEngine.offsetToMeters(local - origin, state.project.pixelsPerMeter))
        }
        presetDrag.dropHandled()
    }

    Box(modifier = modifier.clipToBounds()) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .testTag(PLANNER_CANVAS_TAG)
                    .onGloballyPositioned { coords ->
                        val p = coords.positionInRoot()
                        view.rootRect = Rect(p.x, p.y, p.x + coords.size.width, p.y + coords.size.height)
                    }.background(Color(0xFFE9DCBF))
                    .platformScrollZoom(onZoomIn = viewModel::zoomIn, onZoomOut = viewModel::zoomOut)
                    .pointerInput(
                        Unit,
                    ) { detectTwoFingerGestures(view, { currentState }, viewModel, { currentOnPress() }, { currentOnTouchEnd() }) }
                    .pointerInput(Unit) {
                        detectCanvasTaps(
                            view,
                            { currentState },
                            viewModel,
                            { currentShiftPressed },
                            { currentSuppressTap },
                        ) { currentOnTouchEnd() }
                    }.pointerInput(Unit) { detectCanvasDrags(view, { currentState }, viewModel) { currentShiftPressed } },
        ) {
            val origin = view.parcelOriginPx(Size(size.width, size.height), state.project)
            drawCampPlan(
                project = state.project,
                presetsById = presetsById,
                presetNames = presetNames,
                hiddenRopeIndices = state.hiddenRopeIndices,
                origin = origin,
                grassBrush = grassBrush,
                planText = planText,
                selectedAssetIds = state.selectedAssetIds,
                selectedRopeIndex = state.selectedRopeIndex,
                hardCollisionAssetIds = state.hardCollisionAssetIds,
                warningAssetIds = state.warningAssetIds,
                showNames = state.showNames,
                scenery = scenery,
                paths = paths,
                backdrop = backdrop,
                tentNames = tentNames,
                occupancy = occupancy,
            )
            val ppm = state.project.pixelsPerMeter
            state.selectedZone?.let { drawZoneSelection(it, ppm, origin, planText) }
            if (state.currentTool == PlannerToolMode.SiteShape) drawOutlineHandles(state.project.parcel.outline, ppm, origin, planText)
            state.dragHints?.let { drawDragHints(it, state.project, origin, planText) }
            drawMeasurement(state.project.pixelsPerMeter, state.measurementStart, state.measurementEnd, origin, planText)
            state.pendingBlockZoneStart?.let { drawCircle(ZONE_INK, radius = 6f, center = it.toOffsetPx(ppm, origin)) }
            if (state.measurementEnd == null) {
                state.measurementStart?.let { drawCircle(MEASURE_INK, radius = 5f, center = it.toOffsetPx(ppm, origin)) }
            }
            // Being dragged out, or the first corner clicked and the mouse on its way to the second.
            val tapped = state.pendingBlockZoneStart ?: state.measurementStart.takeIf { state.measurementEnd == null }
            val stretch =
                view.stretch ?: tapped?.let { start ->
                    view.hoverPx?.let { start to GeometryEngine.offsetToMeters(it - origin, ppm) }
                }
            stretch?.let { (a, b) ->
                when (state.currentTool) {
                    PlannerToolMode.Measure -> drawMeasurement(ppm, a, b, origin, planText)
                    PlannerToolMode.BlockZone -> drawZonePreview(a, b, ppm, origin, planText)
                    else -> drawSelectionFrame(a, b, ppm, origin)
                }
            }
        }
    }
}

/** Empty unless the plan shows who sleeps where. */
@Composable
private fun occupancyOf(state: PlannerUiState): Map<String, Occupancy> {
    val view = state.nightView ?: return emptyMap()
    val camp = state.project
    return CampPeople.tents(camp, state.presets).associate { (_, asset, preset) ->
        val places = CampPeople.placesIn(asset, preset)
        val sleepers = if (view.night == null) CampPeople.peak(camp, asset.id) else CampPeople.sleepers(camp, asset.id, view.night).size
        val text =
            if (sleepers == 0) stringResource(Res.string.tent_empty) else stringResource(Res.string.people_of, sleepers, places)
        asset.id to Occupancy(text, isUsed = sleepers > 0, isOverfull = sleepers > places)
    }
}

/** The box around the selected tents or zone, in metres. */
private fun selectionBounds(state: PlannerUiState): Rect? {
    val presetsById = state.presets.associateBy { it.id }
    val points =
        state.selectedZone?.points
            ?: state.selectedAssets.flatMap { asset ->
                presetsById[asset.presetId]?.let { GeometryEngine.assetWorldOutline(asset, it) }.orEmpty()
            }
    return if (points.isEmpty()) null else Polygons.boundsOf(points)
}

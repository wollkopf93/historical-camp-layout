package de.voculupo.historicalcamplayout.features.planner.canvas

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.platform.platformScrollZoom
import de.voculupo.historicalcamplayout.rememberPresetNames
import kotlin.math.abs

/** The plan: draws the camp and turns taps, drags, pinches and preset drops into view model calls. */
@Composable
internal fun PlannerCanvas(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    presetDrag: PresetDrag,
    shiftPressed: Boolean,
    modifier: Modifier = Modifier,
    /** Horizontal shift of the plan's resting centre, for panels floating over one side. */
    centerShift: Dp = 0.dp,
) {
    val presetsById = remember(state.presets) { state.presets.associateBy { it.id } }
    val presetNames = rememberPresetNames(state.presets)
    val grassBrush = remember { ShaderBrush(ImageShader(grassTexture(), TileMode.Repeated, TileMode.Repeated)) }
    val textMeasurer = rememberTextMeasurer()
    val view = remember { CanvasViewState(state.project.pixelsPerMeter) }
    val centerShiftPx = with(LocalDensity.current) { centerShift.toPx() }
    SideEffect { view.centerShiftPx = Offset(centerShiftPx, 0f) }
    // Gesture coroutines outlive recompositions; they read everything through these so hit tests use the current plan and zoom.
    val currentState by rememberUpdatedState(state)
    val currentShiftPressed by rememberUpdatedState(shiftPressed)
    val currentSuppressTap by rememberUpdatedState(presetDrag.suppressTap)

    // New parcel (auto setup, import, reset): re-centre instead of keeping a pan that may point at empty grass.
    LaunchedEffect(state.project.parcel) { view.panPx = Offset.Zero }
    // A site wider or taller than the screen (phones, auto setup) zooms out once so all of it is in view.
    LaunchedEffect(state.project.parcel, view.rootRect.isEmpty) {
        if (view.rootRect.isEmpty) return@LaunchedEffect
        val parcel = parcelSizePx(state.project)
        val freeWidth = view.rootRect.width - 2f * view.centerShiftPx.x
        val fit = minOf(freeWidth / parcel.width, view.rootRect.height / parcel.height) * FIT_MARGIN
        if (fit < 1f) viewModel.setZoomLive(state.project.pixelsPerMeter * fit)
    }
    // Zoom changed elsewhere (buttons, wheel): the pinch continues from there.
    LaunchedEffect(state.project.pixelsPerMeter) {
        if (abs(view.pinchZoomPpm - state.project.pixelsPerMeter) > 1f) {
            view.pinchZoomPpm = state.project.pixelsPerMeter
            view.lastCommittedZoomPpm = state.project.pixelsPerMeter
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
                    .pointerInput(Unit) { detectTwoFingerGestures(view, { currentState }, viewModel) }
                    .pointerInput(Unit) {
                        detectCanvasTaps(view, { currentState }, viewModel, { currentShiftPressed }, { currentSuppressTap })
                    }.pointerInput(Unit) { detectCanvasDrags(view, { currentState }, viewModel) },
        ) {
            val origin = view.parcelOriginPx(Size(size.width, size.height), state.project)
            drawCampPlan(
                project = state.project,
                presetsById = presetsById,
                presetNames = presetNames,
                hiddenRopeIndices = state.hiddenRopeIndices,
                origin = origin,
                grassBrush = grassBrush,
                textMeasurer = textMeasurer,
                selectedAssetIds = state.selectedAssetIds,
                selectedRopeIndex = state.selectedRopeIndex,
                hardCollisionAssetIds = state.hardCollisionAssetIds,
                warningAssetIds = state.warningAssetIds,
                showNames = state.showNames,
            )
            drawMeasurement(state.project.pixelsPerMeter, state.measurementStart, state.measurementEnd, origin, textMeasurer)
            state.pendingBlockZoneStart?.let { start ->
                drawCircle(color = Color(0xFFAA3333), radius = 6f, center = start.toOffsetPx(state.project.pixelsPerMeter, origin))
            }
        }
    }
}

/** Share of the screen a zoomed-to-fit site takes, leaving room for the dimension labels. */
private const val FIT_MARGIN = 0.88f

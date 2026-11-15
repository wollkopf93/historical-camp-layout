package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.inventory.InventoryPane
import de.voculupo.historicalcamplayout.features.planner.canvas.PlannerCanvas
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.properties.PropertiesPane
import de.voculupo.historicalcamplayout.rememberWarningTexts
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.auto_setup_short
import lagerplaner.composeapp.generated.resources.ic_auto_setup
import lagerplaner.composeapp.generated.resources.ic_block
import lagerplaner.composeapp.generated.resources.ic_measure
import lagerplaner.composeapp.generated.resources.ic_select
import lagerplaner.composeapp.generated.resources.spacing_title
import lagerplaner.composeapp.generated.resources.tool_block_zone
import lagerplaner.composeapp.generated.resources.tool_measure
import lagerplaner.composeapp.generated.resources.tool_select
import lagerplaner.composeapp.generated.resources.zoom_in
import lagerplaner.composeapp.generated.resources.zoom_out
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** Desktop and tablets: inventory, canvas and properties side by side, tools in a floating top bar. */
@Composable
internal fun ExpandedLayout(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    presetDrag: PresetDrag,
    actions: ShellActions,
    shiftPressed: Boolean,
    darkThemeEnabled: Boolean,
) {
    var leftPaneWidthDp by remember { mutableFloatStateOf(340f) }
    var showWarningsPanel by remember { mutableStateOf(true) }
    val density = LocalDensity.current
    Box(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            InventoryPane(
                modifier = Modifier.width(leftPaneWidthDp.dp),
                state = state,
                onPresetSelect = viewModel::selectPreset,
                onPresetDragStart = presetDrag::start,
                onPresetDrag = presetDrag::move,
                onPresetDragEnd = presetDrag::end,
                onPresetDragCancel = presetDrag::cancel,
            )
            // Drag handle that resizes the inventory.
            Box(
                modifier =
                    Modifier
                        .width(8.dp)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { _, dragAmount ->
                                val dragDp = with(density) { dragAmount.toDp().value }
                                leftPaneWidthDp = (leftPaneWidthDp + dragDp).coerceIn(280f, 520f)
                            }
                        },
            )
            PlannerCanvas(
                modifier = Modifier.weight(1f),
                state = state,
                viewModel = viewModel,
                presetDrag = presetDrag,
                shiftPressed = shiftPressed,
            )
            PropertiesPane(
                state = state,
                viewModel = viewModel,
                onEditPreset = actions.onEditPreset,
                onExportPng = actions.onExportPng,
                showFileActions = false,
            )
        }

        Box(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            FloatingBar {
                UndoRedoButtons(state, viewModel)
                BarDivider()
                ToolButton(Res.drawable.ic_select, Res.string.tool_select, state.currentTool == PlannerToolMode.Select) {
                    viewModel.setTool(PlannerToolMode.Select)
                }
                ToolButton(Res.drawable.ic_measure, Res.string.tool_measure, state.currentTool == PlannerToolMode.Measure) {
                    viewModel.setTool(PlannerToolMode.Measure)
                }
                ToolButton(Res.drawable.ic_block, Res.string.tool_block_zone, state.currentTool == PlannerToolMode.BlockZone) {
                    viewModel.setTool(PlannerToolMode.BlockZone)
                }
                BarDivider()
                val zoomOut = stringResource(Res.string.zoom_out)
                val zoomIn = stringResource(Res.string.zoom_in)
                IconButton(onClick = viewModel::zoomOut, modifier = Modifier.semantics { contentDescription = zoomOut }) { Text("−") }
                TextButton(onClick = viewModel::resetZoom) { Text("${(state.project.pixelsPerMeter / 50f * 100f).roundToInt()} %") }
                IconButton(onClick = viewModel::zoomIn, modifier = Modifier.semantics { contentDescription = zoomIn }) { Text("+") }
                BarDivider()
                FilledTonalButton(onClick = actions.onOpenAutoSetup, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Icon(painterResource(Res.drawable.ic_auto_setup), null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.auto_setup_short))
                }
                TextButton(onClick = actions.onOpenSpacing) { Text(stringResource(Res.string.spacing_title)) }
                FileMenu(viewModel, actions.onExportPng)
                if (state.warnings.isNotEmpty()) {
                    WarningsButton(count = state.warnings.size, onClick = { showWarningsPanel = !showWarningsPanel })
                }
                ThemeToggleButton(darkThemeEnabled = darkThemeEnabled, onToggleTheme = actions.onToggleTheme)
            }
        }

        if (state.currentTool == PlannerToolMode.BlockZone) {
            BlockZoneHint(
                state = state,
                onClearZones = viewModel::clearBlockZones,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp),
            )
        }

        if (state.warnings.isNotEmpty() && showWarningsPanel) {
            WarningsCard(
                warnings = rememberWarningTexts(state),
                maxShown = 8,
                onClick = { showWarningsPanel = false },
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 56.dp)
                        .width(560.dp),
            )
        }
    }
}

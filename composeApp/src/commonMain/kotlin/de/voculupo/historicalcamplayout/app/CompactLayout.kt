package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.inventory.InventoryPane
import de.voculupo.historicalcamplayout.features.planner.canvas.PlannerCanvas
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.properties.PropertiesPane
import de.voculupo.historicalcamplayout.platform.PlatformBackHandler
import de.voculupo.historicalcamplayout.rememberWarningTexts
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.auto_setup_short
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.ic_auto_setup
import lagerplaner.composeapp.generated.resources.ic_close
import lagerplaner.composeapp.generated.resources.ic_more
import lagerplaner.composeapp.generated.resources.ic_select
import lagerplaner.composeapp.generated.resources.ic_settings
import lagerplaner.composeapp.generated.resources.ic_tent
import lagerplaner.composeapp.generated.resources.inventory
import lagerplaner.composeapp.generated.resources.more
import lagerplaner.composeapp.generated.resources.properties
import lagerplaner.composeapp.generated.resources.spacing_title
import lagerplaner.composeapp.generated.resources.toggle_theme
import lagerplaner.composeapp.generated.resources.tool_block_zone
import lagerplaner.composeapp.generated.resources.tool_measure
import lagerplaner.composeapp.generated.resources.tool_select
import lagerplaner.composeapp.generated.resources.zoom_reset
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private enum class CompactSheet { Inventory, Properties }

/** Phones: full-screen canvas, a bottom navigation, and inventory/properties as bottom sheets. */
@Composable
internal fun CompactLayout(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    presetDrag: PresetDrag,
    actions: ShellActions,
) {
    var sheet by remember { mutableStateOf<CompactSheet?>(null) }
    // Keeps the sheet's content visible while it slides out.
    var lastSheet by remember { mutableStateOf(CompactSheet.Inventory) }
    LaunchedEffect(sheet) { sheet?.let { lastSheet = it } }
    // While a preset is dragged out of the sheet, hide it (without disposing the gesture) so the whole plan is a drop target.
    var presetDragging by remember { mutableStateOf(false) }
    var showWarningsPanel by remember { mutableStateOf(false) }
    val hasSelection = state.selectedAssetIds.isNotEmpty()

    PlatformBackHandler(enabled = sheet != null || showWarningsPanel || hasSelection) {
        when {
            sheet != null -> sheet = null
            showWarningsPanel -> showWarningsPanel = false
            else -> viewModel.setSelection(emptySet())
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PlannerCanvas(
            modifier = Modifier.fillMaxSize(),
            state = state,
            viewModel = viewModel,
            presetDrag = presetDrag,
            shiftPressed = false,
        )

        Row(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            FloatingBar { UndoRedoButtons(state, viewModel) }
            FloatingBar {
                if (state.warnings.isNotEmpty()) {
                    WarningsButton(count = state.warnings.size, onClick = { showWarningsPanel = !showWarningsPanel })
                }
                IconButton(onClick = { sheet = if (sheet == CompactSheet.Properties) null else CompactSheet.Properties }) {
                    Icon(painterResource(Res.drawable.ic_settings), stringResource(Res.string.properties))
                }
            }
        }

        if (state.currentTool == PlannerToolMode.BlockZone && sheet == null) {
            BlockZoneHint(
                state = state,
                onClearZones = viewModel::clearBlockZones,
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 68.dp, start = 12.dp, end = 12.dp),
            )
        }

        AnimatedVisibility(
            visible = state.warnings.isNotEmpty() && showWarningsPanel && sheet == null,
            enter = fadeIn() + slideInVertically { -it / 4 },
            exit = fadeOut(),
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 68.dp, start = 12.dp, end = 12.dp)
                    .widthIn(max = 360.dp)
                    .zIndex(1f),
        ) {
            WarningsCard(warnings = rememberWarningTexts(state), maxShown = 6, onClick = { showWarningsPanel = false })
        }

        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AnimatedVisibility(
                visible = hasSelection && sheet == null,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
            ) {
                SelectionActionBar(state, viewModel, onEdit = { sheet = CompactSheet.Properties })
            }
            BottomNavigation(
                state = state,
                viewModel = viewModel,
                actions = actions,
                inventoryOpen = sheet == CompactSheet.Inventory,
                onToggleInventory = { sheet = if (sheet == CompactSheet.Inventory) null else CompactSheet.Inventory },
            )
        }

        // Scrim behind the sheet; a tap on it closes the sheet.
        AnimatedVisibility(
            visible = sheet != null && !presetDragging,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.zIndex(2f),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.32f))
                        .pointerInput(Unit) { detectTapGestures { sheet = null } },
            )
        }

        AnimatedVisibility(
            visible = sheet != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter).zIndex(3f),
        ) {
            val shownSheet = sheet ?: lastSheet
            BottomSheet(
                title = if (shownSheet == CompactSheet.Inventory) Res.string.inventory else Res.string.properties,
                hidden = presetDragging,
                onClose = { sheet = null },
            ) {
                if (shownSheet == CompactSheet.Inventory) {
                    InventoryPane(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        state = state,
                        onPresetSelect = { id ->
                            viewModel.selectPreset(id)
                            viewModel.setTool(PlannerToolMode.PlaceTent)
                            sheet = null
                        },
                        onPresetDragStart = { id, label, rootPosition ->
                            presetDragging = true
                            presetDrag.start(id, label, rootPosition)
                        },
                        onPresetDrag = presetDrag::move,
                        onPresetDragEnd = { id, rootPosition ->
                            presetDragging = false
                            sheet = null
                            presetDrag.end(id, rootPosition)
                        },
                        onPresetDragCancel = {
                            presetDragging = false
                            presetDrag.cancel()
                        },
                    )
                } else {
                    PropertiesPane(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        state = state,
                        viewModel = viewModel,
                        onEditPreset = actions.onEditPreset,
                        onExportPng = actions.onExportPng,
                        fillWidth = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomNavigation(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    actions: ShellActions,
    inventoryOpen: Boolean,
    onToggleInventory: () -> Unit,
) {
    Surface(
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.97f),
        shadowElevation = 6.dp,
    ) {
        NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp) {
            val toolActive = { tool: PlannerToolMode -> state.currentTool == tool && !inventoryOpen }
            NavigationBarItem(
                selected = toolActive(PlannerToolMode.Select),
                onClick = { viewModel.setTool(PlannerToolMode.Select) },
                icon = { Icon(painterResource(Res.drawable.ic_select), null) },
                label = { Text(stringResource(Res.string.tool_select)) },
            )
            NavigationBarItem(
                selected = inventoryOpen || toolActive(PlannerToolMode.PlaceTent),
                onClick = onToggleInventory,
                icon = { Icon(painterResource(Res.drawable.ic_tent), null) },
                label = { Text(stringResource(Res.string.inventory)) },
            )
            NavigationBarItem(
                selected = false,
                onClick = actions.onOpenAutoSetup,
                icon = { Icon(painterResource(Res.drawable.ic_auto_setup), null) },
                label = { Text(stringResource(Res.string.auto_setup_short)) },
            )
            MoreMenuItem(selected = toolActive(PlannerToolMode.Measure) || toolActive(PlannerToolMode.BlockZone), viewModel, actions)
        }
    }
}

/** Last navigation item: the tools and settings that don't fit in the bar. */
@Composable
private fun RowScope.MoreMenuItem(
    selected: Boolean,
    viewModel: PlannerViewModel,
    actions: ShellActions,
) {
    var open by remember { mutableStateOf(false) }
    NavigationBarItem(
        selected = selected,
        onClick = { open = true },
        icon = {
            Box {
                Icon(painterResource(Res.drawable.ic_more), null)
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    listOf(
                        Res.string.tool_measure to { viewModel.setTool(PlannerToolMode.Measure) },
                        Res.string.tool_block_zone to { viewModel.setTool(PlannerToolMode.BlockZone) },
                        Res.string.spacing_title to actions.onOpenSpacing,
                        Res.string.zoom_reset to viewModel::resetZoom,
                        Res.string.toggle_theme to actions.onToggleTheme,
                    ).forEach { (label, action) ->
                        MenuItem(label) {
                            open = false
                            action()
                        }
                    }
                }
            }
        },
        label = { Text(stringResource(Res.string.more)) },
    )
}

@Composable
private fun BottomSheet(
    title: StringResource,
    hidden: Boolean,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .graphicsLayer { alpha = if (hidden) 0f else 1f },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            // Drag handle look; the sheet closes via the scrim, the close button or back.
            Box(
                modifier =
                    Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 10.dp)
                        .size(width = 36.dp, height = 4.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onClose) {
                    Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.close))
                }
            }
            content()
        }
    }
}

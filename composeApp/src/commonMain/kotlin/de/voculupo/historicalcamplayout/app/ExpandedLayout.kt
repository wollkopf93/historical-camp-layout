package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.IssueKind
import de.voculupo.historicalcamplayout.NightView
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.inventory.InventoryPane
import de.voculupo.historicalcamplayout.features.planner.canvas.PlannerCanvas
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.startSiteShape
import de.voculupo.historicalcamplayout.features.planner.state.zoomIn
import de.voculupo.historicalcamplayout.features.planner.state.zoomOut
import de.voculupo.historicalcamplayout.features.properties.PropertiesPane
import de.voculupo.historicalcamplayout.features.properties.ZoneEditor
import de.voculupo.historicalcamplayout.rememberWarningTexts
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.application
import lagerplaner.composeapp.generated.resources.auto_setup_short
import lagerplaner.composeapp.generated.resources.camp_edit
import lagerplaner.composeapp.generated.resources.export_file
import lagerplaner.composeapp.generated.resources.export_png
import lagerplaner.composeapp.generated.resources.ic_application
import lagerplaner.composeapp.generated.resources.ic_auto_setup
import lagerplaner.composeapp.generated.resources.ic_block
import lagerplaner.composeapp.generated.resources.ic_download
import lagerplaner.composeapp.generated.resources.ic_edit
import lagerplaner.composeapp.generated.resources.ic_fit
import lagerplaner.composeapp.generated.resources.ic_image
import lagerplaner.composeapp.generated.resources.ic_info
import lagerplaner.composeapp.generated.resources.ic_measure
import lagerplaner.composeapp.generated.resources.ic_people
import lagerplaner.composeapp.generated.resources.ic_restart
import lagerplaner.composeapp.generated.resources.ic_select
import lagerplaner.composeapp.generated.resources.ic_select_multi
import lagerplaner.composeapp.generated.resources.ic_share
import lagerplaner.composeapp.generated.resources.ic_tent
import lagerplaner.composeapp.generated.resources.ic_upload
import lagerplaner.composeapp.generated.resources.import_file
import lagerplaner.composeapp.generated.resources.info_title
import lagerplaner.composeapp.generated.resources.inventory
import lagerplaner.composeapp.generated.resources.people
import lagerplaner.composeapp.generated.resources.reset_project
import lagerplaner.composeapp.generated.resources.share_file
import lagerplaner.composeapp.generated.resources.share_png
import lagerplaner.composeapp.generated.resources.spacing_title
import lagerplaner.composeapp.generated.resources.sync_share
import lagerplaner.composeapp.generated.resources.tool_area
import lagerplaner.composeapp.generated.resources.tool_measure
import lagerplaner.composeapp.generated.resources.tool_multi_select
import lagerplaner.composeapp.generated.resources.tool_select
import lagerplaner.composeapp.generated.resources.zoom_in
import lagerplaner.composeapp.generated.resources.zoom_out
import lagerplaner.composeapp.generated.resources.zoom_reset
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** What the rail and the tent list beside it cover on the left. */
private val LEFT_PANELS = 380.dp
private val PEOPLE_WIDTH = 400.dp
private val LEFT_PEOPLE = LEFT_PANELS - 288.dp + PEOPLE_WIDTH
private val LEFT_RAIL = 80.dp

/** What the properties cover on the right while something is selected. */
private val RIGHT_PANEL = 344.dp

/** From this width on the plan keeps clear of the properties even before they open, so nothing jumps. */
private val ROOMY_WINDOW = 1400.dp

/** What floats over the left and right side of the plan in a window of [windowWidth]. */
internal fun planInsets(
    windowWidth: Dp,
    tentsOpen: Boolean,
    peopleOpen: Boolean = false,
): Pair<Dp, Dp> =
    (
        if (peopleOpen) {
            LEFT_PEOPLE
        } else if (tentsOpen) {
            LEFT_PANELS
        } else {
            LEFT_RAIL
        }
    ) to (if (windowWidth >= ROOMY_WINDOW) RIGHT_PANEL else 0.dp)

/**
 * Desktop and tablets: the plan fills the window, everything else floats over it. A tool rail on the left opens the
 * tent list beside it, the selection's properties appear on the right only while something is selected.
 */
@Composable
internal fun ExpandedLayout(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    presetDrag: PresetDrag,
    actions: ShellActions,
    shiftPressed: Boolean,
    darkThemeEnabled: Boolean,
) {
    var tentsOpen by remember { mutableStateOf(true) }
    var peopleOpen by remember { mutableStateOf(false) }
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    // The plan shows who sleeps where as long as the list beside it does.
    val showPeople = { open: Boolean ->
        peopleOpen = open
        personId = null
        if (open) tentsOpen = false
        viewModel.campers.showNights(if (open) NightView() else null)
    }
    // Another camp starts without its nights on the plan.
    LaunchedEffect(state.project.id) { showPeople(false) }
    var showWarnings by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val deleteWithUndo = rememberDeleteWithUndo(viewModel, snackbar)

    // The first warning opens the list, so its colours get explained where they appear.
    val explainWarnings = state.showWarningLegend && state.warnings.isNotEmpty()
    LaunchedEffect(explainWarnings) { if (explainWarnings) showWarnings = true }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val (left, rightInset) = planInsets(maxWidth, tentsOpen && !state.viewOnly, peopleOpen)
        val leftInset by animateDpAsState(left)
        PlannerCanvas(
            modifier = Modifier.fillMaxSize(),
            state = state,
            viewModel = viewModel,
            presetDrag = presetDrag,
            shiftPressed = shiftPressed,
            leftInset = leftInset,
            rightInset = rightInset,
            selectionPanel = RIGHT_PANEL,
            onPress = actions.onPlanPress,
        )

        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
            AnimatedVisibility(
                visible = state.showStartCard,
                enter = Motion.cardIn,
                exit = Motion.cardOut,
                modifier = Modifier.align(Alignment.Center),
            ) {
                if (state.viewOnly) return@AnimatedVisibility EmptyViewCard()
                StartCard(
                    state,
                    viewModel,
                    onAutoSetup = actions.onOpenAutoSetup,
                    onTakePlan = actions.onTakePlan,
                    onEditCamp = actions.onEditCamp,
                    onAddTent = {
                        viewModel.dismissStartCard()
                        showPeople(false)
                        tentsOpen = true
                    },
                    // Right of the rail and the tent list.
                    modifier = Modifier.padding(start = 360.dp, top = 68.dp, bottom = 60.dp),
                )
            }

            // Top left: project menu, undo and redo.
            FloatingSurface(modifier = Modifier.align(Alignment.TopStart)) {
                Row(modifier = Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    CampsButton(viewModel)
                    ProjectMenu(state, viewModel, actions, onReset = { confirmReset = true })
                    if (state.viewOnly) ViewOnlyBadge(actions.onViewOnly) else UndoRedoButtons(state, viewModel)
                }
            }

            // Top right: spacing, theme and the one main action.
            FloatingSurface(modifier = Modifier.align(Alignment.TopEnd)) {
                Row(modifier = Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (!state.viewOnly) {
                        TextButton(onClick = actions.onOpenSpacing) { Text(stringResource(Res.string.spacing_title)) }
                    }
                    ThemeToggleButton(darkThemeEnabled = darkThemeEnabled, onToggleTheme = actions.onToggleTheme)
                    if (!state.viewOnly) {
                        Button(onClick = actions.onOpenAutoSetup, modifier = Modifier.padding(start = 4.dp)) {
                            Icon(painterResource(Res.drawable.ic_auto_setup), null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.auto_setup_short))
                        }
                    }
                }
            }

            Column(modifier = Modifier.align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(64.dp))
                ToolHint(state, viewModel)
            }

            // Left: tool rail and the tent list beside it.
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(top = 68.dp).fillMaxHeight(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FloatingSurface(shape = MaterialTheme.shapes.large) {
                    Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        RailButton(Res.drawable.ic_select, Res.string.tool_select, state.currentTool == PlannerToolMode.Select) {
                            viewModel.setTool(PlannerToolMode.Select)
                        }
                        if (!state.viewOnly) {
                            RailButton(
                                Res.drawable.ic_select_multi,
                                Res.string.tool_multi_select,
                                state.currentTool == PlannerToolMode.MultiSelect,
                            ) { viewModel.setTool(PlannerToolMode.MultiSelect) }
                        }
                        RailButton(Res.drawable.ic_measure, Res.string.tool_measure, state.currentTool == PlannerToolMode.Measure) {
                            viewModel.setTool(PlannerToolMode.Measure)
                        }
                        if (!state.viewOnly) {
                            RailButton(Res.drawable.ic_block, Res.string.tool_area, state.currentTool == PlannerToolMode.BlockZone) {
                                viewModel.setTool(PlannerToolMode.BlockZone)
                            }
                        }
                        HorizontalDivider(modifier = Modifier.width(40.dp).padding(vertical = 4.dp).align(Alignment.CenterHorizontally))
                        if (!state.viewOnly) {
                            RailButton(Res.drawable.ic_tent, Res.string.inventory, tentsOpen, panel = true) {
                                val open = !tentsOpen
                                showPeople(false)
                                tentsOpen = open
                            }
                        }
                        RailButton(Res.drawable.ic_people, Res.string.people, peopleOpen, panel = true) { showPeople(!peopleOpen) }
                    }
                }
                AnimatedVisibility(
                    visible = tentsOpen && !state.viewOnly,
                    enter = fadeIn() + slideInHorizontally { -it / 4 },
                    exit = fadeOut() + slideOutHorizontally { -it / 4 },
                ) {
                    FloatingSurface(
                        modifier = Modifier.width(288.dp).fillMaxHeight().padding(bottom = 60.dp),
                        shape = MaterialTheme.shapes.large,
                    ) {
                        InventoryPane(
                            state = state,
                            onNewPreset = actions.onNewPreset,
                            // A click picks the template and the next click on the plan places it; dragging still works.
                            onPresetSelect = {
                                viewModel.selectPreset(it)
                                viewModel.setTool(PlannerToolMode.PlaceTent)
                            },
                            onPresetDragStart = presetDrag::start,
                            onPresetDrag = presetDrag::move,
                            onPresetDragEnd = presetDrag::end,
                            onPresetDragCancel = presetDrag::cancel,
                            onOwnTent = actions.onOwnTent,
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = peopleOpen,
                enter = fadeIn() + slideInHorizontally { -it / 4 },
                exit = fadeOut() + slideOutHorizontally { -it / 4 },
                modifier = Modifier.align(Alignment.TopStart).padding(start = 84.dp, top = 68.dp),
            ) {
                FloatingSurface(
                    modifier = Modifier.width(PEOPLE_WIDTH).fillMaxHeight().padding(bottom = 60.dp),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(modifier = Modifier.padding(top = 16.dp)) {
                        PeopleTitle(state.project)
                        PeoplePane(
                            state,
                            viewModel.campers,
                            personId,
                            onPerson = { personId = it },
                            onEditCrew = actions.onEditCrew,
                            onOpenTent = { viewModel.setSelection(setOf(it)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Right: the selection, only while there is one.
            AnimatedValue(
                state.takeIf { it.selectedAssetIds.isNotEmpty() || it.selectedZone != null },
                enter = fadeIn() + slideInHorizontally { it / 4 },
                exit = fadeOut() + slideOutHorizontally { it / 4 },
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 68.dp, bottom = 60.dp),
            ) { shown ->
                if (shown.viewOnly) {
                    SelectionCard(shown, viewModel, onEdit = {}, onDelete = {}, modifier = Modifier.width(328.dp))
                    return@AnimatedValue
                }
                FloatingSurface(shape = MaterialTheme.shapes.large) {
                    val zone = shown.selectedZone
                    if (zone != null) {
                        ZoneEditor(zone, viewModel, onDelete = deleteWithUndo, modifier = Modifier.width(328.dp).padding(16.dp))
                    } else {
                        PropertiesPane(
                            modifier = Modifier.padding(16.dp),
                            state = shown,
                            viewModel = viewModel,
                            onEditPreset = actions.onEditPreset,
                            onDelete = deleteWithUndo,
                        )
                    }
                }
            }

            // Bottom: warnings, labels, zoom.
            Column(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedValue(
                    state.takeIf { showWarnings && it.warnings.isNotEmpty() },
                    enter = Motion.fromBottom,
                    exit = Motion.toBottom,
                ) { shown ->
                    WarningsCard(
                        warnings = shown.warnings,
                        texts = rememberWarningTexts(shown),
                        onClick = { showWarnings = false },
                        onIssueClick = {
                            if (it.kind == IssueKind.NO_TENT) showPeople(true) else viewModel.setSelection(it.assetIds.toSet())
                        },
                        onLegendDismiss = viewModel::dismissWarningLegend.takeIf { state.showWarningLegend },
                        modifier = Modifier.widthIn(max = 520.dp),
                    )
                }
                SnackbarHost(snackbar)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        warningCount = state.warnings.size,
                        hasErrors = state.warnings.any { it.isError },
                        onClick = { showWarnings = !showWarnings },
                    )
                    val view = state.nightView
                    if (view == null) {
                        FloatingSurface {
                            LabelModeToggle(state.showNames, viewModel::setShowNames, modifier = Modifier.padding(4.dp))
                        }
                    } else if (CampPeople.hasNights(state.project)) {
                        NightPill(state, view, onPick = viewModel.campers::showNights)
                    }
                }
            }
            AnimatedValue(
                state.project.notes.takeIf { it.isNotBlank() && state.selectedAssetIds.isEmpty() && state.selectedZone == null },
                enter = Motion.fromBottom,
                exit = Motion.toBottom,
                modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 60.dp),
            ) { NotesCard(it, actions.onEditCamp, Modifier.widthIn(max = 300.dp)) }
            FloatingSurface(modifier = Modifier.align(Alignment.BottomEnd)) {
                Row(modifier = Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    val zoomOut = stringResource(Res.string.zoom_out)
                    val zoomIn = stringResource(Res.string.zoom_in)
                    IconButton(
                        onClick = viewModel::zoomOut,
                        enabled = state.project.pixelsPerMeter > state.minPixelsPerMeter,
                        modifier = Modifier.semantics { contentDescription = zoomOut },
                    ) { Text("−") }
                    Text("${(state.project.pixelsPerMeter / 50f * 100f).roundToInt()} %", style = MaterialTheme.typography.labelLarge)
                    IconButton(onClick = viewModel::zoomIn, modifier = Modifier.semantics { contentDescription = zoomIn }) { Text("+") }
                    IconButton(
                        onClick = viewModel::fitPlan,
                    ) { Icon(painterResource(Res.drawable.ic_fit), stringResource(Res.string.zoom_reset)) }
                }
            }
        }
    }

    if (confirmReset) {
        ResetProjectDialog(
            onConfirm = {
                confirmReset = false
                viewModel.resetProject()
            },
            onDismiss = { confirmReset = false },
        )
    }
}

/** Project name ▾: name, site size and the file actions in one menu. */
@Composable
private fun ProjectMenu(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    actions: ShellActions,
    onReset: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) {
            Text(
                state.project.name + " ▾",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 220.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            Column(modifier = Modifier.width(340.dp).padding(vertical = 8.dp)) {
                fun run(action: () -> Unit): () -> Unit =
                    {
                        open = false
                        action()
                    }
                if (!state.viewOnly) {
                    ProjectFields(
                        state,
                        viewModel,
                        onShapeSite = run { viewModel.startSiteShape() },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                    MenuRow(Res.drawable.ic_edit, Res.string.camp_edit, run(actions.onEditCamp))
                }
                if (state.project.assets.isNotEmpty()) {
                    MenuRow(Res.drawable.ic_application, Res.string.application, run(actions.onOpenApplication))
                }
                actions.onShareCamp?.let { MenuRow(Res.drawable.ic_people, Res.string.sync_share, run(it)) }
                actions.onSharePng?.let { onSharePng ->
                    MenuRow(Res.drawable.ic_share, Res.string.share_png, run(onSharePng))
                    MenuRow(Res.drawable.ic_share, Res.string.share_file, run(actions.onShareFile))
                }
                MenuRow(Res.drawable.ic_upload, Res.string.export_file, run(actions.onExportFile))
                MenuRow(Res.drawable.ic_download, Res.string.import_file, run(viewModel.camps::importFile))
                MenuRow(Res.drawable.ic_image, Res.string.export_png, run(actions.onExportPng))
                if (!state.viewOnly) {
                    MenuRow(Res.drawable.ic_restart, Res.string.reset_project, run(onReset), tint = MaterialTheme.colorScheme.error)
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                MenuRow(Res.drawable.ic_info, Res.string.info_title, run(actions.onOpenInfo))
            }
        }
    }
}

/** Rail entry: icon over a short label; a tool turns light when active, the tent panel tonal. */
@Composable
private fun RailButton(
    icon: DrawableResource,
    label: StringResource,
    selected: Boolean,
    panel: Boolean = false,
    onClick: () -> Unit,
) {
    val container =
        when {
            panel -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.inverseSurface
        }.copy(alpha = if (selected) 1f else 0f) // not Color.Transparent: fading from its black turns grey
    val content =
        when {
            !selected -> MaterialTheme.colorScheme.onSurfaceVariant
            panel -> MaterialTheme.colorScheme.onSecondaryContainer
            else -> MaterialTheme.colorScheme.inverseOnSurface
        }
    Surface(
        onClick = onClick,
        modifier = Modifier.size(width = 60.dp, height = 58.dp).semantics { this.selected = selected },
        shape = MaterialTheme.shapes.small,
        color = animateColorAsState(container).value,
        contentColor = animateColorAsState(content).value,
    ) {
        Column(
            modifier = Modifier.heightIn(min = 58.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(painterResource(icon), null, modifier = Modifier.size(22.dp))
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

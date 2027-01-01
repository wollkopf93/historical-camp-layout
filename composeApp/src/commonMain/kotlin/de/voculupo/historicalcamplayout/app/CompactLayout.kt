package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.voculupo.historicalcamplayout.IssueKind
import de.voculupo.historicalcamplayout.NightView
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.inventory.InventoryPane
import de.voculupo.historicalcamplayout.features.planner.canvas.PlannerCanvas
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.startSiteShape
import de.voculupo.historicalcamplayout.features.properties.PropertiesPane
import de.voculupo.historicalcamplayout.features.properties.ZoneEditor
import de.voculupo.historicalcamplayout.platform.PlatformBackHandler
import de.voculupo.historicalcamplayout.rememberWarningTexts
import kotlinx.coroutines.launch
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.application
import lagerplaner.composeapp.generated.resources.auto_setup_short
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.export_file
import lagerplaner.composeapp.generated.resources.export_png
import lagerplaner.composeapp.generated.resources.ic_application
import lagerplaner.composeapp.generated.resources.ic_auto_setup
import lagerplaner.composeapp.generated.resources.ic_dark_mode
import lagerplaner.composeapp.generated.resources.ic_download
import lagerplaner.composeapp.generated.resources.ic_fit
import lagerplaner.composeapp.generated.resources.ic_image
import lagerplaner.composeapp.generated.resources.ic_info
import lagerplaner.composeapp.generated.resources.ic_map
import lagerplaner.composeapp.generated.resources.ic_more
import lagerplaner.composeapp.generated.resources.ic_people
import lagerplaner.composeapp.generated.resources.ic_restart
import lagerplaner.composeapp.generated.resources.ic_share
import lagerplaner.composeapp.generated.resources.ic_tent
import lagerplaner.composeapp.generated.resources.ic_tune
import lagerplaner.composeapp.generated.resources.ic_upload
import lagerplaner.composeapp.generated.resources.import_file
import lagerplaner.composeapp.generated.resources.info_title
import lagerplaner.composeapp.generated.resources.inventory
import lagerplaner.composeapp.generated.resources.labels_title
import lagerplaner.composeapp.generated.resources.more
import lagerplaner.composeapp.generated.resources.nav_plan
import lagerplaner.composeapp.generated.resources.people
import lagerplaner.composeapp.generated.resources.properties
import lagerplaner.composeapp.generated.resources.reset_project
import lagerplaner.composeapp.generated.resources.section_file
import lagerplaner.composeapp.generated.resources.section_plan
import lagerplaner.composeapp.generated.resources.section_share
import lagerplaner.composeapp.generated.resources.share_file
import lagerplaner.composeapp.generated.resources.share_png
import lagerplaner.composeapp.generated.resources.sheet_tip
import lagerplaner.composeapp.generated.resources.spacing_title
import lagerplaner.composeapp.generated.resources.sync_share
import lagerplaner.composeapp.generated.resources.toggle_theme
import lagerplaner.composeapp.generated.resources.zoom_reset
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class CompactSheet { Properties, More, People }

/** Space the bottom navigation takes above the system bar; sheets keep their last rows clear of it. */
private val NavClearance = 96.dp

private val SheetCorner = 28.dp

/** Pulled down this far, a modal sheet closes. */
private val SheetCloseDistance = 80.dp

/**
 * Phones: the plan fills the screen. Below it a navigation (Plan · Tents · People · Auto setup · More); the tent list is a
 * sheet that closes with the next touch of the plan or tent picked, properties and the more menu are modal sheets.
 */
@Composable
internal fun CompactLayout(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    presetDrag: PresetDrag,
    actions: ShellActions,
    /** Whether a modal sheet darkens the plan. */
    onDim: (Boolean) -> Unit = {},
) {
    var sheet by remember { mutableStateOf<CompactSheet?>(null) }
    // Keeps the sheet's content visible while it slides out.
    var personId by rememberSaveable { mutableStateOf<String?>(null) }
    var lastSheet by remember { mutableStateOf(CompactSheet.Properties) }
    LaunchedEffect(sheet) { sheet?.let { lastSheet = it } }
    val currentOnDim by rememberUpdatedState(onDim)
    LaunchedEffect(sheet != null) { currentOnDim(sheet != null) }
    var tentsOpen by remember { mutableStateOf(false) }
    var showWarnings by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var canvasCenter by remember { mutableStateOf(Offset.Zero) }
    val hasSelection = state.selectedAssetIds.isNotEmpty() || state.selectedZone != null

    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deleteWithUndo = rememberDeleteWithUndo(viewModel, snackbar) { sheet = null }

    // The first warning opens the list, so its colours get explained where they appear.
    val explainWarnings = state.showWarningLegend && state.warnings.isNotEmpty()
    LaunchedEffect(explainWarnings) { if (explainWarnings) showWarnings = true }

    // With nothing open here, Back is the navigation's and leads to the overview.
    PlatformBackHandler(enabled = sheet != null || showWarnings || tentsOpen || hasSelection || state.nightView != null) {
        when {
            sheet == CompactSheet.People && personId != null -> personId = null
            sheet != null -> sheet = null
            showWarnings -> showWarnings = false
            tentsOpen -> tentsOpen = false
            hasSelection -> viewModel.setSelection(emptySet())
            else -> viewModel.campers.showNights(null)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxHeightPx = constraints.maxHeight.toFloat()
        val anchors =
            with(density) { listOf(200.dp.toPx(), maxHeightPx * 0.65f, maxHeightPx * 0.85f) }
        var sheetPx by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(tentsOpen) {
            animate(sheetPx, if (tentsOpen) anchors[1] else 0f) { value, _ -> sheetPx = value }
        }

        // The plan stays where it is; the sheets lie over it.
        PlannerCanvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned {
                        canvasCenter = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
                    },
            state = state,
            viewModel = viewModel,
            presetDrag = presetDrag,
            shiftPressed = false,
            onPress = actions.onPlanPress,
            onTouchEnd = {
                tentsOpen = false
                showWarnings = false
            },
        )

        AnimatedVisibility(
            visible = state.showStartCard && !tentsOpen && sheet == null,
            enter = Motion.cardIn,
            exit = Motion.cardOut,
            modifier = Modifier.align(Alignment.Center),
        ) {
            if (state.viewOnly) return@AnimatedVisibility EmptyViewCard(Modifier.padding(horizontal = 16.dp))
            StartCard(
                state,
                viewModel,
                onAutoSetup = actions.onOpenAutoSetup,
                onTakePlan = actions.onTakePlan,
                onEditCamp = actions.onEditCamp,
                onAddTent = {
                    viewModel.dismissStartCard()
                    tentsOpen = true
                },
                // Clear of the status row above and the navigation below; scrolls when the keyboard is up.
                modifier =
                    Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(start = 16.dp, end = 16.dp, top = 128.dp, bottom = NavClearance),
            )
        }

        Column(
            modifier =
                Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CampRow(state, viewModel, actions)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MapTools(state, viewModel)
                StatusPill(
                    warningCount = state.warnings.size,
                    hasErrors = state.warnings.any { it.isError },
                    onClick = { showWarnings = !showWarnings },
                )
            }
            ToolHint(state, viewModel, visible = sheet == null)
            AnimatedValue(
                state.takeIf { it.warnings.isNotEmpty() && showWarnings && sheet == null },
                enter = Motion.fromTop,
                exit = Motion.toTop,
                modifier = Modifier.align(Alignment.End).widthIn(max = 380.dp).zIndex(1f),
            ) { shown ->
                WarningsCard(
                    warnings = shown.warnings,
                    texts = rememberWarningTexts(shown),
                    onClick = { showWarnings = false },
                    // Closes too: the list would cover the tents it just selected.
                    onIssueClick = {
                        showWarnings = false
                        tentsOpen = false
                        if (it.kind == IssueKind.NO_TENT) {
                            personId = null
                            sheet = CompactSheet.People
                        } else {
                            viewModel.setSelection(it.assetIds.toSet())
                        }
                    },
                    onLegendDismiss = viewModel::dismissWarningLegend.takeIf { state.showWarningLegend },
                )
            }
        }

        // Tent list: snaps between peek, two thirds and almost full height.
        val addToPlan = { id: String ->
            presetDrag.end(id, canvasCenter)
            tentsOpen = false
        }
        val sheetAlpha by animateFloatAsState(if (presetDrag.dragged != null) 0f else 1f)
        if (sheetPx > 0f) {
            TentsSheet(
                heightPx = sheetPx,
                onDrag = { sheetPx = (sheetPx - it).coerceIn(0f, anchors.last()) },
                onDragStop = { velocity ->
                    scope.launch {
                        val projected = sheetPx - velocity * 0.15f
                        if (projected < anchors.first() * 0.6f) {
                            tentsOpen = false
                            animate(sheetPx, 0f) { v, _ -> sheetPx = v }
                        } else {
                            val target = anchors.minBy { abs(it - projected) }
                            animate(sheetPx, target) { v, _ -> sheetPx = v }
                        }
                    }
                },
                onClose = { tentsOpen = false },
                // While a tent is dragged out the list only fades: the finger still belongs to its row.
                modifier = Modifier.align(Alignment.BottomCenter).alpha(sheetAlpha),
            ) {
                InventoryPane(
                    modifier = Modifier.weight(1f),
                    state = state,
                    showHeader = false,
                    bottomPadding = NavClearance,
                    onNewPreset = actions.onNewPreset,
                    onPresetSelect = addToPlan,
                    onPresetAdd = addToPlan,
                    onPresetDragStart = presetDrag::start,
                    onPresetDrag = presetDrag::move,
                    onPresetDragEnd = { id, at ->
                        presetDrag.end(id, at)
                        tentsOpen = false
                    },
                    onPresetDragCancel = presetDrag::cancel,
                    onOwnTent = {
                        tentsOpen = false
                        actions.onOwnTent(it)
                    },
                )
            }
        }

        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    // The zone's name is typed in the card down here.
                    .then(if (state.selectedZone != null) Modifier.imePadding() else Modifier)
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SnackbarHost(snackbar)
            val free = sheet == null && !tentsOpen
            AnimatedValue(
                state.project.notes.takeIf { it.isNotBlank() && !hasSelection && state.nightView == null && free && !state.showStartCard },
                enter = Motion.fromBottom,
                exit = Motion.toBottom,
            ) { NotesCard(it, actions.onEditCamp, Modifier.fillMaxWidth()) }
            AnimatedValue(state.nightView.takeIf { !hasSelection && free }, enter = Motion.fromBottom, exit = Motion.toBottom) {
                NightCard(state, it, onPick = viewModel.campers::showNights)
            }
            AnimatedValue(state.takeIf { hasSelection && free }, enter = Motion.fromBottom, exit = Motion.toBottom) { shown ->
                val zone = shown.selectedZone
                if (zone != null && shown.viewOnly) return@AnimatedValue
                if (zone == null) {
                    SelectionCard(shown, viewModel, onEdit = { sheet = CompactSheet.Properties }, onDelete = deleteWithUndo)
                } else {
                    FloatingSurface(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                        ZoneEditor(zone, viewModel, onDelete = deleteWithUndo, modifier = Modifier.padding(16.dp))
                    }
                }
            }
            BottomNavigation(
                planActive = sheet == null && !tentsOpen,
                tentsOpen = tentsOpen,
                peopleOpen = sheet == CompactSheet.People,
                moreOpen = sheet == CompactSheet.More,
                viewOnly = state.viewOnly,
                onPlan = {
                    sheet = null
                    tentsOpen = false
                    viewModel.setTool(PlannerToolMode.Select)
                },
                onTents = {
                    sheet = null
                    tentsOpen = !tentsOpen
                },
                onPeople = {
                    tentsOpen = false
                    personId = null
                    sheet = if (sheet == CompactSheet.People) null else CompactSheet.People
                },
                onAutoSetup = actions.onOpenAutoSetup,
                onMore = {
                    tentsOpen = false
                    sheet = if (sheet == CompactSheet.More) null else CompactSheet.More
                },
            )
        }

        // Scrim behind the modal sheets; any touch of it closes them.
        AnimatedVisibility(visible = sheet != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.zIndex(2f)) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown().consume()
                                sheet = null
                            }
                        },
            )
        }

        AnimatedVisibility(
            visible = sheet != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter).zIndex(3f),
        ) {
            val shown = sheet ?: lastSheet
            ModalSheet(
                title = {
                    when (shown) {
                        CompactSheet.Properties -> SheetTitle(stringResource(Res.string.properties))
                        CompactSheet.More -> SheetTitle(stringResource(Res.string.more))
                        CompactSheet.People -> PeopleTitle(state.project)
                    }
                },
                onClose = { sheet = null },
            ) {
                if (shown == CompactSheet.Properties) {
                    PropertiesPane(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        state = state,
                        viewModel = viewModel,
                        onEditPreset = actions.onEditPreset,
                        onDelete = deleteWithUndo,
                        fillWidth = true,
                    )
                } else if (shown == CompactSheet.People) {
                    PeopleSheetContent(
                        state,
                        viewModel,
                        personId,
                        onPerson = { personId = it },
                        actions.onEditCrew,
                        onSheet = { sheet = it },
                    )
                } else {
                    MoreSheetContent(
                        state = state,
                        viewModel = viewModel,
                        actions = actions,
                        onDone = { sheet = null },
                        onReset = { confirmReset = true },
                    )
                }
            }
        }
    }

    if (confirmReset) {
        ResetProjectDialog(
            onConfirm = {
                confirmReset = false
                sheet = null
                viewModel.resetProject()
            },
            onDismiss = { confirmReset = false },
        )
    }
}

/** The way back, the name of the camp, undo and redo. */
@Composable
private fun CampRow(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    actions: ShellActions,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        FloatingSurface(modifier = Modifier.weight(1f, fill = false)) {
            Row(modifier = Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                CampsButton(viewModel)
                TextButton(onClick = actions.onEditCamp) {
                    Text(
                        state.project.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        FloatingSurface {
            Row(modifier = Modifier.padding(horizontal = 4.dp)) {
                if (state.viewOnly) ViewOnlyBadge(actions.onViewOnly) else UndoRedoButtons(state, viewModel)
            }
        }
    }
}

@Composable
private fun BottomNavigation(
    planActive: Boolean,
    tentsOpen: Boolean,
    peopleOpen: Boolean,
    moreOpen: Boolean,
    viewOnly: Boolean,
    onPlan: () -> Unit,
    onTents: () -> Unit,
    onPeople: () -> Unit,
    onAutoSetup: () -> Unit,
    onMore: () -> Unit,
) {
    Surface(
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 8.dp,
    ) {
        NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp, modifier = Modifier.height(72.dp)) {
            NavItem(planActive, Res.drawable.ic_map, Res.string.nav_plan, onPlan)
            if (!viewOnly) NavItem(tentsOpen, Res.drawable.ic_tent, Res.string.inventory, onTents)
            NavItem(peopleOpen, Res.drawable.ic_people, Res.string.people, onPeople)
            if (!viewOnly) NavItem(false, Res.drawable.ic_auto_setup, Res.string.auto_setup_short, onAutoSetup)
            NavItem(moreOpen, Res.drawable.ic_more, Res.string.more, onMore)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(
    selected: Boolean,
    icon: org.jetbrains.compose.resources.DrawableResource,
    label: StringResource,
    onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { Icon(painterResource(icon), null) },
        label = { Text(stringResource(label), maxLines = 1) },
    )
}

/** The tent list as a non-modal sheet: only its header drags it, the list below scrolls. */
@Composable
private fun TentsSheet(
    heightPx: Float,
    onDrag: (Float) -> Unit,
    onDragStop: (Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    Surface(
        modifier = modifier.widthIn(max = 640.dp).fillMaxWidth().height(with(density) { heightPx.toDp() }),
        shape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 12.dp,
    ) {
        Column {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .draggable(
                            state = rememberDraggableState(onDrag),
                            orientation = Orientation.Vertical,
                            onDragStopped = { onDragStop(it) },
                        ).padding(bottom = 8.dp),
            ) {
                DragHandle(onClose)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(Res.string.inventory), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(Res.string.sheet_tip),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun DragHandle(onClose: () -> Unit) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                // For screen readers, which cannot pull the sheet down.
                .clickable(onClickLabel = stringResource(Res.string.close), role = Role.Button, onClick = onClose)
                .padding(top = 10.dp, bottom = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .size(width = 40.dp, height = 4.dp)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
        )
    }
}

@Composable
private fun ModalSheet(
    title: @Composable () -> Unit,
    onClose: () -> Unit,
    content: @Composable () -> Unit,
) {
    var pulledPx by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val closePx = with(LocalDensity.current) { SheetCloseDistance.toPx() }
    Surface(
        modifier =
            Modifier
                .offset { IntOffset(0, pulledPx.roundToInt()) }
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.82f),
        shape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 12.dp,
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            Column(
                modifier =
                    Modifier.draggable(
                        state = rememberDraggableState { pulledPx = (pulledPx + it).coerceAtLeast(0f) },
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            if (pulledPx + velocity * 0.15f > closePx) {
                                onClose()
                            } else {
                                scope.launch { animate(pulledPx, 0f) { v, _ -> pulledPx = v } }
                            }
                        },
                    ),
            ) {
                DragHandle(onClose)
                title()
            }
            content()
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        style = MaterialTheme.typography.titleLarge,
    )
}

/** Phone "More": project, file actions, the less frequent tools and settings. */
@Composable
private fun MoreSheetContent(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    actions: ShellActions,
    onDone: () -> Unit,
    onReset: () -> Unit,
) {
    fun run(action: () -> Unit): () -> Unit =
        {
            onDone()
            action()
        }
    Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        // The next step of a camp that is not settled yet comes first.
        if (state.project.assets.isNotEmpty() && !state.project.template) {
            FilledTonalButton(
                onClick = run(actions.onOpenApplication),
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Icon(painterResource(Res.drawable.ic_application), null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(Res.string.application))
            }
        }
        if (!state.viewOnly) {
            ProjectFields(
                state,
                viewModel,
                onShapeSite = run { viewModel.startSiteShape() },
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        MenuHeading(Res.string.labels_title)
        LabelModeToggle(state.showNames, viewModel::setShowNames, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        if (actions.onSharePng != null || actions.onShareCamp != null) MenuHeading(Res.string.section_share)
        actions.onShareCamp?.let { MenuRow(Res.drawable.ic_people, Res.string.sync_share, run(it)) }
        actions.onSharePng?.let { onSharePng ->
            MenuRow(Res.drawable.ic_share, Res.string.share_png, run(onSharePng))
            MenuRow(Res.drawable.ic_share, Res.string.share_file, run(actions.onShareFile))
        }
        MenuHeading(Res.string.section_file)
        MenuRow(Res.drawable.ic_upload, Res.string.export_file, run(actions.onExportFile))
        MenuRow(Res.drawable.ic_download, Res.string.import_file, run(viewModel.camps::importFile))
        MenuRow(Res.drawable.ic_image, Res.string.export_png, run(actions.onExportPng))
        MenuHeading(Res.string.section_plan)
        if (!state.viewOnly) MenuRow(Res.drawable.ic_tune, Res.string.spacing_title, run(actions.onOpenSpacing))
        MenuRow(Res.drawable.ic_fit, Res.string.zoom_reset, run(viewModel::fitPlan))
        MenuRow(Res.drawable.ic_dark_mode, Res.string.toggle_theme, run(actions.onToggleTheme))
        if (!state.viewOnly) {
            MenuRow(Res.drawable.ic_restart, Res.string.reset_project, onReset, tint = MaterialTheme.colorScheme.error)
        }
        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        MenuRow(Res.drawable.ic_info, Res.string.info_title, run(actions.onOpenInfo))
    }
}

/** The people in their sheet; a tent or the plan can take its place. */
@Composable
private fun PeopleSheetContent(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    personId: String?,
    onPerson: (String?) -> Unit,
    onEditCrew: () -> Unit,
    onSheet: (CompactSheet?) -> Unit,
) {
    PeoplePane(
        state,
        viewModel.campers,
        personId,
        onPerson,
        onEditCrew,
        onOpenTent = {
            viewModel.setSelection(setOf(it))
            onSheet(CompactSheet.Properties)
        },
        onShowOnPlan = {
            onSheet(null)
            viewModel.setSelection(emptySet())
            viewModel.campers.showNights(NightView())
        },
    )
}

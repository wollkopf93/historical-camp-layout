package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEvent
import de.voculupo.historicalcamplayout.CampPlans
import de.voculupo.historicalcamplayout.Notice
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.OwnTents
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.Screen
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.features.planner.canvas.DraggedPreset
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.canvas.grassTexture
import de.voculupo.historicalcamplayout.features.planner.canvas.renderCampPng
import de.voculupo.historicalcamplayout.features.planner.state.CampsViewModel
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.properties.AutoSetupDialog
import de.voculupo.historicalcamplayout.features.properties.PresetDialog
import de.voculupo.historicalcamplayout.features.properties.SpacingDialog
import de.voculupo.historicalcamplayout.getPlatform
import de.voculupo.historicalcamplayout.namesPeople
import de.voculupo.historicalcamplayout.platform.SystemBarIcons
import de.voculupo.historicalcamplayout.rememberPresetNames
import de.voculupo.historicalcamplayout.rememberTentNames
import de.voculupo.historicalcamplayout.sync.SyncViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.copy_suffix
import lagerplaner.composeapp.generated.resources.delete_failed
import lagerplaner.composeapp.generated.resources.export_failed
import lagerplaner.composeapp.generated.resources.import_conflict_text
import lagerplaner.composeapp.generated.resources.import_conflict_title
import lagerplaner.composeapp.generated.resources.import_done
import lagerplaner.composeapp.generated.resources.import_failed
import lagerplaner.composeapp.generated.resources.import_keep_both
import lagerplaner.composeapp.generated.resources.import_missing_types
import lagerplaner.composeapp.generated.resources.import_replace
import lagerplaner.composeapp.generated.resources.people_crew
import lagerplaner.composeapp.generated.resources.plan_view_only
import lagerplaner.composeapp.generated.resources.plan_view_only_text
import lagerplaner.composeapp.generated.resources.save_failed
import lagerplaner.composeapp.generated.resources.site_tight_keep
import lagerplaner.composeapp.generated.resources.site_tight_rearrange
import lagerplaner.composeapp.generated.resources.site_tight_text
import lagerplaner.composeapp.generated.resources.site_tight_title
import lagerplaner.composeapp.generated.resources.sync_no_longer_shared
import lagerplaner.composeapp.generated.resources.sync_part_removed
import lagerplaner.composeapp.generated.resources.sync_view_only
import lagerplaner.composeapp.generated.resources.undo
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock

/** What the layouts need from the app shell besides the view model: dialogs, theme and PNG export. */
internal class ShellActions(
    val onExportPng: () -> Unit,
    val onOpenAutoSetup: () -> Unit,
    val onOpenSpacing: () -> Unit,
    val onEditPreset: (presetId: String) -> Unit,
    val onToggleTheme: () -> Unit,
    val onNewPreset: () -> Unit = {},
    val onEditCamp: () -> Unit = {},
    /** Null while no other camp has a plan to take. */
    val onTakePlan: (() -> Unit)? = null,
    val onOpenApplication: () -> Unit = {},
    val onOpenInfo: () -> Unit = {},
    /** Null where the system has no share sheet. */
    val onSharePng: (() -> Unit)? = null,
    val onExportFile: () -> Unit = {},
    val onShareFile: () -> Unit = {},
    val onEditCrew: () -> Unit = {},
    /** Null while the camp can't go to a group: it is in one, not saved yet, or syncing isn't offered. */
    val onShareCamp: (() -> Unit)? = null,
    /** Says why nothing can be changed in a camp the user only watches. */
    val onViewOnly: () -> Unit = {},
    /** Pitches one of the group's tents; asks first when none of its owners comes. */
    val onOwnTent: (OwnTent) -> Unit = {},
    /** A touch on the plan takes the focus from text fields, so the shortcuts work and the keyboard closes. */
    val onPlanPress: () -> Unit = {},
)

/**
 * [overlay] lies over the app, for example for the desktop's update notice; the intro hides it.
 * The screenshot tests fix [today] and turn on the phone shell ([isAndroid]); the app itself leaves both alone.
 */
@Composable
fun App(
    modifier: Modifier = Modifier,
    viewModel: PlannerViewModel = koinViewModel(),
    campsViewModel: CampsViewModel = viewModel { CampsViewModel(viewModel.session) },
    /** Null where syncing isn't offered. */
    sync: @Composable (PlannerViewModel) -> SyncViewModel? = { null },
    today: LocalDate? = null,
    isAndroid: Boolean = remember { getPlatform().name.startsWith("Android") },
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val syncViewModel = sync(viewModel)
    val presetNames = rememberPresetNames(state.presets)
    val tentNames = rememberTentNames(state.project, state.presets)
    val shownToday = today ?: Clock.System.todayIn(TimeZone.currentSystemDefault())
    val copySuffix = stringResource(Res.string.copy_suffix)
    val fontFamilyResolver = LocalFontFamilyResolver.current
    val planFont = interFontFamily()
    val rootFocusRequester = remember { FocusRequester() }
    val presetDrag = remember { PresetDrag() }
    var shiftPressed by remember { mutableStateOf(false) }

    // Lives here, not in the properties pane: on phones that pane is a bottom sheet that closes when
    // the dialog takes focus, which would take the dialog down with it.
    var showAutoSetup by rememberSaveable { mutableStateOf(false) }
    // The auto setup opens with the tents of the plan instead of the last setup.
    var rearrange by rememberSaveable { mutableStateOf(false) }
    var showSpacing by rememberSaveable { mutableStateOf(false) }
    var editingPresetId by rememberSaveable { mutableStateOf<String?>(null) }
    var showNewPreset by rememberSaveable { mutableStateOf(false) }
    // Empty for a new camp.
    var editingCampId by rememberSaveable { mutableStateOf<String?>(null) }

    // The camp whose plan the new camp starts with.
    var planFromId by rememberSaveable { mutableStateOf<String?>(null) }
    var showPlanPicker by rememberSaveable { mutableStateOf(false) }
    // Its camp may take a moment to open from the overview.
    var applicationCampId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCrew by rememberSaveable { mutableStateOf(false) }
    // Waits for the answer whether the names of the people may go along.
    var handover by rememberSaveable { mutableStateOf<Handover?>(null) }
    // Waits for the answer whether its owners come along.
    var askedTentId by rememberSaveable { mutableStateOf<String?>(null) }
    var showInfo by rememberSaveable { mutableStateOf(false) }
    var showSync by rememberSaveable { mutableStateOf(false) }
    // On its way to a group, which may take signing in first.
    var sharingCampId by rememberSaveable { mutableStateOf<String?>(null) }
    var showViewOnly by rememberSaveable { mutableStateOf(false) }
    val syncState = syncViewModel?.state?.collectAsStateWithLifecycle()?.value
    val planSources = remember(state.camps, state.project.id) { CampPlans.sources(state.camps, state.project.id) }

    // A sheet lies over the plan and dims it (phones).
    var planDimmed by remember { mutableStateOf(false) }

    val systemDarkTheme = isSystemInDarkTheme()
    val darkThemeEnabled = state.darkTheme ?: systemDarkTheme

    LaunchedEffect(presetDrag.suppressTap) {
        if (presetDrag.suppressTap) {
            delay(180)
            presetDrag.suppressTap = false
        }
    }
    LaunchedEffect(Unit) { rootFocusRequester.requestFocus() }
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { grassTexture() } }
    // Autosave waits for a quiet moment; leaving the app (Back, home, task switch) must not drop those edits.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.saveProject()
        syncViewModel?.inFront(false)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { syncViewModel?.inFront(true) }

    fun planPng(withNames: Boolean) =
        renderCampPng(
            state.project,
            state.presets,
            presetNames,
            fontFamilyResolver,
            planFont,
            tentNames = if (withNames) tentNames else emptyMap(),
            showNames = withNames,
        )

    fun handOver(
        what: Handover,
        withNames: Boolean,
    ) = when (what) {
        Handover.SHARE_IMAGE -> viewModel.sharePng(planPng(withNames))
        Handover.EXPORT_IMAGE -> viewModel.exportPng(planPng(withNames))
        Handover.SHARE_FILE -> viewModel.camps.shareFile(withNames)
        Handover.EXPORT_FILE -> viewModel.camps.exportFile(withNames)
        Handover.SHARE_SETUP -> viewModel.camps.shareSetup(withNames)
        Handover.EXPORT_SETUP -> viewModel.camps.exportSetup(withNames)
    }

    // A plan without people has no names to keep back.
    fun start(what: Handover) {
        val setup = what == Handover.SHARE_SETUP || what == Handover.EXPORT_SETUP
        val names = if (setup) viewModel.camps.setupNamesPeople else state.project.namesPeople
        if (names) handover = what else handOver(what, withNames = true)
    }

    val actions =
        ShellActions(
            onExportPng = { start(Handover.EXPORT_IMAGE) },
            onExportFile = { start(Handover.EXPORT_FILE) },
            onOpenAutoSetup = {
                rearrange = false
                showAutoSetup = true
            },
            onOpenSpacing = { showSpacing = true },
            onEditPreset = { editingPresetId = it },
            onNewPreset = { showNewPreset = true },
            onToggleTheme = { viewModel.setDarkTheme(!darkThemeEnabled) },
            onEditCamp = {
                // The start card's name field ignores changes while it has the focus, so it must let go first.
                rootFocusRequester.requestFocus()
                if (state.viewOnly) showViewOnly = true else editingCampId = state.project.id
            },
            onTakePlan = if (planSources.isEmpty()) null else ({ showPlanPicker = true }),
            onOpenApplication = { applicationCampId = state.project.id },
            onOpenInfo = { showInfo = true },
            onSharePng = if (viewModel.canShare) ({ start(Handover.SHARE_IMAGE) }) else null,
            onShareFile = { start(Handover.SHARE_FILE) },
            onEditCrew = { showCrew = true },
            onShareCamp =
                if (syncState != null && syncState.teamOf(state.project.id) == null && state.camps.any { it.id == state.project.id }) {
                    ({ sharingCampId = state.project.id })
                } else {
                    null
                },
            onViewOnly = { showViewOnly = true },
            onOwnTent = { tent ->
                val isFree =
                    tent.owners.isEmpty() || OwnTents.anyOwnerComes(state.project, tent) ||
                        OwnTents.standing(state.project, tent.id) != null
                if (isFree) viewModel.campers.putUp(tent.id) else askedTentId = tent.id
            },
            onPlanPress = { rootFocusRequester.requestFocus() },
        )

    val currentActions by rememberUpdatedState(actions)

    MaterialTheme(
        colorScheme = if (darkThemeEnabled) FeldbuchDarkColorScheme else FeldbuchLightColorScheme,
        shapes = FeldbuchShapes,
        typography = feldbuchTypography(),
    ) {
        BoxWithConstraints(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface)
                    .focusRequester(rootFocusRequester)
                    .focusable()
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.key == Key.ShiftLeft || keyEvent.key == Key.ShiftRight) {
                            shiftPressed = keyEvent.type == KeyEventType.KeyDown
                        }
                        false
                    }
                    // Not a preview handler: a focused text field must get Delete first (it deletes a character there).
                    .onKeyEvent { !state.showCamps && handleShortcut(it, viewModel, state, copySuffix) },
        ) {
            val compact by rememberUpdatedState(AppUiLogic.shouldUseCompactShell(isAndroid = isAndroid, widthDp = maxWidth.value))
            // The wide intro shows a camp on grass behind the status bar, the narrow one is a plain page.
            val planOnTop = if (state.showIntro) maxWidth >= WideIntroWidth else !state.showCamps
            SystemBarIcons(
                darkStatusBarIcons = AppUiLogic.darkStatusBarIcons(darkThemeEnabled, planOnTop, planDimmed && !state.showIntro),
                darkNavigationBarIcons = !darkThemeEnabled,
            )
            NavDisplay(
                backStack = state.backStack,
                modifier = Modifier.fillMaxSize(),
                onBack = viewModel.camps::showOverview,
                transitionSpec = { if (compact) Motion.openScreen else Motion.step(forward = true) },
                popTransitionSpec = { if (compact) Motion.closeScreen else Motion.step(forward = false) },
                predictivePopTransitionSpec = { edge -> Motion.backGesture(toRight = edge != NavigationEvent.EDGE_RIGHT) },
                // Navigation keeps an entry while the back stack is the same: read changing values as state in here.
                entryProvider =
                    entryProvider {
                        entry<Screen.Camps> {
                            val camps by campsViewModel.uiState.collectAsStateWithLifecycle(campsViewModel.currentState)
                            CampsScreen(
                                camps,
                                campsViewModel,
                                shownToday,
                                onEditCamp = { editingCampId = it },
                                onNewWithPlan = {
                                    planFromId = it
                                    editingCampId = ""
                                },
                                onOpenInfo = { showInfo = true },
                                onEditCrew = { showCrew = true },
                                sync = syncViewModel,
                                onOpenSync = { showSync = true },
                                onShareCamp = { sharingCampId = it },
                                onApplication = {
                                    campsViewModel.open(it)
                                    applicationCampId = it
                                },
                                onHandover = ::start,
                            )
                        }
                        entry<Screen.Plan> {
                            if (compact) {
                                CompactLayout(state, viewModel, presetDrag, currentActions, onDim = { planDimmed = it })
                            } else {
                                ExpandedLayout(state, viewModel, presetDrag, currentActions, shiftPressed, darkThemeEnabled)
                            }
                        }
                    },
            )
            presetDrag.dragged?.let { DragLabel(it) }
            if (!state.showIntro) overlay()
            AnimatedVisibility(visible = state.showIntro, enter = fadeIn(), exit = Motion.cardOut) {
                IntroScreen(onDone = viewModel::finishIntro)
            }
        }
        if (showAutoSetup) {
            AutoSetupDialog(
                presets = state.presets,
                project = if (rearrange) state.rearranged() else state.project,
                onConfirm = {
                    // The dialog stays open (and blocks edits) while the draft is made; closing it cancels.
                    val draft = withContext(Dispatchers.Default) { viewModel.autoSetupDraft(it, rearrange) }
                    viewModel.autoSetup(it, draft)
                    showAutoSetup = false
                },
                onDismiss = { showAutoSetup = false },
                rearrange = rearrange,
                camps = state.camps,
                startTents = if (rearrange) emptyList() else OwnTents.missing(state.project, state.ownTents).map { it.presetId },
            )
        }
        if (showSpacing) {
            SpacingDialog(
                rules = state.project.spacing,
                onConfirm = {
                    showSpacing = false
                    viewModel.setSpacing(it)
                },
                onDismiss = { showSpacing = false },
            )
        }
        editingCampId?.let { id ->
            CampDetailsDialog(
                camp = if (id == state.project.id) state.project else state.camps.firstOrNull { it.id == id },
                onConfirm = {
                    campsViewModel.saveDetails(it, planFromId)
                    editingCampId = null
                    planFromId = null
                },
                onDismiss = {
                    editingCampId = null
                    planFromId = null
                },
                planName = state.camps.firstOrNull { it.id == planFromId }?.name,
            )
        }
        if (showPlanPicker) {
            PlanPickerDialog(
                sources = planSources,
                presets = state.presets,
                onPick = {
                    showPlanPicker = false
                    viewModel.camps.takePlan(it)
                },
                onDismiss = { showPlanPicker = false },
            )
        }
        if (applicationCampId == state.project.id) {
            val sketchPng = { sketch: PlannerProject -> renderCampPng(sketch, state.presets, presetNames, fontFamilyResolver, planFont) }
            ApplicationDialog(
                project = state.project,
                presets = state.presets,
                savedContact = state.contact,
                actions =
                    ApplicationActions(
                        onExportPdf = viewModel.applicant::exportPdf,
                        onExportPng = { viewModel.exportPng(sketchPng(it)) },
                        onSharePdf = if (viewModel.canShare) viewModel.applicant::sharePdf else null,
                        onSharePng = if (viewModel.canShare) ({ viewModel.sharePng(sketchPng(it)) }) else null,
                        onKeep = viewModel.applicant::keep,
                        onStatus = if (state.viewOnly) null else ({ viewModel.camps.saveDetails(it) }),
                    ),
                render = { sketch, scale ->
                    renderCampPng(
                        sketch,
                        state.presets,
                        presetNames,
                        fontFamilyResolver,
                        planFont,
                        textDensity = scale.density,
                        paddingMeters = scale.paddingMeters,
                        everyName = scale.everyName,
                    )
                },
                onDismiss = { applicationCampId = null },
            )
        }
        handover?.let { what ->
            ShareNamesDialog(
                what,
                onConfirm = { withNames ->
                    handover = null
                    handOver(what, withNames)
                },
                onDismiss = { handover = null },
            )
        }
        if (syncViewModel != null) {
            SyncDialogs(
                syncViewModel,
                state.camps,
                showSync,
                onShow = { showSync = it },
                sharingCampId,
                onShareEnd = { sharingCampId = null },
            )
            EnterGroup(syncViewModel, viewModel, onEnter = { showSync = false })
        }
        if (showViewOnly) {
            ViewOnlyDialog(syncState?.teamOf(state.project.id)?.name.orEmpty(), onDismiss = { showViewOnly = false })
        }
        if (showCrew) CrewSheet(state, viewModel, shownToday, onDismiss = { showCrew = false })
        askedTentId?.let { OwnersQuestion(it, state, viewModel, onDone = { askedTentId = null }) }
        if (showInfo) InfoDialog(desktop = !isAndroid, onDismiss = { showInfo = false })
        if (state.siteTooTight) {
            SiteTooTightDialog(
                onRearrange = {
                    viewModel.dismissSiteTooTight()
                    rearrange = true
                    showAutoSetup = true
                },
                onUndo = {
                    viewModel.dismissSiteTooTight()
                    viewModel.undo()
                },
                onDismiss = viewModel::dismissSiteTooTight,
            )
        }
        state.notice?.let { NoticeDialog(it, viewModel::dismissNotice) }
        state.pendingImport?.let { import ->
            ImportConflictDialog(
                names = import.camps + import.typeIds.map { presetNames[it] ?: it },
                onReplace = { viewModel.camps.resolveImport(replace = true, copySuffix) },
                onKeepBoth = { viewModel.camps.resolveImport(replace = false, copySuffix) },
                onDismiss = viewModel.camps::cancelImport,
            )
        }
        PresetDialogs(
            viewModel,
            edited = state.presets.firstOrNull { it.id == editingPresetId },
            onEditEnd = { editingPresetId = null },
            isNew = showNewPreset,
            onNewEnd = { showNewPreset = false },
        )
    }
}

@Composable
private fun NoticeDialog(
    notice: Notice,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } },
    text = { Text(stringResource(notice.text)) },
)

/** For a tent type of the user's own, and for changing any. */
@Composable
private fun PresetDialogs(
    viewModel: PlannerViewModel,
    edited: TentPreset?,
    onEditEnd: () -> Unit,
    isNew: Boolean,
    onNewEnd: () -> Unit,
) {
    if (isNew) {
        PresetDialog(
            preset = null,
            onConfirm = {
                onNewEnd()
                viewModel.savePreset(it)
                // Lit in the list and among the recently used, so it is found at once.
                viewModel.selectPreset(it.id)
            },
            onDismiss = onNewEnd,
        )
    }
    if (edited != null) {
        PresetDialog(
            preset = edited,
            onConfirm = {
                onEditEnd()
                viewModel.savePreset(it)
            },
            onDismiss = onEditEnd,
        )
    }
}

/** The plan with a setup of just the tents that stand on it. */
private fun PlannerUiState.rearranged(): PlannerProject =
    project.copy(autoSetup = PlannerDomainOps.rearrangeRequest(project, presets.associateBy { it.id }))

/** A smaller site pushed tents into each other: arrange them anew, take the size back, or leave it. */
@Composable
private fun SiteTooTightDialog(
    onRearrange: () -> Unit,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.site_tight_title)) },
        text = { Text(stringResource(Res.string.site_tight_text)) },
        confirmButton = { Button(onClick = onRearrange) { Text(stringResource(Res.string.site_tight_rearrange)) } },
        dismissButton = {
            TextButton(onClick = onUndo) { Text(stringResource(Res.string.undo)) }
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.site_tight_keep)) }
        },
    )
}

/** The file has other versions of what is here under [names]. */
@Composable
private fun ImportConflictDialog(
    names: List<String>,
    onReplace: () -> Unit,
    onKeepBoth: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.import_conflict_title)) },
        text = {
            Text(
                names.joinToString("\n") { "• $it" } + "\n\n" + stringResource(Res.string.import_conflict_text),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = { Button(onClick = onKeepBoth) { Text(stringResource(Res.string.import_keep_both)) } },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
            TextButton(onClick = onReplace) { Text(stringResource(Res.string.import_replace)) }
        },
    )
}

private val Notice.text: StringResource
    get() =
        when (this) {
            Notice.IMPORT_DONE -> Res.string.import_done
            Notice.IMPORT_FAILED -> Res.string.import_failed
            Notice.IMPORT_MISSING_TYPES -> Res.string.import_missing_types
            Notice.EXPORT_FAILED -> Res.string.export_failed
            Notice.SAVE_FAILED -> Res.string.save_failed
            Notice.DELETE_FAILED -> Res.string.delete_failed
            Notice.VIEW_ONLY -> Res.string.sync_view_only
            Notice.CHANGED_PART_REMOVED -> Res.string.sync_part_removed
            Notice.NO_LONGER_SHARED -> Res.string.sync_no_longer_shared
        }

/** Desktop shortcuts; true when [event] was one. */
private fun handleShortcut(
    event: KeyEvent,
    viewModel: PlannerViewModel,
    state: PlannerUiState,
    copySuffix: String,
): Boolean {
    val hasSelection = state.selectedAssetIds.isNotEmpty()
    val hasTarget = hasSelection || state.selectedZone != null
    if (event.key in ARROWS && hasTarget && !event.isCtrlPressed && !event.isMetaPressed) {
        // A held arrow key is one undo step.
        if (event.type == KeyEventType.KeyUp) viewModel.finishNudge() else viewModel.nudgeSelection(arrowStep(event, state))
        return true
    }
    if (event.type != KeyEventType.KeyDown) return false
    val ctrl = event.isCtrlPressed || event.isMetaPressed
    val key = event.key
    when {
        ctrl && key == Key.Z && event.isShiftPressed -> {
            viewModel.redo()
        }

        ctrl && key == Key.Z -> {
            viewModel.undo()
        }

        ctrl && key == Key.Y -> {
            viewModel.redo()
        }

        ctrl && key == Key.D && hasSelection -> {
            viewModel.duplicateSelection(copySuffix)
        }

        ctrl && key == Key.A -> {
            viewModel.selectAll()
        }

        ctrl -> {
            return false
        }

        // The delete key of a Mac keyboard is Backspace.
        (key == Key.Delete || key == Key.Backspace) && hasTarget -> {
            viewModel.deleteSelection()
        }

        key == Key.R && hasSelection -> {
            viewModel.rotateSelected(if (event.isShiftPressed) -ROTATE_STEP_DEG else ROTATE_STEP_DEG)
            viewModel.commitHistory()
        }

        key == Key.L && hasSelection -> {
            viewModel.toggleLockSelected()
        }

        key == Key.Escape -> {
            viewModel.setSelection(emptySet())
        }

        else -> {
            return false
        }
    }
    return true
}

private val ARROWS = setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)

/** One grid square, or 10 cm with Shift. */
private fun arrowStep(
    event: KeyEvent,
    state: PlannerUiState,
): Vec2 {
    val step = if (event.isShiftPressed) FINE_STEP_METERS else state.project.gridMeters
    return when (event.key) {
        Key.DirectionLeft -> Vec2(-step, 0f)
        Key.DirectionRight -> Vec2(step, 0f)
        Key.DirectionUp -> Vec2(0f, -step)
        else -> Vec2(0f, step)
    }
}

private const val PLAN_OPENS_MS = 600L
private const val FINE_STEP_METERS = 0.1f

/** The preset's name following the finger while it is dragged out of the inventory. */
@Composable
private fun DragLabel(drag: DraggedPreset) {
    val density = LocalDensity.current
    Card(
        modifier =
            Modifier
                .padding(
                    start = with(density) { drag.rootPosition.x.toDp() },
                    top = with(density) { drag.rootPosition.y.toDp() },
                ).border(1.dp, MaterialTheme.colorScheme.primary),
    ) {
        Text(
            "➕ ${drag.label}",
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Everything about other devices and groups that can lie over any screen. */
@Composable
private fun SyncDialogs(
    syncViewModel: SyncViewModel,
    camps: List<PlannerProject>,
    shown: Boolean,
    onShow: (Boolean) -> Unit,
    sharingCampId: String?,
    onShareEnd: () -> Unit,
) {
    val state by syncViewModel.state.collectAsStateWithLifecycle()
    val request by syncViewModel.request.collectAsStateWithLifecycle()
    if (shown) SyncDialog(syncViewModel, camps, onDismiss = { onShow(false) })
    camps.firstOrNull { it.id == sharingCampId }?.let { ShareCampDialog(it, syncViewModel, onDismiss = onShareEnd) }
    OpenedInvitationDialog(syncViewModel)
    SyncNewsDialog(syncViewModel, camps)
    request.invitation?.let { (groupId, link) ->
        state.teams.firstOrNull { it.id == groupId }?.let { InvitationDialog(it, link, syncViewModel) }
    }
    DeletedElsewhereDialog(syncViewModel)
    SyncProblemDialog(syncViewModel)
}

/** Takes whoever joined a group to its camp, or to the overview when there are several. */
@Composable
private fun EnterGroup(
    syncViewModel: SyncViewModel,
    viewModel: PlannerViewModel,
    onEnter: () -> Unit,
) {
    val request by syncViewModel.request.collectAsStateWithLifecycle()
    val enter by rememberUpdatedState(onEnter)
    val groupId = request.entering
    LaunchedEffect(groupId) {
        if (groupId == null) return@LaunchedEffect
        enter()
        viewModel.finishIntro()
        val camps =
            syncViewModel.state.value.shared.values
                .filter { it.groupId == groupId }
        if (camps.size == 1) {
            viewModel.camps.open(camps.single().campId)
            // Once the plan is there: the first look shows all of it.
            delay(PLAN_OPENS_MS)
            viewModel.fitPlan()
        } else {
            viewModel.camps.showOverview()
        }
        syncViewModel.entered()
    }
}

@Composable
private fun ViewOnlyDialog(
    groupName: String,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(stringResource(Res.string.plan_view_only)) },
    text = { Text(stringResource(Res.string.plan_view_only_text, groupName)) },
    confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.close)) } },
)

/** The camp people and their tents, over the plan or the overview. */
@Composable
private fun CrewSheet(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    today: LocalDate,
    onDismiss: () -> Unit,
) {
    var page by rememberSaveable(stateSaver = PeoplePage.Saver) { mutableStateOf<PeoplePage?>(null) }
    SheetDialog(Res.string.people_crew, onDismiss = onDismiss, scrolls = false) {
        // The open camp may be newer than its saved version.
        val camps = state.camps.filter { it.id != state.project.id } + state.project
        val year = (state.project.startDate ?: today).year
        CrewPane(state.crew, state.ownTents, state.presets, camps, viewModel.campers, today, page, { page = it }, year = year)
    }
}

@Composable
private fun OwnersQuestion(
    tentId: String,
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onDone: () -> Unit,
) {
    val tent = state.ownTents.firstOrNull { it.id == tentId } ?: return
    AskOwnersDialog(
        tent,
        onAnswer = { withOwners ->
            onDone()
            viewModel.campers.putUp(tentId, withOwners)
        },
        onDismiss = onDone,
    )
}

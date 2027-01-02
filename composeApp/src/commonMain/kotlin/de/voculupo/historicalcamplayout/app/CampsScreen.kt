package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.voculupo.historicalcamplayout.CampPlans
import de.voculupo.historicalcamplayout.CampSchedule
import de.voculupo.historicalcamplayout.CampStatus
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.canvas.drawAsset
import de.voculupo.historicalcamplayout.features.planner.canvas.inDrawingOrder
import de.voculupo.historicalcamplayout.features.planner.canvas.polygonPath
import de.voculupo.historicalcamplayout.features.planner.canvas.sailCovers
import de.voculupo.historicalcamplayout.features.planner.state.CampsUiState
import de.voculupo.historicalcamplayout.features.planner.state.CampsViewModel
import de.voculupo.historicalcamplayout.sync.GroupRole
import de.voculupo.historicalcamplayout.sync.SyncViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.application
import lagerplaner.composeapp.generated.resources.camp_delete_text
import lagerplaner.composeapp.generated.resources.camp_delete_title
import lagerplaner.composeapp.generated.resources.camp_edit
import lagerplaner.composeapp.generated.resources.camp_has_notes
import lagerplaner.composeapp.generated.resources.camp_mark_applied
import lagerplaner.composeapp.generated.resources.camp_mark_declined
import lagerplaner.composeapp.generated.resources.camp_more
import lagerplaner.composeapp.generated.resources.camp_new
import lagerplaner.composeapp.generated.resources.camp_next_days
import lagerplaner.composeapp.generated.resources.camp_next_today
import lagerplaner.composeapp.generated.resources.camp_next_tomorrow
import lagerplaner.composeapp.generated.resources.camp_no_date
import lagerplaner.composeapp.generated.resources.camp_settle
import lagerplaner.composeapp.generated.resources.camp_size
import lagerplaner.composeapp.generated.resources.camp_tents
import lagerplaner.composeapp.generated.resources.camp_tents_one
import lagerplaner.composeapp.generated.resources.camp_to_draft
import lagerplaner.composeapp.generated.resources.camp_with_plan
import lagerplaner.composeapp.generated.resources.camps_calendar
import lagerplaner.composeapp.generated.resources.camps_empty
import lagerplaner.composeapp.generated.resources.camps_empty_title
import lagerplaner.composeapp.generated.resources.camps_list
import lagerplaner.composeapp.generated.resources.camps_own_devices
import lagerplaner.composeapp.generated.resources.camps_past
import lagerplaner.composeapp.generated.resources.camps_this_device
import lagerplaner.composeapp.generated.resources.camps_title
import lagerplaner.composeapp.generated.resources.camps_undated
import lagerplaner.composeapp.generated.resources.copy_suffix
import lagerplaner.composeapp.generated.resources.date_day
import lagerplaner.composeapp.generated.resources.date_in_month
import lagerplaner.composeapp.generated.resources.date_in_year
import lagerplaner.composeapp.generated.resources.date_short
import lagerplaner.composeapp.generated.resources.date_short_day
import lagerplaner.composeapp.generated.resources.date_short_days
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.duplicate
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_application
import lagerplaner.composeapp.generated.resources.ic_block
import lagerplaner.composeapp.generated.resources.ic_check
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_copy
import lagerplaner.composeapp.generated.resources.ic_delete
import lagerplaner.composeapp.generated.resources.ic_download
import lagerplaner.composeapp.generated.resources.ic_edit
import lagerplaner.composeapp.generated.resources.ic_map
import lagerplaner.composeapp.generated.resources.ic_more
import lagerplaner.composeapp.generated.resources.ic_people
import lagerplaner.composeapp.generated.resources.ic_restart
import lagerplaner.composeapp.generated.resources.ic_share
import lagerplaner.composeapp.generated.resources.ic_template
import lagerplaner.composeapp.generated.resources.ic_tent
import lagerplaner.composeapp.generated.resources.ic_upload
import lagerplaner.composeapp.generated.resources.import_file
import lagerplaner.composeapp.generated.resources.info_title
import lagerplaner.composeapp.generated.resources.months
import lagerplaner.composeapp.generated.resources.more
import lagerplaner.composeapp.generated.resources.no_tents_yet
import lagerplaner.composeapp.generated.resources.people
import lagerplaner.composeapp.generated.resources.setup_export
import lagerplaner.composeapp.generated.resources.setup_share
import lagerplaner.composeapp.generated.resources.sync_delete_text
import lagerplaner.composeapp.generated.resources.sync_share
import lagerplaner.composeapp.generated.resources.sync_short
import lagerplaner.composeapp.generated.resources.sync_title
import lagerplaner.composeapp.generated.resources.sync_unshare
import lagerplaner.composeapp.generated.resources.template_open
import lagerplaner.composeapp.generated.resources.template_save
import lagerplaner.composeapp.generated.resources.templates
import lagerplaner.composeapp.generated.resources.year_month
import lagerplaner.composeapp.generated.resources.year_people
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.min

private val WideCampsWidth = 840.dp

/** All camps: list and calendar side by side, or one at a time on phones. */
@Composable
internal fun CampsScreen(
    state: CampsUiState,
    viewModel: CampsViewModel,
    today: LocalDate,
    onEditCamp: (id: String) -> Unit,
    onNewWithPlan: (id: String) -> Unit = {},
    onOpenInfo: () -> Unit = {},
    onEditCrew: () -> Unit = {},
    sync: SyncViewModel? = null,
    onOpenSync: () -> Unit = {},
    onShareCamp: (id: String) -> Unit = {},
    onApplication: (id: String) -> Unit = {},
    /** Exports or shares everything, after asking about the names in it. */
    onHandover: (Handover) -> Unit = {},
) {
    val newCamp = { onEditCamp("") }
    var phoneTab by rememberSaveable { mutableIntStateOf(0) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        BoxWithConstraints(modifier = Modifier.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= WideCampsWidth
            AnimatedContent(
                state.camps.isEmpty(),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                contentAlignment = Alignment.TopCenter,
            ) { none ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    if (none) {
                        NoCamps(
                            newCamp,
                            viewModel::importFile,
                            onOpenInfo,
                            onOpenSync.takeIf { sync != null },
                            Modifier.align(Alignment.Center),
                        )
                    } else if (wide) {
                        Column(modifier = Modifier.widthIn(max = 1360.dp).fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 24.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(
                                    stringResource(Res.string.camps_title),
                                    style = MaterialTheme.typography.headlineLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                if (sync != null) TextButton(onClick = onOpenSync) { Text(stringResource(Res.string.sync_title)) }
                                FilesMenu(viewModel, onHandover)
                                Button(onClick = newCamp) { Text(stringResource(Res.string.camp_new)) }
                            }
                            Row(modifier = Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                                Box(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                                    CampList(
                                        state,
                                        viewModel,
                                        today,
                                        onEditCamp,
                                        onNewWithPlan,
                                        onOpenInfo,
                                        sync,
                                        onShareCamp,
                                        onApplication,
                                    )
                                }
                                Box(modifier = Modifier.weight(1.7f).verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
                                    YearOrMonths(state, viewModel, today, onEditCrew)
                                }
                            }
                        }
                    } else {
                        PhoneCamps(
                            state,
                            viewModel,
                            today,
                            onEditCamp,
                            onNewWithPlan,
                            onOpenInfo,
                            sync,
                            onOpenSync,
                            onShareCamp,
                            onApplication,
                            phoneTab,
                            onTab = { phoneTab = it },
                            onHandover = onHandover,
                        )
                        // The people have a button of their own.
                        if (phoneTab != CREW_TAB) {
                            ExtendedFloatingActionButton(
                                onClick = newCamp,
                                icon = { Icon(painterResource(Res.drawable.ic_add), stringResource(Res.string.camp_new)) },
                                text = { Text(stringResource(Res.string.camp_new)) },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The last of "Liste | Kalender | Leute" on phones. */
private const val CREW_TAB = 2

/** The calendar, or the same year as a table of who comes where. */
@Composable
private fun YearOrMonths(
    state: CampsUiState,
    viewModel: CampsViewModel,
    today: LocalDate,
    onEditCrew: () -> Unit,
) {
    var showPeople by rememberSaveable { mutableStateOf(false) }
    var year by rememberSaveable { mutableStateOf((CampSchedule.overview(state.camps, today).next?.startDate ?: today).year) }
    val tabs = rememberSaveableStateHolder()
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
            PillToggle(
                Res.string.year_month,
                Res.string.year_people,
                secondSelected = showPeople,
                onChange = { showPeople = it },
                modifier = Modifier.padding(4.dp),
            )
        }
        tabs.SaveableStateProvider(showPeople) {
            if (showPeople) {
                YearTable(state.camps, state.crew, viewModel.campers, year, onYear = { year = it }, onEditCrew = onEditCrew)
            } else {
                CampCalendar(state.camps, today, viewModel::open, listMonth = false, crew = state.crew)
            }
        }
    }
}

/** Before the first camp there is nothing to list or to put in a calendar, only the two ways to get one. */
@Composable
private fun NoCamps(
    onNew: () -> Unit,
    onImport: () -> Unit,
    onOpenInfo: () -> Unit,
    onOpenSync: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.widthIn(max = 400.dp).verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(painterResource(Res.drawable.ic_tent), null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(Res.string.camps_empty_title), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(Res.string.camps_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onNew, modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 52.dp)) {
            Text(stringResource(Res.string.camp_new))
        }
        TextButton(onClick = onImport, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(stringResource(Res.string.import_file))
        }
        // On a second device the camps may already be waiting.
        if (onOpenSync != null) {
            TextButton(onClick = onOpenSync, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(Res.string.sync_title))
            }
        }
        InfoButton(onOpenInfo)
    }
}

/** Quiet, at the very end: nobody plans a camp with it. */
@Composable
private fun InfoButton(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(stringResource(Res.string.info_title), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PhoneCamps(
    state: CampsUiState,
    viewModel: CampsViewModel,
    today: LocalDate,
    onEditCamp: (id: String) -> Unit,
    onNewWithPlan: (id: String) -> Unit,
    onOpenInfo: () -> Unit,
    sync: SyncViewModel?,
    onOpenSync: () -> Unit,
    onShareCamp: (id: String) -> Unit,
    onApplication: (id: String) -> Unit,
    tab: Int,
    onTab: (Int) -> Unit,
    onHandover: (Handover) -> Unit,
) {
    // Keeps the chosen month and the unfolded past while the other tab is shown.
    val tabs = rememberSaveableStateHolder()
    var crewPage by rememberSaveable(stateSaver = PeoplePage.Saver) { mutableStateOf<PeoplePage?>(null) }
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(modifier = Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.camps_title),
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            if (sync != null) {
                TextButton(onClick = onOpenSync, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(painterResource(Res.drawable.ic_people), null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.sync_short), maxLines = 1)
                }
            }
            FilesMenu(viewModel, onHandover)
        }
        Surface(modifier = Modifier.padding(vertical = 10.dp), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
            PillChoice(
                listOf(Res.string.camps_list, Res.string.camps_calendar, Res.string.people).map { stringResource(it) },
                selected = tab,
                onPick = onTab,
                modifier = Modifier.fillMaxWidth().padding(4.dp),
            )
        }
        AnimatedContent(
            tab,
            transitionSpec = { Motion.step(forward = targetState > initialState) },
            modifier = Modifier.weight(1f),
        ) { shown ->
            tabs.SaveableStateProvider(shown) {
                if (shown == CREW_TAB) {
                    CrewPane(
                        state.crew,
                        state.ownTents,
                        state.presets,
                        state.camps,
                        viewModel.campers,
                        today,
                        crewPage,
                        onPage = { crewPage = it },
                        modifier = Modifier.fillMaxHeight(),
                    )
                } else {
                    // The space at the end keeps the last row clear of the floating button.
                    Box(modifier = Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 96.dp)) {
                        if (shown == 0) {
                            CampList(state, viewModel, today, onEditCamp, onNewWithPlan, onOpenInfo, sync, onShareCamp, onApplication)
                        } else {
                            CampCalendar(state.camps, today, viewModel::open, listMonth = true, crew = state.crew)
                        }
                    }
                }
            }
        }
    }
}

/** What moves all camps in and out as a file. */
@Composable
private fun FilesMenu(
    viewModel: CampsViewModel,
    onHandover: (Handover) -> Unit,
) {
    Box {
        var open by remember { mutableStateOf(false) }

        fun run(action: () -> Unit): () -> Unit =
            {
                open = false
                action()
            }
        IconButton(onClick = { open = true }) { Icon(painterResource(Res.drawable.ic_more), stringResource(Res.string.more)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            Column(modifier = Modifier.width(300.dp)) {
                MenuRow(Res.drawable.ic_download, Res.string.import_file, run(viewModel::importFile))
                MenuRow(Res.drawable.ic_upload, Res.string.setup_export, run { onHandover(Handover.EXPORT_SETUP) })
                if (viewModel.canShare) {
                    MenuRow(Res.drawable.ic_share, Res.string.setup_share, run { onHandover(Handover.SHARE_SETUP) })
                }
            }
        }
    }
}

@Composable
private fun CampList(
    state: CampsUiState,
    viewModel: CampsViewModel,
    today: LocalDate,
    onEditCamp: (id: String) -> Unit,
    onNewWithPlan: (id: String) -> Unit,
    onOpenInfo: () -> Unit,
    sync: SyncViewModel?,
    onShareCamp: (id: String) -> Unit,
    onApplication: (id: String) -> Unit,
) {
    val syncState = sync?.state?.collectAsStateWithLifecycle()?.value
    val overview = remember(state.camps, today) { CampSchedule.overview(state.camps, today) }
    val teams =
        remember(overview, syncState) {
            val coming = overview.years.flatMap { it.second } + overview.undated
            syncState
                ?.teams
                .orEmpty()
                .map { team -> team to coming.filter { syncState?.teamOf(it.id)?.id == team.id } }
                .filter { it.second.isNotEmpty() }
        }
    val inTeams = teams.flatMap { it.second }.map { it.id }.toSet()
    var showPast by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<PlannerProject?>(null) }
    var templateFromId by rememberSaveable { mutableStateOf<String?>(null) }
    // Settling needs a date; a camp without one is asked for it first.
    var datingId by rememberSaveable { mutableStateOf<String?>(null) }
    val menu: @Composable (PlannerProject) -> Unit = { camp ->
        CampMenu(
            camp,
            viewModel,
            onEdit = { onEditCamp(camp.id) },
            onNewWithPlan = { onNewWithPlan(camp.id) },
            onSaveTemplate = { templateFromId = camp.id },
            onStatus = {
                if (it == CampStatus.SETTLED && camp.startDate == null) {
                    datingId = camp.id
                } else {
                    viewModel.saveDetails(camp.withStatus(it))
                }
            },
            onDelete = { deleting = camp },
            canDelete = syncState?.teamOf(camp.id) == null || syncState.shared[camp.id]?.role == GroupRole.LEAD,
            canEdit = syncState?.shared?.get(camp.id)?.role != GroupRole.VIEWER,
            onApplication = { onApplication(camp.id) },
            onShare = if (syncState == null || syncState.teamOf(camp.id) != null) null else ({ onShareCamp(camp.id) }),
            onUnshare =
                if (syncState?.teamOf(camp.id) != null &&
                    syncState.shared[camp.id]?.role == GroupRole.LEAD
                ) {
                    ({ sync.unshare(camp.id) })
                } else {
                    null
                },
        )
    }
    val group: @Composable (List<PlannerProject>, Boolean, Boolean) -> Unit = { camps, withYear, ofTeam ->
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
            AnimatedRows(camps, key = { it.id }) { i, camp ->
                Column {
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    // A template is there to start camps from; its own plan is edited through the menu, not by accident.
                    val open = { if (camp.template && camp.assets.isNotEmpty()) onNewWithPlan(camp.id) else viewModel.open(camp.id) }
                    val team = syncState?.teamOf(camp.id)?.name.takeIf { !ofTeam }
                    val looksOn = ofTeam && syncState?.shared?.get(camp.id)?.role == GroupRole.VIEWER
                    CampRow(camp, state.presets, withYear, team, looksOn, onOpen = open, menu = { menu(camp) })
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedValue(overview.next) {
            NextCampCard(
                it,
                state.presets,
                today,
                syncState?.teamOf(it.id)?.name,
                looksOn = syncState?.shared?.get(it.id)?.role == GroupRole.VIEWER,
                onOpen = { viewModel.open(it.id) },
                menu = { menu(it) },
            )
        }
        teams.forEach { (team, camps) ->
            GroupHeading(team.name, camps.size)
            group(camps, true, true)
        }
        val own = overview.years.map { (year, camps) -> year to camps.filter { it.id !in inTeams } }.filter { it.second.isNotEmpty() }
        val undated = overview.undated.filter { it.id !in inTeams }
        if (teams.isNotEmpty() && own.size + undated.size > 0) {
            Text(
                stringResource(if (syncState?.syncOwn == true) Res.string.camps_own_devices else Res.string.camps_this_device),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 8.dp, top = 16.dp),
            )
        }
        AnimatedValue(own.ifEmpty { null }) { years ->
            AnimatedRows(years, key = { (year, _) -> year }) { i, (year, camps) ->
                Column(modifier = Modifier.padding(top = if (i > 0) 8.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    GroupHeading(year.toString(), camps.size)
                    group(camps, false, false)
                }
            }
        }
        AnimatedValue(undated.ifEmpty { null }) { camps ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GroupHeading(stringResource(Res.string.camps_undated), camps.size)
                group(camps, false, false)
            }
        }
        AnimatedValue(overview.templates.ifEmpty { null }) { templates ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GroupHeading(stringResource(Res.string.templates), templates.size)
                group(templates, false, false)
            }
        }
        AnimatedValue(overview.past.ifEmpty { null }) { past ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                GroupHeading(stringResource(Res.string.camps_past), past.size, open = showPast) { showPast = !showPast }
                AnimatedVisibility(showPast, enter = Motion.unfold, exit = Motion.fold) { group(past, true, false) }
            }
        }
        InfoButton(onOpenInfo)
    }
    templateFromId?.let { id ->
        TemplateNameDialog(
            onConfirm = {
                templateFromId = null
                viewModel.saveAsTemplate(id, it)
            },
            onDismiss = { templateFromId = null },
        )
    }
    state.camps.firstOrNull { it.id == datingId }?.let { camp ->
        SettleDialog(
            camp,
            onSettle = {
                datingId = null
                viewModel.saveDetails(it)
            },
            onDismiss = { datingId = null },
        )
    }
    deleting?.let { camp ->
        val shared = syncState?.teamOf(camp.id) != null
        DangerDialog(
            title = stringResource(Res.string.camp_delete_title, camp.name),
            text = stringResource(if (shared) Res.string.sync_delete_text else Res.string.camp_delete_text),
            confirm = stringResource(Res.string.delete),
            onConfirm = {
                deleting = null
                if (shared) sync.deleteShared(camp.id) else viewModel.delete(camp.id)
            },
            onDismiss = { deleting = null },
        )
    }
}

/** Asks for the days of a camp without any, as settling needs them. */
@Composable
internal fun SettleDialog(
    camp: PlannerProject,
    onSettle: (PlannerProject) -> Unit,
    onDismiss: () -> Unit,
) = DatesDialog(
    start = null,
    end = null,
    onConfirm = { from, to ->
        onSettle(
            camp
                .copy(startDate = LocalDate.fromEpochDays(from), endDate = LocalDate.fromEpochDays(to).takeIf { to != from })
                .withStatus(CampStatus.SETTLED),
        )
    },
    onDismiss = onDismiss,
)

/** With [onToggle] the heading folds its group. */
@Composable
private fun GroupHeading(
    title: String,
    count: Int,
    open: Boolean = false,
    onToggle: (() -> Unit)? = null,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.small)
                .then(if (onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier)
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(count.toString(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onToggle != null) {
            Icon(
                painterResource(Res.drawable.ic_chevron_right),
                null,
                modifier = Modifier.padding(start = 6.dp).size(20.dp).rotate(animateFloatAsState(if (open) 270f else 90f).value),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NextCampCard(
    camp: PlannerProject,
    presets: List<TentPreset>,
    today: LocalDate,
    group: String?,
    looksOn: Boolean,
    onOpen: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val days = today.daysUntil(camp.startDate!!)
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PlanPreview(camp, presets, Modifier.size(width = 112.dp, height = 96.dp))
            Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
                Text(
                    when {
                        days <= 0 -> stringResource(Res.string.camp_next_today)
                        days == 1 -> stringResource(Res.string.camp_next_tomorrow)
                        else -> stringResource(Res.string.camp_next_days, days)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(camp.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(campDates(camp), style = MaterialTheme.typography.bodyMedium)
                Text(
                    listOfNotNull(
                        group,
                        if (looksOn) stringResource(GroupRole.VIEWER.label) else null,
                        campFacts(camp, presets),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            menu()
        }
    }
}

@Composable
private fun CampRow(
    camp: PlannerProject,
    presets: List<TentPreset>,
    withYear: Boolean,
    group: String?,
    looksOn: Boolean,
    onOpen: () -> Unit,
    menu: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier.clickable(onClick = onOpen).heightIn(min = 60.dp).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (camp.template) {
            PlanPreview(camp, presets, Modifier.padding(vertical = 8.dp).size(width = 68.dp, height = 52.dp))
        } else {
            ShortDates(camp, Modifier.width(76.dp))
        }
        Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(camp.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(camp.startDate?.year?.takeIf { withYear }, group, campFacts(camp, presets)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (looksOn) Text(stringResource(GroupRole.VIEWER.label), style = MaterialTheme.typography.labelMedium)
        if (camp.isDraft) {
            val color = camp.status.color
            Text(
                stringResource(camp.status.label),
                style = MaterialTheme.typography.labelMedium,
                color = color,
                modifier = Modifier.dashedBorder(color).padding(horizontal = 9.dp, vertical = 3.dp),
            )
        }
        menu()
    }
}

/** Where a camp can go from here, the likeliest first. */
private val CampStatus.next: List<Triple<CampStatus, DrawableResource, StringResource>>
    get() {
        val apply = Triple(CampStatus.APPLIED, Res.drawable.ic_application, Res.string.camp_mark_applied)
        val settle = Triple(CampStatus.SETTLED, Res.drawable.ic_check, Res.string.camp_settle)
        val decline = Triple(CampStatus.DECLINED, Res.drawable.ic_block, Res.string.camp_mark_declined)
        val redraft = Triple(CampStatus.DRAFT, Res.drawable.ic_restart, Res.string.camp_to_draft)
        return when (this) {
            CampStatus.DRAFT -> listOf(apply, settle)
            CampStatus.APPLIED -> listOf(settle, decline, redraft)
            CampStatus.SETTLED -> listOf(decline, redraft)
            CampStatus.DECLINED -> listOf(settle, redraft)
        }
    }

/** What can be done with a camp from the overview. */
@Composable
private fun CampMenu(
    camp: PlannerProject,
    viewModel: CampsViewModel,
    onEdit: () -> Unit,
    onNewWithPlan: () -> Unit,
    onSaveTemplate: () -> Unit,
    onStatus: (CampStatus) -> Unit,
    onDelete: () -> Unit,
    canDelete: Boolean,
    canEdit: Boolean,
    onApplication: () -> Unit,
    onShare: (() -> Unit)?,
    onUnshare: (() -> Unit)?,
) {
    Box {
        var menu by remember { mutableStateOf(false) }
        val copySuffix = stringResource(Res.string.copy_suffix)

        fun run(action: () -> Unit): () -> Unit =
            {
                menu = false
                action()
            }
        IconButton(onClick = { menu = true }) {
            Icon(
                painterResource(Res.drawable.ic_more),
                stringResource(Res.string.camp_more, camp.name),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = MaterialTheme.shapes.large) {
            Column(modifier = Modifier.width(328.dp)) {
                if (camp.assets.isNotEmpty()) {
                    MenuRow(Res.drawable.ic_add, Res.string.camp_with_plan, run(onNewWithPlan))
                    if (!camp.template) MenuRow(Res.drawable.ic_template, Res.string.template_save, run(onSaveTemplate))
                }
                if (camp.template) MenuRow(Res.drawable.ic_map, Res.string.template_open, run { viewModel.open(camp.id) })
                if (canEdit) MenuRow(Res.drawable.ic_edit, Res.string.camp_edit, run(onEdit))
                MenuRow(Res.drawable.ic_copy, Res.string.duplicate, run { viewModel.duplicate(camp.id, copySuffix) })
                if (!camp.template && camp.assets.isNotEmpty()) {
                    MenuRow(Res.drawable.ic_application, Res.string.application, run(onApplication))
                }
                if (!camp.template && canEdit) {
                    camp.status.next.forEach { (status, icon, label) -> MenuRow(icon, label, run { onStatus(status) }) }
                }
                if (onShare != null) MenuRow(Res.drawable.ic_people, Res.string.sync_share, run(onShare))
                if (onUnshare != null) MenuRow(Res.drawable.ic_people, Res.string.sync_unshare, run(onUnshare))
                // A camp of the group is only the lead's to delete.
                if (canDelete) MenuRow(Res.drawable.ic_delete, Res.string.delete, run(onDelete), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Days over the month; a camp across two months shows its first and last day. */
@Composable
private fun ShortDates(
    camp: PlannerProject,
    modifier: Modifier = Modifier,
) {
    val months = stringArrayResource(Res.array.months)
    val start = camp.startDate
    val end = camp.lastDay

    @Composable
    fun short(date: LocalDate) = stringResource(Res.string.date_short, date.day, months.name(date).take(3))
    val (top, bottom) =
        when {
            start == null || end == null -> "–" to ""
            start == end -> stringResource(Res.string.date_short_day, start.day) to months.name(start)
            start.month == end.month -> stringResource(Res.string.date_short_days, start.day, end.day) to months.name(start)
            else -> short(start) to "– " + short(end)
        }
    Column(modifier = modifier) {
        Text(top, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
        if (bottom.isNotEmpty()) {
            Text(bottom, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** Empty while the resource is still loading (first frame). */
internal fun List<String>.name(date: LocalDate) = getOrElse(date.month.ordinal) { "" }

/** "6.–9. Mai 2027", or that there is no date yet. */
@Composable
internal fun campDates(camp: PlannerProject): String = campDates(camp.startDate, camp.lastDay)

@Composable
internal fun campDates(
    start: LocalDate?,
    end: LocalDate?,
): String {
    val months = stringArrayResource(Res.array.months)
    if (start == null || end == null) return stringResource(Res.string.camp_no_date)

    @Composable
    fun day(date: LocalDate) = stringResource(Res.string.date_day, date.day, months.name(date), date.year)
    return when {
        start == end -> day(start)
        start.year != end.year -> day(start) + " – " + day(end)
        start.month == end.month -> stringResource(Res.string.date_in_month, start.day, end.day, months.name(start), start.year)
        else -> stringResource(Res.string.date_in_year, start.day, months.name(start), end.day, months.name(end), end.year)
    }
}

@Composable
private fun campFacts(
    camp: PlannerProject,
    presets: List<TentPreset>,
): String =
    listOfNotNull(
        camp.place.ifBlank { null },
        planFacts(camp, presets),
        if (camp.notes.isBlank()) null else stringResource(Res.string.camp_has_notes),
    ).joinToString(" · ")

/** "8 Zelte · 24 × 18 m": what tells one plan from another. The size is what the camp needs, not the site it stood on. */
@Composable
internal fun planFacts(
    camp: PlannerProject,
    presets: List<TentPreset>,
): String {
    val needs = remember(camp, presets) { CampPlans.needs(camp, presets) }
    val tents =
        when {
            camp.assets.isEmpty() -> stringResource(Res.string.no_tents_yet)
            needs.tents == 1 -> stringResource(Res.string.camp_tents_one)
            else -> stringResource(Res.string.camp_tents, needs.tents)
        }
    return listOfNotNull(tents, needs.area?.let { areaText(it) }).joinToString(" · ")
}

@Composable
internal fun areaText(area: Parcel): String {
    fun meters(v: Float) = if (v % 1f == 0f) v.toInt().toString() else "%.1f".format(v)
    return stringResource(Res.string.camp_size, meters(area.widthMeters), meters(area.heightMeters))
}

/** The site with its tents, too small for labels. */
@Composable
internal fun PlanPreview(
    camp: PlannerProject,
    presets: List<TentPreset>,
    modifier: Modifier = Modifier,
    showRopes: Boolean = false,
) {
    val presetsById = remember(presets) { presets.associateBy { it.id } }
    Canvas(modifier = modifier.clip(MaterialTheme.shapes.small).background(Color(0xFF4E6B3A))) {
        val pad = 8.dp.toPx()
        val ppm = minOf((size.width - 2 * pad) / camp.parcel.widthMeters, (size.height - 2 * pad) / camp.parcel.heightMeters)
        val site = Size(camp.parcel.widthMeters * ppm, camp.parcel.heightMeters * ppm)
        val origin = Offset((size.width - site.width) / 2, (size.height - site.height) / 2)
        drawPath(polygonPath(camp.parcel.outline, origin, ppm), Color(0xCCF4EBD0), style = Stroke(1.dp.toPx()))
        val sails = sailCovers(camp.assets, presetsById)
        inDrawingOrder(camp.assets, sails).forEach { asset ->
            val preset = presetsById[asset.presetId] ?: return@forEach
            drawAsset(
                asset.copy(showRopes = showRopes && asset.showRopes),
                preset,
                ppm,
                highlighted = false,
                warning = false,
                hardCollision = false,
                origin,
                selectedRopeIndex = null,
                hiddenRopeIndices = emptySet(),
                sails = sails,
            )
        }
    }
}

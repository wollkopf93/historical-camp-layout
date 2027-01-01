package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.app.DialogBarIcons
import de.voculupo.historicalcamplayout.app.Motion
import de.voculupo.historicalcamplayout.platform.PlatformBackHandler
import de.voculupo.historicalcamplayout.platform.textDialogProperties
import de.voculupo.historicalcamplayout.rememberPresetNames
import kotlinx.coroutines.launch
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.all_fits
import lagerplaner.composeapp.generated.resources.auto_setup
import lagerplaner.composeapp.generated.resources.auto_setup_tents
import lagerplaner.composeapp.generated.resources.back
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.choose_tent
import lagerplaner.composeapp.generated.resources.combine_sails
import lagerplaner.composeapp.generated.resources.done
import lagerplaner.composeapp.generated.resources.drag_preview_hint
import lagerplaner.composeapp.generated.resources.grow_site
import lagerplaner.composeapp.generated.resources.ic_arrow_back
import lagerplaner.composeapp.generated.resources.ic_close
import lagerplaner.composeapp.generated.resources.more_areas
import lagerplaner.composeapp.generated.resources.more_sails
import lagerplaner.composeapp.generated.resources.more_tents
import lagerplaner.composeapp.generated.resources.next
import lagerplaner.composeapp.generated.resources.next_with_tent
import lagerplaner.composeapp.generated.resources.next_with_tents
import lagerplaner.composeapp.generated.resources.place_question
import lagerplaner.composeapp.generated.resources.replace_hint
import lagerplaner.composeapp.generated.resources.setup_details
import lagerplaner.composeapp.generated.resources.setup_details_hint
import lagerplaner.composeapp.generated.resources.show_suggestions
import lagerplaner.composeapp.generated.resources.step_place
import lagerplaner.composeapp.generated.resources.step_result
import lagerplaner.composeapp.generated.resources.take_over
import lagerplaner.composeapp.generated.resources.tents_question
import lagerplaner.composeapp.generated.resources.visitors_question
import lagerplaner.composeapp.generated.resources.warn_compressed
import lagerplaner.composeapp.generated.resources.warn_displaced
import lagerplaner.composeapp.generated.resources.warn_displaced_one
import lagerplaner.composeapp.generated.resources.warn_no_walkway
import lagerplaner.composeapp.generated.resources.warn_ropes_outside
import lagerplaner.composeapp.generated.resources.warn_skipped
import lagerplaner.composeapp.generated.resources.warn_skipped_one
import lagerplaner.composeapp.generated.resources.your_camp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** From this width on tents, plan and suggestions fit next to each other. */
private val DESKTOP_WIDTH = 1000.dp
private val DESKTOP_HEIGHT = 560.dp

/** The three steps on phones, and the pages that open from them. */
internal enum class SetupPage(
    val parent: SetupPage? = null,
) {
    TENTS,
    PLACE,
    RESULT,
    ALL_TENTS(TENTS),
    ALL_SAILS(TENTS),
    COMBINE(TENTS),
    AREAS(TENTS),
    DETAILS(RESULT),
}

private val steps =
    listOf(
        SetupPage.TENTS to Res.string.auto_setup_tents,
        SetupPage.PLACE to Res.string.step_place,
        SetupPage.RESULT to Res.string.step_result,
    )

/** What the pages need beside the state. */
internal class SetupScope(
    val state: AutoSetupState,
    val presets: List<TentPreset>,
    val presetsById: Map<String, TentPreset>,
    val userZones: List<BlockZone>,
    /** Tents and sails the user takes along most often, see [mostUsed]. */
    val often: List<String>,
    val namesByStored: Map<String, String>,
    /** Tents that go when the draft replaces the plan. */
    val replaces: Boolean,
    val planHasTents: Boolean,
    val onPage: (SetupPage) -> Unit,
) {
    fun changeTent(
        preset: TentPreset,
        add: Boolean,
    ) = state.changeTent(preset, add, presetsById)
}

/**
 * Auto setup with a live preview: on phones the tents, then the site, then the suggested camp; on desktops all of it on
 * one page. Sails and open areas can be dragged in the preview; the setup is stored on the project, so opening the
 * dialog again edits the last one. [rearrange]: the tents of the plan get new spots instead of being replaced. What was used most in [camps] is
 * offered first.
 */
@Composable
internal fun AutoSetupDialog(
    presets: List<TentPreset>,
    project: PlannerProject,
    onConfirm: suspend (AutoSetupRequest) -> Unit,
    onDismiss: () -> Unit,
    rearrange: Boolean = false,
    camps: List<PlannerProject> = emptyList(),
    /** What a first setup begins with: the tents of the people who come. */
    startTents: List<String> = emptyList(),
) {
    val often = remember(camps) { mostUsed(camps) }
    val presetsById = remember(presets) { presets.associateBy { it.id } }
    // AutoLayout reports left-out tents by their stored name; show them in the app language.
    val presetNames = rememberPresetNames(presets)
    val namesByStored =
        remember(presets, presetNames) {
            // Only translated built-ins; a user preset sharing a built-in's name must not shadow its translation.
            presets.filter { presetNames.getValue(it.id) != it.name }.associate { it.name to presetNames.getValue(it.id) }
        }
    val userZones = remember(project) { project.blockZones.filterNot { it.isAuto } }
    var page by rememberSaveable { mutableStateOf(if (rearrange) SetupPage.RESULT else SetupPage.TENTS) }
    var generating by remember { mutableStateOf(false) }
    val coroutines = rememberCoroutineScope()
    val title = stringResource(Res.string.auto_setup)

    Dialog(onDismissRequest = onDismiss, properties = textDialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
                    .semantics { paneTitle = title },
            contentAlignment = Alignment.Center,
        ) {
            val desktop = maxWidth >= DESKTOP_WIDTH && maxHeight >= DESKTOP_HEIGHT
            // Phones get the whole screen, a window in between a card of a phone's shape.
            val card = maxWidth > 700.dp
            DialogBarIcons(fullScreen = !desktop && !card)
            val state =
                rememberAutoSetupState(
                    project,
                    presetsById,
                    userZones,
                    rearrange,
                    compareShapes = desktop || page == SetupPage.PLACE || page == SetupPage.RESULT || page == SetupPage.DETAILS,
                    startTents = startTents,
                )
            val scope =
                SetupScope(
                    state,
                    presets,
                    presetsById,
                    userZones,
                    often,
                    namesByStored,
                    replaces = !rearrange && state.req.replaceExisting && project.assets.any { !it.isLocked },
                    planHasTents = project.assets.isNotEmpty(),
                    onPage = { page = it },
                )
            val apply = {
                generating = true
                coroutines.launch { onConfirm(state.req) }
                Unit
            }
            val canApply = state.hasContent && state.sizeReady && !generating
            Surface(
                shape = if (card) MaterialTheme.shapes.extraLarge else RectangleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                // Inside the measured box: the keyboard must not switch between the layouts.
                modifier =
                    Modifier.imePadding().then(
                        when {
                            desktop -> Modifier.fillMaxWidth(0.96f).fillMaxHeight(0.94f)
                            card -> Modifier.width(560.dp).fillMaxHeight(0.94f)
                            else -> Modifier.fillMaxSize()
                        },
                    ),
            ) {
                if (desktop) {
                    AutoSetupDesktop(scope, page, canApply, onApply = apply, onDismiss = onDismiss)
                } else {
                    SetupSteps(scope, page, canApply, onApply = apply, onDismiss = onDismiss)
                }
            }
        }
    }
}

@Composable
private fun SetupSteps(
    scope: SetupScope,
    page: SetupPage,
    canApply: Boolean,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val step = steps.indexOfFirst { it.first == page }
    val before = page.parent ?: steps.getOrNull(step - 1)?.first
    PlatformBackHandler(enabled = before != null) { before?.let(scope.onPage) }
    Column(modifier = Modifier.fillMaxSize()) {
        if (step >= 0) StepHeader(scope, step, onDismiss) else SubPageHeader(page) { page.parent?.let(scope.onPage) }
        AnimatedContent(
            page,
            transitionSpec = { Motion.step(forward = targetState.ordinal > initialState.ordinal) },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        ) { shown ->
            // Its own scroll state per page: every page starts at the top.
            Column(modifier = Modifier.fillMaxSize()) { PageContent(scope, shown) }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp, 8.dp, 16.dp, 12.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (page == SetupPage.ALL_SAILS) CombineSailsRow(scope.state.req, scope.presetsById) { scope.onPage(SetupPage.COMBINE) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (step > 0) {
                    FilledTonalIconButton(onClick = { before?.let(scope.onPage) }, modifier = Modifier.size(56.dp)) {
                        Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.back))
                    }
                }
                PrimaryButton(scope, page, canApply, onApply, Modifier.weight(1f).height(56.dp))
            }
        }
    }
}

@Composable
private fun PrimaryButton(
    scope: SetupScope,
    page: SetupPage,
    canApply: Boolean,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = scope.state
    val tents = state.req.tentPresetIds.size
    val (text, enabled) =
        when (page) {
            SetupPage.TENTS -> {
                when {
                    !state.hasContent -> stringResource(Res.string.choose_tent)
                    tents == 0 -> stringResource(Res.string.next)
                    tents == 1 -> stringResource(Res.string.next_with_tent)
                    else -> stringResource(Res.string.next_with_tents, tents)
                } to state.hasContent
            }

            SetupPage.PLACE -> {
                stringResource(Res.string.show_suggestions) to state.sizeReady
            }

            SetupPage.RESULT -> {
                stringResource(Res.string.take_over) to canApply
            }

            else -> {
                stringResource(Res.string.done) to true
            }
        }
    Button(
        enabled = enabled,
        onClick = {
            when (page) {
                SetupPage.TENTS -> scope.onPage(SetupPage.PLACE)
                SetupPage.PLACE -> scope.onPage(SetupPage.RESULT)
                SetupPage.RESULT -> onApply()
                SetupPage.DETAILS -> scope.onPage(SetupPage.RESULT)
                else -> scope.onPage(SetupPage.TENTS)
            }
        },
        modifier = modifier,
    ) { Text(text) }
}

@Composable
private fun StepHeader(
    scope: SetupScope,
    step: Int,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth().padding(4.dp, 8.dp, 16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onDismiss) { Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.cancel)) }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { i, (page, label) ->
                val bar =
                    when {
                        i < step -> colors.secondary
                        i == step -> colors.primary
                        else -> colors.surfaceContainerHighest
                    }
                // Nothing to see further on before a tent is chosen and the size is there.
                val reachable = i < step || (scope.state.hasContent && (i <= 1 || scope.state.sizeReady))
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .clip(MaterialTheme.shapes.extraSmall)
                            .selectable(i == step, enabled = reachable, role = Role.Tab) { scope.onPage(page) }
                            .height(48.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                ) {
                    Box(Modifier.fillMaxWidth().height(4.dp).background(animateColorAsState(bar).value, CircleShape))
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (i == step) colors.onSurface else colors.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SubPageHeader(
    page: SetupPage,
    onBack: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(4.dp, 8.dp, 16.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.back)) }
        val title =
            when (page) {
                SetupPage.ALL_TENTS -> Res.string.more_tents
                SetupPage.AREAS -> Res.string.more_areas
                SetupPage.ALL_SAILS -> Res.string.more_sails
                SetupPage.COMBINE -> Res.string.combine_sails
                else -> Res.string.setup_details
            }
        Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
    }
}

@Composable
private fun ColumnScope.PageContent(
    scope: SetupScope,
    page: SetupPage,
) {
    val state = scope.state
    if (page == SetupPage.RESULT) {
        ResultPage(scope)
        return
    }
    BoxWithConstraints(modifier = Modifier.weight(1f)) {
        val previewHeight = previewHeight(maxHeight)
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (page) {
                SetupPage.TENTS -> {
                    PageTitle(Res.string.tents_question)
                    StepTents(
                        state.req,
                        scope.presets,
                        scope.often,
                        state.seen,
                        scope::changeTent,
                        state::changeSail,
                        scope.onPage,
                        state::change,
                    )
                }

                SetupPage.PLACE -> {
                    PageTitle(Res.string.place_question)
                    SiteSize(state)
                    Text(stringResource(Res.string.visitors_question), style = MaterialTheme.typography.titleMedium)
                    VisitorSidePicker(
                        state.req.visitorSide,
                        onSide = { state.change(state.req.copy(visitorSide = it)) },
                        modifier = Modifier.height(previewHeight + 100.dp),
                    ) { SetupPreview(scope, draggable = false, Modifier.fillMaxSize()) }
                    // The size is chosen here, so this is where to say that it is too small.
                    if (!state.sizeUnknown) SetupStatus(scope)
                }

                else -> {
                    SubPageContent(scope, page)
                }
            }
        }
    }
}

/** The pages that open from a step; on desktops they take the place of the tent list. */
@Composable
internal fun SubPageContent(
    scope: SetupScope,
    page: SetupPage,
) {
    val state = scope.state
    when (page) {
        SetupPage.AREAS -> OpenAreas(state.req, state::change)
        SetupPage.ALL_SAILS -> AllSails(state.req, scope.presets, scope.often, state::changeSail)
        SetupPage.COMBINE -> CombineSails(state.req, scope.presetsById, state::change)
        SetupPage.DETAILS -> SetupDetails(state.req, scope.presetsById, scope.planHasTents, state::pickShape, state::change)
        else -> AllTents(state.req, scope.presets, scope.often, scope::changeTent)
    }
}

/** The camp with its suggestions. The plan stays above the scrolling part: a drag in it moves sails and areas. */
@Composable
private fun ColumnScope.ResultPage(scope: SetupScope) {
    val state = scope.state
    BoxWithConstraints(modifier = Modifier.weight(1f)) {
        val previewHeight = previewHeight(maxHeight)
        val pageWidth = maxWidth
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PageTitle(Res.string.your_camp, Modifier.weight(1f))
                Text(
                    siteSizeText(state.req.parcel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // A wide site needs less height; what is left goes to the suggestions.
            val wanted = (pageWidth - 32.dp) * (state.req.parcel.heightMeters / state.req.parcel.widthMeters)
            val height by animateDpAsState(wanted.coerceIn(120.dp, previewHeight))
            SetupPreview(scope, draggable = true, Modifier.fillMaxWidth().height(height).clip(MaterialTheme.shapes.medium))
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The status is as long as the draft has flaws; above the suggestions it would push them around.
                if (state.awaitsSuggestions) {
                    SuggestionPlaceholders()
                } else {
                    ShapeSuggestions(state.suggestions, state.req, scope.presetsById, onSelect = state::pickShape)
                }
                SetupStatus(scope)
                Group {
                    LinkRow(stringResource(Res.string.setup_details), stringResource(Res.string.setup_details_hint)) {
                        scope.onPage(SetupPage.DETAILS)
                    }
                }
                ResultHints(scope)
            }
        }
    }
}

/** What will happen to the tents on the plan, and what can be dragged. */
@Composable
internal fun ResultHints(scope: SetupScope) {
    val req = scope.state.req
    val hints =
        listOfNotNull(
            Res.string.replace_hint.takeIf { scope.replaces },
            Res.string.drag_preview_hint.takeIf { req.sailPresetIds.isNotEmpty() || req.freeAreas.isNotEmpty() },
        )
    hints.forEach {
        Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SetupPreview(
    scope: SetupScope,
    draggable: Boolean,
    modifier: Modifier = Modifier,
) {
    val state = scope.state
    AutoSetupPreview(
        state.result,
        state.req,
        scope.presetsById,
        scope.userZones,
        onChange = state::change,
        modifier = modifier,
        draggable = draggable,
    )
}

@Composable
private fun PageTitle(
    text: StringResource,
    modifier: Modifier = Modifier,
) = Text(stringResource(text), style = MaterialTheme.typography.headlineSmall, modifier = modifier.semantics { heading() })

private fun previewHeight(available: Dp) = (available * 0.42f).coerceIn(150.dp, 300.dp)

/** Whether the camp fits; with a tight site what gives way, and the size on which nothing has to. */
@Composable
internal fun SetupStatus(
    scope: SetupScope,
    modifier: Modifier = Modifier,
) {
    val state = scope.state
    val result = state.result
    if (result.assets.isEmpty() && result.skipped.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val problems = problems(scope)
    val (container, content) =
        when {
            result.skipped.isNotEmpty() -> colors.errorContainer to colors.onErrorContainer
            problems.isNotEmpty() -> colors.primaryContainer to colors.onPrimaryContainer
            else -> colors.secondaryContainer to colors.onSecondaryContainer
        }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = animateColorAsState(container).value,
        contentColor = content,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.animateContentSize().padding(14.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (problems.isEmpty()) Text(stringResource(Res.string.all_fits), style = MaterialTheme.typography.bodyMedium)
            problems.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            state.betterSize?.let { size ->
                Button(
                    onClick = state::growSite,
                    colors = ButtonDefaults.buttonColors(containerColor = content, contentColor = container),
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp).height(48.dp),
                ) { Text(stringResource(Res.string.grow_site, siteSizeText(size))) }
            }
        }
    }
}

/** What gives way on the site, the worst first. */
@Composable
private fun problems(scope: SetupScope): List<String> {
    val result = scope.state.result
    val skipped =
        result.skipped
            .groupingBy { scope.namesByStored[it] ?: it }
            .eachCount()
            .map { (name, n) -> if (n > 1) "$n × $name" else name }
            .joinToString()
    return listOfNotNull(
        when (result.skipped.size) {
            0 -> null
            1 -> stringResource(Res.string.warn_skipped_one, skipped)
            else -> stringResource(Res.string.warn_skipped, result.skipped.size, skipped)
        },
        when {
            result.walkwayMeters >= scope.state.req.spacing.tentToTent -> null
            result.walkwayMeters <= 0f -> stringResource(Res.string.warn_no_walkway)
            else -> stringResource(Res.string.warn_compressed, fmt(result.walkwayMeters))
        },
        stringResource(Res.string.warn_ropes_outside).takeIf { result.ropesOutside > 0 },
        when {
            result.skipped.isNotEmpty() || result.displaced == 0 -> null
            result.displaced == 1 -> stringResource(Res.string.warn_displaced_one)
            else -> stringResource(Res.string.warn_displaced, result.displaced)
        },
    )
}

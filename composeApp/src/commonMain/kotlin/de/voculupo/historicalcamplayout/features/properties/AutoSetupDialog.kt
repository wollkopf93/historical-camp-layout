package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerJson
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.app.Motion
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayout
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayoutResult
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.rememberPresetNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.all_fits
import lagerplaner.composeapp.generated.resources.auto_setup
import lagerplaner.composeapp.generated.resources.auto_setup_generate
import lagerplaner.composeapp.generated.resources.auto_setup_tents
import lagerplaner.composeapp.generated.resources.back
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.ic_check
import lagerplaner.composeapp.generated.resources.ic_close
import lagerplaner.composeapp.generated.resources.next
import lagerplaner.composeapp.generated.resources.nothing_chosen
import lagerplaner.composeapp.generated.resources.required_area
import lagerplaner.composeapp.generated.resources.required_area_busy
import lagerplaner.composeapp.generated.resources.required_area_none
import lagerplaner.composeapp.generated.resources.step_arrange
import lagerplaner.composeapp.generated.resources.step_of
import lagerplaner.composeapp.generated.resources.step_place
import lagerplaner.composeapp.generated.resources.step_sails
import lagerplaner.composeapp.generated.resources.warn_compressed
import lagerplaner.composeapp.generated.resources.warn_displaced
import lagerplaner.composeapp.generated.resources.warn_displaced_one
import lagerplaner.composeapp.generated.resources.warn_ropes_outside
import lagerplaner.composeapp.generated.resources.warn_skipped
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Auto setup in four steps with a live preview. Sails and open areas can be dragged in the preview;
 * the setup is stored on the project, so opening the sheet again edits the last one.
 * [rearrange]: the tents of the plan get new spots instead of being replaced.
 */
@Composable
internal fun AutoSetupDialog(
    presets: List<TentPreset>,
    project: PlannerProject,
    onConfirm: suspend (AutoSetupRequest) -> Unit,
    onDismiss: () -> Unit,
    rearrange: Boolean = false,
) {
    val presetsById = remember(presets) { presets.associateBy { it.id } }
    // AutoLayout reports left-out tents by their stored name; show them in the app language.
    val presetNames = rememberPresetNames(presets)
    val namesByStored =
        remember(presets, presetNames) {
            // Only translated built-ins; a user preset sharing a built-in's name must not shadow its translation.
            presets.filter { presetNames.getValue(it.id) != it.name }.associate { it.name to presetNames.getValue(it.id) }
        }
    // Saveable so rotating the device keeps the half-done setup.
    var req by rememberSaveable(
        stateSaver =
            Saver(
                save = { PlannerJson.json.encodeToString(it) },
                restore = { PlannerJson.json.decodeFromString<AutoSetupRequest>(it) },
            ),
    ) {
        mutableStateOf(
            (project.autoSetup ?: AutoSetupRequest(project.parcel, emptyList(), emptyList(), VisitorSide.BOTTOM, shape = RingShape.U_SHAPE))
                .copy(spacing = project.spacing),
        )
    }
    var widthInput by rememberSaveable { mutableStateOf(fmt(req.parcel.widthMeters)) }
    var heightInput by rememberSaveable { mutableStateOf(fmt(req.parcel.heightMeters)) }
    var step by rememberSaveable { mutableIntStateOf(0) }
    // Its own per step: a new step starts at the top.
    val stepScroll = key(step) { rememberScrollState() }
    val userZones = remember(project) { project.blockZones.filterNot { it.isAuto } }
    val kept =
        remember(project, req.replaceExisting, rearrange, presetsById) {
            PlannerDomainOps.keptInAutoSetup(project, req, rearrange, presetsById)
        }
    // Computed off the main thread: the optimizer needs a moment on phones, taps must stay smooth.
    val result by produceState(
        AutoLayoutResult(emptyList(), emptyList(), emptyList(), req.spacing.tentToTent, emptyList()),
        req,
        presetsById,
        userZones,
        kept,
    ) {
        // Several quick taps on + need only the last draft.
        delay(DRAFT_DELAY_MS)
        value = draftInBackground(req, presetsById, userZones, kept)
    }
    // Every shape once, without fine-tuning, for the suggestions of the last step.
    val suggestions by produceState(
        emptyList<Pair<RingShape, AutoLayoutResult>>(),
        req.copy(shape = RingShape.U_SHAPE, optimize = false),
        presetsById,
        userZones,
        kept,
        step == LAST_STEP,
    ) {
        if (step != LAST_STEP) return@produceState
        delay(SUGGESTION_DELAY_MS)
        value =
            bestShapes(
                RingShape.entries.associateWith { draftInBackground(req.copy(shape = it, optimize = false), presetsById, userZones, kept) },
            )
    }

    fun setParcel(
        w: String,
        h: String,
    ) {
        widthInput = w
        heightInput = h
        val width = parsePositive(w)
        val height = parsePositive(h)
        if (width != null && height != null) req = req.copy(parcel = Parcel(width, height), clusterPins = emptyList())
    }

    // Area search: runs many drafts, so off the main thread; the result becomes the parcel size.
    val scope = rememberCoroutineScope()
    var areaSearch by remember { mutableStateOf(AreaSearch.Idle) }
    var generating by remember { mutableStateOf(false) }
    val findArea = {
        areaSearch = AreaSearch.Running
        val current = req
        scope.launch {
            val found =
                withContext(Dispatchers.Default) { AutoLayout.requiredParcel(current, presetsById, userZones, kept) { ensureActive() } }
            if (found == null) {
                areaSearch = AreaSearch.NotFound
            } else {
                areaSearch = AreaSearch.Idle
                setParcel(fmt(found.widthMeters), fmt(found.heightMeters))
                req = req.copy(freeAreas = req.freeAreas.map { it.copy(position = null) })
            }
        }
        Unit
    }
    val areaButton: @Composable () -> Unit = {
        RequiredAreaButton(areaSearch, enabled = req.tentPresetIds.isNotEmpty() || req.sailPresetIds.isNotEmpty(), onClick = findArea)
    }

    val canGenerate = req.tentPresetIds.isNotEmpty() || req.sailPresetIds.isNotEmpty()
    val parcelValid = parsePositive(widthInput) != null && parsePositive(heightInput) != null
    val steps = listOf(Res.string.step_place, Res.string.step_sails, Res.string.auto_setup_tents, Res.string.step_arrange)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            // Phones get the whole screen: a dialog with a sheet of fields on top of a preview is too cramped.
            val wide = maxWidth > 700.dp
            Surface(
                shape = if (wide) MaterialTheme.shapes.extraLarge else RectangleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = if (wide) Modifier.align(Alignment.Center).fillMaxWidth(0.95f).fillMaxHeight(0.92f) else Modifier.fillMaxSize(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = if (wide) 28.dp else 16.dp, vertical = if (wide) 24.dp else 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (wide) {
                        Text(stringResource(Res.string.auto_setup), style = MaterialTheme.typography.headlineSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            steps.forEachIndexed { i, label ->
                                FilterChip(
                                    selected = step == i,
                                    // Steps already passed can be reopened; later ones only through Next.
                                    onClick = { if (i <= step || parcelValid) step = i },
                                    leadingIcon = {
                                        if (i < step) Icon(painterResource(Res.drawable.ic_check), null, modifier = Modifier.size(18.dp))
                                    },
                                    label = { Text("${i + 1} · ${stringResource(label)}") },
                                    shape = CircleShape,
                                )
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onDismiss,
                            ) { Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.cancel)) }
                            Column(modifier = Modifier.padding(start = 4.dp)) {
                                Text(stringResource(Res.string.auto_setup), style = MaterialTheme.typography.titleLarge)
                                Text(
                                    stringResource(Res.string.step_of, step + 1, steps.size) + " · " + stringResource(steps[step]),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            steps.indices.forEach { i ->
                                val color =
                                    when {
                                        i < step -> MaterialTheme.colorScheme.secondary
                                        i == step -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                Box(Modifier.weight(1f).height(4.dp).background(animateColorAsState(color).value, CircleShape))
                            }
                        }
                    }
                    val content: @Composable () -> Unit = {
                        AnimatedContent(step, transitionSpec = { Motion.step(forward = targetState > initialState) }) { shown ->
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                when (shown) {
                                    0 -> {
                                        StepPlace(widthInput, heightInput, req, ::setParcel, areaButton) { req = it }
                                    }

                                    1 -> {
                                        StepSailsAndAreas(req, presets) { req = it }
                                    }

                                    2 -> {
                                        StepTents(req, presets, presetsById) { req = it }
                                    }

                                    else -> {
                                        StepArrange(
                                            req,
                                            areaButton,
                                            suggestions = {
                                                ShapeSuggestions(
                                                    suggestions,
                                                    req,
                                                    presetsById,
                                                ) { req = req.copy(shape = it) }
                                            },
                                        ) { req = it }
                                    }
                                }
                                AnimatedVisibility(shown >= 2 && !canGenerate, enter = Motion.unfold, exit = Motion.fold) {
                                    Text(
                                        stringResource(Res.string.nothing_chosen),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    val preview: @Composable (Modifier) -> Unit = { canvasModifier ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            AutoSetupPreview(result, req, presetsById, userZones, onChange = { req = it }, modifier = canvasModifier)
                            // Fixed height: warnings coming and going must not shift the list under the user's finger.
                            Column(modifier = Modifier.fillMaxWidth().height(72.dp).verticalScroll(rememberScrollState())) {
                                Warnings(result, req, namesByStored)
                            }
                        }
                    }
                    if (wide) {
                        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                            Column(
                                modifier = Modifier.weight(1f).verticalScroll(stepScroll),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) { content() }
                            // No scroll here: a swipe on the preview would fight its block drag.
                            Column(modifier = Modifier.weight(1f)) {
                                preview(
                                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).aspectRatio(
                                        (req.parcel.widthMeters / req.parcel.heightMeters).coerceIn(0.6f, 2.2f),
                                    ),
                                )
                            }
                        }
                    } else {
                        // Phones: preview fixed on top so + taps show their effect and dragging in it doesn't scroll.
                        preview(Modifier.fillMaxWidth().height(200.dp).clip(MaterialTheme.shapes.medium))
                        Column(
                            modifier = Modifier.weight(1f).verticalScroll(stepScroll),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) { content() }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (wide) TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
                        val buttonModifier = if (wide) Modifier.height(48.dp) else Modifier.weight(1f).height(56.dp)
                        if (step > 0) {
                            FilledTonalButton(onClick = { step-- }, modifier = buttonModifier) { Text(stringResource(Res.string.back)) }
                        }
                        if (step < steps.lastIndex) {
                            Button(onClick = { step++ }, enabled = step != 0 || parcelValid, modifier = buttonModifier) {
                                Text(stringResource(Res.string.next))
                            }
                        } else {
                            Button(
                                enabled = canGenerate && !generating,
                                onClick = {
                                    generating = true
                                    scope.launch { onConfirm(req) }
                                },
                                modifier = buttonModifier,
                            ) {
                                Text(stringResource(Res.string.auto_setup_generate))
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val DRAFT_DELAY_MS = 60L
private const val SUGGESTION_DELAY_MS = 250L
private const val LAST_STEP = 3

/** A draft off the main thread that stops as soon as nobody waits for it any more. */
private suspend fun draftInBackground(
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    userZones: List<BlockZone>,
    kept: List<PlacedAsset>,
): AutoLayoutResult =
    withContext(Dispatchers.Default) {
        var n = 0
        AutoLayout.generate(req, presetsById, userZones, kept, checkActive = { ensureActive() }) { "$it${n++}" }
    }

@Composable
private fun Warnings(
    result: AutoLayoutResult,
    req: AutoSetupRequest,
    namesByStored: Map<String, String>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val colors = MaterialTheme.colorScheme
        if (result.walkwayMeters < req.spacing.tentToTent) {
            ResultBanner(
                stringResource(Res.string.warn_compressed, fmt(result.walkwayMeters)),
                colors.primaryContainer,
                colors.onPrimaryContainer,
            )
        }
        if (result.skipped.isNotEmpty()) {
            ResultBanner(
                stringResource(Res.string.warn_skipped, result.skipped.size, result.skipped.joinToString { namesByStored[it] ?: it }),
                colors.errorContainer,
                colors.onErrorContainer,
            )
        }
        if (result.ropesOutside > 0) {
            ResultBanner(stringResource(Res.string.warn_ropes_outside), colors.primaryContainer, colors.onPrimaryContainer)
        }
        if (result.skipped.isEmpty() && result.displaced > 0) {
            ResultBanner(
                if (result.displaced == 1) {
                    stringResource(Res.string.warn_displaced_one)
                } else {
                    stringResource(Res.string.warn_displaced, result.displaced)
                },
                colors.primaryContainer,
                colors.onPrimaryContainer,
            )
        }
        val asWanted =
            result.skipped.isEmpty() && result.displaced == 0 && result.ropesOutside == 0 && result.walkwayMeters >= req.spacing.tentToTent
        if (asWanted && result.assets.isNotEmpty()) {
            ResultBanner(stringResource(Res.string.all_fits), colors.secondaryContainer, colors.onSecondaryContainer)
        }
    }
}

@Composable
private fun ResultBanner(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
) {
    Surface(shape = MaterialTheme.shapes.small, color = container, contentColor = content, modifier = Modifier.fillMaxWidth()) {
        Text(text, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

internal enum class AreaSearch { Idle, Running, NotFound }

/** "How much space do I need?": sets the parcel to the smallest size the chosen camp fits on. */
@Composable
private fun RequiredAreaButton(
    search: AreaSearch,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FilledTonalButton(onClick = onClick, enabled = enabled && search != AreaSearch.Running) {
            Text(stringResource(if (search == AreaSearch.Running) Res.string.required_area_busy else Res.string.required_area))
        }
        if (search == AreaSearch.NotFound) {
            Text(
                stringResource(Res.string.required_area_none),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

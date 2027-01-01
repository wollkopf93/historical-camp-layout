package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.makeSiteRectangle
import de.voculupo.historicalcamplayout.features.properties.formatMeters
import de.voculupo.historicalcamplayout.features.properties.parsePositive
import de.voculupo.historicalcamplayout.platform.textDialogProperties
import de.voculupo.historicalcamplayout.rememberAssetNames
import de.voculupo.historicalcamplayout.rememberHiddenTypes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.apply_area
import lagerplaner.composeapp.generated.resources.block_zone_hint
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.clear_block_zones
import lagerplaner.composeapp.generated.resources.copy_suffix
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.deleted_snack
import lagerplaner.composeapp.generated.resources.depth_m
import lagerplaner.composeapp.generated.resources.duplicate
import lagerplaner.composeapp.generated.resources.edit_selection
import lagerplaner.composeapp.generated.resources.finish_tool
import lagerplaner.composeapp.generated.resources.ic_block
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_copy
import lagerplaner.composeapp.generated.resources.ic_delete
import lagerplaner.composeapp.generated.resources.ic_edit
import lagerplaner.composeapp.generated.resources.ic_lock
import lagerplaner.composeapp.generated.resources.ic_lock_open
import lagerplaner.composeapp.generated.resources.ic_measure
import lagerplaner.composeapp.generated.resources.ic_rotate_left
import lagerplaner.composeapp.generated.resources.ic_rotate_right
import lagerplaner.composeapp.generated.resources.ic_select_multi
import lagerplaner.composeapp.generated.resources.invalid_size
import lagerplaner.composeapp.generated.resources.label_names
import lagerplaner.composeapp.generated.resources.label_numbers
import lagerplaner.composeapp.generated.resources.lock
import lagerplaner.composeapp.generated.resources.measure_hint
import lagerplaner.composeapp.generated.resources.measurement
import lagerplaner.composeapp.generated.resources.multi_select_count
import lagerplaner.composeapp.generated.resources.multi_select_hint
import lagerplaner.composeapp.generated.resources.outline_rectangle
import lagerplaner.composeapp.generated.resources.plan_view_only
import lagerplaner.composeapp.generated.resources.project_name
import lagerplaner.composeapp.generated.resources.reset
import lagerplaner.composeapp.generated.resources.reset_confirm_text
import lagerplaner.composeapp.generated.resources.reset_confirm_title
import lagerplaner.composeapp.generated.resources.rotate_left
import lagerplaner.composeapp.generated.resources.rotate_right
import lagerplaner.composeapp.generated.resources.select_all
import lagerplaner.composeapp.generated.resources.selection_title
import lagerplaner.composeapp.generated.resources.site_shape
import lagerplaner.composeapp.generated.resources.site_shape_hint
import lagerplaner.composeapp.generated.resources.status_ok
import lagerplaner.composeapp.generated.resources.status_warning_one
import lagerplaner.composeapp.generated.resources.status_warnings
import lagerplaner.composeapp.generated.resources.terrain
import lagerplaner.composeapp.generated.resources.tool_area
import lagerplaner.composeapp.generated.resources.tool_measure
import lagerplaner.composeapp.generated.resources.tool_multi_select
import lagerplaner.composeapp.generated.resources.undo
import lagerplaner.composeapp.generated.resources.unlock
import lagerplaner.composeapp.generated.resources.width_m
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Floating surface for bars and pills over the plan: tonal, no border, soft shadow. */
@Composable
internal fun FloatingSurface(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = CircleShape,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
        content = content,
    )
}

/** "All good" or the warning count; opens the warning list. */
@Composable
internal fun StatusPill(
    warningCount: Int,
    /** False while there are only hints. */
    hasErrors: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.96f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // The colours of the warning list.
            val dot =
                when {
                    hasErrors -> MaterialTheme.colorScheme.error
                    warningCount > 0 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.secondary
                }
            Box(Modifier.size(8.dp).background(animateColorAsState(dot).value, CircleShape))
            AnimatedContent(warningCount, transitionSpec = { fadeIn() togetherWith fadeOut() }) { count ->
                Text(
                    when (count) {
                        0 -> stringResource(Res.string.status_ok)
                        1 -> stringResource(Res.string.status_warning_one)
                        else -> stringResource(Res.string.status_warnings, count)
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Icon(
                painterResource(Res.drawable.ic_chevron_right),
                null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** While measuring, drawing a no-go zone or picking several tents: what to do next, the result, and a way out. */
@Composable
internal fun ToolHint(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    modifier: Modifier = Modifier,
    visible: Boolean = true,
) {
    val active = state.currentTool != PlannerToolMode.Select && state.currentTool != PlannerToolMode.PlaceTent
    AnimatedValue(state.takeIf { visible && active }, modifier, enter = Motion.fromTop, exit = Motion.toTop) {
        ToolHintCard(it, viewModel)
    }
}

@Composable
private fun ToolHintCard(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
) {
    val tool = state.currentTool
    FloatingSurface(modifier = Modifier.widthIn(max = 560.dp), shape = MaterialTheme.shapes.large) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val text =
                if (tool == PlannerToolMode.MultiSelect) {
                    val count = state.selectedAssetIds.size
                    if (count == 0) stringResource(Res.string.multi_select_hint) else stringResource(Res.string.multi_select_count, count)
                } else if (tool == PlannerToolMode.Measure) {
                    val start = state.measurementStart
                    val end = state.measurementEnd
                    if (start != null && end != null) {
                        stringResource(Res.string.measurement, "%.2f".format(GeometryEngine.distance(start, end)))
                    } else {
                        stringResource(Res.string.measure_hint)
                    }
                } else if (tool == PlannerToolMode.SiteShape) {
                    stringResource(Res.string.site_shape_hint)
                } else {
                    stringResource(Res.string.block_zone_hint)
                }
            Text(text, modifier = Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium)
            if (tool == PlannerToolMode.BlockZone && state.project.blockZones.isNotEmpty()) {
                TextButton(onClick = viewModel::clearBlockZones) { Text(stringResource(Res.string.clear_block_zones)) }
            }
            if (tool == PlannerToolMode.SiteShape && !state.project.parcel.isRectangle) {
                TextButton(onClick = { viewModel.makeSiteRectangle() }) { Text(stringResource(Res.string.outline_rectangle)) }
            }
            if (tool == PlannerToolMode.MultiSelect) {
                TextButton(onClick = viewModel::selectAll) { Text(stringResource(Res.string.select_all)) }
            }
            FilledTonalButton(onClick = { viewModel.setTool(PlannerToolMode.Select) }) { Text(stringResource(Res.string.finish_tool)) }
        }
    }
}

/** Over a plan that the user only watches, where undo and redo would be. */
@Composable
internal fun ViewOnlyBadge(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier) {
        Icon(painterResource(Res.drawable.ic_lock), null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(Res.string.plan_view_only), maxLines = 1)
    }
}

/** Phones: the tools of the desktop's rail as one small bar; a second tap ends a tool. */
@Composable
internal fun MapTools(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    modifier: Modifier = Modifier,
) {
    FloatingSurface(modifier = modifier, shape = MaterialTheme.shapes.large) {
        Row(modifier = Modifier.padding(4.dp)) {
            listOf(
                Triple(PlannerToolMode.Measure, Res.drawable.ic_measure, Res.string.tool_measure),
                Triple(PlannerToolMode.BlockZone, Res.drawable.ic_block, Res.string.tool_area),
                Triple(PlannerToolMode.MultiSelect, Res.drawable.ic_select_multi, Res.string.tool_multi_select),
            ).filter { (tool) -> tool == PlannerToolMode.Measure || !state.viewOnly }.forEach { (tool, icon, label) ->
                MapTool(
                    icon,
                    label,
                    checked = state.currentTool == tool,
                    enabled = tool != PlannerToolMode.MultiSelect || state.project.assets.isNotEmpty(),
                    onChange = { on -> viewModel.setTool(if (on) tool else PlannerToolMode.Select) },
                )
            }
        }
    }
}

@Composable
private fun MapTool(
    icon: DrawableResource,
    label: StringResource,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val content = if (checked) colors.onSecondaryContainer else colors.onSurface
    Surface(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = animateColorAsState(colors.secondaryContainer.copy(alpha = if (checked) 1f else 0f)).value,
        contentColor = if (enabled) content else content.copy(alpha = 0.38f),
    ) {
        Column(
            modifier = Modifier.widthIn(min = 54.dp).heightIn(min = 48.dp).padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(painterResource(icon), null, modifier = Modifier.size(22.dp))
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

/** A side of the site as typed, or null when the app does not take it. */
internal fun parseSiteSide(text: String): Float? = parsePositive(text)?.takeIf { it > PlannerDomainOps.MIN_PARCEL_METERS }

/** The start card belongs to an empty plan, and steps aside for the measure, zone and place tools. */
internal val PlannerUiState.showStartCard: Boolean
    get() =
        project.assets.isEmpty() &&
            !startCardDismissed &&
            currentTool == PlannerToolMode.Select &&
            // Whoever draws on the empty site wants to see it.
            project.blockZones.isEmpty()

/**
 * Deletes the selection and offers to take exactly that back: no message when nothing was deleted (locked
 * tents), and the next edit removes it, since "Undo" would then revert that edit instead.
 */
@Composable
internal fun rememberDeleteWithUndo(
    viewModel: PlannerViewModel,
    snackbar: SnackbarHostState,
    onDelete: () -> Unit = {},
): () -> Unit {
    val scope = rememberCoroutineScope()
    val deletedText = stringResource(Res.string.deleted_snack)
    val undoText = stringResource(Res.string.undo)
    return {
        if (viewModel.deleteSelection()) {
            onDelete()
            val afterDelete = viewModel.uiState.value.project
            scope.launch {
                val offer =
                    launch {
                        val answer = snackbar.showSnackbar(deletedText, undoText, duration = SnackbarDuration.Short)
                        if (answer == SnackbarResult.ActionPerformed) viewModel.undo()
                    }
                val nextEdit =
                    launch {
                        viewModel.uiState.first { !PlannerDomainOps.sameIgnoringZoom(it.project, afterDelete) }
                        offer.cancel()
                    }
                offer.join()
                nextEdit.cancel()
            }
        }
    }
}

/** Reset drops the undo history too, so it asks first. */
@Composable
internal fun ResetProjectDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = DangerDialog(
    title = stringResource(Res.string.reset_confirm_title),
    text = stringResource(Res.string.reset_confirm_text),
    confirm = stringResource(Res.string.reset),
    onConfirm = onConfirm,
    onDismiss = onDismiss,
)

/** Asks before something that can't be undone; the confirm button is red. */
@Composable
internal fun DangerDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** An [AlertDialog] with text fields: it shrinks above the keyboard, so its buttons stay in reach. */
@Composable
internal fun TextInputDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismissRequest,
    title = title,
    text = text,
    confirmButton = confirmButton,
    dismissButton = dismissButton,
    modifier = Modifier.safeDrawingPadding(),
    properties = textDialogProperties(),
)

/** Project name and site size; the name is applied on Enter or when the field loses focus. */
@Composable
internal fun ProjectFields(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onShapeSite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nameInput by remember(state.project.name) { mutableStateOf(state.project.name) }
    var widthInput by remember(state.project.parcel.widthMeters) {
        mutableStateOf(formatMeters(state.project.parcel.widthMeters))
    }
    var heightInput by remember(state.project.parcel.heightMeters) {
        mutableStateOf(formatMeters(state.project.parcel.heightMeters))
    }
    val width = parseSiteSide(widthInput)
    val height = parseSiteSide(heightInput)

    fun applySize() {
        if (width != null && height != null) viewModel.updateParcel(width, height)
    }
    val sizeKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = nameInput,
            onValueChange = { nameInput = it },
            singleLine = true,
            label = { Text(stringResource(Res.string.project_name)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { viewModel.setProjectName(nameInput) }),
            modifier =
                Modifier.fillMaxWidth().onFocusChanged {
                    if (!it.isFocused && nameInput != state.project.name) viewModel.setProjectName(nameInput)
                },
        )
        Text(stringResource(Res.string.terrain), style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = widthInput,
                onValueChange = { widthInput = it },
                singleLine = true,
                isError = width == null,
                label = { Text(stringResource(Res.string.width_m)) },
                keyboardOptions = sizeKeyboard,
                keyboardActions = KeyboardActions(onDone = { applySize() }),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = heightInput,
                onValueChange = { heightInput = it },
                singleLine = true,
                isError = height == null,
                label = { Text(stringResource(Res.string.depth_m)) },
                keyboardOptions = sizeKeyboard,
                keyboardActions = KeyboardActions(onDone = { applySize() }),
                modifier = Modifier.weight(1f),
            )
        }
        if (width == null || height == null) {
            Text(
                stringResource(Res.string.invalid_size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        FilledTonalButton(
            modifier = Modifier.fillMaxWidth(),
            enabled = width != null && height != null,
            onClick = ::applySize,
        ) { Text(stringResource(Res.string.apply_area)) }
        TextButton(modifier = Modifier.fillMaxWidth(), onClick = onShapeSite) { Text(stringResource(Res.string.site_shape)) }
    }
}

/** A full-width menu row with an icon, 52 dp high. */
@Composable
internal fun MenuRow(
    icon: DrawableResource,
    label: StringResource,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = MaterialTheme.shapes.small,
        color = Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val color = if (tint == Color.Unspecified) LocalContentColor.current else tint
            Icon(
                painterResource(icon),
                null,
                tint = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else tint,
            )
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = color)
        }
    }
}

/** Small caps heading inside a menu. */
@Composable
internal fun MenuHeading(label: StringResource) {
    Text(
        stringResource(label).uppercase(),
        modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Rotate, duplicate, lock, edit and delete for the selection; icon buttons of 48 dp. */
@Composable
internal fun SelectionActions(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onEdit: (() -> Unit)? = null,
) {
    val copySuffix = stringResource(Res.string.copy_suffix)
    val allLocked = state.selectionAllLocked

    fun rotate(degrees: Float) {
        viewModel.rotateSelected(degrees)
        viewModel.commitHistory()
    }
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ActionButton(Res.drawable.ic_rotate_left, Res.string.rotate_left) { rotate(-ROTATE_STEP_DEG) }
        ActionButton(Res.drawable.ic_rotate_right, Res.string.rotate_right) { rotate(ROTATE_STEP_DEG) }
        ActionButton(Res.drawable.ic_copy, Res.string.duplicate) { viewModel.duplicateSelection(copySuffix) }
        ActionButton(
            if (allLocked) Res.drawable.ic_lock else Res.drawable.ic_lock_open,
            if (allLocked) Res.string.unlock else Res.string.lock,
            highlighted = allLocked,
            onClick = viewModel::toggleLockSelected,
        )
        if (onEdit != null) ActionButton(Res.drawable.ic_edit, Res.string.edit_selection, onClick = onEdit)
        ActionButton(Res.drawable.ic_delete, Res.string.delete, danger = true, onClick = onDelete)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ActionButton(
    icon: DrawableResource,
    label: StringResource,
    highlighted: Boolean = false,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.weight(1f).height(48.dp),
        colors =
            IconButtonDefaults.filledTonalIconButtonColors(
                containerColor =
                    if (highlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            ),
    ) {
        Icon(painterResource(icon), stringResource(label))
    }
}

/** Phone card above the navigation while something is selected: what it is, and the quick actions. */
@Composable
internal fun SelectionCard(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = state.selectedAssets
    val first = selected.firstOrNull() ?: return
    val preset = state.presets.firstOrNull { it.id == first.presetId }
    FloatingSurface(modifier = modifier.widthIn(max = 480.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(onClick = onEdit, enabled = !state.viewOnly, color = Color.Transparent, shape = MaterialTheme.shapes.small) {
                Row(modifier = Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        val title =
                            if (selected.size > 1) {
                                stringResource(Res.string.selection_title, selected.size)
                            } else {
                                rememberAssetNames(state.project, state.presets)[first.id].orEmpty()
                            }
                        Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (selected.size == 1 && preset != null) {
                            rememberHiddenTypes(state.project, state.presets)[first.id]?.let {
                                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                "${"%.1f".format(
                                    preset.widthMeters,
                                )} × ${"%.1f".format(preset.heightMeters)} m · ${first.rotationDeg.toInt()}°",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (!state.viewOnly) {
                        Icon(painterResource(Res.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (!state.viewOnly) SelectionActions(state, viewModel, onDelete = onDelete)
        }
    }
}

/** Numbers or names on the plan. */
@Composable
internal fun LabelModeToggle(
    showNames: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    PillToggle(Res.string.label_numbers, Res.string.label_names, showNames, onChange, modifier)
}

/** One of two; only the chosen side is filled, so it sits in a floating bar without an outline of its own. */
@Composable
internal fun PillToggle(
    first: StringResource,
    second: StringResource,
    secondSelected: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = PillChoice(listOf(stringResource(first), stringResource(second)), if (secondSelected) 1 else 0, { onChange(it == 1) }, modifier)

/** One of a few, like [PillToggle]; the [details] behind the labels are quieter. */
@Composable
internal fun PillChoice(
    labels: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    details: List<String> = emptyList(),
) {
    val narrow = labels.size > 2
    Row(modifier = modifier.width(IntrinsicSize.Max).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        labels.forEachIndexed { i, label ->
            val colors = MaterialTheme.colorScheme
            val color = if (selected == i) colors.onSecondaryContainer else colors.onSurfaceVariant
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .clip(CircleShape)
                        .background(animateColorAsState(colors.secondaryContainer.copy(alpha = if (selected == i) 1f else 0f)).value)
                        .selectable(selected == i, role = Role.RadioButton, onClick = { onPick(i) })
                        .padding(horizontal = if (narrow) 10.dp else 18.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
                details.getOrNull(i)?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = color.copy(alpha = 0.75f), maxLines = 1)
                }
            }
        }
    }
}

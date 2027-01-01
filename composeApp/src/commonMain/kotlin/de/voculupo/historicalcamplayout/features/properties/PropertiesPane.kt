package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.AssetRope
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.ClothColor
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.app.Motion
import de.voculupo.historicalcamplayout.app.SelectionActions
import de.voculupo.historicalcamplayout.app.appSliderColors
import de.voculupo.historicalcamplayout.app.appSwitchColors
import de.voculupo.historicalcamplayout.assetDisplayLabel
import de.voculupo.historicalcamplayout.features.inventory.PresetPreviewIcon
import de.voculupo.historicalcamplayout.features.planner.canvas.swatch
import de.voculupo.historicalcamplayout.features.planner.state.MAX_TOP_METERS
import de.voculupo.historicalcamplayout.features.planner.state.MIN_TOP_METERS
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.setSelectedHeight
import de.voculupo.historicalcamplayout.presetDisplayName
import de.voculupo.historicalcamplayout.rememberAssetNames
import de.voculupo.historicalcamplayout.rememberHiddenTypes
import de.voculupo.historicalcamplayout.rememberTentNames
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.add_rope
import lagerplaner.composeapp.generated.resources.advanced
import lagerplaner.composeapp.generated.resources.advanced_detail
import lagerplaner.composeapp.generated.resources.anchor_x
import lagerplaner.composeapp.generated.resources.anchor_y
import lagerplaner.composeapp.generated.resources.cloth_black
import lagerplaner.composeapp.generated.resources.cloth_blue
import lagerplaner.composeapp.generated.resources.cloth_brown
import lagerplaner.composeapp.generated.resources.cloth_color
import lagerplaner.composeapp.generated.resources.cloth_green
import lagerplaner.composeapp.generated.resources.cloth_linen
import lagerplaner.composeapp.generated.resources.cloth_plain
import lagerplaner.composeapp.generated.resources.cloth_red
import lagerplaner.composeapp.generated.resources.cloth_stripes
import lagerplaner.composeapp.generated.resources.cloth_white
import lagerplaner.composeapp.generated.resources.cloth_yellow
import lagerplaner.composeapp.generated.resources.edit_tent_type
import lagerplaner.composeapp.generated.resources.group
import lagerplaner.composeapp.generated.resources.height_highest
import lagerplaner.composeapp.generated.resources.height_lowest
import lagerplaner.composeapp.generated.resources.height_tent
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.no_selection_hint
import lagerplaner.composeapp.generated.resources.no_selection_title
import lagerplaner.composeapp.generated.resources.remove_rope
import lagerplaner.composeapp.generated.resources.restore_default_ropes
import lagerplaner.composeapp.generated.resources.rope_angle
import lagerplaner.composeapp.generated.resources.rope_drag_hint
import lagerplaner.composeapp.generated.resources.rope_length
import lagerplaner.composeapp.generated.resources.rope_n_of
import lagerplaner.composeapp.generated.resources.rope_next
import lagerplaner.composeapp.generated.resources.rope_previous
import lagerplaner.composeapp.generated.resources.ropes_count
import lagerplaner.composeapp.generated.resources.ropes_section
import lagerplaner.composeapp.generated.resources.rotation_deg
import lagerplaner.composeapp.generated.resources.selection_title
import lagerplaner.composeapp.generated.resources.tent_name
import lagerplaner.composeapp.generated.resources.tent_name_from_owners
import lagerplaner.composeapp.generated.resources.tent_name_from_people
import lagerplaner.composeapp.generated.resources.tent_name_own
import lagerplaner.composeapp.generated.resources.tent_name_placeholder
import lagerplaner.composeapp.generated.resources.toggle_ropes
import lagerplaner.composeapp.generated.resources.ungroup
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The selection: actions first, then position, then guy ropes behind one expandable row. Desktop shows it as a
 * floating panel while something is selected, phones as a sheet.
 */
@Composable
internal fun PropertiesPane(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onEditPreset: (presetId: String) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier =
                modifier
                    .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(296.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val selected = state.selectedAssets
            when {
                selected.isEmpty() -> {
                    EmptySelection()
                }

                selected.size > 1 -> {
                    Text(stringResource(Res.string.selection_title, selected.size), style = MaterialTheme.typography.titleMedium)
                    SelectionActions(state, viewModel, onDelete = onDelete)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = viewModel::groupSelection,
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(Res.string.group)) }
                        FilledTonalButton(onClick = viewModel::ungroupSelection, modifier = Modifier.weight(1f)) {
                            Text(stringResource(Res.string.ungroup))
                        }
                    }
                    ClothColors(selected, viewModel)
                }

                else -> {
                    SelectedAssetEditor(selected.first(), state, viewModel, onEditPreset, onDelete)
                }
            }
        }
    }
}

@Composable
private fun EmptySelection() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(Res.string.no_selection_title), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(Res.string.no_selection_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ColumnScope.SelectedAssetEditor(
    asset: PlacedAsset,
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onEditPreset: (presetId: String) -> Unit,
    onDelete: () -> Unit,
) {
    val preset = state.presets.firstOrNull { it.id == asset.presetId }
    val presetName = preset?.let { presetDisplayName(it) }
    var showRopes by remember(asset.id) { mutableStateOf(false) }
    val isTent = preset != null && !GeometryEngine.isSunSailPreset(preset)
    val fromPeople = rememberTentNames(state.project, state.presets)[asset.id]
    // What was changed about one of the group's tents goes for the next camp too, once its page is left.
    DisposableEffect(asset.id) { onDispose { viewModel.campers.keepLooks(asset.id) } }
    // A blank label stays blank, so the field can be cleared to type a new name.
    OutlinedTextField(
        value =
            when {
                asset.label.isBlank() -> asset.label
                fromPeople != null -> fromPeople
                presetName != null -> assetDisplayLabel(asset, presetName)
                else -> asset.label
            },
        onValueChange = viewModel::setSelectedLabel,
        singleLine = true,
        label = { Text(stringResource(Res.string.tent_name)) },
        placeholder = { Text(fromPeople ?: stringResource(Res.string.tent_name_placeholder)) },
        supportingText =
            if (isTent && (CampPeople.sleepers(state.project, asset.id).isNotEmpty() || asset.own?.owners?.isNotEmpty() == true)) {
                val source =
                    when {
                        fromPeople == null -> Res.string.tent_name_own
                        asset.own?.owners.isNullOrEmpty() -> Res.string.tent_name_from_people
                        else -> Res.string.tent_name_from_owners
                    }
                { Text(stringResource(source)) }
            } else {
                null
            },
        modifier = Modifier.fillMaxWidth(),
    )
    SelectionActions(state, viewModel, onDelete = onDelete)
    if (preset != null) {
        val size = "${"%.1f".format(preset.widthMeters)} × ${"%.1f".format(preset.heightMeters)} m"
        val type = rememberHiddenTypes(state.project, state.presets)[asset.id]
        Text(
            listOfNotNull(type, size).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    // Whoever plans without people has no use for it.
    val hasPeople = state.crew.isNotEmpty() || state.project.campers.isNotEmpty()
    if (isTent && hasPeople) {
        TentPeople(asset, preset, state.project, state.crew, rememberAssetNames(state.project, state.presets), viewModel.campers)
    }
    NumberSlider(
        label = stringResource(Res.string.rotation_deg, asset.rotationDeg.roundToInt()).substringBefore(':'),
        value = asset.rotationDeg,
        range = 0f..360f,
        shown = "${asset.rotationDeg.roundToInt()}",
        unit = "°",
        onChange = viewModel::setSelectedRotation,
        onDone = viewModel::commitHistory,
    )
    HeightSliders(asset, isSail = preset != null && !isTent, viewModel)
    ClothColors(listOf(asset), viewModel, preset)
    ExpandRow(
        title = stringResource(Res.string.ropes_section),
        detail = stringResource(Res.string.ropes_count, asset.ropes.size),
        expanded = showRopes,
        onClick = { showRopes = !showRopes },
    )
    AnimatedVisibility(showRopes, enter = Motion.unfold, exit = Motion.fold) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { RopeEditor(asset, state.selectedRopeIndex, viewModel) }
    }
    ExpandRow(title = stringResource(Res.string.edit_tent_type), detail = presetName.orEmpty(), expanded = false) {
        onEditPreset(asset.presetId)
    }
}

/** The height of a tent, or the lowest and the highest place of a sail: what stands under it goes by the lowest. */
@Composable
private fun HeightSliders(
    asset: PlacedAsset,
    isSail: Boolean,
    viewModel: PlannerViewModel,
) {
    val heights = asset.heightRange
    if (isSail) {
        NumberSlider(
            label = stringResource(Res.string.height_lowest),
            value = heights.minMeters,
            range = 0f..MAX_TOP_METERS,
            shown = "%.1f".format(heights.minMeters),
            unit = "m",
            onChange = { viewModel.setSelectedHeight(lowestMeters = it) },
            onDone = viewModel::commitHistory,
        )
    }
    NumberSlider(
        label = stringResource(if (isSail) Res.string.height_highest else Res.string.height_tent),
        value = heights.maxMeters,
        range = MIN_TOP_METERS..MAX_TOP_METERS,
        shown = "%.1f".format(heights.maxMeters),
        unit = "m",
        onChange = { viewModel.setSelectedHeight(highestMeters = it) },
        onDone = viewModel::commitHistory,
    )
}

private val clothNames =
    mapOf(
        ClothColor.LINEN to Res.string.cloth_linen,
        ClothColor.WHITE to Res.string.cloth_white,
        ClothColor.BLACK to Res.string.cloth_black,
        ClothColor.BLUE to Res.string.cloth_blue,
        ClothColor.RED to Res.string.cloth_red,
        ClothColor.GREEN to Res.string.cloth_green,
        ClothColor.YELLOW to Res.string.cloth_yellow,
        ClothColor.BROWN to Res.string.cloth_brown,
    )

/** Color and stripes of all [assets]; nothing is marked where they differ. */
@Composable
private fun ColumnScope.ClothColors(
    assets: List<PlacedAsset>,
    viewModel: PlannerViewModel,
    preset: TentPreset? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = assets.map { it.color }.distinct()
    val stripes = assets.map { it.stripes }.distinct()
    val shown =
        if (colors.size > 1 || stripes.size > 1) {
            ""
        } else {
            listOfNotNull(colors[0], stripes[0]).map { stringResource(clothNames.getValue(it)) }.joinToString(" / ")
        }
    ExpandRow(title = stringResource(Res.string.cloth_color), detail = shown, expanded = open) { open = !open }
    AnimatedVisibility(open, enter = Motion.unfold, exit = Motion.fold) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // On phones the sheet covers the tent itself.
            preset?.let { PresetPreviewIcon(it, assets[0].color, assets[0].stripes) }
            Swatches(ClothColor.entries, colors.singleOrNull(), viewModel::setSelectedColor)
            Text(stringResource(Res.string.cloth_stripes), style = MaterialTheme.typography.bodyMedium)
            val noStripes = stripes.size == 1 && stripes[0] == null
            FilterChip(
                selected = noStripes,
                onClick = { viewModel.setSelectedStripes(null) },
                label = { Text(stringResource(Res.string.cloth_plain)) },
                shape = CircleShape,
            )
            Swatches(ClothColor.entries - colors.singleOrNull().let(::setOfNotNull), stripes.singleOrNull(), viewModel::setSelectedStripes)
        }
    }
}

@Composable
private fun Swatches(
    colors: List<ClothColor>,
    selected: ClothColor?,
    onPick: (ClothColor) -> Unit,
) {
    FlowRow(modifier = Modifier.selectableGroup()) {
        colors.forEach { color ->
            val name = stringResource(clothNames.getValue(color))
            val on = color == selected
            Box(
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(on, role = Role.RadioButton) { onPick(color) }
                        .semantics { contentDescription = name }
                        .padding(6.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .border(
                                if (on) 3.dp else 1.dp,
                                if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                CircleShape,
                            ).padding(if (on) 5.dp else 1.dp)
                            .background(color.swatch, CircleShape),
                )
            }
        }
    }
}

/** A tonal row that opens more settings or another dialog. */
@Composable
private fun ExpandRow(
    title: String,
    detail: String,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                detail,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                painterResource(Res.drawable.ic_chevron_right),
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.rotate(animateFloatAsState(if (expanded) 90f else 0f).value),
            )
        }
    }
}

/** Slider with a number field beside it, for values that need to be exact. */
@Composable
private fun NumberSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    shown: String,
    unit: String,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
) {
    // What is being typed stays as typed ("3." on the way to "3.5"); null shows the value.
    var typed by remember { mutableStateOf<String?>(null) }

    fun parse(text: String) =
        text
            .replace(',', '.')
            .toFloatOrNull()
            ?.takeIf { it.isFinite() }
            ?.coerceIn(range)
    // The value changed from outside (slider, undo, another rope): the typed text is outdated.
    LaunchedEffect(value) { if (typed?.let(::parse) != value) typed = null }
    var hadFocus by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                value = typed ?: shown,
                onValueChange = { input ->
                    typed = input
                    parse(input)?.let(onChange)
                },
                singleLine = true,
                suffix = { Text(unit) },
                textStyle = TextStyle(textAlign = TextAlign.End),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone() }),
                shape = CircleShape,
                modifier =
                    Modifier.width(112.dp).onFocusChanged {
                        if (hadFocus && !it.isFocused) {
                            typed = null
                            onDone()
                        }
                        hadFocus = it.isFocused
                    },
            )
        }
        Slider(
            value = value,
            valueRange = range,
            onValueChange = onChange,
            onValueChangeFinished = onDone,
            colors = appSliderColors(),
        )
    }
}

@Composable
private fun ColumnScope.RopeEditor(
    asset: PlacedAsset,
    selectedRopeIndex: Int?,
    viewModel: PlannerViewModel,
) {
    Text(
        stringResource(Res.string.rope_drag_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(Res.string.toggle_ropes), modifier = Modifier.weight(1f))
        Switch(checked = asset.showRopes, onCheckedChange = { viewModel.toggleRopesForSelected() }, colors = appSwitchColors())
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = viewModel::removeRopeFromSelected, enabled = asset.ropes.isNotEmpty(), modifier = Modifier.weight(1f)) {
            Text(stringResource(Res.string.remove_rope))
        }
        FilledTonalButton(
            onClick = viewModel::addRopeToSelected,
            modifier = Modifier.weight(1f),
        ) { Text(stringResource(Res.string.add_rope)) }
    }
    FilledTonalButton(onClick = viewModel::restoreDefaultRopesForSelected, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.restore_default_ropes))
    }
    if (asset.ropes.isEmpty()) return

    val ropeIndex = (selectedRopeIndex ?: 0).coerceIn(0, asset.ropes.lastIndex)
    if (selectedRopeIndex == null) {
        LaunchedEffect(asset.id) { viewModel.selectRopeIndex(ropeIndex) }
    }
    val count = asset.ropes.size
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { viewModel.selectRopeIndex((ropeIndex + count - 1) % count) }) {
            Icon(painterResource(Res.drawable.ic_chevron_right), stringResource(Res.string.rope_previous), modifier = Modifier.rotate(180f))
        }
        Text(
            stringResource(Res.string.rope_n_of, ropeIndex + 1, count),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = { viewModel.selectRopeIndex((ropeIndex + 1) % count) }) {
            Icon(painterResource(Res.drawable.ic_chevron_right), stringResource(Res.string.rope_next))
        }
    }
    val rope: AssetRope = asset.ropes.getOrNull(selectedRopeIndex ?: -1) ?: return
    RopeSlider(
        Res.string.rope_length,
        rope.lengthMeters,
        0.3f..6.0f,
        "%.2f".format(rope.lengthMeters),
        " m",
        viewModel::setSelectedRopeLengthScale,
        viewModel,
    )
    var exact by remember(asset.id) { mutableStateOf(false) }
    ExpandRow(stringResource(Res.string.advanced), stringResource(Res.string.advanced_detail), expanded = exact) { exact = !exact }
    if (!exact) return
    RopeSlider(
        Res.string.rope_angle,
        rope.outwardAngleDeg,
        -180f..180f,
        "${rope.outwardAngleDeg.roundToInt()}",
        "°",
        viewModel::setSelectedRopeAngleOffset,
        viewModel,
    )
    RopeSlider(Res.string.anchor_x, rope.localX, -6f..6f, "%.2f".format(rope.localX), " m", viewModel::setSelectedRopeAnchorX, viewModel)
    RopeSlider(Res.string.anchor_y, rope.localY, -6f..6f, "%.2f".format(rope.localY), " m", viewModel::setSelectedRopeAnchorY, viewModel)
}

@Composable
private fun RopeSlider(
    label: StringResource,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    shown: String,
    unit: String,
    onChange: (Float) -> Unit,
    viewModel: PlannerViewModel,
) {
    NumberSlider(
        label = stringResource(label, shown).substringBefore(':'),
        value = value,
        range = range,
        shown = shown,
        unit = unit,
        onChange = onChange,
        onDone = viewModel::commitHistory,
    )
}

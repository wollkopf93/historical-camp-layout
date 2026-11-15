package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.AssetRope
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.assetDisplayLabel
import de.voculupo.historicalcamplayout.features.inventory.CollapsibleHeader
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.presetDisplayName
import de.voculupo.historicalcamplayout.rememberWarningTexts
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.active_rope
import lagerplaner.composeapp.generated.resources.add_rope
import lagerplaner.composeapp.generated.resources.anchor_x
import lagerplaner.composeapp.generated.resources.anchor_y
import lagerplaner.composeapp.generated.resources.apply_area
import lagerplaner.composeapp.generated.resources.copy_suffix
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.duplicate
import lagerplaner.composeapp.generated.resources.edit_tent_type
import lagerplaner.composeapp.generated.resources.export_file
import lagerplaner.composeapp.generated.resources.export_png
import lagerplaner.composeapp.generated.resources.group
import lagerplaner.composeapp.generated.resources.height_m
import lagerplaner.composeapp.generated.resources.height_range
import lagerplaner.composeapp.generated.resources.import_file
import lagerplaner.composeapp.generated.resources.lock
import lagerplaner.composeapp.generated.resources.measurement
import lagerplaner.composeapp.generated.resources.no_selection
import lagerplaner.composeapp.generated.resources.project
import lagerplaner.composeapp.generated.resources.project_name
import lagerplaner.composeapp.generated.resources.properties
import lagerplaner.composeapp.generated.resources.remove_rope
import lagerplaner.composeapp.generated.resources.reset_project
import lagerplaner.composeapp.generated.resources.restore_default_ropes
import lagerplaner.composeapp.generated.resources.rope_angle
import lagerplaner.composeapp.generated.resources.rope_length
import lagerplaner.composeapp.generated.resources.ropes_total
import lagerplaner.composeapp.generated.resources.rotation_deg
import lagerplaner.composeapp.generated.resources.selection_title
import lagerplaner.composeapp.generated.resources.tent_name
import lagerplaner.composeapp.generated.resources.tent_name_placeholder
import lagerplaner.composeapp.generated.resources.toggle_ropes
import lagerplaner.composeapp.generated.resources.ungroup
import lagerplaner.composeapp.generated.resources.unlock
import lagerplaner.composeapp.generated.resources.warnings_title
import lagerplaner.composeapp.generated.resources.width_m
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Right pane (desktop) or bottom sheet (phone): the selected tent, the project and the warnings. */
@Composable
internal fun PropertiesPane(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onEditPreset: (presetId: String) -> Unit,
    onExportPng: () -> Unit,
    modifier: Modifier = Modifier,
    /** Phones have no top bar with a file menu: export/import/reset live here. */
    showFileActions: Boolean = true,
    fillWidth: Boolean = false,
) {
    var showSelectionSection by remember { mutableStateOf(true) }
    var showProjectSection by remember { mutableStateOf(true) }
    var showWarningsSection by remember { mutableStateOf(false) }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier =
                modifier
                    .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier.width(320.dp))
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!fillWidth) Text(stringResource(Res.string.properties), style = MaterialTheme.typography.titleMedium)
            CollapsibleHeader(
                title = stringResource(Res.string.selection_title, state.selectedAssetIds.size),
                expanded = showSelectionSection,
                onToggle = { showSelectionSection = !showSelectionSection },
            )
            if (showSelectionSection) SelectedAssetEditor(state, viewModel, onEditPreset)
            SelectionButtons(state, viewModel)
            if (state.measurementStart != null && state.measurementEnd != null) {
                val dist = GeometryEngine.distance(state.measurementStart, state.measurementEnd)
                Text(stringResource(Res.string.measurement, "%.2f".format(dist)))
            }
            HorizontalDivider()
            CollapsibleHeader(
                title = stringResource(Res.string.project),
                expanded = showProjectSection,
                onToggle = { showProjectSection = !showProjectSection },
            )
            if (showProjectSection) ProjectEditor(state, viewModel, showFileActions, onExportPng)
            if (state.warnings.isNotEmpty()) {
                HorizontalDivider()
                CollapsibleHeader(
                    title = stringResource(Res.string.warnings_title, state.warnings.size),
                    expanded = showWarningsSection,
                    onToggle = { showWarningsSection = !showWarningsSection },
                )
                if (showWarningsSection) {
                    rememberWarningTexts(state).take(8).forEach { warning ->
                        Text("• $warning", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.SelectedAssetEditor(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onEditPreset: (presetId: String) -> Unit,
) {
    val asset = state.project.assets.firstOrNull { it.id in state.selectedAssetIds }
    if (asset == null) {
        Text(
            stringResource(Res.string.no_selection),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val presetName = state.presets.firstOrNull { it.id == asset.presetId }?.let { presetDisplayName(it) }
    // A blank label stays blank, so the field can be cleared to type a new name.
    OutlinedTextField(
        value = if (presetName != null && asset.label.isNotBlank()) assetDisplayLabel(asset, presetName) else asset.label,
        onValueChange = viewModel::setSelectedLabel,
        singleLine = true,
        label = { Text(stringResource(Res.string.tent_name)) },
        placeholder = { Text(stringResource(Res.string.tent_name_placeholder)) },
        modifier = Modifier.fillMaxWidth(),
    )
    Text(stringResource(Res.string.rotation_deg, asset.rotationDeg.toInt()))
    Slider(
        value = asset.rotationDeg,
        valueRange = 0f..360f,
        onValueChange = viewModel::setSelectedRotation,
        onValueChangeFinished = viewModel::commitHistory,
    )
    Text(stringResource(Res.string.height_range, asset.heightRange.minMeters.toString(), asset.heightRange.maxMeters.toString()))
    OutlinedButton(onClick = { onEditPreset(asset.presetId) }) { Text(stringResource(Res.string.edit_tent_type)) }
    RopeEditor(asset, state.selectedRopeIndex, viewModel)
}

@Composable
private fun ColumnScope.RopeEditor(
    asset: PlacedAsset,
    selectedRopeIndex: Int?,
    viewModel: PlannerViewModel,
) {
    Button(onClick = viewModel::toggleRopesForSelected) { Text(stringResource(Res.string.toggle_ropes)) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = viewModel::addRopeToSelected) { Text(stringResource(Res.string.add_rope)) }
        Button(onClick = viewModel::removeRopeFromSelected, enabled = asset.ropes.isNotEmpty()) {
            Text(stringResource(Res.string.remove_rope))
        }
    }
    Button(onClick = viewModel::restoreDefaultRopesForSelected) { Text(stringResource(Res.string.restore_default_ropes)) }
    MutedText(stringResource(Res.string.ropes_total, asset.ropes.size))
    if (asset.ropes.isEmpty()) return

    val ropeIndex = (selectedRopeIndex ?: 0).coerceIn(0, asset.ropes.lastIndex)
    if (selectedRopeIndex == null) {
        LaunchedEffect(asset.id) { viewModel.selectRopeIndex(ropeIndex) }
    }
    Text(stringResource(Res.string.active_rope, ropeIndex + 1))
    Slider(
        value = ropeIndex.toFloat(),
        valueRange = 0f..asset.ropes.lastIndex.toFloat(),
        onValueChange = { viewModel.selectRopeIndex(it.toInt()) },
    )
    val rope: AssetRope = asset.ropes.getOrNull(selectedRopeIndex ?: -1) ?: return
    RopeSlider(
        Res.string.rope_length,
        "%.2f".format(rope.lengthMeters),
        rope.lengthMeters,
        0.3f..6.0f,
        viewModel::setSelectedRopeLengthScale,
        viewModel,
    )
    RopeSlider(
        Res.string.rope_angle,
        rope.outwardAngleDeg.toInt(),
        rope.outwardAngleDeg,
        -180f..180f,
        viewModel::setSelectedRopeAngleOffset,
        viewModel,
    )
    RopeSlider(Res.string.anchor_x, "%.2f".format(rope.localX), rope.localX, -6f..6f, viewModel::setSelectedRopeAnchorX, viewModel)
    RopeSlider(Res.string.anchor_y, "%.2f".format(rope.localY), rope.localY, -6f..6f, viewModel::setSelectedRopeAnchorY, viewModel)
}

@Composable
private fun ColumnScope.RopeSlider(
    label: StringResource,
    shownValue: Any,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    viewModel: PlannerViewModel,
) {
    MutedText(stringResource(label, shownValue))
    Slider(value = value, valueRange = range, onValueChange = onChange, onValueChangeFinished = viewModel::commitHistory)
}

@Composable
private fun ColumnScope.MutedText(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Group, duplicate, lock and delete for the whole selection. */
@Composable
private fun ColumnScope.SelectionButtons(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
) {
    val copySuffix = stringResource(Res.string.copy_suffix)
    val hasSelection = state.selectedAssetIds.isNotEmpty()
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = viewModel::groupSelection, enabled = state.selectedAssetIds.size > 1) { Text(stringResource(Res.string.group)) }
        Button(onClick = viewModel::ungroupSelection, enabled = hasSelection) { Text(stringResource(Res.string.ungroup)) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = { viewModel.duplicateSelection(copySuffix) }, enabled = hasSelection) {
            Text(stringResource(Res.string.duplicate))
        }
        Button(onClick = viewModel::toggleLockSelected, enabled = hasSelection) {
            Text(stringResource(if (state.selectionAllLocked) Res.string.unlock else Res.string.lock))
        }
    }
    Button(onClick = viewModel::deleteSelection, enabled = hasSelection) {
        Text(stringResource(Res.string.delete))
    }
}

@Composable
private fun ColumnScope.ProjectEditor(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    showFileActions: Boolean,
    onExportPng: () -> Unit,
) {
    var nameInput by remember(state.project.name) { mutableStateOf(state.project.name) }
    var widthInput by remember(state.project.parcel.widthMeters) {
        mutableStateOf(
            state.project.parcel.widthMeters
                .toString(),
        )
    }
    var heightInput by remember(state.project.parcel.heightMeters) {
        mutableStateOf(
            state.project.parcel.heightMeters
                .toString(),
        )
    }
    // Applied on Enter or when leaving the field: no extra button, one undo step per rename.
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
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = widthInput,
            onValueChange = { widthInput = it },
            singleLine = true,
            label = { Text(stringResource(Res.string.width_m)) },
            modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
            value = heightInput,
            onValueChange = { heightInput = it },
            singleLine = true,
            label = { Text(stringResource(Res.string.height_m)) },
            modifier = Modifier.weight(1f),
        )
    }
    Button(
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            val w = widthInput.replace(',', '.').toFloatOrNull()
            val h = heightInput.replace(',', '.').toFloatOrNull()
            if (w != null && h != null) viewModel.updateParcel(w, h)
        },
    ) { Text(stringResource(Res.string.apply_area)) }
    if (!showFileActions) return
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(modifier = Modifier.weight(1f), onClick = viewModel::exportProjectFile) { Text(stringResource(Res.string.export_file)) }
        Button(modifier = Modifier.weight(1f), onClick = viewModel::importProjectFile) { Text(stringResource(Res.string.import_file)) }
    }
    Button(modifier = Modifier.fillMaxWidth(), onClick = onExportPng) { Text(stringResource(Res.string.export_png)) }
    Button(modifier = Modifier.fillMaxWidth(), onClick = viewModel::resetProject) { Text(stringResource(Res.string.reset_project)) }
}

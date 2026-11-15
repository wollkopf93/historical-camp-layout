package de.voculupo.historicalcamplayout.features.inventory

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.TentShapeType
import de.voculupo.historicalcamplayout.features.planner.canvas.drawTentArt
import de.voculupo.historicalcamplayout.getPlatform
import de.voculupo.historicalcamplayout.rememberPresetNames
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cat_all
import lagerplaner.composeapp.generated.resources.cat_other
import lagerplaner.composeapp.generated.resources.cat_round
import lagerplaner.composeapp.generated.resources.cat_saxon
import lagerplaner.composeapp.generated.resources.cat_sun_sail
import lagerplaner.composeapp.generated.resources.cat_wedge
import lagerplaner.composeapp.generated.resources.drag_hint
import lagerplaner.composeapp.generated.resources.inventory
import lagerplaner.composeapp.generated.resources.presets_title
import lagerplaner.composeapp.generated.resources.recently_used
import lagerplaner.composeapp.generated.resources.search_preset
import lagerplaner.composeapp.generated.resources.tip_desktop
import lagerplaner.composeapp.generated.resources.tip_touch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Inventory filter; [ALL] shows everything. Built-in names are German, so the match is on those. */
private enum class PresetCategory(
    val label: StringResource,
) {
    ALL(Res.string.cat_all),
    SUN_SAIL(Res.string.cat_sun_sail),
    SAXON(Res.string.cat_saxon),
    ROUND(Res.string.cat_round),
    WEDGE(Res.string.cat_wedge),
    OTHER(Res.string.cat_other),
    ;

    companion object {
        fun of(preset: TentPreset): PresetCategory {
            val lower = preset.name.lowercase()
            return when {
                "sonnensegel" in lower -> SUN_SAIL
                "sachsen" in lower -> SAXON
                "rund" in lower -> ROUND
                "keil" in lower || preset.shape == TentShapeType.A_FRAME -> WEDGE
                else -> OTHER
            }
        }
    }
}

/** Left pane (desktop) or bottom sheet (phone): tent types to tap or drag onto the plan. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun InventoryPane(
    state: PlannerUiState,
    onPresetSelect: (String) -> Unit,
    onPresetDragStart: (presetId: String, label: String, rootPosition: Offset) -> Unit,
    onPresetDrag: (rootPosition: Offset) -> Unit,
    onPresetDragEnd: (presetId: String, rootPosition: Offset) -> Unit,
    onPresetDragCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // On touch a plain drag must scroll the list; dragging a preset starts with a long press there.
    val useLongPressDrag = remember { getPlatform().name.startsWith("Android") }
    var presetFilter by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(PresetCategory.ALL) }
    var showPresetsSection by remember { mutableStateOf(true) }
    val presetNames = rememberPresetNames(state.presets)
    val visiblePresets =
        remember(state.presets, presetNames, presetFilter, category) {
            val query = presetFilter.trim().lowercase()
            state.presets.filter { preset ->
                val matchesQuery =
                    query.isEmpty() ||
                        listOf(preset.name, presetNames.getValue(preset.id), preset.id, preset.shape.name).any { query in it.lowercase() }
                matchesQuery && (category == PresetCategory.ALL || PresetCategory.of(preset) == category)
            }
        }
    val recentPresets =
        remember(state.recentPresetIds, state.presets) {
            state.recentPresetIds.mapNotNull { id -> state.presets.firstOrNull { it.id == id } }
        }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f))
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(Res.string.inventory), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(Res.string.drag_hint),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
            )
            CollapsibleHeader(
                title = stringResource(Res.string.presets_title, visiblePresets.size),
                expanded = showPresetsSection,
                onToggle = { showPresetsSection = !showPresetsSection },
            )
            if (!showPresetsSection) return@Column
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PresetCategory.entries.forEach { c ->
                    val label = stringResource(c.label)
                    AssistChip(onClick = { category = c }, label = { Text(if (c == category) "• $label" else label) })
                }
            }
            if (recentPresets.isNotEmpty()) {
                HorizontalDivider()
                Text(stringResource(Res.string.recently_used), style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    recentPresets.take(4).forEach { preset ->
                        Card(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .pointerInput(preset.id) { detectTapGestures { onPresetSelect(preset.id) } },
                        ) {
                            Text(
                                presetNames.getValue(preset.id),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = presetFilter,
                onValueChange = { presetFilter = it },
                singleLine = true,
                label = { Text(stringResource(Res.string.search_preset)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                stringResource(if (useLongPressDrag) Res.string.tip_touch else Res.string.tip_desktop),
                style = MaterialTheme.typography.bodySmall,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                visiblePresets.forEach { preset ->
                    val name = presetNames.getValue(preset.id)
                    PresetCard(
                        preset = preset,
                        name = name,
                        active = preset.id == state.activePresetId,
                        longPressDrag = useLongPressDrag,
                        onSelect = { onPresetSelect(preset.id) },
                        onDragStart = { onPresetDragStart(preset.id, name, it) },
                        onDrag = onPresetDrag,
                        onDragEnd = { onPresetDragEnd(preset.id, it) },
                        onDragCancel = onPresetDragCancel,
                    )
                }
            }
        }
    }
}

/** One tent type: tap selects it for placing, a drag carries it onto the plan (positions in root coordinates). */
@Composable
private fun PresetCard(
    preset: TentPreset,
    name: String,
    active: Boolean,
    longPressDrag: Boolean,
    onSelect: () -> Unit,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: (Offset) -> Unit,
    onDragCancel: () -> Unit,
) {
    var cardRootOrigin by remember(preset.id) { mutableStateOf(Offset.Zero) }
    var dragCurrent by remember(preset.id) { mutableStateOf(Offset.Zero) }
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { cardRootOrigin = it.positionInRoot() }
                .border(width = if (active) 2.dp else 0.dp, color = MaterialTheme.colorScheme.primary)
                .pointerInput(preset.id) { detectTapGestures { onSelect() } }
                .pointerInput(preset.id) {
                    detectPresetDrag(
                        longPress = longPressDrag,
                        onDragStart = { localStart ->
                            dragCurrent = cardRootOrigin + localStart
                            onDragStart(dragCurrent)
                        },
                        onDragEnd = { onDragEnd(dragCurrent) },
                        onDragCancel = onDragCancel,
                        onDrag = { change, dragAmount ->
                            dragCurrent += dragAmount
                            onDrag(dragCurrent)
                            change.consume()
                        },
                    )
                },
    ) {
        Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PresetPreviewIcon(preset = preset)
            Column {
                Text(name, style = MaterialTheme.typography.titleSmall)
                Text("${preset.widthMeters}m x ${preset.heightMeters}m", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private suspend fun PointerInputScope.detectPresetDrag(
    longPress: Boolean,
    onDragStart: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
    onDrag: (PointerInputChange, Offset) -> Unit,
) {
    if (longPress) {
        detectDragGesturesAfterLongPress(onDragStart, onDragEnd, onDragCancel, onDrag)
    } else {
        detectDragGestures(onDragStart, onDragEnd, onDragCancel, onDrag)
    }
}

@Composable
fun CollapsibleHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AssistChip(
        onClick = onToggle,
        label = { Text(if (expanded) "▼ $title" else "▶ $title") },
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
private fun PresetPreviewIcon(preset: TentPreset) {
    Canvas(
        modifier =
            Modifier
                .size(width = 56.dp, height = 42.dp)
                .border(1.dp, Color(0x22000000)),
    ) {
        drawRect(Color(0xFF7E9A52))
        val points = GeometryEngine.localOutlinePoints(preset)
        val minX = points.minOf { it.x }
        val minY = points.minOf { it.y }
        val shapeW = (points.maxOf { it.x } - minX).coerceAtLeast(0.001f)
        val shapeH = (points.maxOf { it.y } - minY).coerceAtLeast(0.001f)
        val pad = 5f
        val scale = minOf((size.width - pad * 2f) / shapeW, (size.height - pad * 2f) / shapeH)
        val offsetX = (size.width - shapeW * scale) / 2f
        val offsetY = (size.height - shapeH * scale) / 2f
        drawTentArt(
            preset = preset,
            outline = points,
            center = Offset(offsetX - minX * scale, offsetY - minY * scale),
            ppm = scale,
            rotationDeg = 0f,
            heightMeters = 0f,
            tint = null,
        )
        drawRect(Color(0xFF3E3E3E), style = Stroke(1f))
    }
}

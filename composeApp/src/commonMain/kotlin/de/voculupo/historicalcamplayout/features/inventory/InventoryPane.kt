package de.voculupo.historicalcamplayout.features.inventory

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.ClothColor
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.OwnTents
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.TentShapeType
import de.voculupo.historicalcamplayout.app.AnimatedValue
import de.voculupo.historicalcamplayout.app.ownerText
import de.voculupo.historicalcamplayout.features.planner.canvas.PRESET_TILE_GRASS
import de.voculupo.historicalcamplayout.features.planner.canvas.drawTentArt
import de.voculupo.historicalcamplayout.getPlatform
import de.voculupo.historicalcamplayout.isMarketTent
import de.voculupo.historicalcamplayout.ownTentName
import de.voculupo.historicalcamplayout.rememberPresetNames
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.add_to_plan
import lagerplaner.composeapp.generated.resources.by_size
import lagerplaner.composeapp.generated.resources.cat_all
import lagerplaner.composeapp.generated.resources.cat_cone
import lagerplaner.composeapp.generated.resources.cat_knight
import lagerplaner.composeapp.generated.resources.cat_other
import lagerplaner.composeapp.generated.resources.cat_saxon
import lagerplaner.composeapp.generated.resources.cat_sun_sail
import lagerplaner.composeapp.generated.resources.cat_wedge
import lagerplaner.composeapp.generated.resources.drag_hint
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_search
import lagerplaner.composeapp.generated.resources.inventory
import lagerplaner.composeapp.generated.resources.market_tent
import lagerplaner.composeapp.generated.resources.new_tent_type
import lagerplaner.composeapp.generated.resources.no_preset_found
import lagerplaner.composeapp.generated.resources.recently_used
import lagerplaner.composeapp.generated.resources.search_preset
import lagerplaner.composeapp.generated.resources.tent_ours
import lagerplaner.composeapp.generated.resources.tent_stands
import lagerplaner.composeapp.generated.resources.tip_desktop
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Inventory filter; [ALL] shows everything. Built-in names are German, so the match is on those. */
internal enum class PresetCategory(
    val label: StringResource,
) {
    ALL(Res.string.cat_all),
    SAXON(Res.string.cat_saxon),
    WEDGE(Res.string.cat_wedge),
    CONE(Res.string.cat_cone),
    KNIGHT(Res.string.cat_knight),
    SUN_SAIL(Res.string.cat_sun_sail),
    OTHER(Res.string.cat_other),
    ;

    companion object {
        fun of(preset: TentPreset): PresetCategory {
            val lower = preset.name.lowercase()
            return when {
                "sonnensegel" in lower || GeometryEngine.isSunSailPreset(preset) -> SUN_SAIL
                listOf("sachsen", "geteld", "normannen", "soldaten", "händler").any { it in lower } -> SAXON
                "kegel" in lower -> CONE
                listOf("ritter", "rund", "oval", "pavillon").any { it in lower } -> KNIGHT
                "keil" in lower || "wikinger" in lower || preset.shape == TentShapeType.A_FRAME -> WEDGE
                else -> OTHER
            }
        }
    }
}

/**
 * The tent list: search, category chips, recently used, then every type by kind and name, or by size. A tap or [onPresetAdd] (the "+" on phones)
 * places one, a drag carries it onto the plan (on touch after a long press, so a plain swipe scrolls the list).
 */
@Composable
internal fun InventoryPane(
    state: PlannerUiState,
    onPresetSelect: (String) -> Unit,
    onNewPreset: () -> Unit,
    onPresetDragStart: (presetId: String, label: String, rootPosition: Offset) -> Unit,
    onPresetDrag: (rootPosition: Offset) -> Unit,
    onPresetDragEnd: (presetId: String, rootPosition: Offset) -> Unit,
    onPresetDragCancel: () -> Unit,
    modifier: Modifier = Modifier,
    onPresetAdd: ((String) -> Unit)? = null,
    showHeader: Boolean = true,
    bottomPadding: Dp = 12.dp,
    onOwnTent: (OwnTent) -> Unit = {},
) {
    val useLongPressDrag = remember { getPlatform().name.startsWith("Android") }
    var presetFilter by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(PresetCategory.ALL) }
    val presetNames = rememberPresetNames(state.presets)
    var bySize by rememberSaveable { mutableStateOf(false) }
    // Each kind with its heading; null where the list has none.
    val groups: Map<PresetCategory?, List<TentPreset>> =
        remember(state.presets, presetNames, presetFilter, category, bySize) {
            val found = searchPresets(state.presets, presetNames, presetFilter, category)
            when {
                // A search has its own order, best match first.
                presetFilter.isNotBlank() -> {
                    mapOf(null to found)
                }

                bySize -> {
                    mapOf(null to found.bySize(presetNames))
                }

                category != PresetCategory.ALL -> {
                    mapOf(null to found.byName(presetNames))
                }

                else -> {
                    val kinds = found.byName(presetNames).groupBy(PresetCategory::of)
                    PresetCategory.entries.filter { it in kinds }.associate { it to kinds.getValue(it) }
                }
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
                    .verticalScroll(rememberScrollState())
                    .padding(start = 12.dp, end = 12.dp, top = if (showHeader) 16.dp else 0.dp, bottom = bottomPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showHeader) {
                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(stringResource(Res.string.inventory), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(Res.string.drag_hint) + "\n" + stringResource(Res.string.tip_desktop),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            OutlinedTextField(
                value = presetFilter,
                onValueChange = { presetFilter = it },
                singleLine = true,
                placeholder = { Text(stringResource(Res.string.search_preset)) },
                leadingIcon = { Icon(painterResource(Res.drawable.ic_search), null) },
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CategoryChips(PresetCategory.entries, category, presetFilter) {
                    category = it
                    presetFilter = ""
                }
            }
            AnimatedValue(recentPresets.takeIf { it.isNotEmpty() && presetFilter.isBlank() && category == PresetCategory.ALL }) { recent ->
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(Res.string.recently_used),
                        modifier = Modifier.padding(horizontal = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    recent.take(4).forEach { preset ->
                        AssistChip(
                            onClick = { onPresetSelect(preset.id) },
                            label = { Text(presetNames.getValue(preset.id)) },
                            shape = CircleShape,
                        )
                    }
                }
            }
            if (state.ownTents.isNotEmpty() && category == PresetCategory.ALL) {
                OwnTentRows(state, presetNames, presetFilter, onOwnTent)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(
                    onClick = onNewPreset,
                    label = { Text(stringResource(Res.string.new_tent_type)) },
                    leadingIcon = { Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(18.dp)) },
                    shape = CircleShape,
                )
                if (presetFilter.isBlank()) {
                    FilterChip(
                        selected = bySize,
                        onClick = { bySize = !bySize },
                        label = { Text(stringResource(Res.string.by_size)) },
                        shape = CircleShape,
                    )
                }
            }
            if (groups.values.all { it.isEmpty() } && presetFilter.isNotBlank()) NoPresetFound()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                groups.forEach { (kind, presets) ->
                    if (kind != null) {
                        Text(
                            stringResource(kind.label),
                            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp).semantics { heading() },
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    presets.forEach { preset ->
                        val name = presetNames.getValue(preset.id)
                        PresetRow(
                            preset = preset,
                            name = name,
                            active = preset.id == state.activePresetId,
                            longPressDrag = useLongPressDrag,
                            onSelect = { onPresetSelect(preset.id) },
                            onAdd = onPresetAdd?.let { add -> { add(preset.id) } },
                            onDragStart = { onPresetDragStart(preset.id, name, it) },
                            onDrag = onPresetDrag,
                            onDragEnd = { onPresetDragEnd(preset.id, it) },
                            onDragCancel = onPresetDragCancel,
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/** The tents the group still has at home; a tap pitches one. A search also finds those that stand already, to select them. */
@Composable
private fun OwnTentRows(
    state: PlannerUiState,
    presetNames: Map<String, String>,
    query: String,
    onPick: (OwnTent) -> Unit,
) {
    val rows = state.ownTents.map { Triple(it, ownTentName(it, presetNames), ownerText(it, presetNames)) }
    val shown =
        if (query.isBlank()) {
            rows.filter { (tent, _, _) -> OwnTents.standing(state.project, tent.id) == null }
        } else {
            rows.filter { (_, name, owners) -> query.trim().lowercase() in "$name $owners".lowercase() }
        }
    if (shown.isEmpty()) return
    Column {
        Text(
            stringResource(Res.string.tent_ours),
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 2.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        shown.forEach { (tent, name, owners) ->
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable(role = Role.Button) { onPick(tent) }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        owners,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (OwnTents.standing(state.project, tent.id) != null) {
                    Text(
                        stringResource(Res.string.tent_stands),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                } else {
                    Icon(
                        painterResource(Res.drawable.ic_add),
                        null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** Category filter. A search looks through all tents, so meanwhile [PresetCategory.ALL] is lit; picking one ends the search. */
@Composable
internal fun CategoryChips(
    categories: List<PresetCategory>,
    selected: PresetCategory,
    query: String,
    onSelect: (PresetCategory) -> Unit,
) {
    val shown = if (query.isBlank()) selected else PresetCategory.ALL
    categories.forEach { c ->
        FilterChip(selected = c == shown, onClick = { onSelect(c) }, label = { Text(stringResource(c.label)) }, shape = CircleShape)
    }
}

@Composable
internal fun NoPresetFound() {
    Text(
        stringResource(Res.string.no_preset_found),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

/** One tent type: tap selects it for placing, a drag carries it onto the plan (positions in root coordinates). */
@Composable
private fun PresetRow(
    preset: TentPreset,
    name: String,
    active: Boolean,
    longPressDrag: Boolean,
    onSelect: () -> Unit,
    onAdd: (() -> Unit)?,
    onDragStart: (Offset) -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: (Offset) -> Unit,
    onDragCancel: () -> Unit,
) {
    var rowRootOrigin by remember(preset.id) { mutableStateOf(Offset.Zero) }
    var dragCurrent by remember(preset.id) { mutableStateOf(Offset.Zero) }
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { rowRootOrigin = it.positionInRoot() }
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClick = onSelect)
                .pointerInput(preset.id) {
                    detectPresetDrag(
                        longPress = longPressDrag,
                        onDragStart = { localStart ->
                            dragCurrent = rowRootOrigin + localStart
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
        shape = MaterialTheme.shapes.small,
        color = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 64.dp).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PresetPreviewIcon(preset = preset)
            Column(modifier = Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val (breadth, length) = listOf(preset.widthMeters, preset.heightMeters).sorted()
                Text(
                    "${"%.1f".format(breadth)} × ${"%.1f".format(length)} m" +
                        if (isMarketTent(preset)) ", ${stringResource(Res.string.market_tent)}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onAdd != null) {
                FilledIconButton(onClick = onAdd, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(Res.drawable.ic_add), stringResource(Res.string.add_to_plan))
                }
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

/** The tent drawn as on the plan, on a small round grass tile. */
@Composable
internal fun PresetPreviewIcon(
    preset: TentPreset,
    color: ClothColor = ClothColor.LINEN,
    stripes: ClothColor? = null,
) {
    Canvas(modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))) {
        drawRect(PRESET_TILE_GRASS)
        val points = GeometryEngine.localOutlinePoints(preset)
        val minX = points.minOf { it.x }
        val minY = points.minOf { it.y }
        val shapeW = (points.maxOf { it.x } - minX).coerceAtLeast(0.001f)
        val shapeH = (points.maxOf { it.y } - minY).coerceAtLeast(0.001f)
        val pad = 7f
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
            color = color,
            stripes = stripes,
        )
    }
}

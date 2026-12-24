package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.FreeArea
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.app.Motion
import de.voculupo.historicalcamplayout.app.appSwitchColors
import de.voculupo.historicalcamplayout.features.inventory.CategoryChips
import de.voculupo.historicalcamplayout.features.inventory.NoPresetFound
import de.voculupo.historicalcamplayout.features.inventory.PresetCategory
import de.voculupo.historicalcamplayout.features.inventory.searchPresets
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayout
import de.voculupo.historicalcamplayout.presetDisplayName
import de.voculupo.historicalcamplayout.rememberPresetNames
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.area_arena
import lagerplaner.composeapp.generated.resources.area_custom
import lagerplaner.composeapp.generated.resources.area_fire
import lagerplaner.composeapp.generated.resources.area_lane
import lagerplaner.composeapp.generated.resources.area_name
import lagerplaner.composeapp.generated.resources.area_needed
import lagerplaner.composeapp.generated.resources.auto_setup_replace
import lagerplaner.composeapp.generated.resources.auto_setup_shape
import lagerplaner.composeapp.generated.resources.auto_setup_visitor_side
import lagerplaner.composeapp.generated.resources.choose_tent
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.depth_m
import lagerplaner.composeapp.generated.resources.diameter_m
import lagerplaner.composeapp.generated.resources.ic_search
import lagerplaner.composeapp.generated.resources.invalid_number
import lagerplaner.composeapp.generated.resources.move_down
import lagerplaner.composeapp.generated.resources.move_up
import lagerplaner.composeapp.generated.resources.next
import lagerplaner.composeapp.generated.resources.one_less
import lagerplaner.composeapp.generated.resources.one_more
import lagerplaner.composeapp.generated.resources.optimize_layout
import lagerplaner.composeapp.generated.resources.replace_hint
import lagerplaner.composeapp.generated.resources.required_area_busy
import lagerplaner.composeapp.generated.resources.required_area_none
import lagerplaner.composeapp.generated.resources.reset_positions
import lagerplaner.composeapp.generated.resources.ring_auto
import lagerplaner.composeapp.generated.resources.ring_n
import lagerplaner.composeapp.generated.resources.search_preset
import lagerplaner.composeapp.generated.resources.shape_edge
import lagerplaner.composeapp.generated.resources.shape_full_circle
import lagerplaner.composeapp.generated.resources.shape_half_circle
import lagerplaner.composeapp.generated.resources.shape_horseshoe
import lagerplaner.composeapp.generated.resources.shape_spread
import lagerplaner.composeapp.generated.resources.shape_u
import lagerplaner.composeapp.generated.resources.side_bottom
import lagerplaner.composeapp.generated.resources.side_left
import lagerplaner.composeapp.generated.resources.side_right
import lagerplaner.composeapp.generated.resources.side_top
import lagerplaner.composeapp.generated.resources.size_known
import lagerplaner.composeapp.generated.resources.size_unknown
import lagerplaner.composeapp.generated.resources.sort_by_size
import lagerplaner.composeapp.generated.resources.spacing_title
import lagerplaner.composeapp.generated.resources.tent_order
import lagerplaner.composeapp.generated.resources.visitors
import lagerplaner.composeapp.generated.resources.walkway
import lagerplaner.composeapp.generated.resources.walkway_cloth
import lagerplaner.composeapp.generated.resources.walkway_hint
import lagerplaner.composeapp.generated.resources.width_m
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val sideLabels =
    listOf(
        VisitorSide.TOP to Res.string.side_top,
        VisitorSide.RIGHT to Res.string.side_right,
        VisitorSide.BOTTOM to Res.string.side_bottom,
        VisitorSide.LEFT to Res.string.side_left,
    )

internal val shapeLabels =
    listOf(
        RingShape.U_SHAPE to Res.string.shape_u,
        RingShape.HORSESHOE to Res.string.shape_horseshoe,
        RingShape.FULL_CIRCLE to Res.string.shape_full_circle,
        RingShape.HALF_CIRCLE to Res.string.shape_half_circle,
        RingShape.EDGE to Res.string.shape_edge,
        RingShape.SPREAD to Res.string.shape_spread,
    )

private val walkways = listOf(0f, 0.5f, 1.0f, 1.5f, 2.0f, 3.0f)

private val areaLabels =
    listOf(
        FreeAreaKind.ARENA to Res.string.area_arena,
        FreeAreaKind.FIRE to Res.string.area_fire,
        FreeAreaKind.LANE to Res.string.area_lane,
        FreeAreaKind.CUSTOM to Res.string.area_custom,
    )

/** Defaults: arena incl. 2 m rope gap, 2 m fire pit (the app keeps 2 m around it), 3 m lane. */
internal fun newArea(
    kind: FreeAreaKind,
    label: String,
) = when (kind) {
    FreeAreaKind.ARENA -> FreeArea(kind, label, 12f, 10f)
    FreeAreaKind.FIRE -> FreeArea(kind, label, 2f)
    FreeAreaKind.LANE -> FreeArea(kind, label, 3f)
    FreeAreaKind.CUSTOM -> FreeArea(kind, label, 6f, 6f)
}

private fun TentPreset.area() = widthMeters * heightMeters

/** Known site size as two fields, or "not known yet": then the smallest area for the chosen tents counts. */
@Composable
internal fun SiteSize(state: AutoSetupState) {
    val unknown = state.sizeUnknown
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf(false to Res.string.size_known, true to Res.string.size_unknown).forEachIndexed { i, (value, label) ->
                SegmentedButton(
                    selected = unknown == value,
                    onClick = { state.changeUnknown(value) },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                    icon = {},
                    label = { Text(stringResource(label)) },
                )
            }
        }
        if (unknown) {
            val failed = state.search == AreaSearch.NotFound
            val colors = MaterialTheme.colorScheme
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (failed) colors.errorContainer else colors.secondaryContainer,
                contentColor = if (failed) colors.onErrorContainer else colors.onSecondaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.heightIn(min = 72.dp).padding(16.dp, 12.dp), verticalArrangement = Arrangement.Center) {
                    val size = state.needed
                    when {
                        failed -> {
                            Text(stringResource(Res.string.required_area_none), style = MaterialTheme.typography.bodyMedium)
                        }

                        size != null -> {
                            Text(stringResource(Res.string.area_needed), style = MaterialTheme.typography.bodySmall)
                            Text(siteSizeText(size), style = MaterialTheme.typography.titleLarge)
                        }

                        else -> {
                            val text = if (state.hasContent) Res.string.required_area_busy else Res.string.choose_tent
                            Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SizeField(state.widthInput, Res.string.width_m, Modifier.weight(1f)) { state.typeSize(it, state.heightInput) }
                SizeField(state.heightInput, Res.string.depth_m, Modifier.weight(1f)) { state.typeSize(state.widthInput, it) }
            }
        }
    }
}

@Suppress("ktlint:compose:lambda-param-event-trailing")
@Composable
private fun SizeField(
    value: String,
    label: StringResource,
    modifier: Modifier = Modifier,
    onValue: (String) -> Unit,
) {
    val invalid = parsePositive(value) == null
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        isError = invalid,
        supportingText = if (invalid) ({ Text(stringResource(Res.string.invalid_number)) }) else null,
        label = { Text(stringResource(label)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

/** The preview with a button on each edge: a tap says where the visitors come from. */
@Composable
internal fun VisitorSidePicker(
    side: VisitorSide,
    onSide: (VisitorSide) -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    @Composable
    fun Edge(
        value: VisitorSide,
        buttonModifier: Modifier = Modifier,
        textModifier: Modifier = Modifier,
    ) {
        val colors = MaterialTheme.colorScheme
        val selected = value == side
        val name = stringResource(sideLabels.first { it.first == value }.second)
        val description = stringResource(Res.string.auto_setup_visitor_side) + ": " + name
        Surface(
            selected = selected,
            onClick = { onSide(value) },
            shape = MaterialTheme.shapes.extraSmall,
            color = if (selected) colors.tertiary else colors.surfaceContainerHigh,
            contentColor = if (selected) colors.onTertiary else colors.onSurfaceVariant,
            modifier = buttonModifier.semantics { contentDescription = description },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    if (selected) stringResource(Res.string.visitors) else name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    softWrap = false,
                    modifier = textModifier.clearAndSetSemantics {},
                )
            }
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val long = Modifier.fillMaxWidth().padding(horizontal = 50.dp).height(44.dp)
        Edge(VisitorSide.TOP, long)
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Edge(VisitorSide.LEFT, Modifier.width(44.dp).fillMaxHeight(), Modifier.quarterTurn(-90f))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { preview() }
            Edge(VisitorSide.RIGHT, Modifier.width(44.dp).fillMaxHeight(), Modifier.quarterTurn(90f))
        }
        Edge(VisitorSide.BOTTOM, long)
    }
}

/** Text standing on its side, taking the room it needs that way. */
private fun Modifier.quarterTurn(degrees: Float) =
    layout { measurable, _ ->
        val placeable = measurable.measure(Constraints())
        layout(placeable.height, placeable.width) {
            placeable.place((placeable.height - placeable.width) / 2, (placeable.width - placeable.height) / 2)
        }
    }.rotate(degrees)

/** Open areas. Sizes show up once an area is there. */
@Composable
internal fun OpenAreas(
    req: AutoSetupRequest,
    onChange: (AutoSetupRequest) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        areaLabels.forEach { (kind, res) ->
            val label = stringResource(res)
            val own = req.freeAreas.withIndex().filter { it.value.kind == kind }
            CountedCard(own.isNotEmpty()) {
                Column(modifier = Modifier.animateContentSize().padding(16.dp, 4.dp, 8.dp, if (own.isEmpty()) 4.dp else 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        val add = stringResource(Res.string.one_more, label)
                        FilledTonalIconButton(
                            onClick = { onChange(req.copy(freeAreas = req.freeAreas + newArea(kind, label))) },
                            colors = stepColors(own.isNotEmpty()),
                            modifier = Modifier.size(44.dp).semantics { contentDescription = add },
                        ) { Text("+") }
                    }
                    own.forEach { (i, area) ->
                        // Areas have no id; by kind and place in the list their fields keep to them well enough.
                        key(kind, i) {
                            AreaRow(area, onChange = { onChange(req.copy(freeAreas = req.freeAreas.replaced(i, it))) }) {
                                onChange(req.copy(freeAreas = req.freeAreas.removedAt(i)))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Every sail with a count, the most used first. */
@Composable
internal fun AllSails(
    req: AutoSetupRequest,
    presets: List<TentPreset>,
    often: List<String>,
    onSail: (TentPreset, Boolean) -> Unit,
) {
    val sails = presets.filter(GeometryEngine::isSunSailPreset).oftenFirst(often)
    val across = metersAcross(sails)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        sails.forEach { p -> CountRow(p, req.sailPresetIds.count { it == p.id }, across) { add -> onSail(p, add) } }
    }
}

/** A row's ground: green once something of it is chosen. */
@Composable
private fun CountedCard(
    chosen: Boolean,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = animateColorAsState(if (chosen) colors.secondaryContainer else colors.surfaceContainerHigh).value,
        modifier = Modifier.fillMaxWidth(),
        content = content,
    )
}

@Composable
private fun AreaRow(
    area: FreeArea,
    onChange: (FreeArea) -> Unit,
    onRemove: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (area.kind == FreeAreaKind.CUSTOM) {
                OutlinedTextField(
                    value = area.label,
                    onValueChange = { onChange(area.copy(label = it)) },
                    singleLine = true,
                    label = { Text(stringResource(Res.string.area_name)) },
                    modifier = Modifier.weight(1f),
                )
            } else {
                Text(area.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onRemove) { Text(stringResource(Res.string.delete)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val firstLabel = if (area.kind == FreeAreaKind.FIRE) Res.string.diameter_m else Res.string.width_m
            MeterField(area.widthMeters, firstLabel, onValue = { onChange(area.copy(widthMeters = it)) }, modifier = Modifier.weight(1f))
            if (area.kind == FreeAreaKind.ARENA || area.kind == FreeAreaKind.CUSTOM) {
                MeterField(
                    area.depthMeters,
                    Res.string.depth_m,
                    onValue = { onChange(area.copy(depthMeters = it)) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

// ktlint's parameter-order rule moves modifier before the lambda; this rule then objects to the trailing lambda.
@Suppress("ktlint:compose:lambda-param-event-trailing")
@Composable
private fun MeterField(
    value: Float,
    label: StringResource,
    modifier: Modifier = Modifier,
    onValue: (Float) -> Unit,
) {
    var text by remember { mutableStateOf(fmt(value)) }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            parsePositive(it)?.let(onValue)
        },
        singleLine = true,
        isError = parsePositive(text) == null,
        label = { Text(stringResource(label)) },
        modifier = modifier,
    )
}

/** The request with one tent of [preset] more or less. */
internal fun AutoSetupRequest.withTent(
    preset: TentPreset,
    add: Boolean,
    presetsById: Map<String, TentPreset>,
): AutoSetupRequest {
    val ids = tentPresetIds
    val rings = ringPerTent()
    return if (add) {
        // New tents slot in by size, so the default order is biggest first.
        val at = ids.indexOfFirst { (presetsById[it]?.area() ?: 0f) < preset.area() }.let { if (it < 0) ids.size else it }
        copy(tentPresetIds = ids.inserted(at, preset.id), tentRings = rings.inserted(at, null))
    } else {
        val at = ids.lastIndexOf(preset.id)
        if (at < 0) this else copy(tentPresetIds = ids.removedAt(at), tentRings = rings.removedAt(at))
    }
}

private fun AutoSetupRequest.ringPerTent(): List<Int?> =
    tentRings.take(tentPresetIds.size) + List((tentPresetIds.size - tentRings.size).coerceAtLeast(0)) { null }

/** Every tent type with a count, found by name or kind. */
@Composable
internal fun AllTents(
    req: AutoSetupRequest,
    presets: List<TentPreset>,
    often: List<String>,
    onTent: (TentPreset, Boolean) -> Unit,
) {
    var category by rememberSaveable { mutableStateOf(PresetCategory.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    val names = rememberPresetNames(presets)
    val tents = presets.filterNot(GeometryEngine::isSunSailPreset).oftenFirst(often)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(Res.string.search_preset)) },
            leadingIcon = { Icon(painterResource(Res.drawable.ic_search), null) },
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CategoryChips(PresetCategory.entries.filter { it != PresetCategory.SUN_SAIL }, category, query) {
                category = it
                query = ""
            }
        }
        val across = metersAcross(tents)
        val found =
            if (query.isBlank()) {
                tents.filter { category == PresetCategory.ALL || PresetCategory.of(it) == category }
            } else {
                searchPresets(tents, names, query)
            }
        if (found.isEmpty() && query.isNotBlank()) NoPresetFound()
        found.forEach { p -> CountRow(p, req.tentPresetIds.count { it == p.id }, across) { add -> onTent(p, add) } }
    }
}

/** The tents in priority order, to be moved up and down; with several rings also which ring each goes to. */
@Composable
private fun TentOrder(
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    onChange: (AutoSetupRequest) -> Unit,
) {
    val ids = req.tentPresetIds
    val rings = req.ringPerTent()
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.tent_order), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            TextButton(onClick = {
                val order = ids.indices.sortedByDescending { presetsById[ids[it]]?.area() ?: 0f }
                onChange(req.copy(tentPresetIds = order.map { ids[it] }, tentRings = order.map { rings[it] }))
            }) { Text(stringResource(Res.string.sort_by_size)) }
        }
        val ringCount = AutoLayout.ringCount(req, presetsById)
        val up = stringResource(Res.string.move_up)
        val down = stringResource(Res.string.move_down)
        ids.forEachIndexed { i, id ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${i + 1}. ${presetsById[id]?.let { presetDisplayName(it) } ?: id}",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (ringCount > 1) {
                    val ring = rings[i]?.takeIf { it < ringCount }
                    TextButton(onClick = {
                        // Cycles auto -> 1 -> 2 -> ... -> auto.
                        val next =
                            when (ring) {
                                null -> 0
                                ringCount - 1 -> null
                                else -> ring + 1
                            }
                        onChange(req.copy(tentRings = rings.replaced(i, next)))
                    }) { Text(if (ring == null) stringResource(Res.string.ring_auto) else stringResource(Res.string.ring_n, ring + 1)) }
                }
                TextButton(
                    onClick = { onChange(req.copy(tentPresetIds = ids.swapped(i, i - 1), tentRings = rings.swapped(i, i - 1))) },
                    enabled = i > 0,
                    modifier = Modifier.semantics { contentDescription = up },
                ) { Text("↑") }
                TextButton(
                    onClick = { onChange(req.copy(tentPresetIds = ids.swapped(i, i + 1), tentRings = rings.swapped(i, i + 1))) },
                    enabled = i < ids.lastIndex,
                    modifier = Modifier.semantics { contentDescription = down },
                ) { Text("↓") }
            }
        }
    }
}

/** Everything beyond the main path: walkway, arrangement, order, exact gaps and switches. */
@Composable
internal fun SetupDetails(
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    planHasTents: Boolean,
    onShape: (RingShape) -> Unit,
    onChange: (AutoSetupRequest) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val cloth = stringResource(Res.string.walkway_cloth)
        ChipRow(Res.string.walkway, walkways.map { it to if (it == 0f) cloth else "${formatMeters(it)} m" }, req.spacing.tentToTent) {
            onChange(req.copy(spacing = req.spacing.copy(tentToTent = it)))
        }
        Text(
            stringResource(Res.string.walkway_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChipRow(Res.string.auto_setup_shape, shapeLabels.map { (v, l) -> v to stringResource(l) }, req.shape, onShape)
        SwitchRow(stringResource(Res.string.optimize_layout), req.optimize) { onChange(req.copy(optimize = it)) }
        if (planHasTents) {
            SwitchRow(stringResource(Res.string.auto_setup_replace), req.replaceExisting) { onChange(req.copy(replaceExisting = it)) }
            Text(
                stringResource(Res.string.replace_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalButton(
            enabled = req.clusterPins.any { it != null } || req.freeAreas.any { it.position != null },
            onClick = { onChange(req.withoutPins()) },
        ) {
            Text(stringResource(Res.string.reset_positions))
        }
        if (req.tentPresetIds.size > 1) {
            HorizontalDivider()
            TentOrder(req, presetsById, onChange)
        }
        HorizontalDivider()
        Text(stringResource(Res.string.spacing_title), style = MaterialTheme.typography.titleSmall)
        SpacingEditor(req.spacing, { onChange(req.copy(spacing = it)) }, withTentToTent = false)
    }
}

/** Nothing dragged by hand any more: sails and open areas go where the app puts them. */
internal fun AutoSetupRequest.withoutPins() = copy(clusterPins = emptyList(), freeAreas = freeAreas.map { it.copy(position = null) })

@Composable
private fun <T> ChipRow(
    title: StringResource,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (value, label) ->
                FilterChip(selected = value == selected, onClick = { onSelect(value) }, label = { Text(label) })
            }
        }
    }
}

@Composable
internal fun SwitchRow(
    label: String,
    checked: Boolean,
    supporting: String? = null,
    onChange: (Boolean) -> Unit,
) {
    // The whole row toggles, not only the small switch.
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label)
            supporting?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = null, colors = appSwitchColors())
    }
}

/** Outline, name, count and -/+ buttons; [onStep] gets true for +. */
@Composable
private fun CountRow(
    preset: TentPreset,
    count: Int,
    metersAcross: Float,
    onStep: (Boolean) -> Unit,
) {
    val name = presetDisplayName(preset)
    CountedCard(count > 0) {
        Row(
            modifier = Modifier.heightIn(min = 60.dp).padding(8.dp, 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Silhouette(preset, metersAcross, Modifier.size(48.dp))
            Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Stepper(name, count, onStep)
        }
    }
}

/** A chosen type's card is green like the usual tonal button, which would vanish [onGreen]. */
@Composable
private fun stepColors(onGreen: Boolean) =
    MaterialTheme.colorScheme.let { scheme ->
        IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = if (onGreen) scheme.surfaceContainerLow else scheme.secondaryContainer,
            contentColor = if (onGreen) scheme.onSurface else scheme.onSecondaryContainer,
        )
    }

/** - count +, with buttons that say which [name] they change. */
@Composable
internal fun Stepper(
    name: String,
    count: Int,
    onStep: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val less = stringResource(Res.string.one_less, name)
    val more = stringResource(Res.string.one_more, name)
    val colors = stepColors(count > 0)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        FilledTonalIconButton(
            onClick = { onStep(false) },
            enabled = count > 0,
            colors = colors,
            modifier = Modifier.size(44.dp).semantics { contentDescription = less },
        ) { Text("−") }
        AnimatedContent(count, transitionSpec = { Motion.count(up = targetState > initialState) }) { shown ->
            Text(
                "$shown",
                modifier = Modifier.widthIn(min = 32.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        FilledTonalIconButton(
            onClick = { onStep(true) },
            colors = colors,
            modifier = Modifier.size(44.dp).semantics { contentDescription = more },
        ) { Text("+") }
    }
}

/** Metres for parcel and area sizes: above 0 and at most [Parcel.MAX_METERS]. */
internal fun parsePositive(text: String) = text.replace(',', '.').toFloatOrNull()?.takeIf { it > 0f && it <= Parcel.MAX_METERS }

/** "30 × 22.5 m". */
internal fun siteSizeText(parcel: Parcel) = "${fmt(parcel.widthMeters)} × ${fmt(parcel.heightMeters)} m"

internal fun fmt(v: Float): String = formatMeters((v * 10).roundToInt() / 10f)

internal fun <T> List<T>.replaced(
    i: Int,
    value: T,
) = toMutableList().also { it[i] = value }

private fun <T> List<T>.inserted(
    i: Int,
    value: T,
) = toMutableList().also { it.add(i, value) }

private fun <T> List<T>.removedAt(i: Int) = toMutableList().also { it.removeAt(i) }

internal fun <T> List<T>.withoutLast(value: T) = lastIndexOf(value).let { if (it < 0) this else removedAt(it) }

private fun <T> List<T>.swapped(
    i: Int,
    j: Int,
) = toMutableList().also {
    val t = it[i]
    it[i] = it[j]
    it[j] = t
}

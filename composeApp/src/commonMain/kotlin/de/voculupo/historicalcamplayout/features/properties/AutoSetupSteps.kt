package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.FreeArea
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.app.appSwitchColors
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayout
import de.voculupo.historicalcamplayout.presetDisplayName
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.area_arena
import lagerplaner.composeapp.generated.resources.area_custom
import lagerplaner.composeapp.generated.resources.area_fire
import lagerplaner.composeapp.generated.resources.area_lane
import lagerplaner.composeapp.generated.resources.area_name
import lagerplaner.composeapp.generated.resources.auto_setup_join_sails
import lagerplaner.composeapp.generated.resources.auto_setup_replace
import lagerplaner.composeapp.generated.resources.auto_setup_sails
import lagerplaner.composeapp.generated.resources.auto_setup_shape
import lagerplaner.composeapp.generated.resources.auto_setup_visitor_side
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.depth_m
import lagerplaner.composeapp.generated.resources.diameter_m
import lagerplaner.composeapp.generated.resources.drag_preview_hint
import lagerplaner.composeapp.generated.resources.free_areas
import lagerplaner.composeapp.generated.resources.height_m
import lagerplaner.composeapp.generated.resources.invalid_number
import lagerplaner.composeapp.generated.resources.move_down
import lagerplaner.composeapp.generated.resources.move_up
import lagerplaner.composeapp.generated.resources.next
import lagerplaner.composeapp.generated.resources.optimize_layout
import lagerplaner.composeapp.generated.resources.replace_hint
import lagerplaner.composeapp.generated.resources.required_area_hint
import lagerplaner.composeapp.generated.resources.reset_positions
import lagerplaner.composeapp.generated.resources.ring_auto
import lagerplaner.composeapp.generated.resources.ring_n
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
import lagerplaner.composeapp.generated.resources.sort_by_size
import lagerplaner.composeapp.generated.resources.tent_order
import lagerplaner.composeapp.generated.resources.walkway
import lagerplaner.composeapp.generated.resources.walkway_cloth
import lagerplaner.composeapp.generated.resources.walkway_hint
import lagerplaner.composeapp.generated.resources.width_m
import org.jetbrains.compose.resources.StringResource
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
private fun newArea(
    kind: FreeAreaKind,
    label: String,
) = when (kind) {
    FreeAreaKind.ARENA -> FreeArea(kind, label, 12f, 10f)
    FreeAreaKind.FIRE -> FreeArea(kind, label, 2f)
    FreeAreaKind.LANE -> FreeArea(kind, label, 3f)
    FreeAreaKind.CUSTOM -> FreeArea(kind, label, 6f, 6f)
}

private fun TentPreset.area() = widthMeters * heightMeters

@Composable
internal fun StepPlace(
    widthInput: String,
    heightInput: String,
    req: AutoSetupRequest,
    onParcel: (String, String) -> Unit,
    areaButton: @Composable () -> Unit,
    onChange: (AutoSetupRequest) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.required_area_hint), style = MaterialTheme.typography.bodySmall)
        areaButton()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = widthInput,
                onValueChange = { onParcel(it, heightInput) },
                singleLine = true,
                isError = parsePositive(widthInput) == null,
                supportingText = if (parsePositive(widthInput) == null) ({ Text(stringResource(Res.string.invalid_number)) }) else null,
                label = { Text(stringResource(Res.string.width_m)) },
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = heightInput,
                onValueChange = { onParcel(widthInput, it) },
                singleLine = true,
                isError = parsePositive(heightInput) == null,
                supportingText = if (parsePositive(heightInput) == null) ({ Text(stringResource(Res.string.invalid_number)) }) else null,
                label = { Text(stringResource(Res.string.height_m)) },
                modifier = Modifier.weight(1f),
            )
        }
        ChipRow(Res.string.auto_setup_visitor_side, sideLabels.map { (v, l) -> v to stringResource(l) }, req.visitorSide) {
            onChange(req.copy(visitorSide = it, clusterPins = emptyList(), freeAreas = req.freeAreas.map { a -> a.copy(position = null) }))
        }
    }
}

@Composable
internal fun StepSailsAndAreas(
    req: AutoSetupRequest,
    presets: List<TentPreset>,
    onChange: (AutoSetupRequest) -> Unit,
) {
    Column(modifier = Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.auto_setup_sails), style = MaterialTheme.typography.titleSmall)
        presets.filter(GeometryEngine::isSunSailPreset).forEach { p ->
            CountRow(presetDisplayName(p), req.sailPresetIds.count { it == p.id }) { add ->
                // Pins belong to rings by index; a different sail count reshuffles the rings.
                val sails = if (add) req.sailPresetIds + p.id else req.sailPresetIds.withoutLast(p.id)
                onChange(req.copy(sailPresetIds = sails, clusterPins = emptyList()))
            }
        }
        SwitchRow(
            stringResource(Res.string.auto_setup_join_sails),
            req.joinSails,
        ) { onChange(req.copy(joinSails = it, clusterPins = emptyList())) }
        HorizontalDivider()
        Text(stringResource(Res.string.free_areas), style = MaterialTheme.typography.titleSmall)
        req.freeAreas.forEachIndexed { i, area ->
            AreaRow(area, onChange = { onChange(req.copy(freeAreas = req.freeAreas.replaced(i, it))) }) {
                onChange(req.copy(freeAreas = req.freeAreas.removedAt(i)))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            areaLabels.forEach { (kind, res) ->
                val label = stringResource(res)
                FilledTonalButton(onClick = { onChange(req.copy(freeAreas = req.freeAreas + newArea(kind, label))) }) { Text("+ $label") }
            }
        }
    }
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

@Composable
internal fun StepTents(
    req: AutoSetupRequest,
    presets: List<TentPreset>,
    presetsById: Map<String, TentPreset>,
    onChange: (AutoSetupRequest) -> Unit,
) {
    Column(modifier = Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val ids = req.tentPresetIds
        val rings = req.tentRings.take(ids.size) + List((ids.size - req.tentRings.size).coerceAtLeast(0)) { null }
        presets.filterNot(GeometryEngine::isSunSailPreset).forEach { p ->
            CountRow(presetDisplayName(p), ids.count { it == p.id }) { add ->
                if (add) {
                    // New tents slot in by size, so the default order is biggest first.
                    val at = ids.indexOfFirst { (presetsById[it]?.area() ?: 0f) < p.area() }.let { if (it < 0) ids.size else it }
                    onChange(req.copy(tentPresetIds = ids.inserted(at, p.id), tentRings = rings.inserted(at, null)))
                } else {
                    val at = ids.lastIndexOf(p.id)
                    if (at >= 0) onChange(req.copy(tentPresetIds = ids.removedAt(at), tentRings = rings.removedAt(at)))
                }
            }
        }
        if (ids.isEmpty()) return
        HorizontalDivider()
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

@Composable
internal fun StepArrange(
    req: AutoSetupRequest,
    areaButton: @Composable () -> Unit,
    suggestions: @Composable () -> Unit,
    onChange: (AutoSetupRequest) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        areaButton()
        suggestions()
        ChipRow(
            Res.string.auto_setup_shape,
            shapeLabels.map { (v, l) ->
                v to stringResource(l)
            },
            req.shape,
        ) { onChange(req.copy(shape = it)) }
        val cloth = stringResource(Res.string.walkway_cloth)
        ChipRow(Res.string.walkway, walkways.map { it to if (it == 0f) cloth else "${fmt(it)} m" }, req.spacing.tentToTent) {
            onChange(req.copy(spacing = req.spacing.copy(tentToTent = it)))
        }
        Text(
            stringResource(Res.string.walkway_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SpacingEditor(req.spacing, { onChange(req.copy(spacing = it)) }, withTentToTent = false)
        SwitchRow(stringResource(Res.string.optimize_layout), req.optimize) { onChange(req.copy(optimize = it)) }
        SwitchRow(stringResource(Res.string.auto_setup_replace), req.replaceExisting) { onChange(req.copy(replaceExisting = it)) }
        Text(
            stringResource(Res.string.replace_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(Res.string.drag_preview_hint), style = MaterialTheme.typography.bodySmall)
        FilledTonalButton(
            onClick = { onChange(req.copy(clusterPins = emptyList(), freeAreas = req.freeAreas.map { it.copy(position = null) })) },
        ) {
            Text(stringResource(Res.string.reset_positions))
        }
    }
}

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
private fun SwitchRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange, colors = appSwitchColors())
    }
}

/** Name, count and -/+ buttons; [onStep] gets true for +. */
@Composable
private fun CountRow(
    name: String,
    count: Int,
    onStep: (Boolean) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
        FilledTonalIconButton(onClick = { onStep(false) }, enabled = count > 0, modifier = Modifier.size(44.dp)) { Text("−") }
        Text("$count", modifier = Modifier.width(32.dp), textAlign = TextAlign.Center)
        FilledTonalIconButton(onClick = { onStep(true) }, modifier = Modifier.size(44.dp)) { Text("+") }
    }
}

/** Metres for parcel and area sizes: above 0 and at most [Parcel.MAX_METERS]. */
internal fun parsePositive(text: String) = text.replace(',', '.').toFloatOrNull()?.takeIf { it > 0f && it <= Parcel.MAX_METERS }

internal fun fmt(v: Float): String = ((v * 10).roundToInt() / 10f).toString()

internal fun <T> List<T>.replaced(
    i: Int,
    value: T,
) = toMutableList().also { it[i] = value }

private fun <T> List<T>.inserted(
    i: Int,
    value: T,
) = toMutableList().also { it.add(i, value) }

private fun <T> List<T>.removedAt(i: Int) = toMutableList().also { it.removeAt(i) }

private fun <T> List<T>.withoutLast(value: T) = lastIndexOf(value).let { if (it < 0) this else removedAt(it) }

private fun <T> List<T>.swapped(
    i: Int,
    j: Int,
) = toMutableList().also {
    val t = it[i]
    it[i] = it[j]
    it[j] = t
}

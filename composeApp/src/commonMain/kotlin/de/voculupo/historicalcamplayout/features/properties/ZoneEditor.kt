package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.ZoneOps
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.area_custom
import lagerplaner.composeapp.generated.resources.area_name
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.ic_delete
import lagerplaner.composeapp.generated.resources.outline_free
import lagerplaner.composeapp.generated.resources.outline_rectangle
import lagerplaner.composeapp.generated.resources.tool_block_zone
import lagerplaner.composeapp.generated.resources.zone_edit_hint
import lagerplaner.composeapp.generated.resources.zone_move_hint
import lagerplaner.composeapp.generated.resources.zone_name_placeholder
import lagerplaner.composeapp.generated.resources.zone_shape_hint
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The selected no-go zone or free area: name, size and delete; it is moved and resized on the plan itself. */
@Composable
internal fun ZoneEditor(
    zone: BlockZone,
    viewModel: PlannerViewModel,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val box = Polygons.boundsOf(zone.points)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(if (zone.isNoGo) Res.string.tool_block_zone else Res.string.area_custom),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    "${"%.1f".format(box.width)} × ${"%.1f".format(box.height)} m",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FilledTonalIconButton(
                onClick = onDelete,
                colors =
                    IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
            ) { Icon(painterResource(Res.drawable.ic_delete), stringResource(Res.string.delete)) }
        }
        if (!zone.isAuto) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(null to Res.string.tool_block_zone, FreeAreaKind.CUSTOM to Res.string.area_custom).forEach { (kind, label) ->
                    FilterChip(
                        selected = zone.kind == kind,
                        onClick = {
                            viewModel.editSelectedZone { it.copy(kind = kind) }
                            viewModel.commitHistory()
                        },
                        label = { Text(stringResource(label)) },
                        shape = CircleShape,
                    )
                }
            }
        }
        if (zone.kind != FreeAreaKind.FIRE) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(false to Res.string.outline_rectangle, true to Res.string.outline_free).forEach { (free, label) ->
                    FilterChip(
                        selected = zone.freeForm == free,
                        onClick = {
                            viewModel.editSelectedZone { ZoneOps.withFreeForm(it, free) }
                            viewModel.commitHistory()
                        },
                        label = { Text(stringResource(label)) },
                        shape = CircleShape,
                    )
                }
            }
        }
        OutlinedTextField(
            value = zone.label,
            onValueChange = { name -> viewModel.editSelectedZone { it.copy(label = name.take(60)) } },
            singleLine = true,
            label = { Text(stringResource(Res.string.area_name)) },
            placeholder = { Text(stringResource(Res.string.zone_name_placeholder)) },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(
                when {
                    zone.freeForm -> Res.string.zone_shape_hint
                    ZoneOps.corners(zone).isEmpty() -> Res.string.zone_move_hint
                    else -> Res.string.zone_edit_hint
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

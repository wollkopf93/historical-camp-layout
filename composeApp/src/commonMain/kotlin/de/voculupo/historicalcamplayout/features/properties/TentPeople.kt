package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.nightShort
import de.voculupo.historicalcamplayout.nightsText
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_close
import lagerplaner.composeapp.generated.resources.people_of
import lagerplaner.composeapp.generated.resources.tent_homeless
import lagerplaner.composeapp.generated.resources.tent_no_sleepers
import lagerplaner.composeapp.generated.resources.tent_places
import lagerplaner.composeapp.generated.resources.tent_sleepers
import lagerplaner.composeapp.generated.resources.tent_take_out
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** How many can sleep in the tent, how full it is each night, and who sleeps there. */
@Composable
internal fun ColumnScope.TentPeople(
    asset: PlacedAsset,
    preset: TentPreset,
    camp: PlannerProject,
    campers: Campers,
) {
    val places = CampPeople.placesIn(asset, preset)
    val sleepers = CampPeople.sleepers(camp, asset.id)
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val name = stringResource(Res.string.tent_places)
                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Stepper(name, places, onStep = { more -> campers.setPlaces(asset.id, if (more) places + 1 else places - 1) })
            }
            // A bar per night is only readable while there are few.
            val nights = CampPeople.nightCount(camp)
            if (sleepers.isNotEmpty() && nights <= MAX_BARS) NightBars(asset, camp, nights, places)
        }
    }
    Text(stringResource(Res.string.tent_sleepers), style = MaterialTheme.typography.titleSmall)
    if (sleepers.isEmpty()) {
        Text(
            stringResource(Res.string.tent_no_sleepers),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    } else {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column {
                sleepers.forEachIndexed { i, camper ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(modifier = Modifier.heightIn(min = 48.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            camper.name,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (CampPeople.hasNights(camp)) {
                            Text(
                                nightsText(camp, CampPeople.nightsOf(camper, camp).filter { camper.tentOn(it) == asset.id }),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { campers.leaveTent(camper.id, asset.id) }) {
                            Icon(
                                painterResource(Res.drawable.ic_close),
                                stringResource(Res.string.tent_take_out, camper.name),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
    val homeless = CampPeople.homeless(camp).filter { it !in sleepers }
    if (homeless.isNotEmpty()) {
        Text(
            stringResource(Res.string.tent_homeless),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            homeless.forEach { camper ->
                AssistChip(
                    onClick = { campers.moveInto(camper.id, asset.id) },
                    label = { Text(camper.name) },
                    leadingIcon = { Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(18.dp)) },
                )
            }
        }
    }
}

private const val MAX_BARS = 4

@Composable
private fun NightBars(
    asset: PlacedAsset,
    camp: PlannerProject,
    nights: Int,
    places: Int,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(nights) { night ->
            val count = CampPeople.sleepers(camp, asset.id, night).size
            val color = if (count > places) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    val style = MaterialTheme.typography.labelMedium
                    if (CampPeople.hasNights(camp)) Text(nightShort(camp, night), style = style)
                    Text(stringResource(Res.string.people_of, count, places), style = style, color = color, maxLines = 1)
                }
                LinearProgressIndicator(
                    progress = { if (places == 0) 1f else (count / places.toFloat()).coerceAtMost(1f) },
                    color = color,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.NightView
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.nightTitle
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.calendar_people
import lagerplaner.composeapp.generated.resources.calendar_people_one
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.ic_close
import lagerplaner.composeapp.generated.resources.ic_moon
import lagerplaner.composeapp.generated.resources.night
import lagerplaner.composeapp.generated.resources.night_homeless
import lagerplaner.composeapp.generated.resources.night_pick
import lagerplaner.composeapp.generated.resources.night_summary_all
import lagerplaner.composeapp.generated.resources.night_tents
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Phones: which night the plan shows, and what it looks like in short. */
@Composable
internal fun NightCard(
    state: PlannerUiState,
    view: NightView,
    onPick: (NightView?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val camp = state.project
    val dated = CampPeople.hasNights(camp)
    FloatingSurface(modifier = modifier.widthIn(max = 480.dp).fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (dated) NightChoice(camp, view.night, { onPick(NightView(it)) }, Modifier.fillMaxWidth())
            Row(modifier = Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(Res.drawable.ic_moon),
                    null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(end = 12.dp).size(20.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    val night = view.night
                    val title =
                        when {
                            night != null -> nightTitle(camp, night)
                            dated -> stringResource(Res.string.night_summary_all, CampPeople.coming(camp).size, CampPeople.nightCount(camp))
                            else -> peopleCount(CampPeople.coming(camp).size)
                        }
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (night == null && dated) stringResource(Res.string.night_pick) else nightSummary(state, night),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { onPick(null) }) { Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.close)) }
            }
        }
    }
}

/** Desktop: the same choice as one pill in the bar at the bottom. */
@Composable
internal fun NightPill(
    state: PlannerUiState,
    view: NightView,
    onPick: (NightView) -> Unit,
) {
    FloatingSurface {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.night),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp),
            )
            NightChoice(state.project, view.night, { onPick(NightView(it)) }, counts = false)
        }
    }
}

/** "8 Leute, 4 Zelte belegt, 2 leer, 1 ohne Zelt". */
@Composable
private fun nightSummary(
    state: PlannerUiState,
    night: Int?,
): String {
    val camp = state.project
    val tents = CampPeople.tents(camp, state.presets)
    val used = tents.count { (_, asset, _) -> CampPeople.sleepers(camp, asset.id, night).isNotEmpty() }
    val text = stringResource(Res.string.night_tents, CampPeople.comingOn(camp, night).size, used, tents.size - used)
    val homeless = CampPeople.homeless(camp, night).size
    return if (homeless == 0) text else stringResource(Res.string.night_homeless, text, homeless)
}

/** "8 Leute". */
@Composable
internal fun peopleCount(count: Int): String =
    if (count == 1) stringResource(Res.string.calendar_people_one) else stringResource(Res.string.calendar_people, count)

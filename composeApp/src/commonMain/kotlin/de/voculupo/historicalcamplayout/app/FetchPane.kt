package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.listedNames
import de.voculupo.historicalcamplayout.ownTentName
import de.voculupo.historicalcamplayout.rememberPresetNames
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.done
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.people_fetch_crew
import lagerplaner.composeapp.generated.resources.people_fetch_guests
import lagerplaner.composeapp.generated.resources.people_fetch_label
import lagerplaner.composeapp.generated.resources.people_fetch_nobody
import lagerplaner.composeapp.generated.resources.people_fetch_text
import lagerplaner.composeapp.generated.resources.people_fetch_title
import lagerplaner.composeapp.generated.resources.people_fetch_together
import lagerplaner.composeapp.generated.resources.people_new
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Everybody who does not come yet; one tap brings a family, a member of the group or an earlier guest along. */
@Composable
internal fun FetchPane(
    state: PlannerUiState,
    campers: Campers,
    onDone: () -> Unit,
) {
    val camp = state.project
    val presetNames = rememberPresetNames(state.presets)
    val here = CampPeople.coming(camp).map { it.id }.toSet()
    val families = state.ownTents.filter { tent -> tent.owners.size > 1 && tent.owners.none { it.id in here } }
    val crew = state.crew.filter { it.id !in here }
    val members = state.crew.map { it.id }.toSet()
    val guests =
        remember(state.camps, state.crew, state.ownTents, camp) {
            val before = CampPeople.guests(state.camps.filter { it.id != camp.id }, state.crew).map { (guest, _) -> guest }
            (camp.campers + before)
                .map { CrewMember(it.id, it.name, it.child) }
                .plus(state.ownTents.flatMap { it.owners })
                .distinctBy { it.id }
                .filter { it.id !in members }
        }.filter { it.id !in here }
    var adding by rememberSaveable { mutableStateOf(false) }

    @Composable
    fun tentOf(person: CrewMember) =
        state.ownTents
            .firstOrNull { it.belongsTo(person.id) }
            ?.let { ownTentName(it, presetNames) }
            .orEmpty()
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.people_fetch_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDone) { Text(stringResource(Res.string.done)) }
        }
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val nobody = families.isEmpty() && crew.isEmpty() && guests.isEmpty()
            Text(
                stringResource(if (nobody) Res.string.people_fetch_nobody else Res.string.people_fetch_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            FetchGroup(stringResource(Res.string.people_fetch_together), families) { tent ->
                val people = listedNames(tent.owners.map { it.name })
                FetchRow(ownTentName(tent, presetNames), people) { campers.come(tent.owners) }
            }
            FetchGroup(stringResource(Res.string.people_fetch_crew), crew) { person ->
                FetchRow(person.name, tentOf(person), person.child) { campers.come(listOf(person)) }
            }
            FetchGroup(stringResource(Res.string.people_fetch_guests), guests) { person ->
                FetchRow(person.name, tentOf(person), person.child) { campers.come(listOf(person)) }
            }
        }
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).heightIn(min = 48.dp)) {
            Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(20.dp))
            Text(stringResource(Res.string.people_new), modifier = Modifier.padding(start = 8.dp))
        }
    }
    if (adding) {
        AddPersonDialog(
            asGuest = state.crew.isNotEmpty(),
            onConfirm = { name, guest, child ->
                adding = false
                campers.add(name, guest, child)
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun <T> ColumnScope.FetchGroup(
    title: String,
    entries: List<T>,
    row: @Composable (T) -> Unit,
) {
    if (entries.isEmpty()) return
    SmallHeading(title, entries.size.toString())
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            entries.forEachIndexed { i, entry ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(entry)
            }
        }
    }
}

@Composable
private fun FetchRow(
    name: String,
    detail: String,
    child: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(Res.string.people_fetch_label, name), role = Role.Button, onClick = onClick)
                .heightIn(min = 52.dp)
                .padding(start = 16.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (child) ChildBadge()
            }
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(painterResource(Res.drawable.ic_add), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

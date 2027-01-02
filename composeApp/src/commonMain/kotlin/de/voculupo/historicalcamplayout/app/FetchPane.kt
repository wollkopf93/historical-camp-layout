package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.listedNames
import de.voculupo.historicalcamplayout.ownTentName
import de.voculupo.historicalcamplayout.rememberPresetNames
import kotlinx.coroutines.flow.map
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.people_fetch_single
import lagerplaner.composeapp.generated.resources.people_fetch_title
import lagerplaner.composeapp.generated.resources.people_fetch_together
import lagerplaner.composeapp.generated.resources.people_guest
import lagerplaner.composeapp.generated.resources.people_just_added
import lagerplaner.composeapp.generated.resources.person_crew_text
import lagerplaner.composeapp.generated.resources.person_guest_text
import org.jetbrains.compose.resources.stringResource

/** Brings people along: somebody new by name, or with one tap a family, a member of the group or an earlier guest. */
@Composable
internal fun FetchPane(
    state: PlannerUiState,
    campers: Campers,
    onPick: (personId: String) -> Unit,
    onDone: () -> Unit,
) {
    val camp = state.project
    val presetNames = rememberPresetNames(state.presets)
    val coming = CampPeople.coming(camp)
    val here = coming.map { it.id }.toSet()
    val families = state.ownTents.filter { tent -> tent.owners.size > 1 && tent.owners.none { it.id in here } }
    val members = state.crew.map { it.id }.toSet()
    val others =
        remember(state.camps, state.crew, state.ownTents, camp) {
            val before = CampPeople.guests(state.camps.filter { it.id != camp.id }, state.crew).map { (guest, _) -> guest }
            val guests = (camp.campers + before).map { CrewMember(it.id, it.name, it.child) } + state.ownTents.flatMap { it.owners }
            (state.crew + guests).distinctBy { it.id }.filter { it.id !in here }
        }
    var guest by rememberSaveable { mutableStateOf(state.crew.isNotEmpty()) }
    var addedIds by rememberSaveable { mutableStateOf(listOf<String>()) }

    fun come(people: List<CrewMember>) {
        campers.come(people)
        addedIds = addedIds + people.map { it.id }
    }

    @Composable
    fun about(person: CrewMember): String {
        val tent = state.ownTents.firstOrNull { it.belongsTo(person.id) }?.let { ownTentName(it, presetNames) }
        val known = if (person.id in members) null else stringResource(Res.string.people_guest)
        return listOfNotNull(known, tent).joinToString(" · ")
    }
    Column {
        PageTitle(stringResource(Res.string.people_fetch_title), onDone)
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NewPersonCard(
                onAdd = { name, child ->
                    campers.add(name, guest, child)?.let { addedIds = addedIds + it }
                    true
                },
            ) {
                TogglePill(stringResource(Res.string.people_guest), guest, onChange = { guest = it })
            }
            Text(
                stringResource(if (guest) Res.string.person_guest_text else Res.string.person_crew_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            val added = addedIds.distinct().mapNotNull { id -> coming.firstOrNull { it.id == id } }
            if (added.isNotEmpty()) {
                SmallHeading(stringResource(Res.string.people_just_added))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    added.forEach { PersonChip(it.name, it.child, selected = false) { onPick(it.id) } }
                }
            }
            FetchGroup(stringResource(Res.string.people_fetch_together), families) { tent ->
                val name = ownTentName(tent, presetNames)
                val names = listedNames(tent.owners.map { it.name })
                FetchRow(name, if (names == name) presetNames[tent.presetId].orEmpty() else names) { come(tent.owners) }
            }
            FetchGroup(stringResource(Res.string.people_fetch_single), others) { person ->
                FetchRow(person.name, about(person), person.child) { come(listOf(person)) }
            }
        }
    }
}

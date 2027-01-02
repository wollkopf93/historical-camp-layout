package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.Camper
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.listedNames
import de.voculupo.historicalcamplayout.ownTentName
import de.voculupo.historicalcamplayout.platform.PlatformBackHandler
import de.voculupo.historicalcamplayout.rememberPresetNames
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.crew_add_title
import lagerplaner.composeapp.generated.resources.crew_admit
import lagerplaner.composeapp.generated.resources.crew_camps
import lagerplaner.composeapp.generated.resources.crew_camps_one
import lagerplaner.composeapp.generated.resources.crew_empty
import lagerplaner.composeapp.generated.resources.crew_guests
import lagerplaner.composeapp.generated.resources.crew_join_planned
import lagerplaner.composeapp.generated.resources.crew_join_planned_text
import lagerplaner.composeapp.generated.resources.crew_no_camps
import lagerplaner.composeapp.generated.resources.crew_no_own_tent
import lagerplaner.composeapp.generated.resources.crew_out
import lagerplaner.composeapp.generated.resources.crew_tap_other_tent
import lagerplaner.composeapp.generated.resources.people_just_added
import lagerplaner.composeapp.generated.resources.people_move_label
import lagerplaner.composeapp.generated.resources.person_child
import lagerplaner.composeapp.generated.resources.tent_add
import lagerplaner.composeapp.generated.resources.tent_belongs_group
import lagerplaner.composeapp.generated.resources.tent_belongs_to
import lagerplaner.composeapp.generated.resources.tent_delete
import lagerplaner.composeapp.generated.resources.tent_delete_text
import lagerplaner.composeapp.generated.resources.tent_fresh_own
import lagerplaner.composeapp.generated.resources.tent_ours_empty
import lagerplaner.composeapp.generated.resources.tent_own_title
import lagerplaner.composeapp.generated.resources.tent_type
import lagerplaner.composeapp.generated.resources.tent_types_all
import org.jetbrains.compose.resources.stringResource

/**
 * The fixed group, whose people every new camp starts with, its tents and the guests there have been. It works like the
 * people of a camp: a tap on a name or a tent edits it. The [page] is the caller's, which may have a title to hide.
 */
@Composable
internal fun CrewPane(
    crew: List<CrewMember>,
    tents: List<OwnTent>,
    presets: List<TentPreset>,
    camps: List<PlannerProject>,
    campers: Campers,
    today: LocalDate,
    page: PeoplePage?,
    onPage: (PeoplePage?) -> Unit,
    modifier: Modifier = Modifier,
    /** The one the camps are counted in. */
    year: Int = today.year,
) {
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    PlatformBackHandler(enabled = page != null || selectedId != null) {
        if (page == null) selectedId = null else onPage(page.before)
    }
    AnimatedContent(
        page,
        modifier = modifier,
        transitionSpec = { Motion.step(forward = (targetState?.depth ?: 0) > (initialState?.depth ?: 0)) },
    ) { shown ->
        when (shown) {
            null -> {
                CrewList(
                    crew,
                    tents,
                    presets,
                    camps,
                    campers,
                    year,
                    selectedId,
                    onSelect = { selectedId = it },
                    onPage = {
                        selectedId = null
                        onPage(it)
                    },
                )
            }

            PeoplePage.NewPerson -> {
                val planned = remember(camps, today) { camps.filter { it.isPlanned(today) }.map { it.id }.toSet() }
                NewMembers(
                    crew,
                    planned,
                    campers,
                    onPick = {
                        selectedId = it
                        onPage(null)
                    },
                    onDone = { onPage(null) },
                )
            }

            PeoplePage.NewTent -> {
                TentTypePage(
                    stringResource(Res.string.tent_add),
                    stringResource(Res.string.tent_types_all),
                    presets,
                    onPick = { presetId ->
                        val tent = campers.newTent(presetId)
                        campers.saveTent(tent)
                        onPage(PeoplePage.Tent(tent.id, fresh = true))
                    },
                    onBack = { onPage(null) },
                )
            }

            is PeoplePage.Tent -> {
                OwnTentPage(shown, tents, presets, crew, campers, onPage)
            }

            is PeoplePage.TentType -> {
                TentTypePage(
                    stringResource(Res.string.tent_type),
                    stringResource(Res.string.tent_types_all),
                    presets,
                    onPick = { presetId ->
                        tents.firstOrNull { it.id == shown.tentId }?.let { campers.changeOwnType(it, presetId) }
                        onPage(shown.before)
                    },
                    onBack = { onPage(shown.before) },
                )
            }
        }
    }
}

/** Not over yet, so new people of the group may still come along. */
private fun PlannerProject.isPlanned(today: LocalDate) = !template && lastDay.let { it == null || it >= today }

@Composable
private fun CrewList(
    crew: List<CrewMember>,
    tents: List<OwnTent>,
    presets: List<TentPreset>,
    camps: List<PlannerProject>,
    campers: Campers,
    year: Int,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onPage: (PeoplePage) -> Unit,
) {
    val presetNames = rememberPresetNames(presets)
    val guests = remember(camps, crew) { CampPeople.guests(camps, crew) }
    val member = crew.firstOrNull { it.id == selectedId }
    val guest = guests.firstOrNull { (guest, _) -> guest.id == selectedId }
    val pick = { id: String -> onSelect(id.takeIf { it != selectedId }) }
    Column {
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (crew.isEmpty()) CrewText(stringResource(Res.string.crew_empty))
            if (tents.isEmpty()) CrewText(stringResource(Res.string.tent_ours_empty))
            val without = crew.filter { person -> tents.none { it.belongsTo(person.id) } }
            if (without.isNotEmpty()) {
                TentCard(stringResource(Res.string.crew_no_own_tent), "", without.size.toString(), people = without.size) {
                    without.forEach { PersonChip(it.name, it.child, it.id == selectedId) { pick(it.id) } }
                }
            }
            tents.forEach { tent ->
                val name = ownTentName(tent, presetNames)
                val moves = member != null && !tent.belongsTo(member.id)
                key(tent.id) {
                    TentCard(
                        name,
                        presetNames[tent.presetId].orEmpty().takeIf { it != name }.orEmpty(),
                        "",
                        people = tent.owners.size,
                        target = if (moves) stringResource(Res.string.people_move_label, member.name, name) else null,
                        onClick = { if (moves) campers.giveTent(member, tent.id) else onPage(PeoplePage.Tent(tent.id)) },
                    ) {
                        tent.owners.forEach { PersonChip(it.name, it.child, it.id == selectedId) { pick(it.id) } }
                    }
                }
            }
            if (guests.isNotEmpty()) {
                TentCard(
                    stringResource(Res.string.crew_guests),
                    "",
                    guests.size.toString(),
                    people = guests.size,
                ) {
                    guests.forEach { (guest, _) -> PersonChip(guest.name, guest.child, guest.id == selectedId) { pick(guest.id) } }
                }
            }
        }
        when {
            member != null -> {
                val count = CampPeople.campsOf(member.id, camps).count { it.startDate?.year == year }
                MemberBar(member, crew, campers, campCount(count, year), tents.isNotEmpty(), onClose = { onSelect(null) })
            }

            guest != null -> {
                GuestBar(guest.first, guest.second, campers, onClose = { onSelect(null) })
            }

            else -> {
                AddButtons(onPage)
            }
        }
    }
}

@Composable
private fun CrewText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** Somebody of the group; the tents above become theirs at a tap. */
@Composable
private fun MemberBar(
    member: CrewMember,
    crew: List<CrewMember>,
    campers: Campers,
    camps: String,
    hasTents: Boolean,
    onClose: () -> Unit,
) {
    var typed by rememberSaveable(member.id) { mutableStateOf(member.name) }
    var dismissing by rememberSaveable(member.id) { mutableStateOf(false) }
    val taken = crew.any { it.id != member.id && it.name.equals(typed.trim(), ignoreCase = true) }
    // All camps get the new name once the bar is left.
    val save by rememberUpdatedState {
        if (!taken && typed.isNotBlank() && typed.trim() != member.name) campers.changeMember(member.id, typed, member.child)
    }
    DisposableEffect(member.id) { onDispose { save() } }
    PersonBar(typed, onName = { typed = it }, onClose, nameTaken = taken) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TogglePill(stringResource(Res.string.person_child), member.child, onChange = { campers.setChild(member.id, it) })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { dismissing = true }) { Text(stringResource(Res.string.crew_out)) }
        }
        val hint = if (hasTents) stringResource(Res.string.crew_tap_other_tent) else null
        BarText(listOfNotNull(camps, hint).joinToString(". "))
    }
    if (dismissing) {
        DismissDialog(
            member.name,
            onConfirm = {
                dismissing = false
                campers.dismiss(member.id)
                onClose()
            },
            onDismiss = { dismissing = false },
        )
    }
}

/** Somebody who was there as a guest and can join the group. */
@Composable
private fun GuestBar(
    guest: Camper,
    visits: List<PlannerProject>,
    campers: Campers,
    onClose: () -> Unit,
) {
    var typed by rememberSaveable(guest.id) { mutableStateOf(guest.name) }
    val save by rememberUpdatedState {
        if (typed.isNotBlank() && typed.trim() != guest.name) campers.changeMember(guest.id, typed, guest.child)
    }
    DisposableEffect(guest.id) { onDispose { save() } }
    PersonBar(typed, onName = { typed = it }, onClose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TogglePill(stringResource(Res.string.person_child), guest.child, onChange = { campers.setChild(guest.id, it) })
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { campers.admit(guest.id, guest.name, guest.child) }) { Text(stringResource(Res.string.crew_admit)) }
        }
        BarText(visits.joinToString(", ") { it.name })
    }
}

@Composable
private fun BarText(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

/** Enters new people of the group, on request at the camps that are [planned] too. */
@Composable
private fun NewMembers(
    crew: List<CrewMember>,
    planned: Set<String>,
    campers: Campers,
    onPick: (personId: String) -> Unit,
    onDone: () -> Unit,
) {
    var join by rememberSaveable { mutableStateOf(true) }
    var addedNames by rememberSaveable { mutableStateOf(listOf<String>()) }
    Column {
        PageTitle(stringResource(Res.string.crew_add_title), onDone)
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NewPersonCard(
                onAdd = { name, child ->
                    campers.addMember(name, child, if (join) planned else emptySet()).also { if (it) addedNames = addedNames + name.trim() }
                },
            )
            if (planned.isNotEmpty()) {
                Box(modifier = Modifier.padding(horizontal = 4.dp)) {
                    SwitchRow(
                        stringResource(Res.string.crew_join_planned),
                        stringResource(Res.string.crew_join_planned_text),
                        join,
                        onChange = { join = it },
                    )
                }
            }
            val added = crew.filter { person -> addedNames.any { it.equals(person.name, ignoreCase = true) } }
            if (added.isNotEmpty()) {
                SmallHeading(stringResource(Res.string.people_just_added))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    added.forEach { PersonChip(it.name, it.child, selected = false) { onPick(it.id) } }
                }
            }
        }
    }
}

/** One of the group's tents, as it is for every camp. */
@Composable
private fun OwnTentPage(
    page: PeoplePage.Tent,
    tents: List<OwnTent>,
    presets: List<TentPreset>,
    crew: List<CrewMember>,
    campers: Campers,
    onPage: (PeoplePage?) -> Unit,
) {
    val tent = tents.firstOrNull { it.id == page.id }
    val preset = presets.firstOrNull { it.id == tent?.presetId }
    if (tent == null || preset == null) {
        val leave by rememberUpdatedState(onPage)
        LaunchedEffect(Unit) { leave(null) }
        return
    }
    val presetNames = rememberPresetNames(presets)
    var typed by rememberSaveable(tent.id) { mutableStateOf(tent.name) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    // All camps get the new name once the page is left.
    val save by rememberUpdatedState { if (typed.trim() != tent.name) campers.saveTent(tent.copy(name = typed)) }
    DisposableEffect(tent.id) { onDispose { if (!deleting) save() } }
    TentPage(
        TentFacts(
            tent.id,
            ownTentName(tent.copy(name = typed), presetNames),
            typed,
            ownTentName(tent.copy(name = ""), presetNames),
            preset,
            presetNames[preset.id].orEmpty(),
            tent.color,
            tent.stripes,
            CampPeople.placesIn(tent.sleeps, preset),
        ),
        hint = if (page.fresh) stringResource(Res.string.tent_fresh_own) else null,
        onName = { typed = it },
        onPlaces = { campers.saveTent(tent.copy(sleeps = it.coerceIn(CampPeople.PLACES))) },
        onType = { onPage(PeoplePage.TentType(tent.id)) },
        onBack = { onPage(null) },
        people = {
            PeoplePicker(
                stringResource(Res.string.tent_own_title),
                (tent.owners + crew).distinctBy { it.id },
                tent.owners.map { it.id }.toSet(),
                onPick = { person, owns -> campers.saveTent(tent.withOwner(person, owns)) },
                startOpen = page.fresh,
            )
        },
    ) {
        Spacer(Modifier)
        TextButton(onClick = { deleting = true }) {
            Text(stringResource(Res.string.tent_delete), color = MaterialTheme.colorScheme.error)
        }
    }
    if (deleting) {
        DangerDialog(
            title = stringResource(Res.string.tent_delete),
            text = stringResource(Res.string.tent_delete_text),
            confirm = stringResource(Res.string.tent_delete),
            onConfirm = {
                onPage(null)
                campers.removeTent(tent.id)
            },
            onDismiss = { deleting = false },
        )
    }
}

/** "Sachsenzelt 2×4, gehört Hannes". */
@Composable
internal fun ownerText(
    tent: OwnTent,
    presetNames: Map<String, String>,
): String {
    val type = presetNames[tent.presetId].orEmpty()
    return if (tent.owners.isEmpty()) {
        stringResource(Res.string.tent_belongs_group, type)
    } else {
        stringResource(Res.string.tent_belongs_to, type, listedNames(tent.owners.map { it.name }))
    }
}

/** "5 Lager 2027". */
@Composable
private fun campCount(
    count: Int,
    year: Int,
) = when (count) {
    0 -> stringResource(Res.string.crew_no_camps, year)
    1 -> stringResource(Res.string.crew_camps_one, year)
    else -> stringResource(Res.string.crew_camps, count, year)
}

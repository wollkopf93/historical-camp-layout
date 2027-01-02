package de.voculupo.historicalcamplayout.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.Camper
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.OwnTents
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.inventory.PresetPreviewIcon
import de.voculupo.historicalcamplayout.features.planner.state.Campers
import de.voculupo.historicalcamplayout.hasDefaultLabel
import de.voculupo.historicalcamplayout.headsText
import de.voculupo.historicalcamplayout.nightBetween
import de.voculupo.historicalcamplayout.nightShort
import de.voculupo.historicalcamplayout.nightsText
import de.voculupo.historicalcamplayout.ownTentName
import de.voculupo.historicalcamplayout.platform.PlatformBackHandler
import de.voculupo.historicalcamplayout.presetDisplayName
import de.voculupo.historicalcamplayout.rememberAssetNames
import de.voculupo.historicalcamplayout.rememberHiddenTypes
import de.voculupo.historicalcamplayout.rememberPresetNames
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.crew_tap_other_tent
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_map
import lagerplaner.composeapp.generated.resources.leave_home
import lagerplaner.composeapp.generated.resources.leave_lend
import lagerplaner.composeapp.generated.resources.leave_text
import lagerplaner.composeapp.generated.resources.leave_title
import lagerplaner.composeapp.generated.resources.people
import lagerplaner.composeapp.generated.resources.people_add_crew
import lagerplaner.composeapp.generated.resources.people_all
import lagerplaner.composeapp.generated.resources.people_edit_crew
import lagerplaner.composeapp.generated.resources.people_empty
import lagerplaner.composeapp.generated.resources.people_for_all_nights
import lagerplaner.composeapp.generated.resources.people_for_one_night
import lagerplaner.composeapp.generated.resources.people_guest
import lagerplaner.composeapp.generated.resources.people_move_label
import lagerplaner.composeapp.generated.resources.people_no_tent
import lagerplaner.composeapp.generated.resources.people_not_coming
import lagerplaner.composeapp.generated.resources.people_of
import lagerplaner.composeapp.generated.resources.people_on_plan
import lagerplaner.composeapp.generated.resources.people_tap_other_tent
import lagerplaner.composeapp.generated.resources.people_tap_tent
import lagerplaner.composeapp.generated.resources.people_tents_missing
import lagerplaner.composeapp.generated.resources.people_tents_put_up
import lagerplaner.composeapp.generated.resources.person_child
import lagerplaner.composeapp.generated.resources.person_night_label
import lagerplaner.composeapp.generated.resources.tent_add
import lagerplaner.composeapp.generated.resources.tent_fresh
import lagerplaner.composeapp.generated.resources.tent_lent
import lagerplaner.composeapp.generated.resources.tent_ours_missing
import lagerplaner.composeapp.generated.resources.tent_own_add
import lagerplaner.composeapp.generated.resources.tent_own_title
import lagerplaner.composeapp.generated.resources.tent_sleepers
import lagerplaner.composeapp.generated.resources.tent_take_down
import lagerplaner.composeapp.generated.resources.tent_type
import lagerplaner.composeapp.generated.resources.tent_types_all
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.min

/** More nights than these have no room beside each other. */
private const val MAX_NIGHT_BUTTONS = 4

/**
 * Who comes to the open camp, tent by tent: a tap on a name or a tent edits it, and two buttons bring in more of both.
 * Phones show it in a sheet, the desktop beside the tool rail.
 */
@Composable
internal fun PeoplePane(
    state: PlannerUiState,
    campers: Campers,
    onEditCrew: () -> Unit,
    onShowTent: (assetId: String) -> Unit,
    modifier: Modifier = Modifier,
    /** Null where the plan is in view anyway. */
    onShowOnPlan: (() -> Unit)? = null,
) {
    val camp = state.project
    var page by rememberSaveable(camp.id, stateSaver = PeoplePage.Saver) { mutableStateOf<PeoplePage?>(null) }
    var selectedId by rememberSaveable(camp.id) { mutableStateOf<String?>(null) }
    var leavingId by rememberSaveable { mutableStateOf<String?>(null) }

    // Nobody is asked about a tent that one of its other owners still comes with.
    fun leave(id: String) = if (OwnTents.leftBy(camp, id).isEmpty()) campers.leave(id) else leavingId = id
    PlatformBackHandler(enabled = page != null || selectedId != null) {
        if (page == null) selectedId = null else page = page?.before
    }
    AnimatedContent(
        page,
        modifier = modifier,
        transitionSpec = { Motion.step(forward = (targetState?.depth ?: 0) > (initialState?.depth ?: 0)) },
    ) { shown ->
        when (shown) {
            null -> {
                PeopleList(
                    state,
                    campers,
                    selectedId,
                    onSelect = { selectedId = it },
                    onPage = {
                        selectedId = null
                        page = it
                    },
                    ::leave,
                    onEditCrew,
                    onShowOnPlan,
                )
            }

            PeoplePage.NewPerson -> {
                FetchPane(
                    state,
                    campers,
                    onPick = {
                        selectedId = it
                        page = null
                    },
                    onDone = { page = null },
                )
            }

            PeoplePage.NewTent -> {
                NewTentPage(state, campers, onPage = { page = it })
            }

            is PeoplePage.Tent -> {
                CampTentPage(shown, state, campers, onPage = { page = it }, onShowTent)
            }

            is PeoplePage.TentType -> {
                TentTypePage(
                    stringResource(Res.string.tent_type),
                    stringResource(Res.string.tent_types_all),
                    state.presets,
                    onPick = {
                        campers.changeType(shown.tentId, it)
                        page = shown.before
                    },
                    onBack = { page = shown.before },
                )
            }
        }
    }
    leavingId?.let { id ->
        LeaveDialog(
            state,
            id,
            onLeave = { takingTents ->
                leavingId = null
                campers.leave(id, takingTents)
            },
            onDismiss = { leavingId = null },
        )
    }
}

/** "Leute" with their number beside it, or the dates of the camp while nobody comes. */
@Composable
private fun PeopleTitle(camp: PlannerProject) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(Res.string.people), style = MaterialTheme.typography.titleLarge)
        Text(
            when {
                CampPeople.coming(camp).isNotEmpty() -> headsText(CampPeople.coming(camp).size, CampPeople.children(camp))
                camp.startDate == null -> camp.name
                else -> campDates(camp)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/** The last owner of a tent on the plan stays at home: lend it or leave it there too. */
@Composable
private fun LeaveDialog(
    state: PlannerUiState,
    personId: String,
    onLeave: (takingTents: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val names = rememberAssetNames(state.project, state.presets)
    val person = state.project.campers.firstOrNull { it.id == personId }
    val tents = OwnTents.leftBy(state.project, personId).joinToString(", ") { names[it.id].orEmpty() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.leave_title, person?.name.orEmpty())) },
        text = { Text(stringResource(Res.string.leave_text, tents)) },
        confirmButton = { Button(onClick = { onLeave(false) }) { Text(stringResource(Res.string.leave_lend)) } },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
            TextButton(onClick = { onLeave(true) }) { Text(stringResource(Res.string.leave_home)) }
        },
    )
}

@Composable
private fun PeopleList(
    state: PlannerUiState,
    campers: Campers,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onPage: (PeoplePage) -> Unit,
    onLeave: (personId: String) -> Unit,
    onEditCrew: () -> Unit,
    onShowOnPlan: (() -> Unit)?,
) {
    val camp = state.project
    // The only night that a tap on another tent is for; null for all of them.
    var night by rememberSaveable(selectedId) { mutableStateOf<Int?>(null) }
    val coming = CampPeople.coming(camp)
    val selected = coming.firstOrNull { it.id == selectedId }
    val onlyNight = night?.takeIf { selected?.staysOn(it) == true }
    // Kitchens and stores are no place to sleep.
    val tents =
        remember(camp, state.presets) {
            CampPeople
                .tents(camp, state.presets)
                .filter { (_, asset, preset) -> CampPeople.placesIn(asset, preset) > 0 || CampPeople.sleepers(camp, asset.id).isNotEmpty() }
        }
    val pick = { id: String -> onSelect(id.takeIf { it != selectedId }) }
    Column {
        PeopleTitle(camp)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (coming.isEmpty()) NobodyYet(state, onAddCrew = campers::inviteCrew)
            MissingTents(state, onPutUp = campers::putUpMissing)
            HomelessCard(camp, selectedId, pick)
            TentCards(
                state,
                tents,
                selected,
                onlyNight,
                onTap = { assetId, moves ->
                    when {
                        selected == null || !moves -> onPage(PeoplePage.Tent(assetId))
                        onlyNight == null -> campers.setTent(selected.id, assetId)
                        else -> campers.setTent(selected.id, onlyNight, assetId)
                    }
                    night = null
                },
                onPick = pick,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onEditCrew) { Text(stringResource(Res.string.people_edit_crew)) }
                if (onShowOnPlan != null && camp.assets.isNotEmpty() && coming.isNotEmpty()) {
                    TextButton(onClick = onShowOnPlan) {
                        Icon(painterResource(Res.drawable.ic_map), null, modifier = Modifier.padding(end = 8.dp).size(18.dp))
                        Text(stringResource(Res.string.people_on_plan))
                    }
                }
            }
        }
        Box(modifier = Modifier.padding(horizontal = 12.dp)) {
            if (selected == null) {
                AddButtons(onPage)
            } else {
                CamperBar(
                    selected,
                    camp,
                    campers,
                    hasTents = tents.isNotEmpty(),
                    night = onlyNight,
                    onNight = { night = it },
                    onLeave = { onLeave(selected.id) },
                    onClose = { onSelect(null) },
                )
            }
        }
    }
}

@Composable
private fun NobodyYet(
    state: PlannerUiState,
    onAddCrew: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(Res.string.people_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(4.dp),
        )
        if (state.crew.isNotEmpty()) {
            FilledTonalButton(onClick = onAddCrew, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(Res.string.people_add_crew))
            }
        }
    }
}

/** Tents whose owners come but that nobody has pitched yet, as in every new camp. */
@Composable
private fun MissingTents(
    state: PlannerUiState,
    onPutUp: () -> Unit,
) {
    val presetNames = rememberPresetNames(state.presets)
    val missing = OwnTents.missing(state.project, state.ownTents).map { ownTentName(it, presetNames) }
    if (missing.isEmpty()) return
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(Res.string.people_tents_missing, missing.joinToString(", ")),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onPutUp) {
                Text(stringResource(Res.string.people_tents_put_up), color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

/** Who comes and has no tent, for one night at least. */
@Composable
private fun HomelessCard(
    camp: PlannerProject,
    selectedId: String?,
    onPick: (String) -> Unit,
) {
    val homeless = CampPeople.homeless(camp)
    if (homeless.isEmpty()) return
    val standing = camp.assets.map { it.id }.toSet()
    TentCard(
        stringResource(Res.string.people_no_tent),
        stringResource(Res.string.people_tap_tent),
        homeless.size.toString(),
        people = homeless.size,
        full = true,
        hint = true,
    ) {
        homeless.forEach { camper ->
            val nights = CampPeople.nightsOf(camper, camp).filter { camper.tentOn(it) !in standing }
            PersonChip(camper.name, camper.child, camper.id == selectedId, someNights(camp, nights)) { onPick(camper.id) }
        }
    }
}

/** Empty for all nights, which goes without saying. */
@Composable
private fun someNights(
    camp: PlannerProject,
    nights: List<Int>,
): String = if (nights.size == CampPeople.nightCount(camp)) "" else nightsText(camp, nights)

@Composable
private fun TentCards(
    state: PlannerUiState,
    tents: List<Triple<Int, PlacedAsset, TentPreset>>,
    selected: Camper?,
    night: Int?,
    onTap: (assetId: String, moves: Boolean) -> Unit,
    onPick: (personId: String) -> Unit,
) {
    val camp = state.project
    val names = rememberAssetNames(camp, state.presets)
    val types = rememberHiddenTypes(camp, state.presets)
    val theirTents =
        selected
            ?.let { camper -> (if (night == null) CampPeople.nightsOf(camper, camp) else listOf(night)).map { camper.tentOn(it) }.toSet() }
    tents.forEach { (_, asset, preset) ->
        val name = names[asset.id].orEmpty()
        val sleepers = CampPeople.sleepers(camp, asset.id)
        val lent = if (OwnTents.isLent(camp, asset)) stringResource(Res.string.tent_lent) else null
        val places = CampPeople.placesIn(asset, preset)
        val peak = CampPeople.peak(camp, asset.id)
        // Whoever sleeps in several tents can still be put into one of them for good.
        val moves = theirTents != null && theirTents != setOf(asset.id)
        key(asset.id) {
            TentCard(
                name,
                listOfNotNull(lent, types[asset.id]).joinToString(" · "),
                "$peak/$places",
                people = sleepers.size,
                full = peak > places,
                target = if (moves) stringResource(Res.string.people_move_label, selected.name, name) else null,
                onClick = { onTap(asset.id, moves) },
            ) {
                sleepers.forEach { camper ->
                    val nights = CampPeople.nightsOf(camper, camp).filter { camper.tentOn(it) == asset.id }
                    PersonChip(camper.name, camper.child, camper.id == selected?.id, someNights(camp, nights)) { onPick(camper.id) }
                }
            }
        }
    }
}

/** The person that was tapped: name, nights, child or guest; the tents above take them in, for all nights or for one. */
@Composable
private fun CamperBar(
    camper: Camper,
    camp: PlannerProject,
    campers: Campers,
    hasTents: Boolean,
    night: Int?,
    onNight: (Int?) -> Unit,
    onLeave: () -> Unit,
    onClose: () -> Unit,
) {
    var dismissing by rememberSaveable(camper.id) { mutableStateOf(false) }
    val nights = CampPeople.nightsOf(camper, camp)
    // The group and the other camps get the new name once the bar is left.
    val before = remember(camper.id) { camper.name }
    DisposableEffect(camper.id) { onDispose { campers.finishRename(camper.id, before) } }
    PersonBar(camper.name, onName = { campers.renameLive(camper.id, it) }, onClose) {
        if (CampPeople.hasNights(camp)) {
            val few = nightButtons(camp)
            Row(
                modifier = if (few) Modifier.fillMaxWidth() else Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                repeat(CampPeople.nightCount(camp)) {
                    val day = nightShort(camp, it)
                    TogglePill(
                        day,
                        camper.staysOn(it),
                        // Without the last night they do not come at all, and a tent may have to stay at home too.
                        onChange = { _ -> if (nights == listOf(it)) onLeave() else campers.toggleNight(camper.id, it) },
                        modifier = if (few) Modifier.weight(1f) else Modifier,
                        description = stringResource(Res.string.person_night_label, camper.name, day),
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TogglePill(stringResource(Res.string.person_child), camper.child, onChange = { campers.setChild(camper.id, it) })
            TogglePill(
                stringResource(Res.string.people_guest),
                camper.guest,
                // Out of the group is out of it everywhere, so that is asked first.
                onChange = { guest -> if (guest) dismissing = true else campers.setGuest(camper.id, false) },
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onLeave) { Text(stringResource(Res.string.people_not_coming)) }
        }
        if (hasTents) OtherTent(camp, nights, night, onNight)
    }
    if (dismissing) {
        DismissDialog(
            camper.name,
            onConfirm = {
                dismissing = false
                campers.dismiss(camper.id)
            },
            onDismiss = { dismissing = false },
        )
    }
}

/** "Anderes Zelt? Oben antippen, für alle Nächte ▾". */
@Composable
private fun OtherTent(
    camp: PlannerProject,
    nights: List<Int>,
    night: Int?,
    onNight: (Int?) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(if (nights.size < 2) Res.string.crew_tap_other_tent else Res.string.people_tap_other_tent),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f, fill = false).padding(start = 4.dp, top = 6.dp, bottom = 6.dp),
        )
        if (nights.size > 1) NightMenu(camp, nights, night, onNight)
    }
}

@Composable
private fun NightMenu(
    camp: PlannerProject,
    nights: List<Int>,
    night: Int?,
    onNight: (Int?) -> Unit,
) {
    Box {
        var open by remember { mutableStateOf(false) }

        @Composable
        fun label(night: Int?) =
            if (night == null) {
                stringResource(Res.string.people_for_all_nights)
            } else {
                stringResource(Res.string.people_for_one_night, nightBetween(camp, night))
            }
        TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(label(night), maxLines = 1)
            Icon(
                painterResource(Res.drawable.ic_chevron_right),
                null,
                modifier = Modifier.padding(start = 2.dp).size(18.dp).rotate(DOWN),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = MaterialTheme.shapes.large) {
            (listOf(null) + nights).forEach { choice ->
                DropdownMenuItem(
                    text = { Text(label(choice)) },
                    onClick = {
                        open = false
                        onNight(choice)
                    },
                )
            }
        }
    }
}

/** The chevron, which points to the right, turned into the sign of a menu. */
private const val DOWN = 90f

/** A tent on the open plan: whose it is, who sleeps in it, and what it is. */
@Composable
private fun CampTentPage(
    page: PeoplePage.Tent,
    state: PlannerUiState,
    campers: Campers,
    onPage: (PeoplePage?) -> Unit,
    onShowTent: (assetId: String) -> Unit,
) {
    val camp = state.project
    val asset = camp.assets.firstOrNull { it.id == page.id }
    val preset = state.presets.firstOrNull { it.id == asset?.presetId }
    // Undo or somebody else may have taken it away.
    if (asset == null || preset == null) {
        val leave by rememberUpdatedState(onPage)
        LaunchedEffect(Unit) { leave(null) }
        return
    }
    val id = asset.id
    DisposableEffect(id) { onDispose { campers.finishLabel(id) } }
    val typeName = presetDisplayName(preset)
    val typed = asset.label.takeUnless { hasDefaultLabel(asset) || it == preset.name }.orEmpty()
    val unnamed = camp.copy(assets = camp.assets.map { if (it.id == id) it.copy(label = "") else it })
    val sleepers = CampPeople.sleepers(camp, id)
    val places = CampPeople.placesIn(asset, preset)
    val coming = CampPeople.coming(camp).map { CrewMember(it.id, it.name, it.child) }
    val homeless = CampPeople.homeless(camp).map { it.id }.toSet()
    val owners = asset.own?.owners.orEmpty()
    TentPage(
        TentFacts(
            id,
            rememberAssetNames(camp, state.presets)[id].orEmpty(),
            typed,
            rememberAssetNames(unnamed, state.presets)[id].orEmpty(),
            preset,
            typeName,
            asset.color,
            asset.stripes,
            places,
        ),
        hint = if (page.fresh) stringResource(Res.string.tent_fresh) else null,
        onName = { campers.labelLive(id, it) },
        onPlaces = { campers.setPlaces(id, it) },
        onType = { onPage(PeoplePage.TentType(id)) },
        onBack = { onPage(null) },
        people = {
            PeoplePicker(
                stringResource(Res.string.tent_own_title),
                (owners + coming + state.crew).distinctBy { it.id },
                owners.map { it.id }.toSet(),
                onPick = { person, owns -> campers.setOwner(id, person, owns) },
                detail = if (OwnTents.isLent(camp, asset)) stringResource(Res.string.tent_lent) else "",
                startOpen = page.fresh,
            )
            if (coming.isNotEmpty()) {
                val peak = CampPeople.peak(camp, id)
                PeoplePicker(
                    stringResource(Res.string.tent_sleepers),
                    coming,
                    sleepers.map { it.id }.toSet(),
                    onPick = { person, sleeps ->
                        when {
                            !sleeps -> campers.leaveTent(person.id, id)
                            person.id in homeless -> campers.moveInto(person.id, id)
                            else -> campers.setTent(person.id, id)
                        }
                    },
                    detail = stringResource(Res.string.people_of, peak, places),
                    full = peak > places,
                    nights = { personId ->
                        val camper = sleepers.firstOrNull { it.id == personId }
                        if (camper == null) "" else someNights(camp, CampPeople.nightsOf(camper, camp).filter { camper.tentOn(it) == id })
                    },
                )
            }
        },
    ) {
        TextButton(onClick = { onShowTent(id) }) { Text(stringResource(Res.string.people_on_plan)) }
        TextButton(
            enabled = !asset.isLocked,
            onClick = {
                onPage(null)
                campers.takeDown(id)
            },
        ) { Text(stringResource(Res.string.tent_take_down)) }
    }
}

/** Another tent for the camp: one of the group's that is not there yet, or a new one, which is pitched at once. */
@Composable
private fun NewTentPage(
    state: PlannerUiState,
    campers: Campers,
    onPage: (PeoplePage?) -> Unit,
) {
    val presetNames = rememberPresetNames(state.presets)
    val atHome = state.ownTents.filter { OwnTents.standing(state.project, it.id) == null && it.presetId in presetNames }
    var askingId by rememberSaveable { mutableStateOf<String?>(null) }

    fun putUp(
        tentId: String,
        withOwners: Boolean,
    ) {
        campers.putUp(tentId, withOwners, select = false)
        onPage(null)
    }
    TentTypePage(
        stringResource(Res.string.tent_add),
        stringResource(Res.string.tent_own_add),
        state.presets,
        onPick = { presetId -> campers.pitch(presetId)?.let { onPage(PeoplePage.Tent(it, fresh = true)) } },
        onBack = { onPage(null) },
    ) {
        FetchGroup(stringResource(Res.string.tent_ours_missing), atHome) { tent ->
            val name = ownTentName(tent, presetNames)
            val type = presetNames[tent.presetId].orEmpty().takeIf { it != name }.orEmpty()
            val preset = state.presets.first { it.id == tent.presetId }
            FetchRow(name, type, picture = { PresetPreviewIcon(preset, tent.color, tent.stripes) }) {
                val lent = tent.owners.isNotEmpty() && !OwnTents.anyOwnerComes(state.project, tent)
                if (lent) askingId = tent.id else putUp(tent.id, withOwners = false)
            }
        }
    }
    atHome.firstOrNull { it.id == askingId }?.let { tent ->
        AskOwnersDialog(
            tent,
            onAnswer = {
                askingId = null
                putUp(tent.id, it)
            },
            onDismiss = { askingId = null },
        )
    }
}

/** False where the nights are too many to have a button each in a row. */
internal fun nightButtons(camp: PlannerProject) = CampPeople.nightCount(camp) <= MAX_NIGHT_BUTTONS

/** "Alle 8 | Do 4 | Fr 6 | Sa 8"; many nights scroll sideways. */
@Composable
internal fun NightChoice(
    camp: PlannerProject,
    night: Int?,
    onPick: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    counts: Boolean = true,
) {
    val nights = listOf(null) + (0 until CampPeople.nightCount(camp))
    val scroll = if (nightButtons(camp)) Modifier else Modifier.horizontalScroll(rememberScrollState())
    PillChoice(
        labels = nights.map { if (it == null) stringResource(Res.string.people_all) else nightShort(camp, it) },
        selected = nights.indexOf(night).coerceAtLeast(0),
        onPick = { onPick(nights[it]) },
        modifier = modifier.then(scroll),
        details = if (counts) nights.map { CampPeople.comingOn(camp, it).size.toString() } else emptyList(),
    )
}

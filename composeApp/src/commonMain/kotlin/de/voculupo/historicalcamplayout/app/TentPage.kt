package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.ClothColor
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.inventory.NoPresetFound
import de.voculupo.historicalcamplayout.features.inventory.PresetPreviewIcon
import de.voculupo.historicalcamplayout.features.inventory.searchPresets
import de.voculupo.historicalcamplayout.features.properties.Stepper
import de.voculupo.historicalcamplayout.rememberPresetNames
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_check
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.ic_search
import lagerplaner.composeapp.generated.resources.people_person
import lagerplaner.composeapp.generated.resources.search_preset
import lagerplaner.composeapp.generated.resources.tent_name
import lagerplaner.composeapp.generated.resources.tent_places
import lagerplaner.composeapp.generated.resources.tent_places_count
import lagerplaner.composeapp.generated.resources.tent_type
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.min

/** What the page of a tent shows, on the open plan or among the group's. */
internal class TentFacts(
    val id: String,
    val title: String,
    /** The name typed by hand; empty while the tent is called [autoName] after its people or its type. */
    val name: String,
    val autoName: String,
    val preset: TentPreset,
    val typeName: String,
    val color: ClothColor,
    val stripes: ClothColor?,
    val places: Int,
)

/** All about one tent on one page; every change counts at once. */
@Composable
internal fun TentPage(
    facts: TentFacts,
    /** What to do with a tent that was just added. */
    hint: String?,
    onName: (String) -> Unit,
    onPlaces: (Int) -> Unit,
    onType: () -> Unit,
    onBack: () -> Unit,
    /** Whose it is and who sleeps in it. */
    people: @Composable ColumnScope.() -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    Column {
        PageTitle(facts.title, onBack)
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (hint != null) FreshHint(hint)
            val focus = LocalFocusManager.current
            val label = stringResource(Res.string.tent_name)
            SmallHeading(label)
            OutlinedTextField(
                value = facts.name,
                onValueChange = onName,
                singleLine = true,
                placeholder = { Text(facts.autoName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = NameKeyboard,
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
            people()
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column {
                    TypeRow(facts, onType)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.heightIn(min = 56.dp).padding(start = 16.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val label = stringResource(Res.string.tent_places)
                        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Stepper(label, facts.places, onStep = { more -> onPlaces(if (more) facts.places + 1 else facts.places - 1) })
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, content = actions)
        }
    }
}

@Composable
private fun FreshHint(text: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(painterResource(Res.drawable.ic_check), null, modifier = Modifier.size(20.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun TypeRow(
    facts: TentFacts,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 60.dp)
                .padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PresetPreviewIcon(facts.preset, facts.color, facts.stripes)
        Column(modifier = Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(facts.typeName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(Res.string.tent_type),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            painterResource(Res.drawable.ic_chevron_right),
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** The people picked for a tent; "+ Person" unfolds all of them, in an order that holds while they are tapped. */
@Composable
internal fun PeoplePicker(
    title: String,
    /** Everybody, whoever is picked already too. */
    people: List<CrewMember>,
    pickedIds: Set<String>,
    onPick: (CrewMember, picked: Boolean) -> Unit,
    detail: String = "",
    full: Boolean = false,
    startOpen: Boolean = false,
    nights: @Composable (personId: String) -> String = { "" },
) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val order = remember { people.sortedBy { it.id !in pickedIds }.map { it.id } }
    SmallHeading(title, detail, full)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        people.sortedBy { person -> order.indexOf(person.id).let { if (it < 0) order.size else it } }.forEach { person ->
            val picked = person.id in pickedIds
            if (!open && !picked) return@forEach
            PersonChip(person.name, person.child, picked, if (picked) nights(person.id) else "") {
                open = true
                onPick(person, !picked)
            }
        }
        if (!open) {
            TextButton(onClick = { open = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(18.dp))
                Text(stringResource(Res.string.people_person), modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** All types of tents with their pictures, to add one or to correct what a tent is; [above] are those the group has already. */
@Composable
internal fun TentTypePage(
    title: String,
    heading: String,
    presets: List<TentPreset>,
    onPick: (presetId: String) -> Unit,
    onBack: () -> Unit,
    onDone: () -> Unit = onBack,
    above: @Composable ColumnScope.() -> Unit = {},
) {
    val names = rememberPresetNames(presets)
    var query by rememberSaveable { mutableStateOf("") }
    val tents = remember(presets) { presets.filterNot(GeometryEngine::isSunSailPreset) }
    val found =
        remember(tents, names, query) {
            searchPresets(tents, names, query).let { found -> if (query.isBlank()) found.sortedBy { names[it.id] } else found }
        }
    Column {
        PageTitle(title, onBack, onDone)
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    above()
                    SmallHeading(heading)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(Res.string.search_preset)) },
                        leadingIcon = { Icon(painterResource(Res.drawable.ic_search), null, modifier = Modifier.size(20.dp)) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (found.isEmpty()) NoPresetFound()
                }
            }
            items(found, key = { it.id }) { preset ->
                val places = stringResource(Res.string.tent_places_count, CampPeople.placesIn(null, preset))
                FetchRow(names.getValue(preset.id), places, picture = { PresetPreviewIcon(preset) }) { onPick(preset.id) }
            }
        }
    }
}

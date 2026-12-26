package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampMaterials
import de.voculupo.historicalcamplayout.MaterialCount
import de.voculupo.historicalcamplayout.MaterialItem
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.TypeCount
import de.voculupo.historicalcamplayout.features.properties.jsonSaver
import de.voculupo.historicalcamplayout.platform.textDialogProperties
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.application_copied
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_delete
import lagerplaner.composeapp.generated.resources.materials
import lagerplaner.composeapp.generated.resources.materials_add
import lagerplaner.composeapp.generated.resources.materials_cloth
import lagerplaner.composeapp.generated.resources.materials_copy
import lagerplaner.composeapp.generated.resources.materials_count
import lagerplaner.composeapp.generated.resources.materials_empty
import lagerplaner.composeapp.generated.resources.materials_guying
import lagerplaner.composeapp.generated.resources.materials_hint
import lagerplaner.composeapp.generated.resources.materials_name
import lagerplaner.composeapp.generated.resources.materials_own
import lagerplaner.composeapp.generated.resources.materials_own_hint
import lagerplaner.composeapp.generated.resources.materials_pegs
import lagerplaner.composeapp.generated.resources.materials_poles
import lagerplaner.composeapp.generated.resources.materials_remove
import lagerplaner.composeapp.generated.resources.materials_rope_length
import lagerplaner.composeapp.generated.resources.materials_ropes
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** One line of the list; [part] lines break down the one above them. */
private data class MaterialLine(
    val name: String,
    val count: Int?,
    val part: Boolean = false,
) {
    val asText: String get() = (if (part) "  " else "") + (count?.let { "$it × " } ?: "") + name
}

/** What to pack for the camp: counted from its plan, and below that the user's own entries. */
@Suppress("DEPRECATION") // The replacement clipboard has no common way to put plain text on it.
@Composable
internal fun MaterialsDialog(
    project: PlannerProject,
    presets: List<TentPreset>,
    presetNames: Map<String, String>,
    onChange: (List<MaterialItem>) -> Unit,
    onDismiss: () -> Unit,
) {
    val counted = remember(project.assets, presets) { CampMaterials.count(project, presets) }
    // The dialog's own copy: a text field must get back what was typed at once.
    var own by rememberSaveable(stateSaver = jsonSaver<List<MaterialItem>>()) { mutableStateOf(project.materials) }
    var added by remember { mutableStateOf<Int?>(null) }
    var copied by remember { mutableStateOf(false) }

    fun change(items: List<MaterialItem>) {
        own = items
        copied = false
        onChange(items)
    }

    fun add(item: MaterialItem) {
        added = own.size
        change(own + item)
    }

    val cloth = (counted.tents + counted.sails).map { MaterialLine(it.displayName(presetNames), it.count) }
    val guying = guyingLines(counted)
    val clothTitle = stringResource(Res.string.materials_cloth)
    val guyingTitle = stringResource(Res.string.materials_guying)
    val ownTitle = stringResource(Res.string.materials_own)
    val poles = stringResource(Res.string.materials_poles)
    val listTitle = stringResource(Res.string.materials)
    val clipboard = LocalClipboardManager.current

    SheetDialog(Res.string.materials, onDismiss, textDialogProperties(usePlatformDefaultWidth = false)) {
        if (cloth.isEmpty()) {
            Hint(stringResource(Res.string.materials_empty))
        } else {
            LineSection(clothTitle, cloth)
            if (guying.isNotEmpty()) {
                LineSection(guyingTitle, guying)
                Hint(stringResource(Res.string.materials_hint))
            }
        }
        SectionTitle(ownTitle)
        if (own.isEmpty()) Hint(stringResource(Res.string.materials_own_hint))
        own.forEachIndexed { i, item ->
            OwnItemRow(
                item,
                focused = i == added,
                onChange = { new -> change(own.mapIndexed { j, old -> if (j == i) new else old }) },
                onRemove = {
                    added = null
                    change(own.filterIndexed { j, _ -> j != i })
                },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AddButton(poles) { add(MaterialItem(poles)) }
            AddButton(stringResource(Res.string.materials_add)) { add(MaterialItem()) }
        }
        val ownLines = own.filter { it.name.isNotBlank() }.map { MaterialLine(it.name.trim(), it.count) }
        Button(
            enabled = cloth.isNotEmpty() || ownLines.isNotEmpty(),
            onClick = {
                val sections = listOf(clothTitle to cloth, guyingTitle to guying, ownTitle to ownLines)
                clipboard.setText(AnnotatedString(listText("$listTitle: ${project.name}", sections)))
                copied = true
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(stringResource(if (copied) Res.string.application_copied else Res.string.materials_copy)) }
    }
}

private fun TypeCount.displayName(presetNames: Map<String, String>) = presetNames[presetId] ?: label.ifBlank { presetId }

@Composable
private fun guyingLines(counted: MaterialCount): List<MaterialLine> {
    if (counted.ropes.isEmpty()) return emptyList()
    val byLength =
        counted.ropes.map {
            MaterialLine(stringResource(Res.string.materials_rope_length, metersText(it.meters)), it.count, part = true)
        }
    return listOf(
        MaterialLine(stringResource(Res.string.materials_pegs), counted.pegCount),
        MaterialLine(stringResource(Res.string.materials_ropes), counted.ropeCount),
    ) + byLength
}

private fun listText(
    title: String,
    sections: List<Pair<String, List<MaterialLine>>>,
) = (
    listOf(title) +
        sections.filter { (_, lines) -> lines.isNotEmpty() }.map { (name, lines) -> name + lines.joinToString("") { "\n" + it.asText } }
).joinToString("\n\n")

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

@Composable
private fun LineSection(
    title: String,
    lines: List<MaterialLine>,
) {
    SectionTitle(title)
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(modifier = Modifier.padding(vertical = 4.dp)) {
            lines.forEachIndexed { i, line ->
                if (i > 0 && !line.part) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(start = if (line.part) 32.dp else 16.dp, end = 16.dp)
                            .padding(vertical = if (line.part) 4.dp else 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val color = if (line.part) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    Text(line.name, style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.weight(1f))
                    Text(
                        line.count.toString(),
                        style = if (line.part) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium,
                        color = color,
                    )
                }
            }
        }
    }
}

/** @param focused a new entry: the cursor goes to what is still missing. */
@Composable
private fun OwnItemRow(
    item: MaterialItem,
    focused: Boolean,
    onChange: (MaterialItem) -> Unit,
    onRemove: () -> Unit,
) {
    val countFocus = remember { FocusRequester() }
    val nameFocus = remember { FocusRequester() }
    LaunchedEffect(focused) {
        if (focused) (if (item.name.isBlank()) nameFocus else countFocus).requestFocus()
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = item.count?.toString().orEmpty(),
            onValueChange = { typed ->
                val digits = typed.filter { it in '0'..'9' }
                onChange(item.copy(count = digits.toIntOrNull()?.coerceAtMost(CampMaterials.MAX_COUNT) ?: item.count.takeIf { digits.isNotEmpty() }))
            },
            singleLine = true,
            label = { Text(stringResource(Res.string.materials_count), maxLines = 1) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            modifier = Modifier.width(92.dp).focusRequester(countFocus),
        )
        OutlinedTextField(
            value = item.name,
            onValueChange = { onChange(item.copy(name = it.take(CampMaterials.MAX_NAME))) },
            singleLine = true,
            label = { Text(stringResource(Res.string.materials_name)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.weight(1f).focusRequester(nameFocus),
        )
        IconButton(onClick = onRemove) {
            Icon(painterResource(Res.drawable.ic_delete), stringResource(Res.string.materials_remove))
        }
    }
}

@Composable
private fun AddButton(
    label: String,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick) {
        Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(18.dp))
        Text(label, modifier = Modifier.padding(start = 6.dp))
    }
}

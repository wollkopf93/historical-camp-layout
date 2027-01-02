package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.add_short
import lagerplaner.composeapp.generated.resources.back
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.crew_dismiss
import lagerplaner.composeapp.generated.resources.crew_dismiss_hint
import lagerplaner.composeapp.generated.resources.crew_name_taken
import lagerplaner.composeapp.generated.resources.done
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_arrow_back
import lagerplaner.composeapp.generated.resources.ic_close
import lagerplaner.composeapp.generated.resources.ic_edit
import lagerplaner.composeapp.generated.resources.people_fetch_label
import lagerplaner.composeapp.generated.resources.people_move_here
import lagerplaner.composeapp.generated.resources.people_new_name
import lagerplaner.composeapp.generated.resources.people_person
import lagerplaner.composeapp.generated.resources.people_tent
import lagerplaner.composeapp.generated.resources.person_child
import lagerplaner.composeapp.generated.resources.person_name
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.min

/** Which page of the people stands in place of their list. */
internal sealed interface PeoplePage {
    data object NewPerson : PeoplePage

    data object NewTent : PeoplePage

    data class Tent(
        val id: String,
        /** Just added: asks whose it is right away. */
        val fresh: Boolean = false,
    ) : PeoplePage

    data class TentType(
        val tentId: String,
    ) : PeoplePage

    /** Where Back leads; null is the list. */
    val before: PeoplePage? get() = if (this is TentType) Tent(tentId) else null

    val depth: Int get() =
        if (this is NewPerson || this is NewTent) {
            1
        } else if (this is Tent) {
            2
        } else {
            3
        }

    companion object {
        /** Keeps the page through a rotation. */
        val Saver =
            Saver<PeoplePage?, String>(
                save = { page ->
                    when (page) {
                        null -> ""
                        NewPerson -> "person"
                        NewTent -> "new"
                        is Tent -> "tent ${page.id}"
                        is TentType -> "type ${page.tentId}"
                    }
                },
                restore = { text ->
                    val id = text.substringAfter(' ')
                    when (text.substringBefore(' ')) {
                        "person" -> NewPerson
                        "new" -> NewTent
                        "tent" -> Tent(id)
                        "type" -> TentType(id)
                        else -> null
                    }
                },
            )
    }
}

/** The title of a page with the way back to the list. */
@Composable
internal fun PageTitle(
    title: String,
    onBack: () -> Unit,
    onDone: () -> Unit = onBack,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.back)) }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        TextButton(onClick = onDone) { Text(stringResource(Res.string.done)) }
    }
}

/** "+ Person" and "+ Zelt" below the list. */
@Composable
internal fun AddButtons(
    onPage: (PeoplePage) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val content: @Composable (String) -> Unit = { text ->
            Icon(painterResource(Res.drawable.ic_add), null, modifier = Modifier.size(20.dp))
            Text(text, modifier = Modifier.padding(start = 8.dp))
        }
        Button(onClick = { onPage(PeoplePage.NewPerson) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            content(stringResource(Res.string.people_person))
        }
        FilledTonalButton(onClick = { onPage(PeoplePage.NewTent) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
            content(stringResource(Res.string.people_tent))
        }
    }
}

/**
 * A tent with its people, or the people without one. On one line where one or two [people] fit beside the name, else they
 * get lines of their own. With a [target] a tap does what that says: whoever is picked moves in.
 */
@Composable
internal fun TentCard(
    title: String,
    detail: String,
    count: String,
    people: Int,
    full: Boolean = false,
    hint: Boolean = false,
    target: String? = null,
    onClick: (() -> Unit)? = null,
    chips: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceContainerHigh,
        border =
            when {
                target != null -> BorderStroke(1.5.dp, colors.secondary)
                hint -> BorderStroke(1.5.dp, colors.primary)
                else -> null
            },
    ) {
        Layout(
            content = {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { chips() }
                CardEnd(count, full, target != null, canEdit = onClick != null)
            },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (onClick == null) Modifier else Modifier.clickable(onClickLabel = target, role = Role.Button, onClick = onClick),
                    ),
            measurePolicy = { parts, constraints -> tentCard(parts, constraints, oneLine = people <= MOST_ON_ONE_LINE) },
        )
    }
}

private const val MOST_ON_ONE_LINE = 2

private fun MeasureScope.tentCard(
    parts: List<Measurable>,
    constraints: Constraints,
    oneLine: Boolean,
): MeasureResult {
    val (title, detail, chips, end) = parts
    val width = constraints.maxWidth
    val start = 14.dp.roundToPx()
    val gap = 8.dp.roundToPx()
    val endPart = end.measure(Constraints())
    val chipsWidth = chips.maxIntrinsicWidth(Constraints.Infinity)
    val beside = width - start - endPart.width - chipsWidth - gap - if (chipsWidth > 0) gap else 0
    // Enough of the type to tell its size: "Sachsenzelt 4×6 mit Vo…".
    val wanted = max(title.maxIntrinsicWidth(Constraints.Infinity), detail.maxIntrinsicWidth(Constraints.Infinity))
    if (oneLine && beside >= min(wanted, 120.dp.roundToPx())) {
        val room = Constraints(maxWidth = beside)
        val (titlePart, detailPart) = title.measure(room) to detail.measure(room)
        val chipsPart = chips.measure(Constraints(maxWidth = chipsWidth))
        val detailHeight = if (detailPart.width == 0) 0 else detailPart.height
        val height = max(50.dp.roundToPx(), max(chipsPart.height, titlePart.height + detailHeight + gap))
        val top = (height - titlePart.height - detailHeight) / 2
        return layout(width, height) {
            titlePart.placeRelative(start, top)
            detailPart.placeRelative(start, top + titlePart.height)
            chipsPart.placeRelative(width - endPart.width - gap - chipsPart.width, (height - chipsPart.height) / 2)
            endPart.placeRelative(width - endPart.width, (height - endPart.height) / 2)
        }
    }
    val room = width - start - endPart.width - gap
    val titlePart = title.measure(Constraints(maxWidth = room))
    val rest = room - titlePart.width - gap
    val detailPart = detail.measure(Constraints(maxWidth = max(rest, 0)))
    val head = max(36.dp.roundToPx(), titlePart.height + gap)
    val inset = 10.dp.roundToPx()
    val chipsPart = chips.measure(Constraints(maxWidth = width - 2 * inset))
    // What the chips can be tapped on reaches a little under the name.
    val below = head - 3.dp.roundToPx()
    return layout(width, below + chipsPart.height + 1.dp.roundToPx()) {
        val top = (head - titlePart.height) / 2
        titlePart.placeRelative(start, top)
        if (rest > 32.dp.roundToPx()) {
            val baseline = titlePart[FirstBaseline] - detailPart[FirstBaseline]
            detailPart.placeRelative(start + titlePart.width + gap, top + baseline)
        }
        endPart.placeRelative(width - endPart.width, (head - endPart.height) / 2)
        chipsPart.placeRelative(inset, below)
    }
}

/** "4/8" and the pencil, or that a tap moves somebody in here. */
@Composable
private fun CardEnd(
    count: String,
    full: Boolean,
    isTarget: Boolean,
    canEdit: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isTarget) {
            Text(stringResource(Res.string.people_move_here), style = MaterialTheme.typography.labelMedium, color = colors.secondary)
            return@Row
        }
        Text(count, style = MaterialTheme.typography.labelLarge, color = if (full) colors.primary else colors.onSurfaceVariant)
        if (canEdit) Icon(painterResource(Res.drawable.ic_edit), null, tint = colors.primary, modifier = Modifier.size(18.dp))
    }
}

/** Somebody to tap; [detail] are their nights where it is not all of them. */
@Composable
internal fun PersonChip(
    name: String,
    child: Boolean,
    selected: Boolean,
    detail: String = "",
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.heightIn(min = 48.dp).clip(CircleShape).selectable(selected, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = if (selected) colors.inverseSurface else colors.surfaceContainerHighest,
            contentColor = if (selected) colors.inverseOnSurface else colors.onSurface,
            border = BorderStroke(1.dp, if (selected) colors.inverseSurface else colors.outlineVariant),
        ) {
            Row(
                modifier = Modifier.heightIn(min = 38.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (child) ChildBadge()
                if (detail.isNotEmpty()) Text(detail, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun ChildBadge() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Text(
            stringResource(Res.string.person_child),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
        )
    }
}

/** On or off at a tap: a night, "Kind", "Gast". */
@Composable
internal fun TogglePill(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String = label,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier =
            modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
        propagateMinConstraints = true,
    ) {
        Box(
            modifier =
                Modifier
                    .padding(vertical = 4.dp)
                    .defaultMinSize(minWidth = 56.dp)
                    .background(if (checked) colors.secondary else Color.Transparent, CircleShape)
                    .border(1.dp, if (checked) colors.secondary else colors.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (checked) colors.onSecondary else colors.onSurface,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
        }
    }
}

/** Everything about the person that was tapped, below the list; the tents above take them in. */
@Composable
internal fun PersonBar(
    name: String,
    onName: (String) -> Unit,
    onClose: () -> Unit,
    nameTaken: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val label = stringResource(Res.string.person_name)
                val focus = LocalFocusManager.current
                OutlinedTextField(
                    value = name,
                    onValueChange = onName,
                    singleLine = true,
                    isError = nameTaken,
                    supportingText = if (nameTaken) ({ Text(stringResource(Res.string.crew_name_taken)) }) else null,
                    trailingIcon = {
                        Icon(
                            painterResource(Res.drawable.ic_edit),
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    textStyle = MaterialTheme.typography.titleMedium,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = NameKeyboard,
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    modifier = Modifier.weight(1f).semantics { contentDescription = label },
                )
                IconButton(onClick = onClose) { Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.close)) }
            }
            content()
        }
    }
}

internal val NameKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done)

/** Takes somebody out of the fixed group, which reaches every camp they are at. */
@Composable
internal fun DismissDialog(
    name: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    DangerDialog(
        title = stringResource(Res.string.crew_dismiss),
        text = stringResource(Res.string.crew_dismiss_hint, name),
        confirm = stringResource(Res.string.crew_dismiss),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    )
}

/**
 * Enters new people one after the other; the field stays ready for the next name.
 * [onAdd] returns false when the name is taken.
 */
@Composable
internal fun NewPersonCard(
    onAdd: (name: String, child: Boolean) -> Boolean,
    /** What else there is to say about them, beside "Kind". */
    choices: @Composable () -> Unit = {},
) {
    var name by rememberSaveable { mutableStateOf("") }
    var child by rememberSaveable { mutableStateOf(false) }
    var taken by rememberSaveable { mutableStateOf(false) }

    fun add() {
        if (name.isBlank()) return
        taken = !onAdd(name, child)
        if (taken) return
        name = ""
        child = false
    }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        taken = false
                    },
                    singleLine = true,
                    isError = taken,
                    placeholder = { Text(stringResource(Res.string.people_new_name)) },
                    supportingText = if (taken) ({ Text(stringResource(Res.string.crew_name_taken)) }) else null,
                    shape = MaterialTheme.shapes.medium,
                    keyboardOptions = NameKeyboard,
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.weight(1f),
                )
                FilledIconButton(onClick = ::add, enabled = name.isNotBlank(), modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(Res.drawable.ic_add), stringResource(Res.string.add_short))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TogglePill(stringResource(Res.string.person_child), child, onChange = { child = it })
                choices()
            }
        }
    }
}

/** A quiet heading with a number at its end. */
@Composable
internal fun SmallHeading(
    title: String,
    detail: String = "",
    full: Boolean = false,
) {
    val style = MaterialTheme.typography.labelMedium
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp)) {
        Text(title.uppercase(), style = style, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f).semantics { heading() })
        Text(detail, style = style, color = if (full) colors.primary else colors.onSurfaceVariant)
    }
}

/** A list of things to add with one tap. */
@Composable
internal fun <T> ColumnScope.FetchGroup(
    title: String,
    entries: List<T>,
    row: @Composable (T) -> Unit,
) {
    if (entries.isEmpty()) return
    SmallHeading(title)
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
internal fun FetchRow(
    name: String,
    detail: String,
    child: Boolean = false,
    picture: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(Res.string.people_fetch_label, name), role = Role.Button, onClick = onClick)
                .heightIn(min = 52.dp)
                .padding(start = if (picture == null) 16.dp else 8.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (picture != null) Box(modifier = Modifier.padding(vertical = 4.dp)) { picture() }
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

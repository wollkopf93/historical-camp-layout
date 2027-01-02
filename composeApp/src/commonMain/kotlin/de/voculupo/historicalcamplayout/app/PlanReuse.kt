package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.voculupo.historicalcamplayout.CampPlans
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.platform.SystemBarIcons
import kotlinx.coroutines.flow.map
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.camp_name
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.close
import lagerplaner.composeapp.generated.resources.ic_close
import lagerplaner.composeapp.generated.resources.plan_pick_match
import lagerplaner.composeapp.generated.resources.plan_pick_match_one
import lagerplaner.composeapp.generated.resources.plan_pick_max_less
import lagerplaner.composeapp.generated.resources.plan_pick_max_more
import lagerplaner.composeapp.generated.resources.plan_pick_min_less
import lagerplaner.composeapp.generated.resources.plan_pick_min_more
import lagerplaner.composeapp.generated.resources.plan_pick_none
import lagerplaner.composeapp.generated.resources.plan_pick_others
import lagerplaner.composeapp.generated.resources.plan_pick_tents
import lagerplaner.composeapp.generated.resources.plan_pick_to
import lagerplaner.composeapp.generated.resources.plan_take
import lagerplaner.composeapp.generated.resources.save
import lagerplaner.composeapp.generated.resources.template
import lagerplaner.composeapp.generated.resources.template_name_hint
import lagerplaner.composeapp.generated.resources.template_save
import lagerplaner.composeapp.generated.resources.template_text
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.max
import kotlin.math.min

private const val MAX_TENTS = 99

/** Earlier plans to copy into the open camp, sorted by how well their number of tents fits. */
@Composable
internal fun PlanPickerDialog(
    sources: List<PlannerProject>,
    presets: List<TentPreset>,
    onPick: (id: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val presetsById = remember(presets) { presets.associateBy { it.id } }
    val counts = remember(sources, presetsById) { sources.map { CampPlans.tentCount(it, presetsById) } }
    // Starts wide open, so every plan fits until the user narrows it down.
    var min by rememberSaveable { mutableIntStateOf(counts.minOrNull() ?: 0) }
    var max by rememberSaveable { mutableIntStateOf(counts.maxOrNull() ?: 0) }
    val choices = remember(sources, presetsById, min, max) { CampPlans.choices(sources, presetsById, min..max) }

    SheetDialog(Res.string.plan_take, onDismiss) {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    stringResource(Res.string.plan_pick_tents),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TentStepper(min, Res.string.plan_pick_min_less, Res.string.plan_pick_min_more) {
                        min = it
                        max = maxOf(max, it)
                    }
                    Text(stringResource(Res.string.plan_pick_to), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TentStepper(max, Res.string.plan_pick_max_less, Res.string.plan_pick_max_more) {
                        max = it
                        min = minOf(min, it)
                    }
                }
            }
        }
        if (choices.matching.isEmpty()) {
            Text(stringResource(Res.string.plan_pick_none), style = MaterialTheme.typography.bodyMedium)
        } else {
            PickHeading(
                if (min == max) {
                    stringResource(Res.string.plan_pick_match_one, min)
                } else {
                    stringResource(Res.string.plan_pick_match, min, max)
                },
            )
            choices.matching.forEach { PlanCard(it, presets) { onPick(it.id) } }
            if (choices.others.isNotEmpty()) PickHeading(stringResource(Res.string.plan_pick_others))
        }
        choices.others.forEach { PlanCard(it, presets) { onPick(it.id) } }
    }
}

@Composable
private fun PickHeading(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 8.dp, top = 4.dp))
}

@Composable
private fun TentStepper(
    value: Int,
    less: StringResource,
    more: StringResource,
    onChange: (Int) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val lessText = stringResource(less)
        val moreText = stringResource(more)
        IconButton(
            onClick = { onChange(value - 1) },
            enabled = value > 0,
            modifier = Modifier.semantics { contentDescription = lessText },
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(
            value.toString(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 28.dp),
        )
        IconButton(
            onClick = { onChange(value + 1) },
            enabled = value < MAX_TENTS,
            modifier = Modifier.semantics { contentDescription = moreText },
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}

@Composable
private fun PlanCard(
    camp: PlannerProject,
    presets: List<TentPreset>,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PlanPreview(camp, presets, Modifier.size(width = 104.dp, height = 78.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (camp.template) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            stringResource(Res.string.template),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    listOfNotNull(camp.name, camp.startDate?.year).joinToString(" "),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    planFacts(camp, presets),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Asks what the template is called; it starts empty so the market's name is not kept by accident. */
@Composable
internal fun TemplateNameDialog(
    onConfirm: (name: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    TextInputDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.template_save)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.template_text))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text(stringResource(Res.string.camp_name)) },
                    placeholder = { Text(stringResource(Res.string.template_name_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(enabled = name.isNotBlank(), onClick = { onConfirm(name) }) { Text(stringResource(Res.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** Bar icons over a dialog: a full screen one follows the theme, around a card everything is dimmed. */
@Composable
internal fun DialogBarIcons(fullScreen: Boolean) {
    val onLight = fullScreen && MaterialTheme.colorScheme.surfaceContainer.luminance() > 0.5f
    SystemBarIcons(darkStatusBarIcons = onLight, darkNavigationBarIcons = onLight)
}

/** Full screen on phones, a card on larger windows; the content scrolls below a fixed title. */
@Composable
internal fun SheetDialog(
    title: StringResource,
    onDismiss: () -> Unit,
    scrolls: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) = SheetDialog(stringResource(title), onDismiss, scrolls, content)

@Composable
internal fun SheetDialog(
    title: String,
    onDismiss: () -> Unit,
    /** False for a [content] that scrolls by itself and keeps something in view below. */
    scrolls: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val wide = maxWidth > 700.dp
            DialogBarIcons(fullScreen = !wide)
            Surface(
                shape = if (wide) MaterialTheme.shapes.extraLarge else RectangleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = if (wide) Modifier.padding(vertical = 32.dp).widthIn(max = 560.dp) else Modifier.fillMaxSize(),
            ) {
                Column(modifier = if (wide) Modifier else Modifier.safeDrawingPadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.close))
                        }
                        Text(title, style = MaterialTheme.typography.titleLarge)
                    }
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = !wide || !scrolls)
                                .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (scrolls) 24.dp else 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content,
                    )
                }
            }
        }
    }
}

package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.voculupo.historicalcamplayout.CampPlans
import de.voculupo.historicalcamplayout.CampStatus
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.application
import lagerplaner.composeapp.generated.resources.application_applied
import lagerplaner.composeapp.generated.resources.application_copied
import lagerplaner.composeapp.generated.resources.application_copy
import lagerplaner.composeapp.generated.resources.application_png
import lagerplaner.composeapp.generated.resources.application_sails
import lagerplaner.composeapp.generated.resources.application_size
import lagerplaner.composeapp.generated.resources.application_summary
import lagerplaner.composeapp.generated.resources.application_tents
import lagerplaner.composeapp.generated.resources.application_text
import lagerplaner.composeapp.generated.resources.application_unmeasured
import lagerplaner.composeapp.generated.resources.camp_mark_applied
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
import lagerplaner.composeapp.generated.resources.share_sketch
import lagerplaner.composeapp.generated.resources.template
import lagerplaner.composeapp.generated.resources.template_name_hint
import lagerplaner.composeapp.generated.resources.template_save
import lagerplaner.composeapp.generated.resources.template_text
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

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

/** What an organizer's form asks for: number of tents, width and depth with the ropes, and a sketch. */
@Suppress("DEPRECATION") // The replacement clipboard has no common way to put plain text on it.
@Composable
internal fun ApplicationDialog(
    project: PlannerProject,
    presets: List<TentPreset>,
    onExportPng: (sketch: PlannerProject) -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit = {},
    /** Null where the system has no share sheet. */
    onSharePng: ((sketch: PlannerProject) -> Unit)? = null,
) {
    val needs = remember(project, presets) { CampPlans.needs(project, presets) }
    val sketch = remember(project, presets) { CampPlans.sketch(project, presets) }
    val size = needs.area?.let { areaText(it) } ?: "–"
    val summary = stringResource(Res.string.application_summary, needs.tents, needs.sails, size)
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    SheetDialog(Res.string.application, onDismiss) {
        PlanPreview(sketch, presets, Modifier.fillMaxWidth().aspectRatio(1.4f), showRopes = true)
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column {
                Fact(Res.string.application_size, size)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Fact(Res.string.application_tents, needs.tents.toString())
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Fact(Res.string.application_sails, needs.sails.toString())
            }
        }
        if (needs.unmeasured > 0) {
            Text(
                stringResource(Res.string.application_unmeasured, needs.unmeasured),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        Text(
            stringResource(Res.string.application_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        val wide = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        if (onSharePng != null) {
            Button(onClick = { onSharePng(sketch) }, modifier = wide) { Text(stringResource(Res.string.share_sketch)) }
            OutlinedButton(onClick = { onExportPng(sketch) }, modifier = wide) { Text(stringResource(Res.string.application_png)) }
        } else {
            Button(onClick = { onExportPng(sketch) }, modifier = wide) { Text(stringResource(Res.string.application_png)) }
        }
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(summary))
                copied = true
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) { Text(stringResource(if (copied) Res.string.application_copied else Res.string.application_copy)) }
        if (!project.template && project.status == CampStatus.DRAFT) {
            TextButton(onClick = onApply, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(Res.string.camp_mark_applied))
            }
        } else if (project.status == CampStatus.APPLIED) {
            Text(
                stringResource(Res.string.application_applied),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun Fact(
    label: StringResource,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

/** Full screen on phones, a card on larger windows; the content scrolls below a fixed title. */
@Composable
internal fun SheetDialog(
    title: StringResource,
    onDismiss: () -> Unit,
    properties: DialogProperties = DialogProperties(usePlatformDefaultWidth = false),
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = properties) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val wide = maxWidth > 700.dp
            Surface(
                shape = if (wide) MaterialTheme.shapes.extraLarge else RectangleShape,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = if (wide) Modifier.safeDrawingPadding().padding(vertical = 32.dp).widthIn(max = 560.dp) else Modifier.fillMaxSize(),
            ) {
                Column(modifier = if (wide) Modifier else Modifier.safeDrawingPadding()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(painterResource(Res.drawable.ic_close), stringResource(Res.string.close))
                        }
                        Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
                    }
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = !wide)
                                .verticalScroll(rememberScrollState())
                                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        content = content,
                    )
                }
            }
        }
    }
}

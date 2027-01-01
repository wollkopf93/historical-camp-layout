package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CampNeeds
import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.CampPlans
import de.voculupo.historicalcamplayout.CampStatus
import de.voculupo.historicalcamplayout.Contact
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.application.ApplicationSheet
import de.voculupo.historicalcamplayout.features.application.SheetFonts
import de.voculupo.historicalcamplayout.features.application.SheetScale
import de.voculupo.historicalcamplayout.features.application.SheetTexts
import de.voculupo.historicalcamplayout.features.application.TrueTypeFont
import de.voculupo.historicalcamplayout.fileName
import de.voculupo.historicalcamplayout.presetDisplayName
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.application
import lagerplaner.composeapp.generated.resources.application_applied
import lagerplaner.composeapp.generated.resources.application_children
import lagerplaner.composeapp.generated.resources.application_children_one
import lagerplaner.composeapp.generated.resources.application_contact
import lagerplaner.composeapp.generated.resources.application_contact_email
import lagerplaner.composeapp.generated.resources.application_contact_name
import lagerplaner.composeapp.generated.resources.application_contact_phone
import lagerplaner.composeapp.generated.resources.application_contact_text
import lagerplaner.composeapp.generated.resources.application_copied
import lagerplaner.composeapp.generated.resources.application_copy
import lagerplaner.composeapp.generated.resources.application_fires
import lagerplaner.composeapp.generated.resources.application_fires_line
import lagerplaner.composeapp.generated.resources.application_pdf
import lagerplaner.composeapp.generated.resources.application_pdf_share
import lagerplaner.composeapp.generated.resources.application_people
import lagerplaner.composeapp.generated.resources.application_people_text
import lagerplaner.composeapp.generated.resources.application_png
import lagerplaner.composeapp.generated.resources.application_sails
import lagerplaner.composeapp.generated.resources.application_sheet
import lagerplaner.composeapp.generated.resources.application_size
import lagerplaner.composeapp.generated.resources.application_sketch
import lagerplaner.composeapp.generated.resources.application_sketch_note
import lagerplaner.composeapp.generated.resources.application_space
import lagerplaner.composeapp.generated.resources.application_summary
import lagerplaner.composeapp.generated.resources.application_tent_list
import lagerplaner.composeapp.generated.resources.application_tents
import lagerplaner.composeapp.generated.resources.application_text
import lagerplaner.composeapp.generated.resources.application_unmeasured
import lagerplaner.composeapp.generated.resources.camp_mark_applied
import lagerplaner.composeapp.generated.resources.camp_mark_declined
import lagerplaner.composeapp.generated.resources.camp_settle
import lagerplaner.composeapp.generated.resources.fraunces_semibold
import lagerplaner.composeapp.generated.resources.inter_regular
import lagerplaner.composeapp.generated.resources.inter_semibold
import lagerplaner.composeapp.generated.resources.share_sketch
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.FontResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getFontResourceBytes
import org.jetbrains.compose.resources.rememberResourceEnvironment
import org.jetbrains.compose.resources.stringResource

/** What the application dialog can do with its results; the share actions are null where the system has no share sheet. */
internal class ApplicationActions(
    val onExportPdf: (fileName: String, pdf: ByteArray) -> Unit,
    val onExportPng: (sketch: PlannerProject) -> Unit,
    val onSharePdf: ((fileName: String, pdf: ByteArray) -> Unit)? = null,
    val onSharePng: ((sketch: PlannerProject) -> Unit)? = null,
    /** Keeps what was typed; called whenever the user leaves the fields for good or uses what is in them. */
    val onKeep: (people: Int?, contact: Contact) -> Unit = { _, _ -> },
    /** Takes the camp with its new status; null when the user may not change it. */
    val onStatus: ((PlannerProject) -> Unit)? = null,
)

/** What an organizer's form asks for: people, tents, width and depth with the ropes, a contact, and a sketch, all on one sheet. */
@Suppress("DEPRECATION") // The replacement clipboard has no common way to put plain text on it.
@Composable
internal fun ApplicationDialog(
    project: PlannerProject,
    presets: List<TentPreset>,
    savedContact: Contact,
    actions: ApplicationActions,
    /** Draws the sketch for the sheet. */
    render: (sketch: PlannerProject, scale: SheetScale) -> ImageBitmap,
    onDismiss: () -> Unit,
) {
    val needs = remember(project, presets) { CampPlans.needs(project, presets) }
    val sketch = remember(project, presets) { CampPlans.sketch(project, presets) }
    val size = needs.area?.let { areaText(it) } ?: "–"
    var peopleText by rememberSaveable { mutableStateOf(CampPeople.headCount(project)?.toString().orEmpty()) }
    var name by rememberSaveable { mutableStateOf(savedContact.name) }
    var email by rememberSaveable { mutableStateOf(savedContact.email) }
    var phone by rememberSaveable { mutableStateOf(savedContact.phone) }
    val people = peopleText.toIntOrNull()?.takeIf { it > 0 }
    // A number of their own says nothing about the children.
    val children = if (people == CampPeople.coming(project).size) CampPeople.children(project) else 0
    val peopleWords =
        people?.let {
            when (children) {
                0 -> it.toString()
                1 -> stringResource(Res.string.application_children_one, it)
                else -> stringResource(Res.string.application_children, it, children)
            }
        }
    val contact = Contact(name.trim(), email.trim(), phone.trim())
    val summary =
        listOfNotNull(
            peopleWords?.let { stringResource(Res.string.application_people_text, it) },
            stringResource(Res.string.application_summary, needs.tents, needs.sails, size),
            if (needs.fires > 0) stringResource(Res.string.application_fires_line, needs.fires) else null,
        ).joinToString("\n")
    val clipboard = LocalClipboardManager.current
    var copied by remember(summary) { mutableStateOf(false) }
    val fonts = sheetFonts()
    val texts = sheetTexts(project, presets, needs, peopleWords, contact)
    val fileName = "${stringResource(Res.string.application_sheet)} ${project.fileName()}.pdf"

    // Nobody typed a number of their own: it keeps following the list.
    fun keep() = actions.onKeep(people.takeIf { project.people != null || it != CampPeople.headCount(project) }, contact)

    fun withSheet(use: (fileName: String, pdf: ByteArray) -> Unit) {
        keep()
        val pdf = ApplicationSheet(texts, fonts ?: return).toPdf(sketch, presets) { render(sketch, it) }
        use(fileName, pdf)
    }

    SheetDialog(
        Res.string.application,
        onDismiss = {
            keep()
            onDismiss()
        },
    ) {
        PlanPreview(sketch, presets, Modifier.fillMaxWidth().aspectRatio(1.4f), showRopes = true)
        Facts(needs, size)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(
                Res.string.application_people,
                peopleText,
                onChange = { typed -> peopleText = typed.filter { it in '0'..'9' }.take(4) },
                modifier = Modifier.weight(0.4f),
                keyboard = KeyboardType.Number,
            )
            Field(Res.string.application_contact_name, name, onChange = { name = it }, modifier = Modifier.weight(0.6f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(
                Res.string.application_contact_email,
                email,
                onChange = { email = it },
                modifier = Modifier.weight(0.6f),
                keyboard = KeyboardType.Email,
            )
            Field(
                Res.string.application_contact_phone,
                phone,
                onChange = { phone = it },
                modifier = Modifier.weight(0.4f),
                keyboard = KeyboardType.Phone,
                ime = ImeAction.Done,
            )
        }
        if (children > 0) Hint(stringResource(Res.string.application_people_text, peopleWords.orEmpty()))
        Hint(stringResource(Res.string.application_contact_text))
        if (needs.unmeasured > 0) {
            Text(
                stringResource(Res.string.application_unmeasured, needs.unmeasured),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        val wide = Modifier.fillMaxWidth().heightIn(min = 52.dp)
        val sharePdf = actions.onSharePdf
        if (sharePdf != null) {
            Button(onClick = { withSheet(sharePdf) }, enabled = fonts != null, modifier = wide) {
                Text(stringResource(Res.string.application_pdf_share))
            }
            OutlinedButton(onClick = { withSheet(actions.onExportPdf) }, enabled = fonts != null, modifier = wide) {
                Text(stringResource(Res.string.application_pdf))
            }
        } else {
            Button(onClick = { withSheet(actions.onExportPdf) }, enabled = fonts != null, modifier = wide) {
                Text(stringResource(Res.string.application_pdf))
            }
        }
        Hint(stringResource(Res.string.application_text))
        actions.onSharePng?.let { share ->
            OutlinedButton(onClick = { share(sketch) }, modifier = wide) { Text(stringResource(Res.string.share_sketch)) }
        }
        OutlinedButton(onClick = { actions.onExportPng(sketch) }, modifier = wide) { Text(stringResource(Res.string.application_png)) }
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(summary))
                copied = true
            },
            modifier = wide,
        ) { Text(stringResource(if (copied) Res.string.application_copied else Res.string.application_copy)) }
        if (!project.template && actions.onStatus != null) ApplicationStatus(project, actions.onStatus)
    }
}

/** Where the application stands, and the answer once it is there. */
@Composable
private fun ApplicationStatus(
    project: PlannerProject,
    onChange: (PlannerProject) -> Unit,
) {
    val wide = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    var settling by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (project.status == CampStatus.DRAFT) {
            TextButton(onClick = { onChange(project.withStatus(CampStatus.APPLIED)) }, modifier = wide) {
                Text(stringResource(Res.string.camp_mark_applied))
            }
        } else if (project.status == CampStatus.APPLIED) {
            Text(
                stringResource(Res.string.application_applied),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { if (project.startDate == null) settling = true else onChange(project.withStatus(CampStatus.SETTLED)) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(stringResource(Res.string.camp_settle)) }
                OutlinedButton(
                    onClick = { onChange(project.withStatus(CampStatus.DECLINED)) },
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                ) { Text(stringResource(Res.string.camp_mark_declined)) }
            }
        }
    }
    if (settling) {
        SettleDialog(
            project,
            onSettle = {
                settling = false
                onChange(it)
            },
            onDismiss = { settling = false },
        )
    }
}

/** Null until they are read, which takes a moment on the first use. */
@OptIn(ExperimentalResourceApi::class)
@Composable
private fun sheetFonts(): SheetFonts? {
    val environment = rememberResourceEnvironment()
    val fonts by produceState<SheetFonts?>(null) {
        suspend fun read(font: FontResource) = TrueTypeFont(getFontResourceBytes(environment, font))
        value = SheetFonts(read(Res.font.fraunces_semibold), read(Res.font.inter_regular), read(Res.font.inter_semibold))
    }
    return fonts
}

/** Everything on the sheet but the sketch; what is not known is left out. */
@Composable
private fun sheetTexts(
    project: PlannerProject,
    presets: List<TentPreset>,
    needs: CampNeeds,
    people: String?,
    contact: Contact,
): SheetTexts {
    val dates = if (project.startDate == null) "" else campDates(project)
    val space = needs.area?.let { stringResource(Res.string.application_space) to areaText(it) }
    val kinds = remember(presets) { presets.associateBy { it.id } }
    val counts =
        project.assets
            .mapNotNull { kinds[it.presetId] }
            .groupingBy { it }
            .eachCount()
    return SheetTexts(
        kicker = stringResource(Res.string.application_sheet),
        title = project.name,
        subtitle = listOf(dates, project.place).filter { it.isNotBlank() }.joinToString("  ·  "),
        facts =
            listOfNotNull(
                people?.let { stringResource(Res.string.application_people) to it },
                stringResource(Res.string.application_tents) to needs.tents.toString(),
                stringResource(Res.string.application_sails) to needs.sails.toString(),
                stringResource(Res.string.application_fires) to needs.fires.toString(),
                space,
            ),
        contactTitle = stringResource(Res.string.application_contact),
        contact = listOf(contact.name, contact.email, contact.phone).filter { it.isNotEmpty() },
        tentsTitle = stringResource(Res.string.application_tent_list),
        tents = counts.map { (preset, count) -> "$count × ${presetDisplayName(preset)}" },
        sketchTitle = stringResource(Res.string.application_sketch),
        sketchNote = stringResource(Res.string.application_sketch_note),
    )
}

@Composable
private fun Facts(
    needs: CampNeeds,
    size: String,
) {
    val facts =
        listOf(
            Res.string.application_size to size,
            Res.string.application_tents to needs.tents.toString(),
            Res.string.application_sails to needs.sails.toString(),
            Res.string.application_fires to needs.fires.toString(),
        )
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            facts.forEachIndexed { i, (label, value) ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(value, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun Field(
    label: StringResource,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    ime: ImeAction = ImeAction.Next,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(MAX_FIELD_LENGTH)) },
        singleLine = true,
        label = { Text(stringResource(label), maxLines = 1) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime),
        modifier = modifier,
    )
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

private const val MAX_FIELD_LENGTH = 80

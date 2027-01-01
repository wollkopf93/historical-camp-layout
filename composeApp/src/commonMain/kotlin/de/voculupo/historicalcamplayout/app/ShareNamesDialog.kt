package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.export_file
import lagerplaner.composeapp.generated.resources.export_png
import lagerplaner.composeapp.generated.resources.setup_export
import lagerplaner.composeapp.generated.resources.setup_share
import lagerplaner.composeapp.generated.resources.share_file
import lagerplaner.composeapp.generated.resources.share_names
import lagerplaner.composeapp.generated.resources.share_names_file
import lagerplaner.composeapp.generated.resources.share_names_image
import lagerplaner.composeapp.generated.resources.share_names_setup
import lagerplaner.composeapp.generated.resources.share_png
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The ways a plan leaves the app that could carry the names of the people along. */
internal enum class Handover(
    val title: StringResource,
    /** What leaving the names out means. */
    val text: StringResource,
) {
    SHARE_IMAGE(Res.string.share_png, Res.string.share_names_image),
    EXPORT_IMAGE(Res.string.export_png, Res.string.share_names_image),
    SHARE_FILE(Res.string.share_file, Res.string.share_names_file),
    EXPORT_FILE(Res.string.export_file, Res.string.share_names_file),

    /** Everything there is, mostly for another device of the same person: here the names go along unless switched off. */
    SHARE_SETUP(Res.string.setup_share, Res.string.share_names_setup),
    EXPORT_SETUP(Res.string.setup_export, Res.string.share_names_setup),
}

/** Asked while there are people on the plan; the user decides each time whether their names go along. */
@Composable
internal fun ShareNamesDialog(
    handover: Handover,
    onConfirm: (withNames: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var withNames by remember { mutableStateOf(handover == Handover.SHARE_SETUP || handover == Handover.EXPORT_SETUP) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(handover.title)) },
        text = {
            SwitchRow(stringResource(Res.string.share_names), stringResource(handover.text), withNames, onChange = { withNames = it })
        },
        confirmButton = { Button(onClick = { onConfirm(withNames) }) { Text(stringResource(handover.title)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** A switch with what it does below its name; the whole row can be tapped. */
@Composable
internal fun SwitchRow(
    title: String,
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(checked, role = Role.Switch, onValueChange = onChange)
                .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = null, colors = appSwitchColors())
    }
}

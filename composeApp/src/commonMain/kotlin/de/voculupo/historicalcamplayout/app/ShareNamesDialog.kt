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
import lagerplaner.composeapp.generated.resources.share_file
import lagerplaner.composeapp.generated.resources.share_names
import lagerplaner.composeapp.generated.resources.share_names_file
import lagerplaner.composeapp.generated.resources.share_names_image
import lagerplaner.composeapp.generated.resources.share_png
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The ways a plan leaves the app that could carry the names of the people along. */
internal enum class Handover(
    val title: StringResource,
    val isImage: Boolean,
) {
    SHARE_IMAGE(Res.string.share_png, true),
    EXPORT_IMAGE(Res.string.export_png, true),
    SHARE_FILE(Res.string.share_file, false),
    EXPORT_FILE(Res.string.export_file, false),
}

/** Asked while there are people on the plan; their names only go along when the user says so each time. */
@Composable
internal fun ShareNamesDialog(
    handover: Handover,
    onConfirm: (withNames: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var withNames by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(handover.title)) },
        text = {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .toggleable(withNames, role = Role.Switch, onValueChange = { withNames = it })
                        .heightIn(min = 56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(
                        stringResource(Res.string.share_names),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        stringResource(if (handover.isImage) Res.string.share_names_image else Res.string.share_names_file),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(checked = withNames, onCheckedChange = null, colors = appSwitchColors())
            }
        },
        confirmButton = { Button(onClick = { onConfirm(withNames) }) { Text(stringResource(handover.title)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

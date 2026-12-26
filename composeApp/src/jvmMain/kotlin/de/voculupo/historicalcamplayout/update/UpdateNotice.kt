package de.voculupo.historicalcamplayout.update

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.app.AnimatedValue
import de.voculupo.historicalcamplayout.app.Motion
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.update_available
import lagerplaner.composeapp.generated.resources.update_available_text
import lagerplaner.composeapp.generated.resources.update_download_page
import lagerplaner.composeapp.generated.resources.update_downloading
import lagerplaner.composeapp.generated.resources.update_failed
import lagerplaner.composeapp.generated.resources.update_failed_text
import lagerplaner.composeapp.generated.resources.update_install
import lagerplaner.composeapp.generated.resources.update_installing
import lagerplaner.composeapp.generated.resources.update_later
import lagerplaner.composeapp.generated.resources.update_news
import org.jetbrains.compose.resources.stringResource

/** The update card over the app; it does not block planning. */
@Composable
internal fun UpdateNotice(
    state: UpdateState,
    onInstall: (Update) -> Unit,
    onOpenPage: (Update) -> Unit,
    onLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedValue(state.takeIf { it != UpdateState.None }, modifier, enter = Motion.fromBottom, exit = Motion.toBottom) {
        UpdateCard(state = it, onInstall = onInstall, onOpenPage = onOpenPage, onLater = onLater)
    }
}

@Composable
private fun UpdateCard(
    state: UpdateState,
    onInstall: (Update) -> Unit,
    onOpenPage: (Update) -> Unit,
    onLater: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.width(380.dp).animateContentSize().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (state) {
                UpdateState.None -> {}

                is UpdateState.Available -> {
                    Text(stringResource(Res.string.update_available, state.update.version), style = MaterialTheme.typography.titleMedium)
                    if (state.update.news.isNotEmpty()) News(state.update.news)
                    Text(
                        stringResource(Res.string.update_available_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Actions(
                        dismiss = stringResource(Res.string.update_later),
                        onDismiss = onLater,
                        confirm = stringResource(Res.string.update_install),
                        onConfirm = { onInstall(state.update) },
                    )
                }

                is UpdateState.Downloading -> {
                    Message(stringResource(Res.string.update_downloading, state.update.version))
                    LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                    Actions(dismiss = stringResource(Res.string.cancel), onDismiss = onLater)
                }

                UpdateState.Installing -> {
                    Message(stringResource(Res.string.update_installing))
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                is UpdateState.Failed -> {
                    Message(stringResource(Res.string.update_failed), stringResource(Res.string.update_failed_text))
                    Actions(
                        dismiss = stringResource(Res.string.update_later),
                        onDismiss = onLater,
                        confirm = stringResource(Res.string.update_download_page),
                        onConfirm = { onOpenPage(state.update) },
                    )
                }
            }
        }
    }
}

/** Cuts through a line, which shows that there is more to scroll to. */
private val MAX_NEWS_HEIGHT = 210.dp

@Composable
private fun News(news: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(Res.string.update_news), style = MaterialTheme.typography.labelLarge)
        Column(
            modifier = Modifier.heightIn(max = MAX_NEWS_HEIGHT).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            news.forEach { entry ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium)
                    Text(entry, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun Message(
    title: String,
    text: String? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (text != null) {
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Actions(
    dismiss: String,
    onDismiss: () -> Unit,
    confirm: String? = null,
    onConfirm: () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onDismiss) { Text(dismiss) }
        if (confirm != null) Button(onClick = onConfirm) { Text(confirm) }
    }
}

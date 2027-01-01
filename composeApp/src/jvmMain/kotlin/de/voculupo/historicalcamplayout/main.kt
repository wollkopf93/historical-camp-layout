package de.voculupo.historicalcamplayout

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.lifecycle.viewmodel.compose.viewModel
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.di.startAppKoin
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.sync.OpenedInvitation
import de.voculupo.historicalcamplayout.sync.SyncViewModel
import de.voculupo.historicalcamplayout.sync.firebase.desktopCloud
import de.voculupo.historicalcamplayout.update.InstalledApp
import de.voculupo.historicalcamplayout.update.UpdateNotice
import de.voculupo.historicalcamplayout.update.Updater
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.already_running
import org.jetbrains.compose.resources.getString
import org.koin.core.parameter.parametersOf
import org.koin.mp.KoinPlatform
import java.awt.Desktop
import java.net.URI
import javax.swing.JOptionPane

/** Only macOS hands links to a running app, and only to an installed one. Elsewhere the user pastes them. */
private fun receiveLinks() {
    if (!Desktop.isDesktopSupported()) return
    val desktop = Desktop.getDesktop()
    if (!desktop.isSupported(Desktop.Action.APP_OPEN_URI)) return
    desktop.setOpenURIHandler {
        OpenedInvitation.open(it.uri.toString())
        if (desktop.isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) desktop.requestForeground(true)
    }
}

fun main() {
    if (!AppLock.claim(campFolder)) {
        val message = runBlocking { getString(Res.string.already_running) }
        JOptionPane.showMessageDialog(null, message, "Lagerplaner", JOptionPane.INFORMATION_MESSAGE)
        return
    }
    receiveLinks()
    startAppKoin()
    val koin = KoinPlatform.getKoin()
    application {
        // Created here (not inside App) so the close handler can flush the last edits to disk.
        val viewModel = remember { koin.get<PlannerViewModel>() }
        val cloud = remember { desktopCloud(campFolder) }
        var syncViewModel by remember { mutableStateOf<SyncViewModel?>(null) }
        var warnedUnsaved by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val updater =
            remember {
                InstalledApp.current()?.let { app ->
                    koin.get<Updater> { parametersOf(app, scope) }
                }
            }
        LaunchedEffect(updater) { updater?.check() }
        Window(
            onCloseRequest = {
                // Autosave is debounced; this catches edits from the last second before closing. When that fails
                // the window stays open once, so the user sees the message and can export; closing again exits.
                if (viewModel.saveProject() || warnedUnsaved) {
                    scope.launch {
                        syncViewModel?.sendAll()
                        exitApplication()
                    }
                } else {
                    warnedUnsaved = true
                }
            },
            title = if (isDebug) "Lagerplaner Test" else "Lagerplaner",
            state =
                rememberWindowState(
                    width = 1920.dp,
                    height = 1200.dp,
                ),
        ) {
            App(viewModel = viewModel, sync = { planner ->
                cloud?.let { viewModel { planner.syncWith(it) } }.also { syncViewModel = it }
            }) {
                if (updater != null) {
                    val updateState by updater.state.collectAsState()
                    UpdateNotice(
                        state = updateState,
                        onInstall = { updater.install(it, save = viewModel::saveProject, exit = ::exitApplication) },
                        onOpenPage = { runCatching { Desktop.getDesktop().browse(URI(it.page)) } },
                        onLater = updater::later,
                        // Above the zoom buttons in the corner.
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 80.dp),
                    )
                }
            }
        }
    }
}

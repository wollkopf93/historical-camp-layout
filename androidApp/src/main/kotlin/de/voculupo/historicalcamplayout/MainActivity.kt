package de.voculupo.historicalcamplayout

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.viewmodel.compose.viewModel
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.sync.OpenedInvitation
import de.voculupo.historicalcamplayout.sync.firebase.AndroidSync

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // The app itself picks dark or light icons for each screen (SystemBarIcons).
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AndroidFilePicker.register(this)
        AndroidSync.register(this)
        // Not again after a rotation, or when the user comes back to the app from the list of recent ones.
        val isNew = savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0
        if (isNew) openLink(intent)

        setContent {
            App(sync = { AndroidSync.viewModel(it) })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLink(intent)
    }

    private fun openLink(intent: Intent) {
        intent.dataString?.let(OpenedInvitation::open)
    }
}

@Preview
@Composable
private fun AppAndroidPreview() {
    App(viewModel = viewModel { PlannerViewModel(PreviewStorage) })
}

/** The preview runs without the Application class, so there is no Koin and no database. */
private object PreviewStorage : ProjectStorage {
    override fun saveProject(project: PlannerProject) = Unit

    override fun loadProjects(): List<PlannerProject> = emptyList()

    override fun deleteProject(id: String) = Unit

    override fun exportProjectFile(
        fileName: String,
        text: String,
        onFailed: () -> Unit,
    ) = Unit

    override fun importProjectFile(onImported: (String?) -> Unit) = Unit

    override fun saveInventory(presets: List<TentPreset>) = Unit

    override fun loadInventory(): List<TentPreset>? = null

    override fun saveSeenHints(hints: Set<String>) = Unit

    override fun loadSeenHints(): Set<String>? = null

    override fun saveSettings(settings: AppSettings) = Unit

    override fun loadSettings(): AppSettings? = null

    override fun exportProjectPng(
        image: ImageBitmap,
        onFailed: () -> Unit,
    ) = Unit

    override fun exportPdf(
        fileName: String,
        pdf: ByteArray,
        onFailed: () -> Unit,
    ) = Unit
}

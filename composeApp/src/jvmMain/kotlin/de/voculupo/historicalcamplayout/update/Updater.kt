package de.voculupo.historicalcamplayout.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files

private const val LATEST_RELEASE = "https://api.github.com/repos/wollkopf93/historical-camp-layout/releases/latest"

internal sealed interface UpdateState {
    data object None : UpdateState

    data class Available(
        val update: Update,
    ) : UpdateState

    data class Downloading(
        val update: Update,
        val progress: Float,
    ) : UpdateState

    data object Installing : UpdateState

    data class Failed(
        val update: Update,
    ) : UpdateState
}

/** Looks for a new version once per start, and installs it when the user agrees. */
internal class Updater(
    private val app: InstalledApp,
    private val scope: CoroutineScope,
    releases: ReleaseDownload,
    private val latestRelease: suspend () -> String = { releases.text(LATEST_RELEASE) },
    private val download: suspend (ReleaseAsset, File, (Float) -> Unit) -> Unit = releases::file,
    private val prepare: (InstalledApp, Update, File) -> ProcessBuilder = UpdateInstaller::prepare,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.None)
    val state: StateFlow<UpdateState> = _state.asStateFlow()
    private var job: Job? = null

    /** Stays silent on any failure: being offline is normal on a camp site. */
    suspend fun check() {
        val update =
            try {
                withContext(Dispatchers.IO) { ReleaseCheck.findUpdate(latestRelease(), app.version, app.system) }
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") _: Exception,
            ) {
                null
            }
        if (update != null) _state.value = UpdateState.Available(update)
    }

    /**
     * Downloads and installs [update]. [save] must store the user's work; the update stops when it returns false.
     * [exit] closes the app, after which the new version starts.
     */
    fun install(
        update: Update,
        save: () -> Boolean,
        exit: () -> Unit,
    ) {
        if (job?.isActive == true) return
        _state.value = UpdateState.Downloading(update, 0f)
        job =
            scope.launch {
                val folder = withContext(Dispatchers.IO) { Files.createTempDirectory("lagerplaner-update").toFile() }
                try {
                    val file = File(folder, update.installer.name)
                    withContext(Dispatchers.IO) {
                        download(update.installer, file) { progress ->
                            // A last report can come in after the user cancelled.
                            _state.update { if (it is UpdateState.Downloading) UpdateState.Downloading(update, progress) else it }
                        }
                    }
                    _state.value = UpdateState.Installing
                    val finish = withContext(Dispatchers.IO) { prepare(app, update, file) }
                    // Only now: the user may have kept planning during the download.
                    if (save()) {
                        finish.start()
                        exit()
                    } else {
                        folder.deleteRecursively()
                        _state.value = UpdateState.Available(update)
                    }
                } catch (e: CancellationException) {
                    folder.deleteRecursively()
                    throw e
                } catch (
                    @Suppress("TooGenericExceptionCaught") _: Exception,
                ) {
                    folder.deleteRecursively()
                    _state.value = UpdateState.Failed(update)
                }
            }
    }

    /** Hides the notice until the next start, and stops a running download. */
    fun later() {
        job?.cancel()
        _state.value = UpdateState.None
    }
}

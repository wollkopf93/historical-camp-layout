package de.voculupo.historicalcamplayout.di

import de.voculupo.historicalcamplayout.JvmProjectStorage
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.update.ReleaseDownload
import de.voculupo.historicalcamplayout.update.Updater
import de.voculupo.historicalcamplayout.update.releaseHttpClient
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val platformModule: Module =
    module {
        single<ProjectStorage> { JvmProjectStorage() }
        single { ReleaseDownload(releaseHttpClient()) }
        // Parameters: the installed app and the scope the update runs in.
        factory { parameters -> Updater(app = parameters.get(), scope = parameters.get(), releases = get()) }
    }

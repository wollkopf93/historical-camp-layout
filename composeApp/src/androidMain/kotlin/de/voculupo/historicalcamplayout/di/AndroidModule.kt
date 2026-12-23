package de.voculupo.historicalcamplayout.di

import android.content.Context
import de.voculupo.historicalcamplayout.AndroidProjectStorage
import de.voculupo.historicalcamplayout.ProjectStorage
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual val platformModule: Module =
    module {
        single<ProjectStorage> { AndroidProjectStorage(androidContext()) }
    }

/** For the Application class, which does not need to know Koin. */
fun startAppKoin(context: Context) = startAppKoin { androidContext(context) }

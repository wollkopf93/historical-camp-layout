package de.voculupo.historicalcamplayout.di

import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

internal val appModule = module { viewModelOf(::PlannerViewModel) }

/** What each system does in its own way: storage, and on the desktop the updater. */
internal expect val platformModule: Module

/** Called once per process, before the first screen. */
internal fun startAppKoin(platform: KoinApplication.() -> Unit = {}) {
    startKoin {
        platform()
        modules(appModule, platformModule)
    }
}

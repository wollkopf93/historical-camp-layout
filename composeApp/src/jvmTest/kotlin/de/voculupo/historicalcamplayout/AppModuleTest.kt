package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.di.appModule
import de.voculupo.historicalcamplayout.di.platformModule
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.update.DesktopSystem
import de.voculupo.historicalcamplayout.update.InstalledApp
import de.voculupo.historicalcamplayout.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class AppModuleTest {
    /** Koin finds a missing definition only when it is asked for one. The storage is replaced, so no real camps are touched. */
    @Test
    fun everythingTheDesktopAppAsksForIsDefined() {
        val storage = InMemoryStorage().apply { saveProject(PlannerProject(id = "a", name = "A")) }
        val koin = koinApplication { modules(appModule, platformModule, module { single<ProjectStorage> { storage } }) }.koin
        assertEquals(
            "A",
            koin
                .get<PlannerViewModel>()
                .uiState.value.project.name,
        )
        val app = InstalledApp("1.0.3", File("/opt/lagerplaner/bin/Lagerplaner"), DesktopSystem.LINUX)
        koin.get<Updater> { parametersOf(app, CoroutineScope(Dispatchers.Default)) }
    }
}

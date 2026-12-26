package de.voculupo.historicalcamplayout.update

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.InMemoryStorage
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class UpdateNoticeUiTest {
    private val locale = Locale.getDefault()
    private val update =
        Update("1.0.4", "https://example.org", ReleaseAsset("app.msi", "https://example.org/app.msi", 5), listOf("New tents."))

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restoreLocale() = Locale.setDefault(locale)

    @Test
    fun noticeWaitsForTheIntroAndOffersTheUpdate() {
        val clicks = mutableListOf<String>()
        var state by mutableStateOf<UpdateState>(UpdateState.Available(update))
        runDesktopComposeUiTest(width = 1280, height = 800) {
            val vm = PlannerViewModel(InMemoryStorage().apply { seenHints = emptySet() })
            setContent {
                App(viewModel = vm) {
                    UpdateNotice(
                        state = state,
                        onInstall = { clicks += "install" },
                        onOpenPage = { clicks += "page" },
                        onLater = { clicks += "later" },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(24.dp),
                    )
                }
            }
            onNodeWithText("Version 1.0.4 is available").assertDoesNotExist()
            vm.finishIntro()
            onNodeWithText("Version 1.0.4 is available").assertIsDisplayed()
            onNodeWithText("New tents.").assertIsDisplayed()
            onNodeWithText("Update").performClick()
            onNodeWithText("Later").performClick()

            state = UpdateState.Downloading(update, 0.4f)
            onNodeWithText("Downloading version 1.0.4").assertIsDisplayed()
            onNodeWithText("Cancel").performClick()

            state = UpdateState.Failed(update)
            onNodeWithText("Open download page").performClick()

            state = UpdateState.None
            onNodeWithText("Later").assertDoesNotExist()
        }
        assertEquals(listOf("install", "later", "later", "page"), clicks)
    }
}

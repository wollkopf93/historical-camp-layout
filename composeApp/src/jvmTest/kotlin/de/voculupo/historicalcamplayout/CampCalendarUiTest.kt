package de.voculupo.historicalcamplayout

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import de.voculupo.historicalcamplayout.app.CampCalendar
import de.voculupo.historicalcamplayout.app.CampsScreen
import de.voculupo.historicalcamplayout.features.planner.state.CampsUiState
import de.voculupo.historicalcamplayout.features.planner.state.CampsViewModel
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The calendar turns by swiping, and goes back no further than the oldest camp. */
@OptIn(ExperimentalTestApi::class)
class CampCalendarUiTest {
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private val old = PlannerProject(id = "old", name = "Old fair", startDate = LocalDate(2026, 11, 6))
    private val next = PlannerProject(id = "next", name = "Market", startDate = LocalDate(2027, 1, 8))
    private var camps by mutableStateOf(listOf(old, next))

    private fun calendar(test: DesktopComposeUiTest.() -> Unit) =
        runDesktopComposeUiTest(width = 411, height = 915) {
            setContent {
                Box(Modifier.verticalScroll(rememberScrollState())) {
                    CampCalendar(camps, LocalDate(2026, 12, 23), onOpen = {}, listMonth = true)
                }
            }
            test()
        }

    private fun DesktopComposeUiTest.swipe(back: Boolean) {
        onRoot().performTouchInput { if (back) swipeRight(width * 0.2f, width * 0.8f) else swipeLeft(width * 0.8f, width * 0.2f) }
        waitForIdle()
    }

    @Test
    fun aSwipeTurnsTheMonth_alsoAcrossTheYear() =
        calendar {
            onNodeWithText("January 2027").assertIsDisplayed()
            swipe(back = false)
            onNodeWithText("February 2027").assertIsDisplayed()
            onNodeWithContentDescription("February").assertIsSelected()
            swipe(back = true)
            swipe(back = true)
            onNodeWithText("December 2026").assertIsDisplayed()
            onNodeWithText("2026").assertIsDisplayed()
        }

    /** January 2027 touches five weeks, February exactly four (one of them with two camps), May six. */
    @Test
    fun nothingBelowMoves_whileAMonthTurns() =
        calendar {
            camps = camps +
                listOf("a", "b").map { PlannerProject(id = it, name = it, startDate = LocalDate(2027, 2, 9)) }
            waitForIdle()

            fun legendTop() = onNodeWithText("Settled").fetchSemanticsNode().boundsInRoot.top
            val before = legendTop()
            mainClock.autoAdvance = false
            repeat(4) { month ->
                onRoot().performTouchInput { swipeLeft(width * 0.8f, width * 0.2f) }
                repeat(60) { frame ->
                    mainClock.advanceTimeByFrame()
                    assertEquals(before, legendTop(), 0.5f, "swipe $month, frame $frame")
                }
            }
            mainClock.autoAdvance = true
            waitForIdle()
            onNodeWithText("May 2027").assertIsDisplayed()
        }

    @Test
    fun theOldestCampIsTheEnd() =
        calendar {
            repeat(4) { swipe(back = true) }
            onNodeWithText("November 2026").assertIsDisplayed()
            onNodeWithContentDescription("October").assertIsNotEnabled()
            onNodeWithContentDescription("December").assertIsEnabled()
            onNodeWithContentDescription("Previous year").assertIsNotEnabled()
        }

    @Test
    fun aYearBackStopsAtTheOldestCamp() =
        calendar {
            onNodeWithContentDescription("Previous year").performClick()
            waitForIdle()
            onNodeWithText("November 2026").assertIsDisplayed()
            onNodeWithContentDescription("Next year").performClick()
            waitForIdle()
            onNodeWithText("November 2027").assertIsDisplayed()
        }

    @Test
    fun theMonthStaysWhenTheOldestCampGoes() =
        calendar {
            swipe(back = false)
            camps = listOf(next)
            waitForIdle()
            onNodeWithText("February 2027").assertIsDisplayed()
            camps = listOf(next, old)
            waitForIdle()
            onNodeWithText("February 2027").assertIsDisplayed()
        }

    @Test
    fun theMonthStaysWhenSwitchingToTheListAndBack() =
        runDesktopComposeUiTest(width = 411, height = 915) {
            val vm = PlannerViewModel(InMemoryStorage().apply { listOf(old, next).forEach(::saveProject) })
            setContent {
                val state by vm.uiState.collectAsState()
                CampsScreen(
                    CampsUiState(state.camps, state.presets),
                    remember { CampsViewModel(vm.session) },
                    LocalDate(2026, 12, 23),
                    onEditCamp = {},
                )
            }
            onNodeWithText("Calendar").performClick()
            waitForIdle()
            swipe(back = false)
            onNodeWithText("February 2027").assertIsDisplayed()
            onNodeWithText("List").performClick()
            waitForIdle()
            onNodeWithText("Calendar").performClick()
            waitForIdle()
            onNodeWithText("February 2027").assertIsDisplayed()
        }
}

package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlinx.datetime.LocalDate
import kotlin.test.Test

/** The intro, the camp overview and its dialogs. See [VisualRegression]. */
@OptIn(ExperimentalTestApi::class)
class CampsVisualRegressionTest : VisualRegression() {
    private fun firstStart() = planner { seenHints = emptySet() }

    private fun noCamps() = planner().apply { camps.showOverview() }

    @Test
    fun desktopIntro() = desktop("intro", firstStart())

    @Test
    fun phoneIntro() = phone("intro", firstStart())

    @Test
    fun desktopCampsEmpty() = desktop("camps-empty", noCamps())

    @Test
    fun phoneCampsEmpty() = phone("camps-empty", noCamps())

    @Test
    fun desktopCamps() = desktop("camps", season())

    @Test
    fun phoneCamps() = phone("camps", season())

    @Test
    fun phoneCampsPast() = phone("camps-past", season()) { onNodeWithText("Vergangene").performScrollTo().performClick() }

    @Test
    fun phoneCampsCalendar() = phone("camps-calendar", season()) { press("Kalender") }

    @Test
    fun phoneCampMenu() = phone("camp-menu", season()) { pressIcon("Mehr zu Burgfest") }

    @Test
    fun phoneCampNew() = phone("camp-new", season()) { pressIcon("Neues Lager") }

    @Test
    fun phoneCampEdit() =
        phone("camp-edit", season()) {
            pressIcon("Mehr zu Frühlingsmarkt")
            press("Angaben bearbeiten")
        }

    /** In the past, because the calendar marks the real today. */
    @Test
    fun phoneCampDates() =
        phone("camp-dates", saved(planned("Burgfest", LocalDate(2025, 5, 28), LocalDate(2025, 5, 30))).apply { camps.showOverview() }) {
            press("Vergangene")
            pressIcon("Mehr zu Burgfest")
            press("Angaben bearbeiten")
            press("28.–30. Mai 2025")
        }

    @Test
    fun phoneCampTemplate() =
        phone("camp-template", season()) {
            pressIcon("Mehr zu Burgfest")
            press("Als Vorlage speichern")
        }

    @Test
    fun desktopInfo() = desktop("info", season()) { openInfo() }

    @Test
    fun phoneInfo() = phone("info", season()) { openInfo() }

    @Test
    fun phoneInfoLicense() =
        phone("info-license", season()) {
            openInfo()
            onNodeWithText("Koin, Stately").performScrollTo().performClick()
            waitForText("Apache License", substring = true)
        }

    private fun DesktopComposeUiTest.openInfo() {
        onNodeWithText("Über Lagerplaner").performScrollTo().performClick()
        settle()
    }

    @Test
    fun phoneCampDelete() =
        phone("camp-delete", season()) {
            pressIcon("Mehr zu Burgfest")
            press("Löschen")
        }
}

package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import kotlin.test.Test

/** The dialogs over the planner. See [VisualRegression]. */
@OptIn(ExperimentalTestApi::class)
class PlannerDialogsVisualRegressionTest : VisualRegression() {
    @Test
    fun desktopPlanPicker() = desktop("plan-picker", newCampWithEarlierPlans()) { press("Früheren Plan übernehmen") }

    @Test
    fun phonePlanPicker() = phone("plan-picker", newCampWithEarlierPlans()) { press("Früheren Plan übernehmen") }

    @Test
    fun desktopApplication() =
        desktop("application") {
            press("Burgfest ▾")
            press("Für die Bewerbung")
        }

    @Test
    fun phoneApplication() =
        phone("application") {
            press("Mehr")
            press("Für die Bewerbung")
        }

    @Test
    fun desktopMaterials() =
        desktop("materials") {
            press("Burgfest ▾")
            press("Materialliste")
        }

    @Test
    fun phoneMaterials() =
        phone("materials") {
            it.editMaterials(listOf(MaterialItem("Stangen 2,5 m", 14), MaterialItem("Ersatzheringe", 10), MaterialItem("Axt")))
            press("Mehr")
            press("Materialliste")
            onNodeWithText("Liste kopieren").performScrollTo()
        }

    @Test
    fun phoneSpacing() =
        phone("spacing") {
            press("Mehr")
            onNodeWithText("Abstände").performScrollTo().performClick()
        }

    @Test
    fun phoneTentType() =
        phone("tent-type") {
            it.selectFirst()
            settle()
            press("Sonnensegel 6×6 flach")
            onNodeWithText("Zelttyp bearbeiten").performScrollTo().performClick()
        }

    @Test
    fun desktopNewTentType() = desktop("new-tent-type") { press("Eigenes Zelt") }

    @Test
    fun phoneReset() =
        phone("reset") {
            press("Mehr")
            onNodeWithText("Projekt zurücksetzen").performScrollTo().performClick()
        }

    @Test
    fun phoneSiteTooTight() = phone("site-too-tight") { it.updateParcel(16f, 12f) }

    @Test
    fun phoneImportConflict() {
        val open = planned("Burgfest", null)
        phone("import-conflict", saved(open) { importResult = Result.success(open.copy(notes = "Holz")) }) {
            it.camps.importFile()
        }
    }

    @Test
    fun desktopNotice() =
        desktop("notice", saved(planned("Burgfest", null)) { importResult = Result.success(null) }) {
            press("Burgfest ▾")
            press("Import Datei")
        }
}

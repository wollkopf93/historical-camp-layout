package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.properties.formatMeters
import de.voculupo.historicalcamplayout.features.properties.parsePositive
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** From draft to applied to settled, starting from templates, and a site that turns out smaller. */
@OptIn(ExperimentalTestApi::class)
class CampStatusTest {
    private val systemLocale = Locale.getDefault()
    private val may = LocalDate(2027, 5, 1)

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private fun storage(vararg camps: PlannerProject) = InMemoryStorage().apply { camps.forEach(::saveProject) }

    private val PlannerViewModel.state get() = uiState.value

    /** Three round tents in a row on 40 x 30 m. */
    private fun row(id: String) =
        PlannerProject(
            id = id,
            name = id,
            parcel = Parcel(40f, 30f),
            assets = listOf(8f, 20f, 32f).mapIndexed { i, x -> PlacedAsset(id = "t$i", presetId = "round_4", position = Vec2(x, 15f)) },
        )

    @Test
    fun statusSurvivesTheFile_andOldFilesKeepTheirs() {
        val json = PlannerJson.json
        CampStatus.entries.forEach {
            val camp = PlannerProject(id = "a", startDate = may).withStatus(it)
            assertEquals(it, json.decodeFromString<PlannerProject>(json.encodeToString(camp)).status)
            assertEquals(it != CampStatus.SETTLED, camp.draft, "older versions read $it")
        }
        assertEquals(CampStatus.SETTLED, json.decodeFromString<PlannerProject>("""{"startDate":"2027-05-01"}""").status)
        assertEquals(CampStatus.DRAFT, json.decodeFromString<PlannerProject>("""{"startDate":"2027-05-01","draft":true}""").status)
    }

    @Test
    fun onlySettledCampsAreNext_andACopyStartsAsADraft() {
        val applied = PlannerProject(id = "a", startDate = may).withStatus(CampStatus.APPLIED)
        assertNull(CampSchedule.overview(listOf(applied), LocalDate(2027, 1, 1)).next)
        val storage = storage(applied)
        PlannerViewModel(storage).camps.duplicate("a", "(copy)")
        assertEquals(
            CampStatus.DRAFT,
            storage.camps.values
                .single { it.id != "a" }
                .status,
        )
    }

    @Test
    fun resetKeepsATemplateATemplate_andTheSite() {
        val vm = PlannerViewModel(storage(row("typical").copy(template = true)))
        vm.camps.open("typical")
        vm.resetProject()
        assertTrue(vm.state.project.template)
        assertEquals(Parcel(40f, 30f), vm.state.project.parcel)
        assertTrue(
            vm.state.project.assets
                .isEmpty(),
        )
    }

    @Test
    fun aSmallerSiteOffersToArrangeAnew_onlyWhenTentsCollide() {
        val vm = PlannerViewModel(storage(row("a")))
        vm.updateParcel(38f, 30f)
        assertFalse(vm.state.siteTooTight)
        vm.updateParcel(12f, 30f)
        assertTrue(vm.state.siteTooTight)

        val presets = vm.state.presets.associateBy { it.id }
        val request = PlannerDomainOps.rearrangeRequest(vm.state.project, presets)
        assertEquals(Parcel(12f, 30f), request.parcel)
        assertEquals(List(3) { "round_4" }, request.tentPresetIds)
        vm.autoSetup(request)
        assertEquals(3, vm.state.project.assets.size)
        assertEquals(0, vm.state.warnings.count { it.isError })
    }

    @Test
    fun tooTightDialog_undoesOrArrangesTheSameTents() {
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val vm = PlannerViewModel(storage(row("a")))
            setContent { App(viewModel = vm) }
            vm.updateParcel(12f, 30f)
            onNodeWithText("Too tight for this plan").assertIsDisplayed()
            onNodeWithText("Undo").performClick()
            waitForIdle()
            assertEquals(40f, vm.state.project.parcel.widthMeters)

            vm.updateParcel(12f, 30f)
            onNodeWithText("Arrange anew").performClick()
            onNodeWithText("Too tight for this plan").assertDoesNotExist()
            onNode(hasSetTextAction() and hasText("12")).assertIsDisplayed()
            onNodeWithText("Pick a tent").assertDoesNotExist()
        }
    }

    @Test
    fun arrangingAnewKeepsTheTents_lockedAndUnknownOnesStay() {
        val camp = row("a")
        val rope = AssetRope(0f, -2f, lengthMeters = 1.25f, outwardAngleDeg = 270f)
        val own =
            camp.assets[0].copy(label = "Smith", ropes = listOf(rope), safetyMarginMeters = 0.5f, showRopes = false, ownHeight = true)
        val locked = camp.assets[1].copy(label = "Entrance", position = Vec2(4f, 25f), isLocked = true, ownHeight = true)
        val unknown = PlacedAsset(id = "u", presetId = "gone", label = "Unknown", position = Vec2(8f, 4f))
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val vm = PlannerViewModel(storage(camp.copy(assets = listOf(own, locked, camp.assets[2], unknown))))
            setContent { App(viewModel = vm) }
            vm.updateParcel(8f, 30f)
            onNodeWithText("Arrange anew").performClick()
            onNodeWithText("Apply").performClick()
            waitUntil(timeoutMillis = 20_000) { vm.state.project.autoSetup != null }

            val arranged = vm.state.project
            val after = arranged.assets.associateBy { it.id }
            assertEquals(setOf("t0", "t1", "t2", "u"), after.keys)
            val moved = after.getValue("t0")
            assertEquals(own.copy(position = moved.position, rotationDeg = moved.rotationDeg), moved)
            assertEquals(locked, after.getValue("t1"))
            assertEquals(unknown, after.getValue("u"))
            assertEquals(0, vm.state.warnings.count { it.isError })
        }
    }

    @Test
    fun aTapOnATemplateStartsACamp_theMenuOpensItsPlan() {
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val vm = PlannerViewModel(storage(row("Typical").copy(template = true)))
            setContent { App(viewModel = vm) }
            onNodeWithText("Typical").performClick()
            onNodeWithText("With the plan of “Typical”").assertIsDisplayed()
            onNodeWithText("Cancel").performClick()
            assertTrue(vm.state.showCamps)
            onNodeWithContentDescription("More for Typical").performClick()
            onNodeWithText("Edit the template’s plan").performClick()
            waitForIdle()
            assertFalse(vm.state.showCamps)
            assertEquals("Typical", vm.state.project.id)
        }
    }

    @Test
    fun applyFromTheFigures_thenSettleWithADate() {
        val storage = storage(row("Fair"), row("Other"))
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val vm = PlannerViewModel(storage)
            vm.camps.open("Fair")
            setContent { App(viewModel = vm) }
            onNodeWithText("Fair ▾").performClick()
            onNodeWithText("For the application").performClick()
            onNodeWithText("Mark as applied").performScrollTo().performClick()
            onNodeWithText("Marked as applied", substring = true).assertExists()
            onNodeWithContentDescription("Close").performClick()
            onNodeWithContentDescription("Back to my camps").performClick()
            onNodeWithText("Applied").assertIsDisplayed()

            // Without a date, settling asks for one first.
            onNodeWithContentDescription("More for Fair").performClick()
            onNodeWithText("Settle").performClick()
            onNodeWithText("Apply").assertIsNotEnabled()
            onNodeWithText("Cancel").performClick()
            assertEquals(CampStatus.APPLIED, storage.camps.getValue("Fair").status)

            onNodeWithContentDescription("More for Fair").performClick()
            onNodeWithText("Mark as declined").performClick()
            onNode(hasText("Declined") and hasText("Fair")).assertIsDisplayed()
        }
        assertEquals(CampStatus.DECLINED, storage.camps.getValue("Fair").status)
    }

    /** From the overview to the sheet, and the answer is entered where the application was. */
    @Test
    fun theApplicationIsInTheMenuOfEachCamp() {
        val storage = storage(row("Fair").copy(startDate = LocalDate(2027, 5, 7)).withStatus(CampStatus.DRAFT), row("Other"))
        runDesktopComposeUiTest(width = 1280, height = 900) {
            setContent { App(viewModel = PlannerViewModel(storage), today = LocalDate(2027, 4, 1)) }
            onNodeWithContentDescription("More for Fair").performClick()
            onNodeWithText("For the application").performClick()
            onNodeWithText("Mark as applied").performScrollTo().performClick()
            onNodeWithText("Settle").performScrollTo().performClick()
            waitForIdle()
            assertEquals(CampStatus.SETTLED, storage.camps.getValue("Fair").status)
        }
    }

    @Test
    fun sizesUseTheDecimalSignOfTheLanguage() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals(listOf("25", "22,5", "0,25"), listOf(25f, 22.5f, 0.25f).map(::formatMeters))
            Locale.setDefault(Locale.ENGLISH)
            assertEquals("22.5", formatMeters(22.5f))
        } finally {
            Locale.setDefault(before)
        }
        assertEquals(22.5f, parsePositive("22,5"))
    }

    @Test
    fun theStartCardAsksForPlaceAndDate() {
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val vm = PlannerViewModel(InMemoryStorage())
            setContent { App(viewModel = vm) }
            onNodeWithText("Add place and dates").performClick()
            onNodeWithText("Settled").assertIsNotEnabled()
            onNode(hasSetTextAction() and hasText("Place")).performTextReplacement("Castle")
            onNodeWithText("Save").performClick()
            waitForIdle()
            assertEquals("Castle", vm.state.project.place)
            onNodeWithText("Add place and dates").assertDoesNotExist()
        }
    }
}

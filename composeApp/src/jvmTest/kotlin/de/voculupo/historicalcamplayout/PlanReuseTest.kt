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
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Templates, taking an earlier plan, and the figures for an application. */
@OptIn(ExperimentalTestApi::class)
class PlanReuseTest {
    private val presets = defaultPresets()
    private val presetsById = presets.associateBy { it.id }
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun english() = Locale.setDefault(Locale.ENGLISH)

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private val PlannerViewModel.state get() = uiState.value

    /** A camp with [tents] round tents in a row and one sun sail. */
    private fun camp(
        name: String,
        tents: Int,
        template: Boolean = false,
        start: LocalDate? = null,
    ): PlannerProject {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.updateParcel(80f, 40f)
        repeat(tents) { vm.placePresetAt("round_4", Vec2(6f + it * 9f, 8f)) }
        vm.placePresetAt("sun_sail_4x4_flat", Vec2(20f, 28f))
        return vm.state.project.copy(id = name, name = name, place = "Castle", notes = "wood", startDate = start, template = template)
    }

    private fun storage(vararg camps: PlannerProject) = InMemoryStorage().apply { camps.forEach(::saveProject) }

    @Test
    fun sailsAreNotCountedAsTents() {
        val needs = CampPlans.needs(camp("a", 3), presets)
        assertEquals(3 to 1, needs.tents to needs.sails)
    }

    @Test
    fun areaReachesTheOutermostPegs_notTheSite() {
        val camp = camp("a", 2)
        val area = assertNotNull(CampPlans.needs(camp, presets).area)
        val bodies = camp.assets.map { GeometryEngine.assetBodyAabb(it, presetsById.getValue(it.presetId)) }
        assertTrue(area.widthMeters > bodies.maxOf { it.right } - bodies.minOf { it.left }, "ropes are included")
        assertTrue(area.widthMeters < camp.parcel.widthMeters && area.heightMeters < camp.parcel.heightMeters)
        assertEquals(0f, area.widthMeters % 0.5f)
        assertNull(CampPlans.needs(PlannerProject(), presets).area)
    }

    @Test
    fun sketchHasTheSizeOfTheApplication_andNothingSticksOut() {
        val own = BlockZone("zone", listOf(Vec2(0f, 0f), Vec2(1f, 0f), Vec2(1f, 1f)))
        val pit = BlockZone(BlockZone.AUTO_ZONE_PREFIX + "1", listOf(Vec2(40f, 30f), Vec2(42f, 30f), Vec2(42f, 32f)))
        val camp = camp("a", 3).copy(blockZones = listOf(own, pit))
        val sketch = CampPlans.sketch(camp, presets)
        val bounds = assertNotNull(CampPlans.assetBounds(sketch, presets))
        assertEquals(CampPlans.needs(camp, presets).area, sketch.parcel)
        assertTrue(bounds.left > -0.02f && bounds.top > -0.02f)
        assertTrue(bounds.right < sketch.parcel.widthMeters + 0.02f && bounds.bottom < sketch.parcel.heightMeters + 0.02f)
        assertEquals(listOf(pit.id), sketch.blockZones.map { it.id }, "zones drawn for the old site stay out")
        assertTrue(
            sketch.blockZones
                .single()
                .points
                .all { it.x <= sketch.parcel.widthMeters + 0.02f },
        )
    }

    @Test
    fun ropesSwitchedOffStillCount() {
        val camp = camp("a", 2)
        val hidden = camp.copy(assets = camp.assets.map { it.copy(showRopes = false) })
        assertEquals(CampPlans.needs(camp, presets).area, CampPlans.needs(hidden, presets).area)
        assertEquals(CampPlans.sketch(camp, presets), CampPlans.sketch(hidden, presets))
    }

    @Test
    fun aLaneAcrossTheSiteDoesNotCount_andIsCutInTheSketch() {
        val camp = camp("a", 3)

        fun lane(
            id: String,
            x: Float,
        ) = BlockZone(
            BlockZone.AUTO_ZONE_PREFIX + id,
            listOf(Vec2(x, 0f), Vec2(x + 2f, 0f), Vec2(x + 2f, 40f), Vec2(x, 40f)),
            kind = FreeAreaKind.LANE,
        )
        val withLanes = camp.copy(blockZones = listOf(lane("inside", 10f), lane("beside", 70f)))
        assertEquals(CampPlans.needs(camp, presets).area, CampPlans.needs(withLanes, presets).area)
        val sketch = CampPlans.sketch(withLanes, presets)
        val lane = sketch.blockZones.single()
        assertTrue(lane.id.endsWith("inside"))
        assertTrue(lane.points.all { it.y > -0.02f && it.y < sketch.parcel.heightMeters + 0.02f })
    }

    @Test
    fun tentsOfUnknownTypeAreReported() {
        val camp = camp("a", 2)
        val unknown = camp.copy(assets = camp.assets.mapIndexed { i, a -> if (i == 0) a.copy(presetId = "gone") else a })
        assertEquals(0, CampPlans.needs(camp, presets).unmeasured)
        assertEquals(1, CampPlans.needs(unknown, presets).unmeasured)
    }

    @Test
    fun choicesPutFittingPlansFirst_andHideNothing() {
        val camps =
            listOf(camp("big", 6), camp("old", 3, start = LocalDate(2025, 5, 1)), camp("new", 3, start = LocalDate(2026, 5, 1))) +
                listOf(camp("typical", 4, template = true), camp("one", 1), PlannerProject(id = "empty"), camp("open", 3))
        val choices = CampPlans.choices(CampPlans.sources(camps, "open"), presetsById, 3..4)
        assertEquals(listOf("typical", "new", "old"), choices.matching.map { it.name })
        assertEquals(setOf("big", "one"), choices.others.map { it.name }.toSet())
    }

    @Test
    fun takingAPlanKeepsTheCampsDetails_andIsOneUndoStep() {
        val old = camp("old", 3)
        val vm = PlannerViewModel(storage(old, PlannerProject(id = "new", name = "Fair", place = "Lake")))
        vm.camps.open("new")
        vm.camps.takePlan("old")
        val project = vm.state.project
        assertEquals(listOf("new", "Fair", "Lake", ""), listOf(project.id, project.name, project.place, project.notes))
        assertEquals(old.assets to old.parcel, project.assets to project.parcel)
        vm.undo()
        assertTrue(
            vm.state.project.assets
                .isEmpty(),
        )
    }

    @Test
    fun aTemplateIsACopyWithoutMarket_thatLaterEditsDoNotTouch() {
        val storage = storage(camp("old", 2, start = LocalDate(2026, 5, 1)))
        val vm = PlannerViewModel(storage)
        vm.camps.saveAsTemplate("old", " Typical ")
        vm.placePresetAt("round_4", Vec2(40f, 20f))
        vm.saveProject()
        val template = storage.camps.values.single { it.template }
        assertEquals(listOf("Typical", "", ""), listOf(template.name, template.place, template.notes))
        assertNull(template.startDate)
        assertFalse(template.isDraft)
        assertEquals(3, template.assets.size)
        assertEquals(
            4,
            storage.camps
                .getValue("old")
                .assets.size,
        )
    }

    @Test
    fun templatesHaveTheirOwnGroup_andDoNotCountAsCampsAtStart() {
        val template = camp("typical", 2, template = true)
        val overview = CampSchedule.overview(listOf(template, camp("a", 1)), LocalDate(2026, 12, 22))
        assertEquals(listOf("typical") to listOf("a"), overview.templates.map { it.name } to overview.undated.map { it.name })
        assertEquals("a", PlannerViewModel(storage(template, camp("a", 1))).state.project.id)
        assertFalse(PlannerViewModel(storage(template, camp("a", 1))).state.showCamps)
        assertTrue(PlannerViewModel(storage(template)).state.showCamps)
    }

    @Test
    fun filesFromBeforeTemplatesStillLoad() {
        val old = PlannerJson.json.decodeFromString(PlannerProject.serializer(), """{"id":"a","name":"Old"}""")
        assertFalse(old.template)
    }

    @Test
    fun saveATemplateAndStartACampWithItThroughTheUi() {
        val storage = storage(camp("Market", 2), camp("Fair", 1))
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val vm = PlannerViewModel(storage)
            setContent { App(viewModel = vm) }
            onNodeWithContentDescription("More for Market").performClick()
            onNodeWithText("Save as template").performClick()
            onNodeWithText("Save").assertIsNotEnabled()
            onNode(hasSetTextAction() and hasText("Name")).performTextInput("Typical camp")
            onNodeWithText("Save").performClick()
            onNodeWithText("Templates").assertIsDisplayed()

            onNodeWithContentDescription("More for Typical camp").performClick()
            onNodeWithText("New camp with this plan").performClick()
            onNodeWithText("With the plan of “Typical camp”").assertIsDisplayed()
            onNode(hasSetTextAction() and hasText("Name")).performTextInput("Autumn")
            onNodeWithText("Create").performClick()
            waitForIdle()
            assertEquals("Autumn", vm.state.project.name)
            assertEquals(3, vm.state.project.assets.size)
            assertFalse(vm.state.project.template)
        }
    }

    @Test
    fun theNextCampHasTheMenuToo() {
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val next = camp("Fair", 1, start = LocalDate(2999, 5, 1))
            setContent { App(viewModel = PlannerViewModel(storage(next, camp("Market", 2)))) }
            onNodeWithText("Next camp", substring = true).assertIsDisplayed()
            onNodeWithContentDescription("More for Fair").performClick()
            onNodeWithText("Save as template").assertIsDisplayed()
        }
    }

    @Test
    fun startCardOffersEarlierPlans_andTheApplicationShowsTheFigures() {
        val storage = storage(camp("Market", 2), PlannerProject(id = "new", name = "Autumn"))
        runDesktopComposeUiTest(width = 1280, height = 900) {
            val vm = PlannerViewModel(storage)
            vm.camps.open("new")
            setContent { App(viewModel = vm) }
            onNodeWithText("Use an earlier plan").performClick()
            onNodeWithContentDescription("Minimum: one tent more").performClick()
            onNodeWithText("No earlier plan has that many tents. These come closest:").assertIsDisplayed()
            onNodeWithText("Market").performClick()
            waitForIdle()
            assertEquals(3, vm.state.project.assets.size)

            onNodeWithText("Autumn ▾").performClick()
            onNodeWithText("For the application").performClick()
            onNodeWithText("Save sketch as PNG").performScrollTo().assertIsDisplayed()
            onNodeWithText("Sun sails").performScrollTo().assertIsDisplayed()
            onNodeWithText("Copy details").performScrollTo().performClick()
            onNodeWithText("Copied").assertIsDisplayed()
        }
    }
}

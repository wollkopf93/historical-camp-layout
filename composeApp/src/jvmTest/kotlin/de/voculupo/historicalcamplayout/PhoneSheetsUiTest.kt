package de.voculupo.historicalcamplayout

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.canvas.PLANNER_CANVAS_TAG
import de.voculupo.historicalcamplayout.features.planner.canvas.centeredParcelOriginPx
import de.voculupo.historicalcamplayout.features.planner.canvas.parcelSizePx
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.coroutines.runBlocking
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.add_to_plan
import lagerplaner.composeapp.generated.resources.export_file
import lagerplaner.composeapp.generated.resources.inventory
import lagerplaner.composeapp.generated.resources.more
import lagerplaner.composeapp.generated.resources.search_preset
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The bottom sheets of the phone layout get out of the way of the plan. */
@OptIn(ExperimentalTestApi::class)
class PhoneSheetsUiTest {
    private fun text(res: StringResource) = runBlocking { getString(res) }

    private fun runApp(test: DesktopComposeUiTest.(PlannerViewModel) -> Unit) =
        runDesktopComposeUiTest(width = 411, height = 915) {
            val vm =
                PlannerViewModel(InMemoryStorage()).apply {
                    dismissStartCard()
                    // Tall, so that the open list leaves some of it free.
                    updateParcel(20f, 40f)
                    placePresetAt("round_4", Vec2(5f, 9f))
                    placePresetAt("round_4", Vec2(15f, 30f))
                    setSelection(emptySet())
                }
            setContent { App(viewModel = vm, isAndroid = true) }
            settle()
            test(vm)
        }

    private fun DesktopComposeUiTest.settle() {
        mainClock.advanceTimeBy(1500)
        waitForIdle()
    }

    private fun DesktopComposeUiTest.openTents() {
        onNodeWithText(text(Res.string.inventory)).performClick()
        settle()
        assertTrue(shows(Res.string.search_preset))
    }

    private fun DesktopComposeUiTest.shows(res: StringResource) = onAllNodesWithText(text(res)).fetchSemanticsNodes().isNotEmpty()

    private fun DesktopComposeUiTest.px(
        vm: PlannerViewModel,
        at: Vec2,
    ): Offset {
        val bounds = onNodeWithTag(PLANNER_CANVAS_TAG).fetchSemanticsNode().boundsInRoot
        val project = vm.uiState.value.project
        return centeredParcelOriginPx(Size(bounds.width, bounds.height), parcelSizePx(project)) +
            Offset(at.x, at.y) * project.pixelsPerMeter
    }

    @Test
    fun addingATent_closesTheList() =
        runApp { vm ->
            openTents()
            // Without the recently used, so the first tent is clear of the navigation.
            onNode(hasSetTextAction()).performTextInput("3")
            settle()
            onAllNodesWithContentDescription(text(Res.string.add_to_plan)).onFirst().performClick()
            settle()
            assertEquals(3, vm.uiState.value.project.assets.size)
            assertTrue(!shows(Res.string.search_preset))
        }

    /** The list lies over the lower half of the plan; while a tent is dragged out of it, that half can be reached. */
    @Test
    fun aTentDraggedOutOfTheList_landsWhereTheListWas() =
        runApp { vm ->
            openTents()
            onNode(hasSetTextAction()).performTextInput("3")
            settle()
            val add = onAllNodesWithContentDescription(text(Res.string.add_to_plan)).onFirst()
            val from = add.fetchSemanticsNode().boundsInRoot.center - Offset(200f, 0f)
            val to = px(vm, Vec2(10f, 22f))
            onRoot().performTouchInput {
                down(from)
                (1..10).forEach { moveTo(from + (to - from) * (it / 10f)) }
                up()
            }
            settle()
            val tents = vm.uiState.value.project.assets
            assertEquals(3, tents.size)
            assertTrue(GeometryEngine.distance(tents.last().position, Vec2(10f, 22f)) < 0.8f, "was ${tents.last().position}")
            assertTrue(!shows(Res.string.search_preset))
        }

    @Test
    fun tappingATentOnThePlan_picksItAndClosesTheList() =
        runApp { vm ->
            openTents()
            val tent = vm.uiState.value.project.assets[0]
            val at = px(vm, tent.position)
            onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput {
                down(at)
                up()
            }
            settle()
            assertEquals(setOf(tent.id), vm.uiState.value.selectedAssetIds)
            assertTrue(!shows(Res.string.search_preset))
        }

    @Test
    fun draggingATentOnThePlan_closesTheListOnlyAfterwards() =
        runApp { vm ->
            // Only a tent picked before can be moved.
            vm.setSelection(
                setOf(
                    vm.uiState.value.project.assets[0]
                        .id,
                ),
            )
            openTents()
            val from = px(vm, Vec2(5f, 9f))
            val step = Offset(vm.uiState.value.project.pixelsPerMeter / 2f, 0f)
            onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput {
                down(from)
                (1..10).forEach { moveTo(from + step * it.toFloat()) }
            }
            settle()
            assertTrue(shows(Res.string.search_preset))
            onNodeWithTag(PLANNER_CANVAS_TAG).performTouchInput { up() }
            settle()
            assertTrue(!shows(Res.string.search_preset))
            val x =
                vm.uiState.value.project.assets[0]
                    .position.x
            assertTrue(x in 9f..11f, "5 m to the right under the finger, was $x")
        }

    @Test
    fun theMoreSheet_closesWhenPulledDown_orWithADragBesideIt() =
        runApp {
            fun open() {
                onAllNodesWithText(text(Res.string.more)).onFirst().performClick()
                settle()
                assertTrue(shows(Res.string.export_file))
            }

            fun drag(from: Offset) {
                onRoot().performTouchInput {
                    down(from)
                    (1..10).forEach { moveTo(from + Offset(0f, 15f * it)) }
                    up()
                }
                settle()
            }
            open()
            // The sheet covers the lower 82 % of the screen.
            drag(Offset(200f, 915f * 0.18f + 12f))
            assertTrue(!shows(Res.string.export_file))
            open()
            drag(Offset(200f, 20f))
            assertTrue(!shows(Res.string.export_file))
        }
}

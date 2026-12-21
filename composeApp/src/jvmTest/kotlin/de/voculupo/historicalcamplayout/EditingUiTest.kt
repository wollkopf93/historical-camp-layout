package de.voculupo.historicalcamplayout

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.coroutines.runBlocking
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.deleted_snack
import lagerplaner.composeapp.generated.resources.ropes_section
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class EditingUiTest {
    private fun text(resource: StringResource) = runBlocking { getString(resource) }

    private fun DesktopComposeUiTest.snackbars() = onAllNodesWithText(text(Res.string.deleted_snack)).fetchSemanticsNodes().size

    @Test
    fun numberField_takesADecimalTypedKeyByKey() =
        runDesktopComposeUiTest(width = 1600, height = 1400) {
            val vm = PlannerViewModel(InMemoryStorage()).apply { placePresetAt("saxon_2x4", Vec2(8f, 8f)) }

            fun length() =
                vm.uiState.value.project.assets
                    .single()
                    .ropes[0]
                    .lengthMeters
            setContent { App(viewModel = vm) }
            onNodeWithText(text(Res.string.ropes_section)).performClick()
            waitForIdle()
            val found = onAllNodes(hasSetTextAction() and hasText("%.2f".format(length()))).onFirst()
            val id = found.fetchSemanticsNode().id
            val field = onNode(SemanticsMatcher("the rope length field") { it.id == id })
            field.performScrollTo()
            field.performClick()
            field.performTextClearance()
            "3.5".forEach { field.performTextInput(it.toString()) }
            waitForIdle()

            assertEquals(3.5f, length())
            assertEquals("3.5", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
        }

    @Test
    fun undoOffer_onlyForARealDelete_andOnlyUntilTheNextEdit() =
        runDesktopComposeUiTest(width = 1600, height = 1000) {
            val vm = PlannerViewModel(InMemoryStorage()).apply { placePresetAt("round_4", Vec2(5f, 5f)) }
            vm.toggleLockSelected()
            setContent { App(viewModel = vm) }
            waitForIdle()
            mainClock.autoAdvance = false

            fun delete() {
                onNodeWithContentDescription(text(Res.string.delete)).performClick()
                mainClock.advanceTimeBy(600)
            }
            delete()
            assertEquals(0, snackbars(), "a locked tent is not deleted")

            vm.toggleLockSelected()
            mainClock.advanceTimeBy(100)
            delete()
            assertEquals(1, snackbars())

            vm.placePresetAt("round_4", Vec2(9f, 9f))
            mainClock.advanceTimeBy(1000)
            assertEquals(0, snackbars(), "Undo would revert the new tent, not the delete")
        }
}

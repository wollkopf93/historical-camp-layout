package de.voculupo.historicalcamplayout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.features.properties.PresetDialog
import de.voculupo.historicalcamplayout.features.properties.SpacingDialog
import kotlin.test.Test

/** Rotating a phone rebuilds the screen; what was typed must still be there. */
@OptIn(ExperimentalTestApi::class)
class DialogRotationTest {
    @Test
    fun tentTypeDialog_keepsTheInput() =
        keepsInput("Mein Zelt") { PresetDialog(defaultPresets().first { it.id == "round_4" }, onConfirm = {}, onDismiss = {}) }

    @Test
    fun spacingDialog_keepsTheInput() = keepsInput("4.25") { SpacingDialog(SpacingRules(), onConfirm = {}, onDismiss = {}) }

    private fun keepsInput(
        typed: String,
        dialog: @Composable () -> Unit,
    ) = runDesktopComposeUiTest {
        fun registry(saved: Map<String, List<Any?>>?) = SaveableStateRegistry(saved) { true }
        var state by mutableStateOf<SaveableStateRegistry?>(registry(null))
        setContent {
            state?.let { CompositionLocalProvider(LocalSaveableStateRegistry provides it, content = dialog) }
        }
        onAllNodes(hasSetTextAction()).onFirst().performTextReplacement(typed)
        waitForIdle()
        val saved = state!!.performSave()
        state = null
        waitForIdle()
        state = registry(saved)
        waitForIdle()
        onNode(hasSetTextAction() and hasText(typed)).assertExists()
    }
}

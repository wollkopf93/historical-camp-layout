package de.voculupo.historicalcamplayout

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.features.planner.canvas.DraftView
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayout
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayoutResult
import de.voculupo.historicalcamplayout.features.properties.AutoSetupPreview
import de.voculupo.historicalcamplayout.features.properties.scenery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AutoSetupPreviewTest {
    private val presetsById = defaultPresets().associateBy { it.id }

    private fun draft(req: AutoSetupRequest): AutoLayoutResult {
        var n = 0
        return AutoLayout.generate(req, presetsById, emptyList(), emptyList(), checkActive = {}) { "$it${n++}" }
    }

    @Test
    fun joinedSails_leaveOutTheSameRopesAsOnThePlan() {
        val sails = List(2) { "sun_sail_6x6_flat" }
        val req = AutoSetupRequest(Parcel(30f, 22f), listOf("round_4"), sails, VisitorSide.BOTTOM, joinSails = true)
        val scenery = draft(req).scenery(presetsById)
        val onPlan = SailJoins.hiddenRopeIndices(PlannerProject(assets = scenery.assets), defaultPresets())
        assertTrue(onPlan.isNotEmpty(), "the two sails should be joined")
        assertEquals(onPlan, scenery.hiddenRopes)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun aDraggedSail_isPinnedWhereItWasDropped() =
        runDesktopComposeUiTest(width = 600, height = 440) {
            val req = AutoSetupRequest(Parcel(30f, 22f), listOf("round_4"), listOf("sun_sail_6x6_flat"), VisitorSide.BOTTOM)
            val result = draft(req)
            val block = result.blocks.first { it.key.isRing }
            var changed: AutoSetupRequest? = null
            setContent {
                val modifier = Modifier.size(600.dp, 440.dp).testTag("preview")
                MaterialTheme { AutoSetupPreview(result, req, presetsById, emptyList(), { changed = it }, modifier) }
            }
            waitForIdle()
            val view = DraftView(Size(600f, 440f), req.parcel, 10f)
            val start = view.toPx(Vec2(block.bounds.center.x, block.bounds.center.y))
            val metres = Vec2(3f, -2f)
            onNodeWithTag("preview").performTouchInput {
                swipe(start, start + Offset(metres.x, metres.y) * view.pixelsPerMeter)
            }
            waitForIdle()
            val pin = assertNotNull(assertNotNull(changed).clusterPins.first())
            // The finger has to move a little before it counts as a drag.
            assertEquals(block.anchor.x + metres.x, pin.x, 1f)
            assertEquals(block.anchor.y + metres.y, pin.y, 1f)
        }
}

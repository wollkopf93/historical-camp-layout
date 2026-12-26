package de.voculupo.historicalcamplayout

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.finishSiteShape
import de.voculupo.historicalcamplayout.features.planner.state.shapeSiteLive
import de.voculupo.historicalcamplayout.features.planner.state.startSiteShape
import de.voculupo.historicalcamplayout.update.ReleaseAsset
import de.voculupo.historicalcamplayout.update.Update
import de.voculupo.historicalcamplayout.update.UpdateNotice
import de.voculupo.historicalcamplayout.update.UpdateState
import kotlin.test.Test

/** The planner with its panels and sheets. See [VisualRegression]. */
@OptIn(ExperimentalTestApi::class)
class PlannerVisualRegressionTest : VisualRegression() {
    @Test
    fun desktopStart() = desktop("start", planner())

    @Test
    fun phoneStart() = phone("start", planner())

    @Test
    fun phoneStartWithEarlierPlans() = phone("start-earlier-plans", newCampWithEarlierPlans())

    @Test
    fun desktopPlanDark() = desktop("plan-dark", dark = true)

    @Test
    fun phonePlan() = phone("plan")

    @Test
    fun phonePlanLight() = phone("plan-light", dark = false)

    @Test
    fun desktopSelection() = desktop("selection") { it.selectFirst() }

    @Test
    fun phoneSelection() = phone("selection") { it.selectFirst() }

    @Test
    fun desktopRopes() =
        desktop("ropes") {
            it.selectFirst()
            settle()
            press("Abspannung")
            onNodeWithText("Genaue Werte").performScrollTo().performClick()
        }

    @Test
    fun phoneProperties() =
        phone("properties") {
            it.selectFirst()
            settle()
            press("Sonnensegel 6×6 flach")
        }

    @Test
    fun desktopColors() =
        desktop("colors") { vm ->
            val colors = ClothColor.entries
            vm.uiState.value.project.assets.forEachIndexed { i, tent ->
                vm.setSelection(setOf(tent.id))
                vm.setSelectedColor(colors[(i + 1) % colors.size])
                if (i % 3 != 2) vm.setSelectedStripes(colors[(i + 4) % colors.size])
            }
            settle()
            press("Stoff")
        }

    @Test
    fun phoneColors() =
        phone("colors") {
            it.placePresetAt("round_4", Vec2(15f, 5f))
            settle()
            press("Ritterzelt rund 4 m")
            press("Stoff")
            onAllNodesWithContentDescription("Rot").onFirst().performClick()
        }

    /** Collisions ring colored tents instead of tinting them. */
    @Test
    fun phoneColorsWithCollision() =
        phone("colors-collision") { vm ->
            vm.placePresetAt("round_4", Vec2(15f, 5f))
            vm.setSelection(vm.uiState.value.hardCollisionAssetIds)
            vm.setSelectedColor(ClothColor.RED)
            vm.setSelectedStripes(ClothColor.YELLOW)
            vm.setSelection(emptySet())
        }

    @Test
    fun phoneOpenArea() =
        phone("open-area") {
            it.addTreeZone()
            settle()
            press("Freifläche")
        }

    @Test
    fun desktopZone() = desktop("zone") { it.addTreeZone() }

    /** A site and a no-go zone that are no rectangles, and tents too close to the fire and beyond the line. */
    @Test
    fun desktopBentSite() =
        desktop("bent-site") {
            it.bendSite()
            it.addTreeZone()
            it.editSelectedZone { zone ->
                zone.copy(freeForm = true, points = listOf(Vec2(1f, 14f), Vec2(6f, 13f), Vec2(8f, 17f), Vec2(4f, 21f), Vec2(1f, 20f)))
            }
            it.commitHistory()
        }

    @Test
    fun phoneSiteShape() =
        phone("site-shape") {
            it.bendSite()
            it.startSiteShape()
        }

    @Test
    fun phoneZone() = phone("zone") { it.addTreeZone() }

    @Test
    fun desktopWarnings() =
        desktop("warnings") {
            it.causeWarning()
            settle()
            press("Warnung", substring = true)
        }

    @Test
    fun phoneWarnings() =
        phone("warnings") {
            it.causeWarning()
            settle()
            press("Warnung", substring = true)
        }

    @Test
    fun phoneMeasure() =
        phone("measure") {
            it.setTool(PlannerToolMode.Measure)
            it.setMeasurement(Vec2(4f, 11f), Vec2(24f, 11f))
        }

    @Test
    fun phoneSeveral() =
        phone("several") {
            it.setTool(PlannerToolMode.MultiSelect)
            it.selectAll()
        }

    @Test
    fun phoneDragHints() =
        phone("drag-hints") {
            it.setSelection(
                setOf(
                    it.uiState.value.project.assets
                        .last()
                        .id,
                ),
            )
            it.dragSelection(Vec2(-3f, 0f))
        }

    @Test
    fun phoneTents() = phone("tents") { press("Zelte") }

    @Test
    fun phoneTentSearch() =
        phone("tent-search") {
            press("Zelte")
            onNode(hasSetTextAction()).performTextInput("eckig 4x6")
        }

    /** The tents of every kind, two overlapping sails without shadow on each other, and a search by another name. */
    @Test
    fun desktopTentKinds() =
        desktop("tent-kinds", planner()) { vm ->
            vm.updateParcel(44f, 26f)
            listOf(
                "viking_oseberg_large" to Vec2(4f, 5f),
                "geteld_5x3" to Vec2(11f, 4f),
                "norman_6x3" to Vec2(18f, 4f),
                "soldier_4x2_5" to Vec2(24f, 4f),
                "cone_4" to Vec2(29f, 5f),
                "trader_4x6" to Vec2(37f, 6f),
                "pavilion_7x11" to Vec2(8f, 18f),
                "knight_rect_5x8" to Vec2(22f, 17f),
                "sun_sail_6x6_flat" to Vec2(34f, 16f),
                "sun_sail_4x4_flat" to Vec2(37.5f, 19.5f),
            ).forEach { (id, at) -> vm.placePresetAt(id, at) }
            vm.setSelection(emptySet())
            settle()
            onNode(hasSetTextAction() and hasText("Name, Größe oder Seile")).performTextInput("oseberg")
        }

    @Test
    fun desktopMenu() = desktop("menu") { press("Burgfest ▾") }

    @Test
    fun phoneMore() = phone("more", saved(planned("Burgfest", null)) { canShare = true }) { press("Mehr") }

    @Test
    fun desktopUpdate() =
        desktop(
            "update",
            overlay = {
                val installer = ReleaseAsset("app.dmg", "https://example.org/app.dmg", 5)
                val news = List(4) { "Zelte und Segel haben eine Stofffarbe, einfarbig oder gestreift." } + List(4) { "Neue Zelte." }
                val update = Update("9.9.9", "https://example.org", installer, news)
                UpdateNotice(UpdateState.Available(update), {}, {}, {}, Modifier.align(Alignment.BottomEnd).padding(24.dp))
            },
        )

    private fun PlannerViewModel.bendSite() {
        shapeSiteLive(listOf(Vec2(0f, 4f), Vec2(14f, 0f), Vec2(30f, 6f), Vec2(27f, 22f), Vec2(0f, 22f)))
        finishSiteShape()
    }
}

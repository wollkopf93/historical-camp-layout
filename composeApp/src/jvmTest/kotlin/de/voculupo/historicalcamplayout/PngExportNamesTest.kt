package de.voculupo.historicalcamplayout

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.font.FontFamily
import de.voculupo.historicalcamplayout.features.planner.canvas.renderCampPng
import kotlin.test.Test
import kotlin.test.assertFalse

@OptIn(ExperimentalTestApi::class)
class PngExportNamesTest {
    /** Nobody can zoom into a printed plan, so even names wider than their tent and close together are there. */
    @Test
    fun everyTentHasItsName() =
        runDesktopComposeUiTest {
            val tents =
                (0..5).map { i ->
                    PlacedAsset(
                        "t$i",
                        "saxon_2x4",
                        label = "Familie Nummer $i mit langem Namen",
                        position = Vec2(4f + i * 2.5f, 20f),
                        heightRange = HeightRange(0f, 2f),
                    )
                }
            lateinit var render: (List<PlacedAsset>) -> ImageBitmap
            setContent {
                val fonts = LocalFontFamilyResolver.current
                render = { assets ->
                    val camp = PlannerProject(parcel = Parcel(60f, 40f), assets = assets)
                    renderCampPng(camp, defaultPresets(), defaultPresets().associate { it.id to it.name }, fonts, FontFamily.Default)
                }
            }
            waitForIdle()
            val all = render(tents).toPixelMap().buffer
            tents.indices.forEach { i ->
                val renamed = tents.map { if (it.id == "t$i") it.copy(label = "Xaver") else it }
                assertFalse(all.contentEquals(render(renamed).toPixelMap().buffer), "tent $i has no name")
            }
        }
}

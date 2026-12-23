package de.voculupo.historicalcamplayout

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.app.CampsScreen
import de.voculupo.historicalcamplayout.app.CompactLayout
import de.voculupo.historicalcamplayout.app.FeldbuchDarkColorScheme
import de.voculupo.historicalcamplayout.app.FeldbuchShapes
import de.voculupo.historicalcamplayout.app.ShellActions
import de.voculupo.historicalcamplayout.app.feldbuchTypography
import de.voculupo.historicalcamplayout.features.planner.canvas.PresetDrag
import de.voculupo.historicalcamplayout.features.planner.state.CampsUiState
import de.voculupo.historicalcamplayout.features.planner.state.CampsViewModel
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import org.junit.Assume.assumeTrue
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Compares the main screens with the reference images in src/jvmTest/golden. Text is drawn differently on every
 * system, so this only runs on macOS, where the references are made; visual.yml runs it for every push.
 *
 * After a wanted change: `UPDATE_GOLDEN=1 ./gradlew :composeApp:jvmTest --rerun --tests '*VisualRegressionTest*'`,
 * then look at the changed images before committing them.
 */
@OptIn(ExperimentalTestApi::class)
class VisualRegressionTest {
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        assumeTrue("the reference images are made on macOS", System.getProperty("os.name").startsWith("Mac"))
        Locale.setDefault(Locale.GERMANY)
    }

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private fun camp(): PlannerViewModel =
        PlannerViewModel(InMemoryStorage()).apply {
            setDarkTheme(false)
            setProjectName("Burgfest")
            autoSetup(
                AutoSetupRequest(
                    parcel = Parcel(30f, 22f),
                    tentPresetIds = listOf("saxon_4x6", "round_5", "saxon_3x5", "a_tent_3x4_frame", "round_4", "saxon_2x4"),
                    sailPresetIds = listOf("sun_sail_6x6_flat"),
                    visitorSide = VisitorSide.BOTTOM,
                    freeAreas = listOf(FreeArea(FreeAreaKind.FIRE, "Feuer", 2f, 2f)),
                ),
            )
        }

    private fun PlannerViewModel.selectFirst() =
        setSelection(
            setOf(
                uiState.value.project.assets
                    .first()
                    .id,
            ),
        )

    private fun DesktopComposeUiTest.check(name: String) {
        waitForIdle()
        mainClock.advanceTimeBy(2000)
        waitForIdle()
        GoldenImages.check(name, onRoot().captureToImage().toAwtImage())
    }

    private fun desktop(
        name: String,
        vm: PlannerViewModel = camp(),
        action: DesktopComposeUiTest.(PlannerViewModel) -> Unit = {},
    ) = runDesktopComposeUiTest(width = 1440, height = 900) {
        setContent { App(viewModel = vm) }
        waitForIdle()
        action(vm)
        check(name)
    }

    private fun phone(
        name: String,
        vm: PlannerViewModel = camp(),
        action: DesktopComposeUiTest.(PlannerViewModel) -> Unit = {},
    ) = runDesktopComposeUiTest(width = 411, height = 915) {
        setContent {
            MaterialTheme(colorScheme = FeldbuchDarkColorScheme, shapes = FeldbuchShapes, typography = feldbuchTypography()) {
                val state by vm.uiState.collectAsState()
                if (state.showCamps) {
                    CampsScreen(
                        CampsUiState(state.camps, state.presets),
                        remember { CampsViewModel(vm.session) },
                        LocalDate(2027, 4, 22),
                        {},
                    )
                } else {
                    CompactLayout(state, vm, remember { PresetDrag() }, ShellActions({}, {}, {}, {}, {}, onSharePng = {}))
                }
            }
        }
        waitForIdle()
        action(vm)
        check(name)
    }

    private fun season(): PlannerViewModel {
        val plan = camp().uiState.value.project

        fun camp(
            name: String,
            month: Int,
            day: Int,
            status: CampStatus,
        ) = plan
            .copy(
                id = name,
                name = name,
                place = "Festwiese",
                startDate = LocalDate(2027, month, day),
                endDate =
                    LocalDate(
                        2027,
                        month,
                        day + 2,
                    ),
            ).withStatus(status)
        val camps =
            listOf(
                camp("Frühlingsmarkt", 5, 7, CampStatus.SETTLED),
                camp("Burgfest", 5, 28, CampStatus.APPLIED),
                camp("Erntefest", 9, 10, CampStatus.DECLINED),
            )
        return PlannerViewModel(InMemoryStorage().apply { this.camps.putAll(camps.associateBy { it.id }) })
    }

    @Test
    fun desktopStart() = desktop("desktop-start", PlannerViewModel(InMemoryStorage()).apply { setDarkTheme(false) })

    @Test
    fun desktopSelection() = desktop("desktop-selection") { it.selectFirst() }

    @Test
    fun desktopRopes() =
        desktop("desktop-ropes") {
            it.selectFirst()
            waitForIdle()
            onNodeWithText("Abspannung").performClick()
            waitForIdle()
            onNodeWithText("Genaue Werte").performScrollTo().performClick()
        }

    @Test
    fun desktopZone() =
        desktop("desktop-zone") {
            it.addBlockZone(Vec2(1f, 9f), Vec2(6f, 13f))
            it.editSelectedZone { zone -> zone.copy(label = "Alte Eiche") }
        }

    @Test
    fun desktopWarnings() =
        desktop("desktop-warnings") {
            it.placePresetAt("round_4", Vec2(15f, 5f))
            it.setSelection(emptySet())
            waitForIdle()
            onNodeWithText("Warnung", substring = true).performClick()
        }

    @Test
    fun phonePlan() = phone("phone-plan")

    @Test
    fun phoneSelection() = phone("phone-selection") { it.selectFirst() }

    @Test
    fun phoneZone() =
        phone("phone-zone") {
            it.addBlockZone(Vec2(1f, 9f), Vec2(6f, 13f))
            it.editSelectedZone { zone -> zone.copy(label = "Alte Eiche") }
        }

    @Test
    fun phoneSeveral() =
        phone("phone-several") {
            it.setTool(PlannerToolMode.MultiSelect)
            it.selectAll()
        }

    @Test
    fun phoneDragHints() =
        phone("phone-drag-hints") {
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
    fun phoneTents() = phone("phone-tents") { onNodeWithText("Zelte").performClick() }

    @Test
    fun phoneMore() = phone("phone-more") { onNodeWithText("Mehr").performClick() }

    @Test
    fun phoneCamps() = phone("phone-camps", season())

    @Test
    fun theComparison_ignoresNoise_butSeesAMovedButton() {
        fun picture(buttonX: Int) =
            BufferedImage(1440, 900, BufferedImage.TYPE_INT_RGB).apply {
                val g = createGraphics()
                g.color = Color(80, 110, 60)
                g.fillRect(0, 0, width, height)
                g.color = Color(245, 240, 230)
                g.fillRect(buttonX, 100, 48, 48)
                g.dispose()
            }
        val base = GoldenImages.half(picture(100))
        val noisy = GoldenImages.half(picture(100).apply { (0 until width).forEach { setRGB(it, 500, Color(90, 120, 70).rgb) } })
        assertEquals(0, GoldenImages.differingPixels(base, noisy))
        assertTrue(GoldenImages.differingPixels(base, GoldenImages.half(picture(110))) > GoldenImages.allowed(base))
    }
}

/** Reading, comparing and writing the reference images. */
private object GoldenImages {
    private val references = File("src/jvmTest/golden")
    private val results = File("build/visual-diff")
    private val update = System.getenv("UPDATE_GOLDEN") == "1"

    /** A step per colour channel that is only smoothing at an edge. */
    private const val CHANNEL_TOLERANCE = 40

    /** One pixel in 4000 may differ: less than an icon. */
    fun allowed(image: BufferedImage) = image.width * image.height / 4000

    /** Half size keeps the repository small and swallows differences of a fraction of a pixel. */
    fun half(image: BufferedImage): BufferedImage {
        val small = BufferedImage(image.width / 2, image.height / 2, BufferedImage.TYPE_INT_RGB)
        val g = small.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(image, 0, 0, small.width, small.height, null)
        g.dispose()
        return small
    }

    private fun differs(
        a: Int,
        b: Int,
    ) = listOf(16, 8, 0).any { abs(((a shr it) and 0xFF) - ((b shr it) and 0xFF)) > CHANNEL_TOLERANCE }

    fun differingPixels(
        a: BufferedImage,
        b: BufferedImage,
    ): Int = (0 until a.height).sumOf { y -> (0 until a.width).count { x -> differs(a.getRGB(x, y), b.getRGB(x, y)) } }

    fun check(
        name: String,
        screen: BufferedImage,
    ) {
        val actual = half(screen)
        val reference = File(references, "$name.png")
        if (update) {
            references.mkdirs()
            ImageIO.write(actual, "png", reference)
            return
        }
        val expected = if (reference.exists()) ImageIO.read(reference) else null
        val problem =
            when {
                expected == null -> "there is no reference image"
                expected.width != actual.width || expected.height != actual.height -> "the size changed"
                else -> differingPixels(expected, actual).takeIf { it > allowed(actual) }?.let { "$it pixels differ" }
            } ?: return
        results.mkdirs()
        ImageIO.write(actual, "png", File(results, "$name-actual.png"))
        if (expected != null) ImageIO.write(sideBySide(expected, actual), "png", File(results, "$name-compare.png"))
        fail("$name: $problem. See ${results.absolutePath}; UPDATE_GOLDEN=1 accepts the new look.")
    }

    /** Before, after, and the differing pixels in red. */
    private fun sideBySide(
        expected: BufferedImage,
        actual: BufferedImage,
    ): BufferedImage {
        val sheet = BufferedImage(expected.width + actual.width * 2, maxOf(expected.height, actual.height), BufferedImage.TYPE_INT_RGB)
        val g = sheet.createGraphics()
        g.drawImage(expected, 0, 0, null)
        g.drawImage(actual, expected.width, 0, null)
        g.dispose()
        for (y in 0 until actual.height) {
            for (x in 0 until actual.width) {
                val same = x < expected.width && y < expected.height && !differs(expected.getRGB(x, y), actual.getRGB(x, y))
                if (!same) sheet.setRGB(expected.width + actual.width + x, y, Color.RED.rgb)
            }
        }
        return sheet
    }
}

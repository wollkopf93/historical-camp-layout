package de.voculupo.historicalcamplayout

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.lifecycle.viewmodel.compose.viewModel
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.canvas.LocalScenerySeed
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import de.voculupo.historicalcamplayout.features.planner.state.startSiteShape
import de.voculupo.historicalcamplayout.sync.CampCloud
import de.voculupo.historicalcamplayout.sync.CloudAccount
import de.voculupo.historicalcamplayout.sync.FakeCloud
import de.voculupo.historicalcamplayout.sync.FakeServer
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.all_fits
import lagerplaner.composeapp.generated.resources.application
import lagerplaner.composeapp.generated.resources.application_pdf_share
import lagerplaner.composeapp.generated.resources.auto_setup_short
import lagerplaner.composeapp.generated.resources.more
import lagerplaner.composeapp.generated.resources.next_with_tents
import lagerplaner.composeapp.generated.resources.people
import lagerplaner.composeapp.generated.resources.show_suggestions
import lagerplaner.composeapp.generated.resources.suggestions
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.junit.Assume.assumeTrue
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.Test

/**
 * The app screens in the Play Store pictures, in German and English, with a made-up season.
 * .github/scripts/store_screenshots.py puts them in a phone frame under a caption. Skipped unless SCREENSHOT_DIR is set:
 * `SCREENSHOT_DIR=/tmp/store ./gradlew :composeApp:jvmTest --tests '*StoreScreenshots*'`
 */
@OptIn(ExperimentalTestApi::class)
class StoreScreenshots {
    private val outDir = System.getenv("SCREENSHOT_DIR")?.let(::File)
    private val systemLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private object NoAnimations : MotionDurationScale {
        override val scaleFactor = 0f
    }

    private class Words(
        val fire: String,
        val group: String,
        val summerCamp: String,
        /** Name and place of the other camps, by date. */
        val season: List<Pair<String, String>>,
        val summerPlace: String,
        /** One household for each tent, children with a star. */
        val people: List<String>,
    )

    private val german =
        Words(
            "Feuer",
            "Gruppe Eichenhain",
            "Sommerlager",
            listOf(
                "Maimarkt" to "Festwiese",
                "Pfingstlager" to "Waldlichtung",
                "Burgfest" to "Vorburg",
                "Mittsommer" to "Seeufer",
                "Herbstmarkt" to "Festwiese",
            ),
            "Wiese am Bach",
            listOf("Julian,Mara,Finn*", "Runa,Hannes", "Falk,Edda,Ida*", "Svea,Ole", "Gerda", "Arne"),
        )

    private val english =
        Words(
            "Fire",
            "Oak Grove Camp",
            "Summer camp",
            listOf(
                "Spring fair" to "Meadow",
                "Forest camp" to "Clearing",
                "Castle fair" to "Outer ward",
                "Midsummer" to "Lakeside",
                "Autumn fair" to "Meadow",
            ),
            "By the brook",
            listOf("Julian,Mara,Finn*", "Rowan,Hazel", "Falk,Edith,Ida*", "Sven,Olive", "Greta", "Arne"),
        )

    private fun plan(
        words: Words,
        parcel: Parcel = Parcel(22f, 28f),
        tents: List<String> = TENTS,
    ): PlannerProject =
        PlannerViewModel(InMemoryStorage())
            .apply {
                autoSetup(
                    AutoSetupRequest(
                        parcel = parcel,
                        tentPresetIds = tents,
                        sailPresetIds = listOf("sun_sail_6x6_flat"),
                        visitorSide = VisitorSide.BOTTOM,
                        freeAreas = listOf(FreeArea(FreeAreaKind.FIRE, words.fire, 2f, 2f)),
                    ),
                )
            }.uiState.value.project
            .copy(id = words.summerCamp, name = words.summerCamp, place = words.summerPlace, people = 14)
            .copy(startDate = LocalDate(2027, 7, 23), endDate = LocalDate(2027, 8, 1))

    private fun planWithPeople(words: Words) = plan(words).withHouseholds(words.people)

    private fun season(words: Words): List<PlannerProject> {
        val plan = plan(words)
        val dates =
            listOf(
                LocalDate(2027, 5, 6) to LocalDate(2027, 5, 9),
                LocalDate(2027, 5, 14) to LocalDate(2027, 5, 17),
                LocalDate(2027, 5, 28) to LocalDate(2027, 5, 30),
                LocalDate(2027, 6, 18) to LocalDate(2027, 6, 20),
                LocalDate(2027, 10, 1) to LocalDate(2027, 10, 3),
            )
        val others =
            words.season.zip(dates) { (name, place), (start, end) ->
                plan.copy(id = name, name = name, place = place, startDate = start, endDate = end)
            }
        return others.mapIndexed { i, camp -> if (i == 2) camp.withStatus(CampStatus.APPLIED) else camp } + plan
    }

    private fun text(
        id: StringResource,
        vararg args: Any,
    ) = runBlocking { getString(id, *args) }

    private fun DesktopComposeUiTest.settle() {
        waitForIdle()
        repeat(2) {
            mainClock.advanceTimeBy(1000, ignoreFrameDuration = true)
            waitForIdle()
        }
    }

    private fun DesktopComposeUiTest.press(node: SemanticsNodeInteraction) {
        node.performClick()
        settle()
    }

    private fun DesktopComposeUiTest.waitFor(text: String) =
        waitUntil("\"$text\" is shown", DRAFT_TIMEOUT_MS) { onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun shoot(
        name: String,
        camps: (Words) -> List<PlannerProject> = { listOf(plan(it)) },
        cloud: (Words) -> CampCloud = { FakeCloud(FakeServer(), CloudAccount("me", "Me"), signedIn = false) },
        action: DesktopComposeUiTest.(PlannerViewModel) -> Unit = {},
    ) {
        assumeTrue("SCREENSHOT_DIR not set", outDir != null)
        for ((locale, words) in listOf(Locale.GERMANY to german, Locale.US to english)) {
            Locale.setDefault(locale)
            val dir = File(outDir, locale.language).apply { mkdirs() }
            val storage =
                InMemoryStorage().apply {
                    this.camps.putAll(camps(words).associateBy { it.id })
                    settings = AppSettings(contact = Contact(words.group, "lager@example.org", "0151 00000"))
                    canShare = true
                }
            // 387 x 688 dp, the inside of the phone frame.
            runDesktopComposeUiTest(width = 774, height = 1376, effectContext = NoAnimations) {
                val vm = PlannerViewModel(storage)
                vm.setDarkTheme(true)
                val server = cloud(words)
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(2f), LocalScenerySeed provides "store") {
                        App(viewModel = vm, sync = { viewModel { it.syncWith(server) } }, today = LocalDate(2027, 4, 22), isAndroid = true)
                    }
                }
                settle()
                action(vm)
                settle()
                ImageIO.write(captureToImage().toAwtImage(), "png", File(dir, "$name.png"))
            }
        }
    }

    @Test
    fun plan() = shoot("plan")

    @Test
    fun auto() =
        shoot("auto") {
            press(onNodeWithText(text(Res.string.auto_setup_short)))
            press(onNodeWithText(text(Res.string.next_with_tents, TENTS.size)))
            waitFor(text(Res.string.show_suggestions))
            press(onNodeWithText(text(Res.string.show_suggestions)))
            waitFor(text(Res.string.suggestions))
            waitFor(text(Res.string.all_fits))
        }

    @Test
    fun site() {
        val corners = listOf(Vec2(0f, 4f), Vec2(13f, 0f), Vec2(28f, 3f), Vec2(26f, 28f), Vec2(2f, 26f))
        shoot("site", { listOf(plan(it, Parcel(28f, 28f, corners), TENTS.dropLast(1))) }) {
            // Down a little, so that the hint about the corners covers none of them.
            onRoot().performTouchInput { swipe(Offset(200f, 1100f), Offset(200f, 1280f), durationMillis = 800) }
            settle()
            it.startSiteShape()
        }
    }

    @Test
    fun camps() = shoot("camps", ::season) { it.camps.showOverview() }

    @Test
    fun people() =
        shoot("people", { listOf(planWithPeople(it)) }) {
            press(onNodeWithText(text(Res.string.people)))
        }

    @Test
    fun group() =
        shoot("group", ::season, { sampleGroup(it.group, it.people) }) {
            it.camps.showOverview()
            settle()
            openSharedGroup(it, (if (Locale.getDefault() == Locale.GERMANY) german else english).group) { settle() }
        }

    @Test
    fun check() =
        shoot("check") {
            it.placePresetAt("round_4", Vec2(15f, 3.5f))
            it.setSelection(emptySet())
        }

    @Test
    fun application() =
        shoot("application") {
            press(onNodeWithText(text(Res.string.more)))
            press(onNodeWithText(text(Res.string.application)).performScrollTo())
            onNodeWithText(text(Res.string.application_pdf_share)).performScrollTo()
        }

    private companion object {
        const val DRAFT_TIMEOUT_MS = 60_000L
        val TENTS = listOf("saxon_4x6", "round_5", "saxon_3x5", "a_tent_3x4_frame", "round_4", "saxon_2x4")
    }
}

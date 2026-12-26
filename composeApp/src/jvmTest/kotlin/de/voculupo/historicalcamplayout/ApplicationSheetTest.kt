package de.voculupo.historicalcamplayout

import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.application.SheetScale
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlinx.datetime.LocalDate
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.InflaterOutputStream
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The application for a market as a PDF: what is asked for, kept, and written on it. */
@OptIn(ExperimentalTestApi::class)
class ApplicationSheetTest {
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun german() = Locale.setDefault(Locale.GERMANY)

    @AfterTest
    fun restoreLocale() = Locale.setDefault(systemLocale)

    private fun camp(): PlannerProject {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.updateParcel(40f, 30f)
        vm.placePresetAt("round_4", Vec2(8f, 8f))
        vm.placePresetAt("round_4", Vec2(18f, 8f))
        vm.placePresetAt("sun_sail_4x4_flat", Vec2(12f, 20f))
        val fire = listOf(Vec2(20f, 18f), Vec2(22f, 18f), Vec2(22f, 20f), Vec2(20f, 20f))
        return vm.uiState.value.project.copy(
            id = "camp",
            name = "Frühlingsmarkt Łódź",
            place = "Festwiese",
            startDate = LocalDate(2027, 5, 7),
            endDate = LocalDate(2027, 5, 9),
            blockZones = listOf(BlockZone("fire", fire, kind = FreeAreaKind.FIRE)),
        )
    }

    private fun DesktopComposeUiTest.openDialog(vm: PlannerViewModel) {
        setContent { App(viewModel = vm) }
        onNodeWithText("Frühlingsmarkt Łódź ▾").performClick()
        onNodeWithText("Für die Bewerbung").performClick()
        waitUntil(timeoutMillis = 10_000) {
            onAllNodes(hasText("Bewerbungsblatt als PDF speichern").and(isEnabled())).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun sheetHasFiguresContactAndSketch_andTheFieldsAreKept() {
        val storage = InMemoryStorage().apply { saved = camp() }
        val vm = PlannerViewModel(storage)
        runDesktopComposeUiTest(width = 1280, height = 900) {
            openDialog(vm)
            onNodeWithText("Personen").performScrollTo().performTextInput("12a")
            onNodeWithText("Name oder Gruppe").performTextInput("Wolfsrudel")
            onNodeWithText("E-Mail").performTextInput("lager@example.org")
            onNodeWithText("Telefon").performTextInput("0123 456")
            onNodeWithText("Bewerbungsblatt als PDF speichern").performScrollTo().performClick()
            waitForIdle()
        }
        val (name, pdf) = assertNotNull(storage.exportedPdf)
        // Looked at by hand when the layout changes.
        File("build/application-sheet.pdf").writeBytes(pdf)
        assertEquals("Bewerbung Frühlingsmarkt Łódź.pdf", name)
        val texts = textsOf(pdf)
        listOf("Frühlingsmarkt Łódź", "7.–9. Mai 2027  ·  Festwiese", "12", "2", "1", "Feuerstellen", "Kontakt").forEach {
            assertTrue(it in texts, "$it is missing in $texts")
        }
        assertTrue("Wolfsrudel  ·  lager@example.org  ·  0123 456" in texts, "$texts")
        assertTrue(texts.any { it.matches(Regex("Skizze im Maßstab 1:\\d+")) }, "$texts")

        assertEquals(12, vm.uiState.value.project.people)
        val contact = Contact("Wolfsrudel", "lager@example.org", "0123 456")
        assertEquals(contact, PlannerViewModel(storage).uiState.value.contact)
        vm.setDarkTheme(true)
        assertEquals(AppSettings(darkTheme = true, contact = contact), storage.loadSettings())
        vm.undo()
        assertNull(vm.uiState.value.project.people)
    }

    /** Every kind of tent, on a wide site: the list ends early and the sketch still has its place. */
    @Test
    fun aFullSheetStaysOnePage() {
        val storage = InMemoryStorage()
        val tents =
            defaultPresets().mapIndexed { i, preset ->
                PlacedAsset("t$i", preset.id, position = Vec2(8f + i % 13 * 11f, 8f + i / 13 * 11f))
            }
        storage.saved = camp().copy(parcel = Parcel(150f, 55f), assets = tents, place = "Festwiese am alten Hafen ".repeat(8))
        runDesktopComposeUiTest(width = 1280, height = 900) {
            openDialog(PlannerViewModel(storage))
            onNodeWithText("Bewerbungsblatt als PDF speichern").performScrollTo().performClick()
            waitForIdle()
        }
        val pdf = assertNotNull(storage.exportedPdf).second
        File("build/application-sheet-full.pdf").writeBytes(pdf)
        val texts = textsOf(pdf)
        assertTrue("Personen" !in texts && "Kontakt" !in texts, "what is not known is left out: $texts")
        assertEquals(2, texts.count { it.endsWith("…") }, "$texts")
        assertTrue(texts.any { it.startsWith("Skizze im Maßstab 1:") }, "$texts")
    }

    @Test
    fun closingTheDialogKeepsWhatWasTyped() {
        val vm = PlannerViewModel(InMemoryStorage().apply { saved = camp() })
        runDesktopComposeUiTest(width = 1280, height = 900) {
            openDialog(vm)
            onNodeWithText("Personen").performScrollTo().performTextInput("7")
            onNodeWithContentDescription("Schließen").performClick()
            waitForIdle()
        }
        assertEquals(7, vm.uiState.value.project.people)
    }

    @Test
    fun aNewCampBringsAsManyPeopleAsTheOneItsPlanIsFrom() {
        val source = camp().copy(people = 9)
        assertEquals(9, CampPlans.withPlanOf(PlannerProject(), source).people)
        assertEquals(4, CampPlans.withPlanOf(PlannerProject(people = 4), source).people)
    }

    @Test
    fun sketchIsToScale_andFitsForEverySite() {
        listOf(Parcel(6f, 5f), Parcel(25f, 15f), Parcel(15f, 80f), Parcel(500f, 500f), Parcel(500f, 5f)).forEach { site ->
            val scale = SheetScale.fitting(PlannerProject(parcel = site), emptyList(), 510f, 500f)
            assertTrue(scale.width <= 510f && scale.height <= 500f, "$site is ${scale.width} x ${scale.height}")
            // A point is 1/72 inch: the site's width on paper, times the scale, is its real width.
            val onPaper = (scale.width / 72f * 0.0254f) * scale.denominator - 2 * scale.paddingMeters
            assertEquals(site.widthMeters, onPaper, 0.02f * site.widthMeters)
        }
    }

    /** The texts of a PDF by [de.voculupo.historicalcamplayout.features.application.PdfPage], read the way a viewer copies them. */
    private fun textsOf(pdf: ByteArray): List<String> {
        val file = pdf.toString(Charsets.ISO_8859_1)

        fun stream(id: String): String {
            val at = file.indexOf("stream\n", file.indexOf("\n$id 0 obj\n")) + 7
            val length = Regex("/Length (\\d+)").find(file, file.indexOf("\n$id 0 obj\n"))!!.groupValues[1].toInt()
            val out = ByteArrayOutputStream()
            InflaterOutputStream(out).use { it.write(pdf, at, length) }
            return out.toString(Charsets.UTF_8)
        }
        val fonts =
            Regex("/ToUnicode (\\d+) 0 R").findAll(file).map { found ->
                Regex("<(\\w{4})> <(\\w{4})>")
                    .findAll(stream(found.groupValues[1]).substringAfter("beginbfchar"))
                    .associate { it.groupValues[1] to it.groupValues[2].toInt(16).toChar() }
            }
        val byName = fonts.toList()
        return Regex("/F(\\d) .*<(\\w*)> Tj")
            .findAll(stream(Regex("/Contents (\\d+)").find(file)!!.groupValues[1]))
            .map { line -> line.groupValues[2].chunked(4).joinToString("") { byName[line.groupValues[1].toInt()].getValue(it).toString() } }
            .toList()
    }
}

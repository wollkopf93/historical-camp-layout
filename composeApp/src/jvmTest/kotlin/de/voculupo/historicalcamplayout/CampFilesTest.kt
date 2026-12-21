package de.voculupo.historicalcamplayout

import kotlinx.serialization.encodeToString
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Real files: the project from before the overview must survive the update. */
class CampFilesTest {
    private val base = createTempDirectory("camps").toFile()
    private val legacy = File(base, "project.json")
    private val files = CampFiles(File(base, "camps"), legacy)

    @AfterTest
    fun cleanUp() {
        base.deleteRecursively()
    }

    /** As written by 1.x: none of the new fields. */
    private val oldJson = """{"name":"Sommerlager","parcel":{"widthMeters":30.0,"heightMeters":22.0}}"""

    @Test
    fun legacyProject_becomesACampOnce_andStaysOnDisk() {
        legacy.writeText(oldJson)
        val camp = files.load().single()
        assertEquals("Sommerlager", camp.name)
        assertEquals(Parcel(30f, 22f), camp.parcel)
        assertEquals(oldJson, legacy.readText())
        assertEquals(camp.id, files.load().single().id)

        files.delete(camp.id)
        assertTrue(files.load().isEmpty(), "a deleted camp must not come back from the old file")
    }

    @Test
    fun legacyProject_opensEvenWhenItCannotBeCopied() {
        legacy.writeText(oldJson)
        File(base, "camps").writeText("a file where the folder should be")
        val camp = files.load().single()
        assertEquals("Sommerlager", camp.name)

        // Space again: what the user changed since is saved and not replaced by the old file.
        File(base, "camps").delete()
        files.save(camp.copy(name = "Herbstlager"))
        assertEquals("Herbstlager", files.load().single().name)
    }

    @Test
    fun legacyBackup_isUsedWhenTheFileIsBroken() {
        legacy.writeText("{ broken")
        File(base, "project.json.bak").writeText(oldJson)
        assertEquals("Sommerlager", files.load().single().name)
    }

    @Test
    fun aBrokenCampDoesNotHideTheOthers_andABackupIsEnough() {
        files.save(PlannerProject(id = "a", name = "A"))
        files.save(PlannerProject(id = "b", name = "B"))
        File(base, "camps/a.json").writeText("{ broken")
        assertEquals(listOf("B"), files.load().map { it.name })

        File(base, "camps/b.json").renameTo(File(base, "camps/b.json.bak"))
        assertEquals(listOf("b"), files.load().map { it.id })
    }

    @Test
    fun freshInstall_hasNoCamps() = assertTrue(files.load().isEmpty())

    @Test
    fun datesSurviveTheFile() {
        val camp =
            PlannerProject(
                id = "a",
                startDate = kotlinx.datetime.LocalDate(2027, 5, 6),
                endDate = kotlinx.datetime.LocalDate(2027, 5, 9),
                notes = "Holz",
            )
        files.save(camp)
        assertEquals(camp, files.load().single())
        assertTrue("2027-05-06" in PlannerJson.json.encodeToString(camp))
    }
}

package de.voculupo.historicalcamplayout

import kotlinx.datetime.LocalDate
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A real database file, and the files of the versions before it. */
class CampStoreTest {
    private val folder = createTempDirectory("store").toFile()
    private val stores = mutableListOf<CampStore>()

    private val camp =
        PlannerProject(
            id = "a",
            name = "Frühlingslager",
            parcel = Parcel(30f, 22f),
            assets = listOf(PlacedAsset("t1", "round_4", position = Vec2(5f, 6f), ropes = listOf(AssetRope(1f, 2f, 3f)))),
            blockZones = listOf(BlockZone("z", listOf(Vec2(0f, 0f), Vec2(1f, 1f)))),
            place = "Ronneburg",
            startDate = LocalDate(2027, 5, 6),
            endDate = LocalDate(2027, 5, 9),
            notes = "Holz",
            application = CampApplication.SENT,
        )

    @AfterTest
    fun cleanUp() {
        stores.forEach { it.close() }
        folder.deleteRecursively()
    }

    /** What the next start of the app sees. */
    private fun restart(): CampStore {
        stores.forEach { it.close() }
        return CampStore(folder).also { stores += it }
    }

    private fun oldFile(
        name: String,
        text: String,
    ) = File(folder, name).apply { parentFile.mkdirs() }.writeText(text)

    @Test
    fun campsSurviveARestart_andDeletedOnesDoNot() {
        restart().apply {
            saveCamp(camp)
            saveCamp(camp.copy(id = "b", template = true))
            saveCamp(camp.copy(name = "Sommerlager"))
        }
        val store = restart()
        assertEquals(setOf(camp.copy(name = "Sommerlager"), camp.copy(id = "b", template = true)), store.loadCamps().toSet())
        store.deleteCamp("a")
        assertEquals(listOf("b"), restart().loadCamps().map { it.id })
    }

    @Test
    fun tentTypesKeepTheirOrder_andUnreadableOnesStay() {
        assertNull(restart().loadTentTypes())
        val types = defaultPresets().reversed()
        restart().saveTentTypes(types)
        assertEquals(types, restart().loadTentTypes())
        // Sorted anew, and one is missing because this version could not read it.
        restart().saveTentTypes(types.drop(1).reversed())
        assertEquals(types.toSet(), restart().loadTentTypes()?.toSet())
        assertEquals(types.drop(1).reversed(), restart().loadTentTypes()?.minus(types.first()))
    }

    @Test
    fun filesOfTheVersionBefore_areTakenOverOnce_andStay() {
        CampFiles(File(folder, "camps"), File(folder, "none.json")).save(camp)
        val types = defaultPresets().take(2)
        oldFile("historical_camp_inventory.json", PlannerJson.json.encodeToString(types))

        val store = restart()
        assertEquals(listOf(camp), store.loadCamps())
        assertEquals(types, store.loadTentTypes())
        assertTrue(File(folder, "camps/a.json").exists())

        store.deleteCamp("a")
        assertTrue(restart().loadCamps().isEmpty(), "a deleted camp must not come back from the old file")
    }

    @Test
    fun theSingleProjectOfTheFirstVersions_isTakenOver() {
        oldFile("historical_camp_project.json", """{"name":"Altes Lager","parcel":{"widthMeters":30.0,"heightMeters":22.0}}""")
        val old = restart().loadCamps().single()
        assertEquals("Altes Lager" to Parcel(30f, 22f), old.name to old.parcel)
        assertEquals(listOf(old), restart().loadCamps())
    }

    @Test
    fun aDamagedDatabase_isKeptAside_andTheAppStillStarts() {
        oldFile("lagerplaner.db", "this is not a database ".repeat(500))
        val store = restart()
        assertTrue(store.loadCamps().isEmpty())
        store.saveCamp(camp)
        assertEquals(listOf(camp), restart().loadCamps())
        assertTrue(folder.list().orEmpty().any { it.startsWith("lagerplaner.db.corrupt-") })
    }

    @Test
    fun withoutAUsableDatabase_theOldCampsOpen_andSavingFails() {
        CampFiles(File(folder, "camps"), File(folder, "none.json")).save(camp)
        val store = restart()
        // A folder in the database's place: it can't be opened.
        File(folder, "lagerplaner.db").mkdirs()
        assertEquals(listOf(camp), store.loadCamps())
        assertTrue(runCatching { store.saveCamp(camp) }.isFailure, "the user must hear that nothing is saved")

        File(folder, "lagerplaner.db").delete()
        store.saveCamp(camp.copy(name = "Herbstlager"))
        assertEquals(listOf("Herbstlager"), restart().loadCamps().map { it.name })
    }
}

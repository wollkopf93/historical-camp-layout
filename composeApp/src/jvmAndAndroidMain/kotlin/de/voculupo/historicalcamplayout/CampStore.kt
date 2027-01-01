package de.voculupo.historicalcamplayout

import androidx.room3.Room
import androidx.sqlite.SQLiteException
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import de.voculupo.historicalcamplayout.database.CampDao
import de.voculupo.historicalcamplayout.database.CampDatabase
import de.voculupo.historicalcamplayout.database.toPreset
import de.voculupo.historicalcamplayout.database.toProject
import de.voculupo.historicalcamplayout.database.toRow
import de.voculupo.historicalcamplayout.database.toRows
import de.voculupo.historicalcamplayout.database.toSyncedCamp
import de.voculupo.historicalcamplayout.sync.SyncedCamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val DATABASE_FILE = "lagerplaner.db"

/** Files of versions before the database. They are read once and stay where they are. */
private const val PROJECT_FILE = "historical_camp_project.json"
private const val CAMPS_DIR = "camps"
private const val INVENTORY_FILE = "historical_camp_inventory.json"
private const val FILES_IMPORT = "json-files"

/** SQLITE_CORRUPT and SQLITE_NOTADB; the driver only puts the code into the message. */
private val DAMAGED = Regex("""Error code: (11|26)\b""")

/**
 * The camps and tent types in [folder]'s database. Calls block until the data is on disk: a camp must be saved
 * when the window closes or Android stops the app, and all of them together are a few kilobytes.
 */
internal class CampStore(
    private val folder: File,
) : AutoCloseable {
    private val file = File(folder, DATABASE_FILE)
    private val firstStart = !file.exists()
    private val oldCamps = CampFiles(File(folder, CAMPS_DIR), File(folder, PROJECT_FILE))

    // Opening that failed (a full disk) is tried again on the next call.
    private val opened = lazy { open() }

    fun loadCamps(): List<PlannerProject> =
        // Without a usable database the older version's camps can still be opened; saving tells the user about it.
        runCatching { query { camps() }.mapNotNull { it.toProject() } }
            .getOrElse { if (firstStart) oldCamps.load() else emptyList() }

    fun saveCamp(camp: PlannerProject) = query { saveCamp(camp.toRow()) }

    fun deleteCamp(id: String) = query { deleteCamp(id) }

    /** Null when none were ever saved. */
    fun loadTentTypes(): List<TentPreset>? =
        runCatching { query { tentTypes() }.mapNotNull { it.toPreset() } }
            .getOrElse { if (firstStart) oldTentTypes() else null }
            ?.ifEmpty { null }

    fun saveTentTypes(types: List<TentPreset>) = query { saveTentTypes(types.toRows()) }

    fun loadSyncedCamps(): List<SyncedCamp> =
        runCatching { query { syncedCamps() }.mapNotNull { it.toSyncedCamp() } }.getOrDefault(emptyList())

    fun saveSyncedCamp(camp: SyncedCamp) = query { saveSyncedCamp(camp.toRow()) }

    fun deleteSyncedCamp(campId: String) = query { deleteSyncedCamp(campId) }

    override fun close() {
        if (opened.isInitialized()) opened.value.close()
    }

    private fun <T> query(block: suspend CampDao.() -> T): T {
        val dao = opened.value.campDao()
        return runBlocking(Dispatchers.IO) { dao.block() }
    }

    private fun oldTentTypes(): List<TentPreset>? =
        SafeFiles.read(File(folder, INVENTORY_FILE)) { PlannerJson.json.decodeFromString<List<TentPreset>>(it) }

    /** A damaged database is moved aside, not overwritten, and the app starts over with the older version's files. */
    private fun open(): CampDatabase =
        try {
            connect()
        } catch (e: SQLiteException) {
            if (DAMAGED.find(e.message.orEmpty()) == null) throw e
            val suffix = ".corrupt-${System.currentTimeMillis()}"
            listOf("", "-wal", "-shm").map { File(folder, DATABASE_FILE + it) }.filter { it.exists() }.forEach {
                Files.move(it.toPath(), File(folder, it.name + suffix).toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            connect()
        }

    private fun connect(): CampDatabase {
        folder.mkdirs()
        val database =
            Room
                .databaseBuilder<CampDatabase>(name = file.absolutePath)
                .setDriver(BundledSQLiteDriver())
                .setQueryCoroutineContext(Dispatchers.IO)
                .build()
        var ready = false
        try {
            runBlocking(Dispatchers.IO) {
                val dao = database.campDao()
                if (!dao.isImported(FILES_IMPORT)) {
                    dao.importOnce(FILES_IMPORT, oldCamps.load().map { it.toRow() }, oldTentTypes().orEmpty().toRows())
                }
            }
            ready = true
        } finally {
            if (!ready) database.close()
        }
        return database
    }
}

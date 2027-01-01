package de.voculupo.historicalcamplayout.database

import androidx.room3.AutoMigration
import androidx.room3.ConstructedBy
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.Transaction
import androidx.room3.Upsert

@Dao
interface CampDao {
    @Query("SELECT * FROM camps")
    suspend fun camps(): List<CampRow>

    @Upsert
    suspend fun saveCamp(camp: CampRow)

    /** Leaves camps that are already there alone. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addCamps(camps: List<CampRow>)

    @Query("DELETE FROM camps WHERE id = :id")
    suspend fun deleteCamp(id: String)

    @Query("SELECT * FROM tent_types ORDER BY position")
    suspend fun tentTypes(): List<TentTypeRow>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTentTypes(types: List<TentTypeRow>)

    /** Removes nothing: a type that this version can't read must still be there for the next one. */
    @Upsert
    suspend fun saveTentTypes(types: List<TentTypeRow>)

    @Query("SELECT EXISTS(SELECT 1 FROM imports WHERE source = :source)")
    suspend fun isImported(source: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markImported(source: ImportRow)

    @Query("SELECT * FROM synced_camps")
    suspend fun syncedCamps(): List<SyncedCampRow>

    @Upsert
    suspend fun saveSyncedCamp(camp: SyncedCampRow)

    @Query("DELETE FROM synced_camps WHERE campId = :campId")
    suspend fun deleteSyncedCamp(campId: String)

    /** All or nothing, so an import that was cut off starts over on the next launch. */
    @Transaction
    suspend fun importOnce(
        source: String,
        camps: List<CampRow>,
        types: List<TentTypeRow>,
    ) {
        addCamps(camps)
        addTentTypes(types)
        markImported(ImportRow(source))
    }
}

/** A change to the rows needs a higher version and a migration; the schemas so far are in composeApp/schemas. */
@Database(
    entities = [CampRow::class, TentTypeRow::class, ImportRow::class, SyncedCampRow::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@ConstructedBy(CampDatabaseConstructor::class)
abstract class CampDatabase : RoomDatabase() {
    abstract fun campDao(): CampDao
}

/** Room generates the actual objects. */
@Suppress("KotlinNoActualForExpect")
expect object CampDatabaseConstructor : RoomDatabaseConstructor<CampDatabase> {
    override fun initialize(): CampDatabase
}

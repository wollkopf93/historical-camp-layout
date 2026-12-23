package de.voculupo.historicalcamplayout.database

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

    @Query("DELETE FROM tent_types")
    suspend fun deleteTentTypes()

    @Transaction
    suspend fun replaceTentTypes(types: List<TentTypeRow>) {
        deleteTentTypes()
        addTentTypes(types)
    }

    @Query("SELECT EXISTS(SELECT 1 FROM imports WHERE source = :source)")
    suspend fun isImported(source: String): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markImported(source: ImportRow)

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
@Database(entities = [CampRow::class, TentTypeRow::class, ImportRow::class], version = 1)
@ConstructedBy(CampDatabaseConstructor::class)
abstract class CampDatabase : RoomDatabase() {
    abstract fun campDao(): CampDao
}

/** Room generates the actual objects. */
@Suppress("KotlinNoActualForExpect")
expect object CampDatabaseConstructor : RoomDatabaseConstructor<CampDatabase> {
    override fun initialize(): CampDatabase
}

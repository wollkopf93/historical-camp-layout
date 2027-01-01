package de.voculupo.historicalcamplayout.database

import androidx.room3.Entity
import androidx.room3.PrimaryKey
import de.voculupo.historicalcamplayout.PlannerJson
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.sync.GroupRole
import de.voculupo.historicalcamplayout.sync.SyncedCamp
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json

/**
 * One camp. What the overview shows has columns; the plan is always read and written as a whole, so it stays one
 * JSON text, without the values that have a column. A new field of [PlannerProject] lands there without a migration.
 */
@Entity(tableName = "camps")
data class CampRow(
    @PrimaryKey val id: String,
    val name: String,
    val place: String,
    val startDate: String?,
    val endDate: String?,
    val notes: String,
    val template: Boolean,
    val plan: String,
)

/** A tent type, built in or the user's own; [position] keeps the order of the list. */
@Entity(tableName = "tent_types")
data class TentTypeRow(
    @PrimaryKey val id: String,
    val position: Int,
    val type: String,
)

/** Older files that were taken over, so a camp deleted since does not come back from them. */
@Entity(tableName = "imports")
data class ImportRow(
    @PrimaryKey val source: String,
)

/** See [SyncedCamp]; [base] is one JSON text, as nothing looks into it. */
@Entity(tableName = "synced_camps")
data class SyncedCampRow(
    @PrimaryKey val campId: String,
    val groupId: String,
    val cloudId: String,
    val role: String,
    val rev: Long,
    val base: String,
)

internal fun SyncedCamp.toRow() = SyncedCampRow(campId, groupId, cloudId, role.name, rev, Json.encodeToString(base))

internal fun SyncedCampRow.toSyncedCamp(): SyncedCamp? =
    runCatching { SyncedCamp(campId, groupId, cloudId, GroupRole.valueOf(role), rev, Json.decodeFromString(base)) }.getOrNull()

internal fun PlannerProject.toRow(): CampRow {
    val blank = PlannerProject()
    val plan =
        copy(
            id = blank.id,
            name = blank.name,
            place = blank.place,
            startDate = blank.startDate,
            endDate = blank.endDate,
            notes = blank.notes,
            template = blank.template,
        )
    return CampRow(
        id = id,
        name = name,
        place = place,
        startDate = startDate?.toString(),
        endDate = endDate?.toString(),
        notes = notes,
        template = template,
        plan = PlannerJson.json.encodeToString(plan),
    )
}

/** Null when the row can't be read; it stays in the database, and the other camps still open. */
internal fun CampRow.toProject(): PlannerProject? =
    runCatching {
        PlannerJson.json.decodeFromString<PlannerProject>(plan).copy(
            id = id,
            name = name,
            place = place,
            startDate = startDate?.let(LocalDate::parse),
            endDate = endDate?.let(LocalDate::parse),
            notes = notes,
            template = template,
        )
    }.getOrNull()

internal fun List<TentPreset>.toRows(): List<TentTypeRow> =
    mapIndexed { index, type -> TentTypeRow(type.id, index, PlannerJson.json.encodeToString(type)) }

internal fun TentTypeRow.toPreset(): TentPreset? = runCatching { PlannerJson.json.decodeFromString<TentPreset>(type) }.getOrNull()

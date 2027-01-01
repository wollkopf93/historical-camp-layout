package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.Camper
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** The fields of one part, each as JSON text. */
internal typealias Part = Map<String, String>

/**
 * A shared camp, cut into parts that change on their own: the camp itself, every tent, every zone, everybody who
 * comes along and every tent type of the user's own. Two people who change different tents, or different fields of one
 * tent, don't get in each other's way.
 */
internal typealias CampParts = Map<String, Part>

internal const val CAMP_PART = "camp"
internal const val TENT = "tent:"
private const val ZONE = "zone:"
internal const val PERSON = "person:"
internal const val TYPE = "type:"

/** Where a tent, zone or type stands in its list; the numbers on the plan follow from it. */
private const val ORDER = "order"

/** Above every number in a real camp. */
private const val NEW_PART = 1_000_000

/** Belongs to one device, is the key of its part, or has parts of its own. */
private val NOT_IN_CAMP_PART =
    setOf("id", "assets", "blockZones", "pixelsPerMeter", "customPresets", "campers", "withoutNames")

/** Writes every value, so a field that goes back to its default counts as a change. */
private val json =
    Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

/** What of this camp everybody in the group sees. */
internal fun PlannerProject.toParts(presets: List<TentPreset>): CampParts {
    val types = PlannerDomainOps.withCustomPresets(this, presets).customPresets
    return buildMap {
        val camp = copy(assets = emptyList(), blockZones = emptyList(), campers = emptyList())
        put(CAMP_PART, fieldsOf(PlannerProject.serializer(), camp) - NOT_IN_CAMP_PART)
        putNumbered(TENT, assets, PlacedAsset.serializer()) { it.id }
        putNumbered(ZONE, blockZones, BlockZone.serializer()) { it.id }
        putNumbered(PERSON, campers, Camper.serializer()) { it.id }
        putNumbered(TYPE, types, TentPreset.serializer()) { it.id }
    }
}

internal fun <T> MutableMap<String, Part>.putNumbered(
    kind: String,
    items: List<T>,
    serializer: KSerializer<T>,
    id: (T) -> String,
) = items.forEachIndexed { i, item -> put(kind + id(item), fieldsOf(serializer, item) - "id" + (ORDER to i.toString())) }

private fun <T> fieldsOf(
    serializer: KSerializer<T>,
    value: T,
): Part = json.encodeToJsonElement(serializer, value).jsonObject.mapValues { (_, field) -> field.toString() }

/**
 * The camp these parts make up. What is not shared comes from [local]. A tent that can't be read is left out; it is
 * probably from a newer version of the app. The tent types are in [PlannerProject.customPresets].
 */
internal fun CampParts.toProject(local: PlannerProject): PlannerProject {
    val header = this[CAMP_PART].orEmpty().mapNotNull { (name, text) -> parsed(text)?.let { name to it } }.toMap() - NOT_IN_CAMP_PART
    val own = json.encodeToJsonElement(PlannerProject.serializer(), local).jsonObject
    val camp =
        read(PlannerProject.serializer(), own + header)
            // One field that can't be read must not take the others along.
            ?: header.entries.fold(local) { camp, (name, value) ->
                val fields = json.encodeToJsonElement(PlannerProject.serializer(), camp).jsonObject
                read(PlannerProject.serializer(), fields + (name to value)) ?: camp
            }
    return camp.copy(
        parcel = camp.parcel.withinLimits(),
        assets = items(TENT, PlacedAsset.serializer()),
        blockZones = items(ZONE, BlockZone.serializer()),
        campers = items(PERSON, Camper.serializer()),
        customPresets = items(TYPE, TentPreset.serializer()).mapNotNull(PlannerDomainOps::importedPreset),
    )
}

/** Other apps could write anything; a site without area would crash the plan. */
private fun Parcel.withinLimits(): Parcel {
    fun side(meters: Float) = meters.coerceIn(PlannerDomainOps.MIN_PARCEL_METERS, Parcel.MAX_METERS)
    val sides = side(widthMeters) to side(heightMeters)
    return if (sides == widthMeters to heightMeters) this else Parcel(sides.first, sides.second, corners)
}

internal fun <T> CampParts.items(
    kind: String,
    serializer: KSerializer<T>,
): List<T> =
    entries
        .filter { it.key.startsWith(kind) }
        .sortedWith(compareBy({ it.value[ORDER]?.toIntOrNull() ?: Int.MAX_VALUE }, { it.key }))
        .mapNotNull { (id, part) -> readItem(id, part, serializer) }

private fun <T> readItem(
    id: String,
    part: Part,
    serializer: KSerializer<T>,
): T? {
    val fields = part.mapNotNull { (name, text) -> parsed(text)?.let { name to it } }.toMap()
    return read(serializer, fields + ("id" to JsonPrimitive(id.substringAfter(':'))))
}

private fun parsed(text: String): JsonElement? = runCatching { json.parseToJsonElement(text) }.getOrNull()

private fun <T> read(
    serializer: KSerializer<T>,
    fields: Map<String, JsonElement>,
): T? = runCatching { json.decodeFromJsonElement(serializer, JsonObject(fields)) }.getOrNull()

/**
 * Without what is left when somebody changed a tent at the very moment somebody else removed it: a change never says
 * where the tent stands in the list, and every whole part does.
 */
internal fun CampParts.whole(): CampParts = filter { (id, part) -> id == CAMP_PART || ORDER in part }

/** One change to a shared camp. */
internal sealed interface PartChange {
    val id: String

    data class Add(
        override val id: String,
        val part: Part,
    ) : PartChange

    data class Change(
        override val id: String,
        val fields: Part,
    ) : PartChange

    data class Remove(
        override val id: String,
    ) : PartChange
}

/**
 * What [local] has changed since [base]. Whatever this version of the app can't read of [base] does not count as
 * removed, so an older version leaves a newer one's fields and tents alone.
 */
internal fun changesSince(
    base: CampParts,
    local: PlannerProject,
    presets: List<TentPreset>,
): List<PartChange> = changesBetween(base.readable(), local.toParts(presets), base)

/** Only what this version of the app understands. */
internal fun CampParts.readable(): CampParts = toProject(PlannerProject()).let { it.toParts(it.customPresets) }

/** What a user of this device sees change when the group's camp goes from [old] to [new]. */
internal fun changesBetween(
    old: CampParts,
    new: CampParts,
    /** Added parts get numbers after the ones in here; [new] itself counts from 0, whatever was removed before. */
    numbers: CampParts = old,
): List<PartChange> {
    val added =
        new.filterKeys { it !in old }.map { (id, part) ->
            if (ORDER !in part) return@map PartChange.Add(id, part)
            val kind = id.substringBefore(':') + ":"
            val last = numbers.filterKeys { it.startsWith(kind) }.maxOfOrNull { it.value[ORDER]?.toIntOrNull() ?: 0 } ?: -1
            val first = new.entries.filter { it.key.startsWith(kind) && it.key !in old }.minOf { it.value.getValue(ORDER).toInt() }
            PartChange.Add(id, part + (ORDER to (last + 1 + part.getValue(ORDER).toInt() - first).toString()))
        }
    val changed =
        new.mapNotNull { (id, part) ->
            val before = old[id] ?: return@mapNotNull null
            val fields = part.filter { (name, value) -> name != ORDER && before[name] != value }
            if (fields.isEmpty()) null else PartChange.Change(id, fields)
        }
    return added + changed + (old.keys - new.keys).filter { it != CAMP_PART }.map(PartChange::Remove)
}

/** Puts tents, zones and types in the order they have in [other]; what is not in there goes to the end. */
internal fun CampParts.orderedLike(other: CampParts): CampParts =
    mapValues { (id, part) ->
        val own = part[ORDER]?.toIntOrNull() ?: return@mapValues part
        part + (ORDER to (other[id]?.get(ORDER) ?: (NEW_PART + own).toString()))
    }

internal fun CampParts.with(changes: List<PartChange>): CampParts =
    toMutableMap().also { parts ->
        changes.forEach { change ->
            when (change) {
                is PartChange.Add -> parts[change.id] = change.part

                // Nothing to change when the part is gone: a removal wins.
                is PartChange.Change -> parts[change.id]?.let { parts[change.id] = it + change.fields }

                is PartChange.Remove -> parts.remove(change.id)
            }
        }
    }

/** Own changes that still have to be sent, now that the group's camp is [remote]. */
internal data class Rebased(
    val changes: List<PartChange>,
    /** Somebody removed what the user was changing. */
    val lostToRemoval: Boolean,
)

internal fun List<PartChange>.onTopOf(remote: CampParts): Rebased {
    var lost = false
    val changes =
        mapNotNull { change ->
            val there = remote[change.id]
            when (change) {
                is PartChange.Add -> {
                    change.takeIf { there != change.part }
                }

                is PartChange.Change -> {
                    if (there == null) {
                        lost = true
                        return@mapNotNull null
                    }
                    change.fields
                        .filter { (name, value) -> there[name] != value }
                        .ifEmpty { null }
                        ?.let { PartChange.Change(change.id, it) }
                }

                is PartChange.Remove -> {
                    change.takeIf { there != null }
                }
            }
        }
    return Rebased(changes, lost)
}

/** The same as far as the group sees it: zoom and tent types aside. */
internal fun sameForGroup(
    a: PlannerProject,
    b: PlannerProject,
): Boolean = a == b.copy(pixelsPerMeter = a.pixelsPerMeter, customPresets = a.customPresets, withoutNames = a.withoutNames)

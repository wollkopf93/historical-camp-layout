package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import kotlinx.serialization.Serializable

/** In the group for the user's own devices, this is no camp but the camp people and their tents. */
internal const val CREW = "crew"

internal const val MEMBER = "member:"
internal const val OWN_TENT = "own:"

/** There as soon as any device has sent its people, so an empty list is not taken for one that was never sent. */
private val HEADER = mapOf("kind" to "\"$CREW\"")

/** What the user's own devices share besides the camps. [types] are the user's own tent types among the [tents]. */
internal data class Crew(
    val people: List<CrewMember>,
    val tents: List<OwnTent>,
    val types: List<TentPreset>,
)

/** The state of the server that this device last saw; what it has beyond that still has to be sent. */
@Serializable
data class SyncedCrew(
    val groupId: String,
    val base: Map<String, Map<String, String>>,
)

internal fun crewOf(
    people: List<CrewMember>,
    tents: List<OwnTent>,
    presets: List<TentPreset>,
): Crew {
    val used = tents.map { it.presetId }.toSet()
    return Crew(people, tents, presets.filter { it.userModified && it.id in used })
}

internal fun Crew.toParts(): CampParts =
    buildMap {
        put(CAMP_PART, HEADER)
        putNumbered(MEMBER, people, CrewMember.serializer()) { it.id }
        putNumbered(OWN_TENT, tents, OwnTent.serializer()) { it.id }
        putNumbered(TYPE, types, TentPreset.serializer()) { it.id }
    }

internal fun CampParts.toCrew(): Crew =
    Crew(
        people = items(MEMBER, CrewMember.serializer()),
        tents = items(OWN_TENT, OwnTent.serializer()),
        types = items(TYPE, TentPreset.serializer()).mapNotNull(PlannerDomainOps::importedPreset),
    )

/**
 * Two devices that meet for the first time may both know Anna, each with an id of its own. Returns which ids of [this]
 * device stand for somebody, or some tent, that is in [there] already.
 */
internal fun Crew.sameAs(there: Crew): Map<String, String> {
    val people =
        people
            .filter { person -> there.people.none { it.id == person.id } }
            .mapNotNull { person ->
                there.people
                    .firstOrNull { it.name.equals(person.name, ignoreCase = true) }
                    ?.let { person.id to it.id }
            }.toMap()
    val tents =
        tents.filter { tent -> there.tents.none { it.id == tent.id } }.mapNotNull { tent ->
            val moved = tent.withIds(people)
            there.tents.firstOrNull { other -> other.looksLike(moved) }?.let { tent.id to it.id }
        }
    return people + tents
}

private fun OwnTent.looksLike(other: OwnTent) =
    presetId == other.presetId && name == other.name && owners.map { it.id }.toSet() == other.owners.map { it.id }.toSet()

internal fun OwnTent.withIds(moved: Map<String, String>): OwnTent =
    copy(id = moved[id] ?: id, owners = owners.map { it.copy(id = moved[it.id] ?: it.id) })

/** The same crew under the ids in [moved]; nobody is in it twice. */
internal fun Crew.withIds(moved: Map<String, String>): Crew =
    copy(
        people = people.map { it.copy(id = moved[it.id] ?: it.id) }.distinctBy { it.id },
        tents = tents.map { it.withIds(moved) }.distinctBy { it.id },
    )

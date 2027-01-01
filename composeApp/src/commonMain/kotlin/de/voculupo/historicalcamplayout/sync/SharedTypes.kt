package de.voculupo.historicalcamplayout.sync

import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset

/** The tent types on this device after taking in a group's, and which of the own ones had to move to another id. */
internal data class TakenTypes(
    val presets: List<TentPreset>,
    val moved: Map<String, String>,
)

/**
 * In a group a tent type looks the same for everybody, so [incoming] types win. If this device already had another
 * type under the same id, that one is kept under a new id for the camps that use it. [shared] are the types the camp
 * had before; those only follow the group.
 */
internal fun takeTypes(
    presets: List<TentPreset>,
    incoming: List<TentPreset>,
    shared: Set<String>,
    otherCamps: List<PlannerProject>,
    ownTents: List<OwnTent>,
    newId: () -> String,
): TakenTypes {
    val types = presets.associateBy { it.id }.toMutableMap()
    val moved = mutableMapOf<String, String>()
    val used by lazy { (otherCamps.flatMap { it.typesInUse() } + ownTents.map { it.presetId }).toSet() }
    incoming.forEach { type ->
        val own = types[type.id]
        if (own != null && own.copy(userModified = true) != type && type.id !in shared && (own.userModified || own.id in used)) {
            val id = newId()
            types[id] = own.copy(id = id, userModified = true)
            moved[own.id] = id
        }
        types[type.id] = type
    }
    return TakenTypes(types.values.sortedBy { it.name }, moved)
}

private fun PlannerProject.typesInUse() =
    assets.map { it.presetId } + autoSetup?.tentPresetIds.orEmpty() + autoSetup?.sailPresetIds.orEmpty()

/** The same camp with types that moved to another id. */
internal fun PlannerProject.withTypeIds(moved: Map<String, String>): PlannerProject {
    fun id(old: String) = moved[old] ?: old
    return copy(
        assets = assets.map { it.copy(presetId = id(it.presetId), own = it.own?.withTypeIds(moved)) },
        autoSetup = autoSetup?.copy(tentPresetIds = autoSetup.tentPresetIds.map(::id), sailPresetIds = autoSetup.sailPresetIds.map(::id)),
    )
}

internal fun OwnTent.withTypeIds(moved: Map<String, String>): OwnTent = copy(presetId = moved[presetId] ?: presetId)

package de.voculupo.historicalcamplayout

import kotlinx.serialization.Serializable

/** A tent the group really has, and whose it is; without [owners] it is everybody's. It looks the same at every camp. */
@Serializable
data class OwnTent(
    val id: String,
    val presetId: String,
    /** "Familie Weber"; empty to call it after its owners. */
    val name: String = "",
    /** Several for a family that always shares one. */
    val owners: List<CrewMember> = emptyList(),
    val color: ClothColor = ClothColor.LINEN,
    val stripes: ClothColor? = null,
    val sleeps: Int? = null,
) {
    /** The tent is called after the grown-ups, if there are any. */
    val ownerNames: List<String> get() = owners.filterNot { it.child }.ifEmpty { owners }.map { it.name }

    fun belongsTo(personId: String): Boolean = owners.any { it.id == personId }

    /** With [person] beside its other owners, or without. */
    fun withOwner(
        person: CrewMember,
        owns: Boolean,
    ): OwnTent = copy(owners = owners.filterNot { it.id == person.id } + listOfNotNull(person.takeIf { owns }))
}

/** Tents that come and go with their owners. Who pitches one without its owners has borrowed it, so that is not stored. */
object OwnTents {
    fun anyOwnerComes(
        camp: PlannerProject,
        tent: OwnTent,
    ): Boolean = camp.campers.any { it.comes && tent.belongsTo(it.id) }

    fun isLent(
        camp: PlannerProject,
        asset: PlacedAsset,
    ): Boolean = asset.own?.let { it.owners.isNotEmpty() && !anyOwnerComes(camp, it) } == true

    fun standing(
        camp: PlannerProject,
        ownId: String,
    ): PlacedAsset? = camp.assets.firstOrNull { it.own?.id == ownId }

    /** Tents whose owners come but which are not on the plan yet. */
    fun missing(
        camp: PlannerProject,
        tents: List<OwnTent>,
    ): List<OwnTent> = tents.filter { anyOwnerComes(camp, it) && standing(camp, it.id) == null }

    /** Tents on the plan that nobody they belong to would be with any more once [personId] stays at home. */
    fun leftBy(
        camp: PlannerProject,
        personId: String,
    ): List<PlacedAsset> {
        val without = camp.copy(campers = camp.campers.filterNot { it.id == personId })
        return camp.assets.filter { it.own?.belongsTo(personId) == true && !isLent(camp, it) && isLent(without, it) }
    }

    /** Puts [personId] into the first tent of their own on the plan, unless they have one for each night already. */
    fun settle(
        camp: PlannerProject,
        personId: String,
    ): PlannerProject {
        val standing = camp.assets.map { it.id }.toSet()
        val home = camp.assets.firstOrNull { it.own?.belongsTo(personId) == true } ?: return camp
        return camp.copy(
            campers =
                camp.campers.map { camper ->
                    if (camper.id != personId || camper.tentId in standing) return@map camper
                    camper.copy(
                        tentId = home.id,
                        tentSince = camp.campers.maxOf { it.tentSince } + 1,
                        moves = camper.moves.filterValues { it in standing },
                    )
                },
        )
    }

    /** [asset] as the group's [tent]; a name typed only for this camp stays. */
    fun linked(
        asset: PlacedAsset,
        tent: OwnTent,
        typeName: String,
    ): PlacedAsset {
        val ownName = asset.label.isNotBlank() && !hasDefaultLabel(asset) && asset.label != asset.own?.name && asset.label != typeName
        return asset.copy(own = tent, label = if (ownName) asset.label else tent.name.ifBlank { typeName })
    }

    /** After an auto setup: tents of the right type nobody has a claim to become those of the people who come. */
    fun claimed(
        camp: PlannerProject,
        tents: List<OwnTent>,
        presets: Map<String, TentPreset>,
    ): PlannerProject =
        missing(camp, tents).fold(camp) { plan, tent ->
            val typeName = presets[tent.presetId]?.name.orEmpty()
            val used = CampPeople.tentsInUse(plan)
            val free =
                plan.assets.firstOrNull {
                    it.presetId == tent.presetId && it.own == null && it.id !in used && (hasDefaultLabel(it) || it.label == typeName)
                } ?: return@fold plan
            val dressed = linked(free, tent, typeName).copy(color = tent.color, stripes = tent.stripes, sleeps = tent.sleeps)
            val placed = plan.copy(assets = plan.assets.map { if (it.id == free.id) dressed else it })
            tent.owners.fold(placed) { settled, owner -> settle(settled, owner.id) }
        }
}

package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.Camper
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.NightView
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.OwnTents
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.newId
import de.voculupo.historicalcamplayout.hasDefaultLabel
import kotlinx.coroutines.flow.update

/** The fixed group, and who is at which camp, for which nights and in which tent. */
class Campers internal constructor(
    private val session: CampSession,
    private val storage: ProjectStorage,
) {
    private val crew get() = session.state.value.crew

    /** Guests of all camps, the open one as it is now and not as it was last saved. */
    private val knownGuests: List<Camper>
        get() {
            val state = session.state.value
            return CampPeople.guests(state.camps.filter { it.id != state.project.id } + state.project, crew).map { (guest, _) -> guest }
        }

    // --- The open camp

    fun setNights(
        personId: String,
        nights: Set<Int>,
    ) = session.mutateProject { arriving(personId) { withNights(personId, nights) } }

    fun toggleNight(
        personId: String,
        night: Int,
    ) = session.mutateProject {
        val now =
            campers
                .firstOrNull { it.id == personId }
                ?.let { CampPeople.nightsOf(it, this) }
                .orEmpty()
                .toSet()
        arriving(personId) { withNights(personId, if (night in now) now - night else now + night) }
    }

    /** Puts the whole group on the list, all nights. */
    fun inviteCrew() = come(crew)

    /** These come along for all nights, each with their own tent. */
    fun come(people: List<CrewMember>) = session.mutateProject { people.fold(this) { camp, person -> camp.joinedBy(person) } }

    /** Stays at home this time; [takingTents] with the tents that only came because of them. */
    fun leave(
        personId: String,
        takingTents: Boolean = false,
    ) = session.mutateProject {
        val gone = if (takingTents) OwnTents.leftBy(this, personId).map { it.id }.toSet() else emptySet()
        withNights(personId, emptySet()).copy(assets = assets.filterNot { it.id in gone })
    }

    /** The same tent for all nights; null takes the person out of theirs. */
    fun setTent(
        personId: String,
        tentId: String?,
    ) = session.mutateProject {
        edit(personId) { if (tentId == this.tentId && moves.isEmpty()) this else inTent(tentId, campers).copy(moves = emptyMap()) }
    }

    /** Another tent for one night only. */
    fun setTent(
        personId: String,
        night: Int,
        tentId: String?,
    ) = session.mutateProject {
        edit(personId) {
            // Who has no tent at all yet gets this one, except for the nights that were left open on purpose.
            if (this.tentId == null && tentId != null && moves.isEmpty()) {
                val others = CampPeople.nightsOf(this, this@mutateProject) - night
                inTent(tentId, campers).copy(moves = others.associateWith { null })
            } else {
                copy(moves = if (tentId == this.tentId) moves - night else moves + (night to tentId))
            }
        }
    }

    private fun Camper.inTent(
        tentId: String?,
        all: List<Camper>,
    ) = copy(tentId = tentId, tentSince = if (tentId == null) 0 else all.maxOf { it.tentSince } + 1)

    /** Takes the person out of [tentId] in every night, and leaves their other nights alone. */
    fun leaveTent(
        personId: String,
        tentId: String,
    ) = session.mutateProject {
        edit(personId) {
            val left = copy(moves = moves.mapValues { (_, tent) -> tent.takeIf { it != tentId } })
            if (left.tentId != tentId) left else left.copy(tentId = null, tentSince = 0, moves = left.moves.filterValues { it != null })
        }
    }

    /** Gives the person [tentId] for every night they have no tent yet. */
    fun moveInto(
        personId: String,
        tentId: String,
    ) = session.mutateProject {
        val standing = assets.map { it.id }.toSet()
        edit(personId) {
            if (this.tentId == null || this.tentId !in standing) {
                inTent(tentId, campers).copy(moves = moves.filterValues { it in standing })
            } else {
                copy(moves = moves.mapValues { (_, tent) -> if (tent in standing) tent else tentId })
            }
        }
    }

    fun setPlaces(
        tentId: String,
        places: Int,
    ) = session.mutateProject {
        copy(assets = assets.map { if (it.id == tentId) it.copy(sleeps = places.coerceIn(CampPeople.PLACES)) else it })
    }

    /** Adds somebody who comes this once and returns their id. A guest of an earlier camp is the same person again. */
    fun addGuest(
        name: String,
        child: Boolean = false,
    ): String? {
        val clean = name.cleanName() ?: return null
        val open = session.state.value.project
        open.campers.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.let { here ->
            if (!here.comes) come(listOf(CrewMember(here.id, here.name, here.child)))
            return here.id
        }
        val member = crew.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        val before = knownGuests.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        val person = member ?: before?.let { CrewMember(it.id, it.name, it.child) } ?: CrewMember(newId("p-"), clean, child)
        come(listOf(person))
        return person.id
    }

    /** Somebody new at the open camp, all nights; returns their id. */
    fun add(
        name: String,
        guest: Boolean,
        child: Boolean = false,
    ): String? {
        if (guest) return addGuest(name, child)
        val clean = name.cleanName() ?: return null
        val here =
            session.state.value.project.campers
                .firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (here == null) addMember(clean, child) else admit(here.id, here.name, here.child)
        val member = crew.firstOrNull { it.name.equals(clean, ignoreCase = true) } ?: return null
        come(listOf(member))
        return member.id
    }

    /** Live while typing; [finishRename] then carries it to the group and the other camps. */
    fun renameLive(
        personId: String,
        name: String,
    ) = session.updateProjectLive { edit(personId) { copy(name = name.take(MAX_NAME)) } }

    fun finishRename(
        personId: String,
        before: String,
    ) {
        val typed =
            session.state.value.project.campers
                .firstOrNull { it.id == personId }
                ?.name ?: return
        val clean = typed.cleanName() ?: before
        session.updateProjectLive { edit(personId) { copy(name = clean) } }
        session.commitHistory()
        if (clean != before) changeEverywhere(personId) { copy(name = clean) }
    }

    /** Takes the person into the fixed group, or out of it; then they are a guest at every camp they are at. */
    fun setGuest(
        personId: String,
        guest: Boolean,
    ) {
        val camper = CampPeople.listed(session.state.value.project, crew).firstOrNull { it.id == personId } ?: return
        if (guest) dismiss(personId) else admit(camper.id, camper.name, camper.child)
    }

    fun showNights(view: NightView?) = session.state.update { it.copy(nightView = view) }

    // --- The fixed group

    /** Returns false when the name is empty or taken. The person is also put on the lists of the camps in [campIds]. */
    fun addMember(
        name: String,
        child: Boolean = false,
        campIds: Set<String> = emptySet(),
    ): Boolean {
        val clean = name.cleanName() ?: return false
        if (crew.any { it.name.equals(clean, ignoreCase = true) }) return false
        val guest = knownGuests.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        val member = CrewMember(guest?.id ?: newId("p-"), guest?.name ?: clean, guest?.child ?: child)
        admit(member.id, member.name, member.child)
        if (campIds.isNotEmpty()) {
            inAllCamps {
                if (id in campIds && campers.none { it.id == member.id }) {
                    listing(member).withNights(member.id, null)
                } else {
                    this
                }
            }
        }
        return true
    }

    /** From now on the person is in the group, at the camps they were a guest at too. */
    fun admit(
        personId: String,
        name: String,
        child: Boolean = false,
    ) {
        changeCrew { if (any { it.id == personId }) this else this + CrewMember(personId, name, child) }
        inAllCamps { if (campers.any { it.id == personId }) edit(personId) { copy(guest = false) } else this }
    }

    fun changeMember(
        personId: String,
        name: String,
        child: Boolean,
    ) = name.cleanName()?.let { changeEverywhere(personId) { copy(name = it, child = child) } }

    fun setChild(
        personId: String,
        child: Boolean,
    ) = changeEverywhere(personId) { copy(child = child) }

    /** The person stays on the lists of the camps they are at, as a guest. */
    fun dismiss(personId: String) {
        changeCrew { filterNot { it.id == personId } }
        inAllCamps { if (campers.any { it.id == personId }) edit(personId) { copy(guest = true) } else this }
    }

    /** For the table of the year: the nights of one person at any camp. */
    fun setNightsAt(
        campId: String,
        personId: String,
        nights: Set<Int>,
    ) {
        // A guest may not be on the list of this camp yet.
        val guest = knownGuests.firstOrNull { it.id == personId }
        session.camps.edit(campId) {
            val known = guest == null || campers.any { it.id == personId }
            val listed = if (known) this else listing(CrewMember(guest.id, guest.name, guest.child))
            val changed = listed.withNights(personId, nights)
            // The tent itself waits until the camp is open: nobody would see where it went.
            if (nights.isEmpty()) changed else OwnTents.settle(changed, personId)
        }
    }

    /** The name or age of a person, in the group, on the lists of all camps and for the tents that are theirs. */
    private fun changeEverywhere(
        personId: String,
        change: CrewMember.() -> CrewMember,
    ) {
        fun List<CrewMember>.changed() = map { if (it.id == personId) it.change() else it }
        changeCrew { changed() }
        changeTents { map { it.copy(owners = it.owners.changed()) } }
        inAllCamps {
            copy(
                campers =
                    campers.map { camper ->
                        if (camper.id != personId) return@map camper
                        val person = CrewMember(camper.id, camper.name, camper.child).change()
                        camper.copy(name = person.name, child = person.child)
                    },
                assets = assets.map { it.copy(own = it.own?.copy(owners = it.own.owners.changed())) },
            )
        }
    }

    // --- The tents of the group

    /** Adds one of the group's tents or changes it, at all camps where it stands. [assetId] says which one on the open plan it is. */
    fun saveTent(
        tent: OwnTent,
        assetId: String? = null,
    ) {
        val clean = tent.copy(name = tent.name.trim().take(MAX_NAME))
        val typeName = typeName(clean.presetId)
        val before =
            session.state.value.ownTents
                .firstOrNull { it.id == clean.id }
        changeTents { if (any { it.id == clean.id }) map { if (it.id == clean.id) clean else it } else this + clean }
        inAllCamps {
            copy(
                assets =
                    assets.map {
                        val isIt = it.own?.id == clean.id || (it.id == assetId && it.own == null && it.presetId == clean.presetId)
                        when {
                            it.id == assetId && isIt -> it.copy(own = clean, label = clean.name.ifBlank { typeName })
                            isIt -> OwnTents.linked(it, clean, typeName)
                            else -> it
                        }
                    },
            )
        }
        // A new owner who has no tent yet sleeps in this one; who was taken out of it stays out.
        val joined = clean.owners.filterNot { before?.belongsTo(it.id) == true }
        session.mutateProject { joined.fold(this) { camp, owner -> OwnTents.settle(camp, owner.id) } }
    }

    fun newTent(presetId: String) = OwnTent(id = newId("own-"), presetId = presetId)

    /** The tents on the plans stay, as any tent of their type. */
    fun removeTent(id: String) {
        changeTents { filterNot { it.id == id } }
        inAllCamps { copy(assets = assets.map { if (it.own?.id == id) it.copy(own = null) else it }) }
    }

    /** What was changed on the plan about one of the group's tents, kept for the next camp. */
    fun keepLooks(assetId: String) {
        val asset =
            session.state.value.project.assets
                .firstOrNull { it.id == assetId } ?: return
        val own = asset.own ?: return
        val label = asset.label.trim()
        val name = if (hasDefaultLabel(asset) || label == typeName(asset.presetId)) "" else label
        val now = own.copy(name = name.take(MAX_NAME), color = asset.color, stripes = asset.stripes, sleeps = asset.sleeps)
        if (now != own &&
            session.state.value.ownTents
                .any { it.id == own.id }
        ) {
            saveTent(now)
        }
    }

    /** Puts a tent of the group on the open plan where there is room; returns its id there. [withOwners] brings them along. */
    fun putUp(
        tentId: String,
        withOwners: Boolean = false,
        select: Boolean = true,
    ): String? {
        val tent =
            session.state.value.ownTents
                .firstOrNull { it.id == tentId } ?: return null
        session.mutateProject {
            val placed = pitched(tent)
            if (withOwners) {
                tent.owners.fold(placed) { camp, owner -> camp.joinedBy(owner) }
            } else {
                tent.owners.fold(placed) { camp, owner -> OwnTents.settle(camp, owner.id) }
            }
        }
        val id = OwnTents.standing(session.state.value.project, tentId)?.id
        if (id != null &&
            select
        ) {
            session.state.update { it.copy(selectedAssetIds = setOf(id), selectedZoneId = null, selectedRopeIndex = null) }
        }
        return id
    }

    /** Puts up all tents whose owners come and which are not on the plan yet. */
    fun putUpMissing() =
        session.mutateProject {
            OwnTents.missing(this, session.state.value.ownTents).fold(this) { camp, tent ->
                tent.owners.fold(camp.pitched(tent)) { settled, owner -> OwnTents.settle(settled, owner.id) }
            }
        }

    // --- A tent on the open plan

    /** Puts up a tent of this type where there is room, nobody's yet; returns its id. */
    fun pitch(presetId: String): String? {
        val presets = session.state.value.presets
        val asset = newAsset(presets.firstOrNull { it.id == presetId } ?: return null)
        session.mutateProject { copy(assets = assets + asset.copy(position = FreeSpot.find(this, asset, presets))) }
        return asset.id.takeIf { assetOf(it) != null }
    }

    fun takeDown(assetId: String) {
        session.mutateProject { copy(assets = assets.filterNot { it.id == assetId }) }
        session.state.update { it.copy(selectedAssetIds = it.selectedAssetIds - assetId, selectedRopeIndex = null) }
    }

    /** Live while typing; [finishLabel] then keeps the name for the next camp too. Empty goes back to the name after its people. */
    fun labelLive(
        assetId: String,
        name: String,
    ) = session.updateProjectLive { copy(assets = assets.map { if (it.id == assetId) it.copy(label = name.take(MAX_NAME)) else it }) }

    fun finishLabel(assetId: String) {
        session.commitHistory()
        keepLooks(assetId)
    }

    /** Makes the tent [person]'s, beside its other owners, or no longer theirs. */
    fun setOwner(
        assetId: String,
        person: CrewMember,
        owns: Boolean,
    ) {
        val asset = assetOf(assetId) ?: return
        val tent = asset.own ?: if (owns) ownTentLike(asset) else return
        saveTent(tent.withOwner(person, owns), assetId)
    }

    /** One of the group's tents that looks like [asset]; not saved yet. */
    fun ownTentLike(asset: PlacedAsset): OwnTent {
        val typed = asset.label.takeUnless { hasDefaultLabel(asset) || it == typeName(asset.presetId) }.orEmpty()
        return newTent(asset.presetId).copy(name = typed, color = asset.color, stripes = asset.stripes, sleeps = asset.sleeps)
    }

    /** The tent is of another type after all; one of the group's is that at every camp. */
    fun changeType(
        assetId: String,
        presetId: String,
    ) {
        val asset = assetOf(assetId) ?: return
        val own = asset.own
        if (own != null) return changeOwnType(own, presetId)
        session.mutateProject { copy(assets = assets.map { if (it.id == assetId) retyped(it, presetId) else it }) }
    }

    fun changeOwnType(
        tent: OwnTent,
        presetId: String,
    ) {
        val changed = tent.copy(presetId = presetId, sleeps = null)
        changeTents { map { if (it.id == tent.id) changed else it } }
        inAllCamps { copy(assets = assets.map { if (it.own?.id == tent.id) retyped(it, presetId).copy(own = changed) else it }) }
    }

    private fun PlannerProject.retyped(
        asset: PlacedAsset,
        presetId: String,
    ): PlacedAsset {
        val preset =
            session.state.value.presets
                .firstOrNull { it.id == presetId }
        if (preset == null || asset.presetId == presetId) return asset
        val fresh = newAsset(preset)
        val unnamed = hasDefaultLabel(asset) || asset.label.trim() == typeName(asset.presetId)
        return fresh.copy(
            id = asset.id,
            label = if (unnamed) preset.name else asset.label,
            position = PlannerDomainOps.constrainAssetCenterToParcel(asset.position, preset, parcel),
            rotationDeg = asset.rotationDeg,
            groupId = asset.groupId,
            color = asset.color,
            stripes = asset.stripes,
            own = asset.own,
            isLocked = asset.isLocked,
            showRopes = asset.showRopes,
        )
    }

    private fun assetOf(id: String) =
        session.state.value.project.assets
            .firstOrNull { it.id == id }

    /** From now on [tentId] is the only tent of the group that is [person]'s, beside its other owners. */
    fun giveTent(
        person: CrewMember,
        tentId: String,
    ) = session.state.value.ownTents.forEach { tent ->
        if (tent.belongsTo(person.id) != (tent.id == tentId)) saveTent(tent.withOwner(person, tent.id == tentId))
    }

    private fun typeName(presetId: String) =
        session.state.value.presets
            .firstOrNull { it.id == presetId }
            ?.name
            .orEmpty()

    private fun newAsset(preset: TentPreset) =
        PlacedAsset(
            id = newId(),
            presetId = preset.id,
            label = preset.name,
            position = Vec2(0f, 0f),
            safetyMarginMeters = preset.defaultSafetyMarginMeters,
            heightRange = preset.defaultHeightRange,
            ropes = PlannerDomainOps.defaultRopes(preset),
        )

    private fun PlannerProject.pitched(tent: OwnTent): PlannerProject {
        if (OwnTents.standing(this, tent.id) != null) return this
        val presets = session.state.value.presets
        val preset = presets.firstOrNull { it.id == tent.presetId } ?: return this
        val asset =
            newAsset(preset).copy(
                label = tent.name.ifBlank { preset.name },
                color = tent.color,
                stripes = tent.stripes,
                sleeps = tent.sleeps,
                own = tent,
            )
        return copy(assets = assets + asset.copy(position = FreeSpot.find(this, asset, presets)))
    }

    /** [change] may bring [personId] along who was not coming before; then their tents come too. */
    private fun PlannerProject.arriving(
        personId: String,
        change: PlannerProject.() -> PlannerProject,
    ): PlannerProject {
        fun PlannerProject.isThere() = campers.any { it.id == personId && it.comes }
        val changed = change()
        if (isThere() || !changed.isThere()) return changed
        val tents =
            session.state.value.ownTents
                .filter { it.belongsTo(personId) }
        return OwnTents.settle(tents.fold(changed) { camp, tent -> camp.pitched(tent) }, personId)
    }

    private fun PlannerProject.joinedBy(person: CrewMember) = arriving(person.id) { listing(person).withNights(person.id, null) }

    /** With [person] on the list, not coming yet. */
    private fun PlannerProject.listing(person: CrewMember) =
        if (campers.any { it.id == person.id }) {
            this
        } else {
            copy(campers = campers + CampPeople.atHome(person).copy(guest = crew.none { it.id == person.id }))
        }

    private fun inAllCamps(change: PlannerProject.() -> PlannerProject) {
        // Not an undo step of its own: undo must not bring back an old name in one camp only.
        session.changeWithHistory(change)
        session.camps.editOthers(change)
    }

    private fun changeCrew(change: List<CrewMember>.() -> List<CrewMember>) {
        val changed = crew.change()
        if (changed == crew) return
        session.state.update { it.copy(crew = changed) }
        storage.changeSettings { copy(crew = changed) }
    }

    private fun changeTents(change: List<OwnTent>.() -> List<OwnTent>) {
        val changed =
            session.state.value.ownTents
                .change()
        if (changed == session.state.value.ownTents) return
        session.state.update { it.copy(ownTents = changed) }
        storage.changeSettings { copy(tents = changed) }
    }

    /** Changes a person of this camp; somebody of the group who was not on its list yet comes onto it. */
    private fun PlannerProject.edit(
        personId: String,
        change: Camper.() -> Camper,
    ): PlannerProject {
        if (campers.any { it.id == personId }) return copy(campers = campers.map { if (it.id == personId) it.change() else it })
        val member = crew.firstOrNull { it.id == personId } ?: return this
        return copy(campers = campers + CampPeople.atHome(member).change())
    }

    private fun PlannerProject.withNights(
        personId: String,
        nights: Set<Int>?,
    ) = edit(personId) { copy(nights = nights?.let { CampPeople.tidyNights(it, CampPeople.nightCount(this@withNights)) }) }

    private fun String.cleanName() = trim().take(MAX_NAME).ifBlank { null }

    private companion object {
        const val MAX_NAME = 40
    }
}

package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.CampPeople
import de.voculupo.historicalcamplayout.Camper
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.NightView
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.ProjectStorage
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.newId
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
    ) = session.mutateProject { withNights(personId, nights) }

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
        withNights(personId, if (night in now) now - night else now + night)
    }

    /** Puts the whole group on the list, all nights. */
    fun inviteCrew() =
        session.mutateProject { copy(campers = crew.fold(this) { camp, member -> camp.withNights(member.id, null) }.campers) }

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
    fun addGuest(name: String): String? {
        val clean = name.cleanName() ?: return null
        val open = session.state.value.project
        open.campers.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.let { here ->
            if (!here.comes) setNights(here.id, (0 until CampPeople.nightCount(open)).toSet())
            return here.id
        }
        val member = crew.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        val before = knownGuests.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        val id = member?.id ?: before?.id ?: newId("p-")
        session.mutateProject { copy(campers = campers + Camper(id, member?.name ?: before?.name ?: clean, guest = member == null)) }
        return id
    }

    /** Somebody new at the open camp, all nights; returns their id. */
    fun add(
        name: String,
        guest: Boolean,
    ): String? {
        if (guest) return addGuest(name)
        val clean = name.cleanName() ?: return null
        val here =
            session.state.value.project.campers
                .firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (here == null) addMember(clean) else admit(here.id, here.name)
        val id = crew.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.id ?: return null
        session.mutateProject { withNights(id, null) }
        return id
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
        if (clean != before) renameEverywhere(personId, clean)
    }

    /** Takes the person into the fixed group, or out of it and keeps them as a guest here. */
    fun setGuest(
        personId: String,
        guest: Boolean,
    ) {
        val camper = CampPeople.listed(session.state.value.project, crew).firstOrNull { it.id == personId } ?: return
        session.mutateProject { edit(personId) { copy(guest = guest) } }
        if (guest) changeCrew { filterNot { it.id == personId } } else admit(camper.id, camper.name)
    }

    /** Takes a guest off the list of the open camp. */
    fun removeFromCamp(personId: String) = session.mutateProject { copy(campers = campers.filterNot { it.id == personId }) }

    fun showNights(view: NightView?) = session.state.update { it.copy(nightView = view) }

    // --- The fixed group

    /** Returns false when the name is empty or taken. */
    fun addMember(name: String): Boolean {
        val clean = name.cleanName() ?: return false
        if (crew.any { it.name.equals(clean, ignoreCase = true) }) return false
        val guest = knownGuests.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        admit(guest?.id ?: newId("p-"), guest?.name ?: clean)
        return true
    }

    /** From now on the person is in the group, at the camps they were a guest at too. */
    fun admit(
        personId: String,
        name: String,
    ) {
        changeCrew { if (any { it.id == personId }) this else this + CrewMember(personId, name) }
        inAllCamps { if (campers.any { it.id == personId }) edit(personId) { copy(guest = false) } else this }
    }

    fun renameMember(
        personId: String,
        name: String,
    ) = name.cleanName()?.let { renameEverywhere(personId, it) }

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
            val listed = if (known) this else copy(campers = campers + Camper(guest.id, guest.name, guest = true, nights = emptySet()))
            listed.withNights(personId, nights)
        }
    }

    private fun renameEverywhere(
        personId: String,
        name: String,
    ) {
        changeCrew { map { if (it.id == personId) it.copy(name = name) else it } }
        inAllCamps { if (campers.any { it.id == personId }) edit(personId) { copy(name = name) } else this }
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

    /** Changes a person of this camp; somebody of the group who was not on its list yet comes onto it. */
    private fun PlannerProject.edit(
        personId: String,
        change: Camper.() -> Camper,
    ): PlannerProject {
        if (campers.any { it.id == personId }) return copy(campers = campers.map { if (it.id == personId) it.change() else it })
        val member = crew.firstOrNull { it.id == personId } ?: return this
        return copy(campers = campers + Camper(member.id, member.name, nights = emptySet()).change())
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

package de.voculupo.historicalcamplayout

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.plus
import kotlin.math.PI
import kotlin.math.roundToInt

/** Who is at a camp, for which nights and in which tent. */
object CampPeople {
    /** Sleeping places that can be set for a tent; 0 for a kitchen or a store. */
    val PLACES = 0..20

    /** Ground one sleeper takes with their things. */
    private const val SQUARE_METERS_PER_SLEEPER = 4f

    // --- Nights

    /** At least one: a camp of one day or without a date asks only whether somebody comes at all. */
    fun nightCount(camp: PlannerProject): Int = nightCount(camp.startDate, camp.lastDay)

    private fun nightCount(
        start: LocalDate?,
        end: LocalDate?,
    ): Int = if (start == null || end == null) 1 else start.daysUntil(end).coerceAtLeast(1)

    /** False where there is nothing to choose between but coming or not. */
    fun hasNights(camp: PlannerProject): Boolean = camp.startDate != null && camp.lastDay != camp.startDate

    fun dateOf(
        camp: PlannerProject,
        night: Int,
    ): LocalDate? = camp.startDate?.plus(night, DateTimeUnit.DAY)

    fun nightsOf(
        camper: Camper,
        camp: PlannerProject,
    ): List<Int> = (0 until nightCount(camp)).filter(camper::staysOn)

    /** All nights are kept as null, so they stay all when the camp gets longer. */
    fun tidyNights(
        nights: Set<Int>,
        count: Int,
    ): Set<Int>? = nights.filter { it in 0 until count }.toSet().takeIf { it.size < count }

    /**
     * New dates for [camp]. Whoever comes for some nights keeps their dates where the old and the new ones overlap;
     * a camp moved to another week keeps the first, second, third night instead.
     */
    fun withDates(
        camp: PlannerProject,
        start: LocalDate?,
        end: LocalDate?,
    ): PlannerProject {
        val dated = camp.copy(startDate = start, endDate = end)
        if (start == null || (start == camp.startDate && end == camp.endDate)) return dated
        val count = nightCount(dated)
        val oldStart = camp.startDate
        val overlap = oldStart != null && oldStart <= (end ?: start) && camp.lastDay!! >= start
        val shift = if (overlap) start.daysUntil(oldStart) else 0
        return dated.copy(
            campers =
                camp.campers.map { camper ->
                    camper.copy(
                        nights =
                            camper.nights
                                ?.map { it + shift }
                                ?.filter { it in 0 until count }
                                ?.toSet(),
                        moves = camper.moves.mapKeys { (night, _) -> night + shift }.filterKeys { it in 0 until count },
                    )
                },
        )
    }

    // --- Who

    fun coming(camp: PlannerProject): List<Camper> = camp.campers.filter { it.comes }

    fun comingOn(
        camp: PlannerProject,
        night: Int?,
    ): List<Camper> = if (night == null) coming(camp) else camp.campers.filter { it.staysOn(night) }

    /** What applications say: the number the user typed, else everybody on the list. */
    fun headCount(camp: PlannerProject): Int? = camp.people ?: coming(camp).size.takeIf { it > 0 }

    fun children(camp: PlannerProject): Int = coming(camp).count { it.child }

    /** The list of a camp with all of the [crew] on it; those it does not know yet are not coming. */
    fun listed(
        camp: PlannerProject,
        crew: List<CrewMember>,
    ): List<Camper> {
        val known = camp.campers.associateBy { it.id }
        val members = crew.map { known[it.id] ?: atHome(it) }
        val ids = crew.map { it.id }.toSet()
        return members + camp.campers.filter { it.id !in ids }
    }

    fun everybody(crew: List<CrewMember>): List<Camper> = crew.map { Camper(it.id, it.name, child = it.child) }

    /** Listed, but not coming. */
    fun atHome(member: CrewMember): Camper = Camper(member.id, member.name, nights = emptySet(), child = member.child)

    /** Next time everybody of the group is in again, in the same tents; guests are not. */
    fun nextTime(
        camp: PlannerProject,
        crew: List<CrewMember>,
    ): List<Camper> {
        val known = camp.campers.associateBy { it.id }
        return everybody(crew).map { it.copy(tentId = known[it.id]?.tentId, tentSince = known[it.id]?.tentSince ?: 0) }
    }

    /** Guests of all [camps] who are not in the group, each once, with the camps they were at. */
    fun guests(
        camps: List<PlannerProject>,
        crew: List<CrewMember>,
    ): List<Pair<Camper, List<PlannerProject>>> {
        val members = crew.map { it.id }.toSet()
        return camps
            .filterNot { it.template }
            .sortedBy { it.startDate }
            .flatMap { camp -> coming(camp).filter { it.id !in members }.map { it to camp } }
            .groupBy { (camper, _) -> camper.id }
            .values
            .map { visits -> visits.last().first to visits.map { (_, camp) -> camp } }
            .sortedBy { (camper, _) -> camper.name.lowercase() }
    }

    fun campsOf(
        personId: String,
        camps: List<PlannerProject>,
    ): List<PlannerProject> = camps.filter { camp -> !camp.template && camp.campers.any { it.id == personId && it.comes } }

    // --- Tents

    fun placesIn(
        asset: PlacedAsset,
        preset: TentPreset,
    ): Int = placesIn(asset.sleeps, preset)

    /** [set] by hand, or what the size allows. */
    fun placesIn(
        set: Int?,
        preset: TentPreset,
    ): Int {
        if (set != null) return set.coerceIn(PLACES)
        val round = preset.shape == TentShapeType.CIRCLE
        val area = preset.widthMeters * preset.heightMeters * if (round) (PI / 4).toFloat() else 1f
        return (area / SQUARE_METERS_PER_SLEEPER).roundToInt().coerceIn(1, PLACES.last)
    }

    /** The tents somebody can sleep in, with their number on the plan. */
    fun tents(
        camp: PlannerProject,
        presets: List<TentPreset>,
    ): List<Triple<Int, PlacedAsset, TentPreset>> {
        val byId = presets.associateBy { it.id }
        return camp.assets.mapIndexedNotNull { i, asset ->
            byId[asset.presetId]?.takeUnless(GeometryEngine::isSunSailPreset)?.let { Triple(i + 1, asset, it) }
        }
    }

    fun tentsInUse(camp: PlannerProject): Set<String> =
        camp.campers
            .flatMap { it.moves.values + it.tentId }
            .filterNotNull()
            .toSet()

    /** Who sleeps in [tentId] in this [night]; null asks for everybody who ever does. Whoever got the tent first comes first. */
    fun sleepers(
        camp: PlannerProject,
        tentId: String,
        night: Int? = null,
    ): List<Camper> {
        val nights = if (night == null) 0 until nightCount(camp) else night..night
        return camp.campers
            .filter { camper -> nights.any { camper.staysOn(it) && camper.tentOn(it) == tentId } }
            .sortedWith(compareBy({ it.tentId != tentId }, { it.tentSince }))
    }

    /** The most people in [tentId] in one of the [nights]. */
    fun peak(
        camp: PlannerProject,
        tentId: String,
        nights: Iterable<Int> = 0 until nightCount(camp),
    ): Int = nights.maxOfOrNull { sleepers(camp, tentId, it).size } ?: 0

    /** People who come but have no tent for at least one of their nights, or for this [night]. */
    fun homeless(
        camp: PlannerProject,
        night: Int? = null,
    ): List<Camper> {
        // A tent that was taken off the plan gives no shelter; undo brings it back with its people.
        val standing = camp.assets.map { it.id }.toSet()
        val nights = if (night == null) 0 until nightCount(camp) else night..night
        return camp.campers.filter { camper -> nights.any { camper.staysOn(it) && camper.tentOn(it) !in standing } }
    }

    /** Hints about tents and people. Quiet until somebody has a tent: until then the user isn't planning with them. */
    fun issues(
        camp: PlannerProject,
        presets: List<TentPreset>,
    ): List<CollisionIssue> {
        val tents = tents(camp, presets)
        val used = tents.filter { (_, asset, _) -> sleepers(camp, asset.id).isNotEmpty() }
        if (used.isEmpty()) return emptyList()
        val overfull =
            used.mapNotNull { (_, asset, preset) ->
                val places = placesIn(asset, preset)
                val worst = (0 until nightCount(camp)).maxBy { sleepers(camp, asset.id, it).size }
                val count = sleepers(camp, asset.id, worst).size
                if (count <= places) return@mapNotNull null
                CollisionIssue(IssueKind.TENT_OVERFULL, listOf(asset.id), night = worst, sleepers = count, places = places)
            }
        val homeless = homeless(camp).map { it.name }
        return overfull + listOfNotNull(homeless.ifEmpty { null }?.let { CollisionIssue(IssueKind.NO_TENT, emptyList(), people = it) })
    }

    /** Tent id to the name of whoever it is called after. A name typed by hand wins, so those tents are not in here. */
    fun namesakes(
        camp: PlannerProject,
        presets: List<TentPreset>,
    ): Map<String, String> =
        tents(camp, presets)
            .filter { (_, asset, _) -> asset.own?.owners.isNullOrEmpty() }
            .filter { (_, asset, preset) -> hasDefaultLabel(asset) || asset.label.trim() == preset.name }
            .mapNotNull { (_, asset, _) ->
                sleepers(camp, asset.id).firstOrNull { it.name.isNotBlank() }?.let { asset.id to it.name.trim() }
            }.toMap()

    /** Tent id to the names of its owners, unless it has a name of its own. They stay while others sleep in it. */
    fun ownerNames(
        camp: PlannerProject,
        presets: List<TentPreset>,
    ): Map<String, List<String>> {
        val types = presets.associate { it.id to it.name }
        return camp.assets
            .filter { hasDefaultLabel(it) || it.label.trim() == types[it.presetId] }
            .mapNotNull { asset ->
                asset.own
                    ?.ownerNames
                    ?.ifEmpty { null }
                    ?.let { asset.id to it }
            }.toMap()
    }
}

/** True when sharing the camp could give away who is there or whose tents these are. */
val PlannerProject.namesPeople: Boolean get() = campers.isNotEmpty() || assets.any { it.own != null }

/** A file for others: only the plan, nobody's name. */
fun PlannerProject.withoutPeople(): PlannerProject =
    if (!namesPeople) {
        this
    } else {
        copy(
            campers = emptyList(),
            withoutNames = true,
            // "Familie Weber" is a name too; "Küche", which belongs to everybody, is not.
            assets = assets.map { it.copy(own = null, label = if (it.own?.owners.isNullOrEmpty()) it.label else "") },
        )
    }

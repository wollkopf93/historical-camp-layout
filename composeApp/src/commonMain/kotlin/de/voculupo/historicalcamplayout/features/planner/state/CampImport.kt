package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.CampSetup
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps.newId

/**
 * What the camps and tent types look like with a file added; nothing is ever removed. A camp or type is the same
 * one when its id is. If its content differs too it is a conflict, and the file's version replaces the one here or
 * comes in beside it, whichever the user chose.
 */
internal class CampImport(
    file: CampSetup,
    camps: List<PlannerProject>,
    presets: List<TentPreset>,
    private val replace: Boolean = false,
    private val copySuffix: String = "",
) {
    var camps: List<PlannerProject> = camps
        private set
    var presets: List<TentPreset> = presets
        private set

    /** Ids of the camps in the file as they are here now. */
    val importedIds: List<String>
    val missesTypes: Boolean

    /** The group's tents in the file, with the types as they are called here now. */
    val tents: List<OwnTent>
    val campConflicts = mutableListOf<String>()
    val typeConflicts = mutableListOf<String>()

    init {
        file.customPresets.mapNotNull(PlannerDomainOps::importedPreset).forEach(::takeType)
        // Types that no camp uses come along too.
        adopt(PlannerProject(), file.customPresets)
        val imported = file.camps.map { takeCamp(adopt(it, it.customPresets + file.customPresets)) }
        importedIds = imported.map { it.id }
        val known = this.presets.map { it.id }.toSet()
        missesTypes = imported.any { camp -> camp.assets.any { it.presetId !in known } }
        tents =
            file.tents.map { tent ->
                val type = file.customPresets.firstOrNull { it.id == tent.presetId }?.let(PlannerDomainOps::importedPreset)
                tent.copy(presetId = type?.let { PlannerDomainOps.sameType(this.presets, it) }?.id ?: tent.presetId)
            }
    }

    /** Puts [type] in the place of the one with its id if the user wants that or never changed that one. */
    private fun takeType(type: TentPreset) {
        val old = presets.firstOrNull { it.id == type.id } ?: return
        if (PlannerDomainOps.sameType(presets, type) != null) return
        if (old.userModified) typeConflicts += old.id
        if (old.userModified && !replace) return
        presets = presets - old + type
        camps = camps.map { PlannerDomainOps.withEditedType(it, old, type) }
    }

    private fun adopt(
        camp: PlannerProject,
        types: List<TentPreset>,
    ): PlannerProject {
        val (adopted, added) = PlannerDomainOps.adoptCustomPresets(camp.copy(customPresets = types), presets) { newId("custom_") }
        presets = presets + added
        return sanitized(adopted)
    }

    private fun sanitized(camp: PlannerProject) = PlannerDomainOps.sanitized(camp, presets.associateBy { it.id })

    /** Returns the camp as it is here afterwards. */
    private fun takeCamp(camp: PlannerProject): PlannerProject {
        val here = camps.firstOrNull { it.id == camp.id }
        // The names were left out of the file; that must not empty the list here.
        if (camp.withoutNames) return takeCamp(withNamesOf(here, camp))
        // Files of the first versions have no id: then only the content can tell.
        if (here == null && camp.id.isNotBlank()) return add(camp)
        if (here != null && PlannerDomainOps.sameIgnoringZoom(sanitized(here), camp)) return here
        // Kept beside the other version by an earlier import of the same file.
        camps.firstOrNull { isCopy(it, camp) }?.let { return it }
        if (here == null) return add(camp.copy(id = newId()))
        campConflicts += here.name
        return add(if (replace) camp else camp.copy(id = newId(), name = "${camp.name} $copySuffix"))
    }

    /** The people and the owners of the tents as they are [here]. */
    private fun withNamesOf(
        here: PlannerProject?,
        camp: PlannerProject,
    ): PlannerProject {
        val owned =
            here
                ?.assets
                .orEmpty()
                .filter { it.own != null }
                .associateBy { it.id }
        return camp.copy(
            campers = here?.campers.orEmpty(),
            withoutNames = false,
            assets =
                camp.assets.map { asset ->
                    val mine = owned[asset.id]?.takeIf { it.presetId == asset.presetId } ?: return@map asset
                    asset.copy(own = mine.own, label = asset.label.ifBlank { mine.label })
                },
        )
    }

    private fun isCopy(
        other: PlannerProject,
        camp: PlannerProject,
    ) = other.id != camp.id &&
        "${other.name} ".startsWith("${camp.name} ") &&
        PlannerDomainOps.sameIgnoringZoom(sanitized(other).copy(id = camp.id, name = camp.name), camp)

    private fun add(camp: PlannerProject): PlannerProject {
        camps = camps.filterNot { it.id == camp.id } + camp
        return camp
    }
}

package de.voculupo.historicalcamplayout.features.planner.state

import androidx.lifecycle.ViewModel
import de.voculupo.historicalcamplayout.CrewMember
import de.voculupo.historicalcamplayout.OwnTent
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.TentPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

data class CampsUiState(
    val camps: List<PlannerProject> = emptyList(),
    /** For the small pictures of the plans. */
    val presets: List<TentPreset> = emptyList(),
    val crew: List<CrewMember> = emptyList(),
    val ownTents: List<OwnTent> = emptyList(),
)

/** The camp overview: the list, the calendar and what their menus do. */
class CampsViewModel(
    session: CampSession,
) : ViewModel() {
    private val library = session.camps

    /** The fixed group and who is at which camp. */
    val campers = session.campers
    private val planner = session.state

    /** Only changes with the camps, not with every edit of the open plan. */
    val uiState: Flow<CampsUiState> = planner.map { it.toCampsState() }.distinctUntilChanged()

    /** What [uiState] shows first. */
    val currentState: CampsUiState get() = planner.value.toCampsState()

    fun open(id: String) = library.open(id)

    fun saveDetails(
        details: PlannerProject,
        planFromId: String? = null,
    ) = library.saveDetails(details, planFromId)

    fun saveAsTemplate(
        id: String,
        name: String,
    ) = library.saveAsTemplate(id, name)

    fun duplicate(
        id: String,
        copySuffix: String,
    ) = library.duplicate(id, copySuffix)

    fun delete(id: String) = library.delete(id)

    fun importFile() = library.importFile()

    val canShare: Boolean get() = library.canShare

    private fun PlannerUiState.toCampsState() = CampsUiState(camps, presets, crew, ownTents)
}

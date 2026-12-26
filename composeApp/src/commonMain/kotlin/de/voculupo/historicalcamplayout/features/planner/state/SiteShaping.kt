package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.PlannerToolMode
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.withSettledSite

/** Lets the user drag the corners of the site. */
internal fun PlannerViewModel.startSiteShape() {
    setSelection(emptySet())
    setTool(PlannerToolMode.SiteShape)
}

/** New corners while one is dragged; width and depth follow in [finishSiteShape]. */
internal fun PlannerViewModel.shapeSiteLive(corners: List<Vec2>) =
    session.updateProjectLive { copy(parcel = parcel.copy(corners = corners)) }

/** Ends a corner drag as one undo step. The plan may get a new top left corner, see [withSettledSite]. */
internal fun PlannerViewModel.finishSiteShape() {
    val presetsById = uiState.value.presets.associateBy { it.id }
    session.mutateProject(foldLiveEdits = true) { PlannerDomainOps.clampAssetsToParcel(withSettledSite(), presetsById) }
}

internal fun PlannerViewModel.makeSiteRectangle() = session.mutateProject { copy(parcel = parcel.copy(corners = emptyList())) }

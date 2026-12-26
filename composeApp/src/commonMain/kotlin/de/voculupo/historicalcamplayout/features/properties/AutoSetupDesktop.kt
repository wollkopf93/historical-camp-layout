package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.app.Motion
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.auto_setup
import lagerplaner.composeapp.generated.resources.auto_setup_tents
import lagerplaner.composeapp.generated.resources.cancel
import lagerplaner.composeapp.generated.resources.choose_tent
import lagerplaner.composeapp.generated.resources.empty_plan
import lagerplaner.composeapp.generated.resources.n_tents
import lagerplaner.composeapp.generated.resources.one_tent
import lagerplaner.composeapp.generated.resources.tab_areas
import lagerplaner.composeapp.generated.resources.tab_sails
import lagerplaner.composeapp.generated.resources.take_over
import org.jetbrains.compose.resources.stringResource

/** All of the setup at once: tents on the left, the plan in the middle, suggestions and details on the right. */
@Composable
internal fun AutoSetupDesktop(
    scope: SetupScope,
    page: SetupPage,
    canApply: Boolean,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(modifier = Modifier.padding(24.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            stringResource(Res.string.auto_setup),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            TentsColumn(scope, page, Modifier.width(340.dp).fillMaxHeight())
            PlanColumn(scope, Modifier.weight(1f).fillMaxHeight())
            Column(
                modifier =
                    Modifier
                        .width(300.dp)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val state = scope.state
                ShapeSuggestions(
                    state.suggestions,
                    state.req,
                    scope.presetsById,
                    stacked = true,
                    onSelect = state::pickShape,
                )
                SetupDetails(state.req, scope.presetsById, scope.planHasTents, state::pickShape, state::change)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                summary(scope),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
            Button(onClick = onApply, enabled = canApply, modifier = Modifier.height(48.dp)) { Text(stringResource(Res.string.take_over)) }
        }
    }
}

/** Tents, sails and areas under one tab each, so nothing hides below the long list of tents. */
@Composable
private fun TentsColumn(
    scope: SetupScope,
    page: SetupPage,
    modifier: Modifier = Modifier,
) {
    val req = scope.state.req
    val tabs =
        listOf(
            Triple(SetupPage.ALL_TENTS, Res.string.auto_setup_tents, req.tentPresetIds.size),
            Triple(SetupPage.ALL_SAILS, Res.string.tab_sails, req.sailPresetIds.size),
            Triple(SetupPage.AREAS, Res.string.tab_areas, req.freeAreas.size),
        )
    val shownPage = page.takeIf { it == SetupPage.COMBINE || tabs.any { (tab) -> tab == it } } ?: SetupPage.ALL_TENTS
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            tabs.forEachIndexed { i, (tab, label, count) ->
                SegmentedButton(
                    selected = tab == shownPage || (tab == SetupPage.ALL_SAILS && shownPage == SetupPage.COMBINE),
                    onClick = { scope.onPage(tab) },
                    shape = SegmentedButtonDefaults.itemShape(i, tabs.size),
                    icon = {},
                ) { Text(if (count > 0) stringResource(label) + " · $count" else stringResource(label), maxLines = 1) }
            }
        }
        AnimatedContent(
            shownPage,
            modifier = Modifier.weight(1f),
            transitionSpec = { Motion.step(forward = targetState.ordinal > initialState.ordinal) },
        ) { shown ->
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (shown == SetupPage.COMBINE) SubPageHeader(shown) { scope.onPage(SetupPage.ALL_SAILS) }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) { SubPageContent(scope, shown) }
                if (shown == SetupPage.ALL_SAILS) {
                    CombineSailsRow(req, scope.presetsById) { scope.onPage(SetupPage.COMBINE) }
                }
            }
        }
    }
}

@Composable
private fun PlanColumn(
    scope: SetupScope,
    modifier: Modifier = Modifier,
) {
    val state = scope.state
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SiteSize(state)
        VisitorSidePicker(
            state.req.visitorSide,
            onSide = { state.change(state.req.copy(visitorSide = it)) },
            modifier = Modifier.weight(1f),
        ) {
            SetupPreview(scope, draggable = true, modifier = Modifier.fillMaxSize())
            if (!state.hasContent) {
                // On a plate, because the plan behind it is grass in both themes.
                Surface(shape = MaterialTheme.shapes.small, modifier = Modifier.padding(24.dp)) {
                    Text(
                        stringResource(Res.string.empty_plan),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(16.dp, 10.dp),
                    )
                }
            }
        }
        // Room for one line, so the plan keeps its size when the draft is replaced.
        Box(Modifier.heightIn(min = 44.dp)) { SetupStatus(scope) }
        ResultHints(scope)
    }
}

@Composable
private fun summary(scope: SetupScope): String {
    val req = scope.state.req
    if (!scope.state.hasContent) return stringResource(Res.string.choose_tent)
    val tents =
        if (req.tentPresetIds.size ==
            1
        ) {
            stringResource(Res.string.one_tent)
        } else {
            stringResource(Res.string.n_tents, req.tentPresetIds.size)
        }
    return "$tents · ${siteSizeText(req.parcel)}"
}

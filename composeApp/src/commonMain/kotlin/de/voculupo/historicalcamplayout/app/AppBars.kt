package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.CollisionIssue
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.camps_back
import lagerplaner.composeapp.generated.resources.got_it
import lagerplaner.composeapp.generated.resources.ic_arrow_back
import lagerplaner.composeapp.generated.resources.ic_dark_mode
import lagerplaner.composeapp.generated.resources.ic_error
import lagerplaner.composeapp.generated.resources.ic_light_mode
import lagerplaner.composeapp.generated.resources.ic_redo
import lagerplaner.composeapp.generated.resources.ic_undo
import lagerplaner.composeapp.generated.resources.ic_warning
import lagerplaner.composeapp.generated.resources.redo
import lagerplaner.composeapp.generated.resources.toggle_theme
import lagerplaner.composeapp.generated.resources.undo
import lagerplaner.composeapp.generated.resources.warning_hint_legend
import lagerplaner.composeapp.generated.resources.warnings_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Rotation per button press or R key, in degrees. */
internal const val ROTATE_STEP_DEG = 15f

@Composable
internal fun RowScope.UndoRedoButtons(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
) {
    IconButton(onClick = viewModel::undo, enabled = state.canUndo) {
        Icon(painterResource(Res.drawable.ic_undo), stringResource(Res.string.undo))
    }
    IconButton(onClick = viewModel::redo, enabled = state.canRedo) {
        Icon(painterResource(Res.drawable.ic_redo), stringResource(Res.string.redo))
    }
}

/** Leaves the plan for the overview of all camps. */
@Composable
internal fun CampsButton(viewModel: PlannerViewModel) {
    IconButton(onClick = viewModel.camps::showOverview) {
        Icon(painterResource(Res.drawable.ic_arrow_back), stringResource(Res.string.camps_back))
    }
}

@Composable
internal fun ThemeToggleButton(
    darkThemeEnabled: Boolean,
    onToggleTheme: () -> Unit,
) {
    IconButton(onClick = onToggleTheme) {
        Icon(
            painterResource(if (darkThemeEnabled) Res.drawable.ic_light_mode else Res.drawable.ic_dark_mode),
            stringResource(Res.string.toggle_theme),
        )
    }
}

/** Cuts through a line, which shows that there is more to scroll to. */
private val MAX_LIST_HEIGHT = 370.dp

/** The warning list: errors in red, spacing hints in ochre; a tap on one selects its tents. */
@Composable
internal fun WarningsCard(
    warnings: List<CollisionIssue>,
    texts: List<String>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onIssueClick: ((CollisionIssue) -> Unit)? = null,
    /** Set while the colours still need explaining. */
    onLegendDismiss: (() -> Unit)? = null,
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                stringResource(Res.string.warnings_title, warnings.size),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            Column(
                // Shrinks first when there is little room, so that the explanation below stays in view.
                modifier = Modifier.weight(1f, fill = false).heightIn(max = MAX_LIST_HEIGHT).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                warnings.zip(texts).forEach { (issue, text) ->
                    val error = issue.isError
                    Surface(
                        onClick = { onIssueClick?.invoke(issue) ?: onClick() },
                        shape = MaterialTheme.shapes.small,
                        color = Color.Transparent,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(32.dp)
                                        .background(
                                            if (error) {
                                                MaterialTheme.colorScheme.errorContainer
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer
                                            },
                                            CircleShape,
                                        ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painterResource(if (error) Res.drawable.ic_error else Res.drawable.ic_warning),
                                    null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                )
                            }
                            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
            if (onLegendDismiss != null) {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 10.dp))
                Row(
                    modifier = Modifier.padding(start = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(Res.string.warning_hint_legend),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = onLegendDismiss) { Text(stringResource(Res.string.got_it)) }
                }
            }
        }
    }
}

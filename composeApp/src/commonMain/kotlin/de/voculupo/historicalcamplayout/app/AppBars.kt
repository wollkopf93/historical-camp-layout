package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.PlannerUiState
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.block_zone_hint
import lagerplaner.composeapp.generated.resources.clear_block_zones
import lagerplaner.composeapp.generated.resources.copy_suffix
import lagerplaner.composeapp.generated.resources.delete
import lagerplaner.composeapp.generated.resources.duplicate
import lagerplaner.composeapp.generated.resources.edit_selection
import lagerplaner.composeapp.generated.resources.export_file
import lagerplaner.composeapp.generated.resources.export_png
import lagerplaner.composeapp.generated.resources.file_menu
import lagerplaner.composeapp.generated.resources.ic_copy
import lagerplaner.composeapp.generated.resources.ic_dark_mode
import lagerplaner.composeapp.generated.resources.ic_delete
import lagerplaner.composeapp.generated.resources.ic_edit
import lagerplaner.composeapp.generated.resources.ic_light_mode
import lagerplaner.composeapp.generated.resources.ic_lock
import lagerplaner.composeapp.generated.resources.ic_lock_open
import lagerplaner.composeapp.generated.resources.ic_redo
import lagerplaner.composeapp.generated.resources.ic_rotate_left
import lagerplaner.composeapp.generated.resources.ic_rotate_right
import lagerplaner.composeapp.generated.resources.ic_undo
import lagerplaner.composeapp.generated.resources.ic_warning
import lagerplaner.composeapp.generated.resources.import_file
import lagerplaner.composeapp.generated.resources.lock
import lagerplaner.composeapp.generated.resources.more_count
import lagerplaner.composeapp.generated.resources.redo
import lagerplaner.composeapp.generated.resources.reset_project
import lagerplaner.composeapp.generated.resources.rotate_left
import lagerplaner.composeapp.generated.resources.rotate_right
import lagerplaner.composeapp.generated.resources.toggle_theme
import lagerplaner.composeapp.generated.resources.undo
import lagerplaner.composeapp.generated.resources.unlock
import lagerplaner.composeapp.generated.resources.warnings
import lagerplaner.composeapp.generated.resources.warnings_title
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Rotation per button press or R key, in degrees. */
internal const val ROTATE_STEP_DEG = 15f

@Composable
internal fun FloatingBar(content: @Composable RowScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.95f),
        // Explicit: contentColorFor() can't match a color whose alpha was changed.
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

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

/** Phone bar above the navigation while something is selected. */
@Composable
internal fun SelectionActionBar(
    state: PlannerUiState,
    viewModel: PlannerViewModel,
    onEdit: () -> Unit,
) {
    val copySuffix = stringResource(Res.string.copy_suffix)
    val allLocked = state.selectionAllLocked

    fun rotate(degrees: Float) {
        viewModel.rotateSelected(degrees)
        viewModel.commitHistory()
    }
    FloatingBar {
        IconButton(onClick = { rotate(-ROTATE_STEP_DEG) }) {
            Icon(painterResource(Res.drawable.ic_rotate_left), stringResource(Res.string.rotate_left))
        }
        IconButton(onClick = { rotate(ROTATE_STEP_DEG) }) {
            Icon(painterResource(Res.drawable.ic_rotate_right), stringResource(Res.string.rotate_right))
        }
        IconButton(onClick = { viewModel.duplicateSelection(copySuffix) }) {
            Icon(painterResource(Res.drawable.ic_copy), stringResource(Res.string.duplicate))
        }
        IconButton(onClick = viewModel::toggleLockSelected) {
            Icon(
                painterResource(if (allLocked) Res.drawable.ic_lock else Res.drawable.ic_lock_open),
                stringResource(if (allLocked) Res.string.unlock else Res.string.lock),
                tint = if (allLocked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            )
        }
        IconButton(onClick = onEdit) {
            Icon(painterResource(Res.drawable.ic_edit), stringResource(Res.string.edit_selection))
        }
        IconButton(onClick = viewModel::deleteSelection) {
            Icon(painterResource(Res.drawable.ic_delete), stringResource(Res.string.delete), tint = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
internal fun BarDivider() {
    VerticalDivider(modifier = Modifier.height(24.dp).padding(horizontal = 4.dp))
}

@Composable
internal fun ToolButton(
    icon: DrawableResource,
    label: StringResource,
    selected: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.semantics { this.selected = selected }) {
        Icon(
            painterResource(icon),
            stringResource(label),
            tint = if (selected) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}

@Composable
internal fun MenuItem(
    label: StringResource,
    onClick: () -> Unit,
) {
    DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = onClick)
}

/** Everything about the project file: rarely needed, so behind one menu instead of four buttons. */
@Composable
internal fun FileMenu(
    viewModel: PlannerViewModel,
    onExportPng: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }) { Text(stringResource(Res.string.file_menu) + " ▾") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(
                Res.string.export_file to viewModel::exportProjectFile,
                Res.string.import_file to viewModel::importProjectFile,
                Res.string.export_png to onExportPng,
                Res.string.reset_project to viewModel::resetProject,
            ).forEach { (label, action) ->
                MenuItem(label) {
                    open = false
                    action()
                }
            }
        }
    }
}

/** Shown while the block zone tool is active: how it works and a way to remove all zones again. */
@Composable
internal fun BlockZoneHint(
    state: PlannerUiState,
    onClearZones: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier, shape = RoundedCornerShape(14.dp)) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(Res.string.block_zone_hint), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onClearZones, enabled = state.project.blockZones.isNotEmpty()) {
                Text(stringResource(Res.string.clear_block_zones))
            }
        }
    }
}

@Composable
internal fun WarningsButton(
    count: Int,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        BadgedBox(badge = { Badge { Text("$count") } }) {
            Icon(painterResource(Res.drawable.ic_warning), stringResource(Res.string.warnings), tint = MaterialTheme.colorScheme.tertiary)
        }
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

@Composable
internal fun WarningsCard(
    warnings: List<String>,
    maxShown: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(Res.string.warnings_title, warnings.size),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.error,
            )
            warnings.take(maxShown).forEach { msg ->
                Text("• $msg", style = MaterialTheme.typography.bodySmall)
            }
            if (warnings.size > maxShown) {
                Text(stringResource(Res.string.more_count, warnings.size - maxShown), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

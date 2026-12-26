package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.app.Motion
import de.voculupo.historicalcamplayout.app.bounce
import de.voculupo.historicalcamplayout.features.planner.canvas.PRESET_TILE_GRASS
import de.voculupo.historicalcamplayout.features.planner.canvas.drawTentArt
import de.voculupo.historicalcamplayout.presetDisplayName
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.add_short
import lagerplaner.composeapp.generated.resources.area_fire
import lagerplaner.composeapp.generated.resources.auto_setup_sails
import lagerplaner.composeapp.generated.resources.fire_hint
import lagerplaner.composeapp.generated.resources.free_areas
import lagerplaner.composeapp.generated.resources.ic_chevron_right
import lagerplaner.composeapp.generated.resources.more_areas
import lagerplaner.composeapp.generated.resources.more_areas_hint
import lagerplaner.composeapp.generated.resources.more_sails
import lagerplaner.composeapp.generated.resources.more_sails_hint
import lagerplaner.composeapp.generated.resources.more_tents
import lagerplaner.composeapp.generated.resources.more_tents_hint
import lagerplaner.composeapp.generated.resources.one_more
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Fills the cards up while there are too few camps to learn from: a big and a small one of the common kinds. */
private val commonTents = listOf("saxon_4x6", "round_5", "saxon_3x5", "a_tent_3x4_frame")

private const val TENT_CARDS = 4
private const val SAIL_CARDS = 2
private val commonSails = listOf("sun_sail_6x6_flat", "sun_sail_4x4_flat")

/** The types used in the most [camps] first, by pieces where that is a tie. */
internal fun mostUsed(camps: List<PlannerProject>): List<String> {
    val perCamp = camps.map { camp -> camp.assets.groupingBy { it.presetId }.eachCount() }
    val ids = perCamp.flatMap { it.keys }.distinct()
    return ids.sortedWith(
        compareByDescending<String> { id -> perCamp.count { id in it } }
            .thenByDescending { id -> perCamp.sumOf { it[id] ?: 0 } }
            .thenBy { it },
    )
}

/** The [often] used ones first, the others stay in their order. */
internal fun List<TentPreset>.oftenFirst(often: List<String>) = sortedBy { p -> often.indexOf(p.id).let { if (it < 0) often.size else it } }

/**
 * First step: tents and sails as cards, each kind drawn to one scale, and the fire pit as a switch. The cards start
 * with the types used most [often]; [seen] types keep their card at 0.
 */
@Composable
internal fun StepTents(
    req: AutoSetupRequest,
    presets: List<TentPreset>,
    often: List<String>,
    seen: List<String>,
    onTent: (TentPreset, Boolean) -> Unit,
    onSail: (TentPreset, Boolean) -> Unit,
    onPage: (SetupPage) -> Unit,
    onChange: (AutoSetupRequest) -> Unit,
) {
    val (sails, tents) = presets.partition(GeometryEngine::isSunSailPreset)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PresetCards(suggested(tents, often + commonTents, TENT_CARDS, seen + req.tentPresetIds), req.tentPresetIds, onTent)
        Group {
            LinkRow(stringResource(Res.string.more_tents), stringResource(Res.string.more_tents_hint)) { onPage(SetupPage.ALL_TENTS) }
        }
        Text(
            stringResource(Res.string.auto_setup_sails),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        PresetCards(suggested(sails, often + commonSails, SAIL_CARDS, seen + req.sailPresetIds), req.sailPresetIds, onSail)
        CombineSailsRow(req, sails.associateBy { it.id }) { onPage(SetupPage.COMBINE) }
        Group {
            LinkRow(stringResource(Res.string.more_sails), stringResource(Res.string.more_sails_hint)) { onPage(SetupPage.ALL_SAILS) }
        }
        Text(
            stringResource(Res.string.free_areas),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(top = 8.dp).semantics { heading() },
        )
        Group {
            FireSwitch(req, onChange)
            LinkRow(stringResource(Res.string.more_areas), stringResource(Res.string.more_areas_hint)) { onPage(SetupPage.AREAS) }
        }
    }
}

/** The first [count] of [wanted] that there are, then those in [keep]. */
private fun suggested(
    presets: List<TentPreset>,
    wanted: List<String>,
    count: Int,
    keep: List<String>,
): List<TentPreset> {
    val first = wanted.distinct().mapNotNull { id -> presets.firstOrNull { it.id == id } }.take(count)
    return first + presets.filter { it !in first && it.id in keep }
}

@Composable
private fun PresetCards(
    shown: List<TentPreset>,
    chosen: List<String>,
    onStep: (TentPreset, Boolean) -> Unit,
) {
    BoxWithConstraints {
        val columns = (maxWidth / 170.dp).toInt().coerceIn(2, 4)
        val across = metersAcross(shown)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            shown.chunked(columns).forEach { row ->
                Row(modifier = Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        key(p.id) {
                            PresetCard(
                                p,
                                chosen.count { it == p.id },
                                across,
                                onStep = { onStep(p, it) },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun FireSwitch(
    req: AutoSetupRequest,
    onChange: (AutoSetupRequest) -> Unit,
) {
    val label = stringResource(Res.string.area_fire)
    var last by remember { mutableStateOf(listOf(newArea(FreeAreaKind.FIRE, label))) }
    val fires = req.freeAreas.filter { it.kind == FreeAreaKind.FIRE }
    Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        SwitchRow(label, fires.isNotEmpty(), supporting = stringResource(Res.string.fire_hint)) { on ->
            if (!on) last = fires
            onChange(req.copy(freeAreas = if (on) req.freeAreas + last else req.freeAreas - fires.toSet()))
        }
    }
}

/** One type: a tap on the empty card adds the first one, after that it has - and +. */
@Composable
private fun PresetCard(
    preset: TentPreset,
    count: Int,
    metersAcross: Float,
    onStep: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val name = presetDisplayName(preset)
    val container by animateColorAsState(if (count > 0) colors.secondaryContainer else colors.surfaceContainerHigh)
    val add = stringResource(Res.string.one_more, name)
    val click =
        if (count == 0) {
            Modifier.clickable(role = Role.Button) { onStep(true) }.clearAndSetSemantics {
                contentDescription = add
                role = Role.Button
                onClick {
                    onStep(true)
                    true
                }
            }
        } else {
            Modifier
        }
    Surface(shape = MaterialTheme.shapes.medium, color = container, modifier = modifier) {
        Column(modifier = click.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PresetTile(preset, metersAcross, Modifier.fillMaxWidth().height(60.dp).bounce(count, 1.15f) { before, now -> now > before })
            Text(
                name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
            )
            // While it fades out, the stepper keeps the last count instead of a 0.
            AnimatedContent(count > 0, transitionSpec = { Motion.cardIn togetherWith Motion.cardOut }) { chosen ->
                if (chosen) {
                    Stepper(name, count.coerceAtLeast(1), onStep, Modifier.fillMaxWidth())
                } else {
                    Surface(shape = CircleShape, color = colors.surfaceContainerLow, modifier = Modifier.fillMaxWidth().height(44.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("+ " + stringResource(Res.string.add_short), style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

/** Common scale for a list of outlines, so sizes can be compared. */
internal fun metersAcross(presets: List<TentPreset>) =
    presets.maxOfOrNull { maxOf(it.widthMeters, it.heightMeters) }?.coerceAtLeast(6f) ?: 6f

/** The tent drawn as on the plan, on a grass tile, at the scale of its list. */
@Composable
internal fun PresetTile(
    preset: TentPreset,
    metersAcross: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.clip(MaterialTheme.shapes.small)) {
        drawRect(PRESET_TILE_GRASS)
        val points = GeometryEngine.localOutlinePoints(preset)
        val scale = (size.height - 6.dp.toPx()) / metersAcross
        val middle = Polygons.boundsOf(points).center
        drawTentArt(
            preset = preset,
            outline = points,
            center = center - middle * scale,
            ppm = scale,
            rotationDeg = 0f,
            heightMeters = 0f,
            tint = null,
        )
    }
}

@Composable
internal fun Group(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) { Column(content = content) }
}

/** A row that opens another page of the setup. */
@Composable
internal fun LinkRow(
    title: String,
    hint: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(16.dp, 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title)
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(painterResource(Res.drawable.ic_chevron_right), null)
    }
}

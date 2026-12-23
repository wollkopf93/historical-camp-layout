package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.app.bounce
import de.voculupo.historicalcamplayout.features.planner.state.AutoLayoutResult
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.suggestion_displaced
import lagerplaner.composeapp.generated.resources.suggestion_fits
import lagerplaner.composeapp.generated.resources.suggestion_ropes
import lagerplaner.composeapp.generated.resources.suggestion_skipped
import lagerplaner.composeapp.generated.resources.suggestion_walkway
import lagerplaner.composeapp.generated.resources.suggestions
import lagerplaner.composeapp.generated.resources.walkway_cloth
import org.jetbrains.compose.resources.stringResource
import kotlin.math.min

private const val MAX_SUGGESTIONS = 3

/** The drafts that suit the parcel best: nobody left out, ropes inside, wide walkways, tents in the chosen shape. */
internal fun bestShapes(drafts: Map<RingShape, AutoLayoutResult>): List<Pair<RingShape, AutoLayoutResult>> =
    drafts
        .toList()
        .filter { it.second.assets.isNotEmpty() }
        .sortedWith(
            compareBy(
                { it.second.skipped.size },
                { it.second.ropesOutside > 0 },
                { -it.second.walkwayMeters },
                { it.second.displaced },
            ),
        ).take(MAX_SUGGESTIONS)

/** Small ready-made drafts, next to each other or [stacked]; a tap picks the shape. */
@Composable
internal fun ShapeSuggestions(
    drafts: List<Pair<RingShape, AutoLayoutResult>>,
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    onSelect: (RingShape) -> Unit,
    stacked: Boolean = false,
) {
    if (drafts.size < 2) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(Res.string.suggestions), style = MaterialTheme.typography.titleSmall)
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                drafts.forEach { (shape, draft) ->
                    SuggestionCard(shape == req.shape, { onSelect(shape) }, Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            DraftThumbnail(draft, req, presetsById, Modifier.width(104.dp).height(76.dp))
                            SuggestionText(shape, draft)
                        }
                    }
                }
            }
        } else {
            // The padding keeps the bounce of a tile from being cut off.
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                drafts.forEach { (shape, draft) ->
                    SuggestionCard(shape == req.shape, { onSelect(shape) }, Modifier.width(132.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            DraftThumbnail(draft, req, presetsById, Modifier.fillMaxWidth().height(76.dp))
                            SuggestionText(shape, draft)
                        }
                    }
                }
            }
        }
    }
}

/** Empty tiles as large as the real ones, so nothing below moves when those arrive. */
@Composable
internal fun SuggestionPlaceholders() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(Res.string.suggestions), style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), enabled = false).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            repeat(MAX_SUGGESTIONS) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.width(132.dp),
                ) {
                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(Modifier.height(76.dp))
                        Column {
                            Text("", style = MaterialTheme.typography.labelLarge)
                            repeat(2) { Text("", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionCard(
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val requester = remember { BringIntoViewRequester() }
    // The first choice is the app's own; it must not start out half hidden.
    LaunchedEffect(chosen) { if (chosen) requester.bringIntoView() }
    Surface(
        selected = chosen,
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = animateColorAsState(if (chosen) colors.secondaryContainer else colors.surfaceContainerHigh).value,
        border = BorderStroke(2.dp, animateColorAsState(if (chosen) colors.secondary else Color.Transparent).value),
        modifier = modifier.bringIntoViewRequester(requester).bounce(chosen) { _, now -> now },
    ) { Box(Modifier.padding(8.dp)) { content() } }
}

@Composable
private fun SuggestionText(
    shape: RingShape,
    draft: AutoLayoutResult,
) {
    Column {
        Text(stringResource(shapeLabels.first { it.first == shape }.second), style = MaterialTheme.typography.labelLarge)
        Text(verdict(draft), style = MaterialTheme.typography.bodySmall)
        Text(
            if (draft.walkwayMeters > 0f) {
                stringResource(Res.string.suggestion_walkway, fmt(draft.walkwayMeters))
            } else {
                stringResource(Res.string.walkway_cloth)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun verdict(draft: AutoLayoutResult): String =
    when {
        draft.skipped.isNotEmpty() -> stringResource(Res.string.suggestion_skipped, draft.skipped.size)
        draft.ropesOutside > 0 -> stringResource(Res.string.suggestion_ropes)
        draft.displaced > 0 -> stringResource(Res.string.suggestion_displaced, draft.displaced)
        else -> stringResource(Res.string.suggestion_fits)
    }

@Composable
private fun DraftThumbnail(
    draft: AutoLayoutResult,
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier) {
        val scale = min(size.width / req.parcel.widthMeters, size.height / req.parcel.heightMeters)
        val ground = Size(req.parcel.widthMeters * scale, req.parcel.heightMeters * scale)
        val origin = Offset((size.width - ground.width) / 2f, (size.height - ground.height) / 2f)

        fun poly(points: List<Vec2>) =
            Path().apply {
                points.forEachIndexed { i, p ->
                    val x = origin.x + p.x * scale
                    val y = origin.y + p.y * scale
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
        drawRect(colors.surfaceVariant, topLeft = origin, size = ground)
        draft.zones.forEach { drawPath(poly(it.points), Color(0x66AA0000)) }
        (draft.kept + draft.assets).forEach { asset ->
            val preset = presetsById[asset.presetId] ?: return@forEach
            val fill = if (GeometryEngine.isSunSailPreset(preset)) Color(0xCCD9B97A) else tentBrown
            drawPath(poly(GeometryEngine.assetWorldOutline(asset, preset)), fill)
        }
    }
}

package de.voculupo.historicalcamplayout.features.properties

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.SailCloth
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.SailLayout
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.app.AnimatedValue
import de.voculupo.historicalcamplayout.app.Motion
import de.voculupo.historicalcamplayout.app.bounce
import de.voculupo.historicalcamplayout.between
import de.voculupo.historicalcamplayout.features.planner.canvas.drawSeamPoles
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.combine_sails
import lagerplaner.composeapp.generated.resources.ic_add
import lagerplaner.composeapp.generated.resources.ic_link
import lagerplaner.composeapp.generated.resources.pitch_flat
import lagerplaner.composeapp.generated.resources.sail_stands_alone
import lagerplaner.composeapp.generated.resources.sails_all_single
import lagerplaner.composeapp.generated.resources.sails_areas
import lagerplaner.composeapp.generated.resources.sails_block
import lagerplaner.composeapp.generated.resources.sails_deep
import lagerplaner.composeapp.generated.resources.sails_one_area
import lagerplaner.composeapp.generated.resources.sails_one_ring
import lagerplaner.composeapp.generated.resources.sails_plus_single
import lagerplaner.composeapp.generated.resources.sails_rings
import lagerplaner.composeapp.generated.resources.sails_row
import lagerplaner.composeapp.generated.resources.sails_stand_alone
import lagerplaner.composeapp.generated.resources.seam_close
import lagerplaner.composeapp.generated.resources.seam_hint
import lagerplaner.composeapp.generated.resources.seam_open
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.min

/** Between two separate areas in the picture, in metres. */
private const val PICTURE_GAP = 3.5f

/** Around the cloth in the picture, for the ropes. */
private const val PICTURE_MARGIN = 2.2f

/** The request with one sail more or less. The second sail joins the first; the seams can be opened again. */
internal fun AutoSetupRequest.withSail(
    id: String,
    add: Boolean,
): AutoSetupRequest {
    val sails = if (add) sailPresetIds + id else sailPresetIds.withoutLast(id)
    // Pins belong to rings by index; a different sail count reshuffles the rings.
    return copy(
        sailPresetIds = sails,
        joinSails = joinSails || (add && sails.size == 2),
        sailCuts = emptyList(),
        clusterPins = emptyList(),
    )
}

private fun AutoSetupRequest.sails(presetsById: Map<String, TentPreset>) =
    sailPresetIds.mapNotNull { presetsById[it]?.takeIf(GeometryEngine::isSunSailPreset) }

/** Open seams, whether they were opened one by one or the sails were never joined. */
private fun AutoSetupRequest.openSeams(joinable: Int): List<Int> = if (joinSails) sailCuts else (0 until joinable - 1).toList()

/** "One area, 6 × 8.1 m" for the joined sails of the request; null with fewer than two sails. */
@Composable
internal fun joinedSailsText(
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
): String? {
    val sails = req.sails(presetsById)
    if (sails.size < 2) return null
    val groups = SailCloth.groups(sails, req.joinSails, req.sailCuts)
    val areas =
        groups.filter { it.size > 1 }.map { group ->
            val b = SailCloth.bounds(SailCloth.arrange(group.map(sails::get), req.sailLayout))
            siteSizeText(Parcel(b.width, b.height))
        }
    if (areas.isEmpty()) return stringResource(Res.string.sails_all_single)
    val joined =
        if (areas.size ==
            1
        ) {
            stringResource(Res.string.sails_one_area, areas[0])
        } else {
            stringResource(Res.string.sails_areas, areas.size, areas.joinToString())
        }
    val single = groups.size - areas.size
    return if (single == 0) joined else joined + ", " + stringResource(Res.string.sails_plus_single, single)
}

/** Opens the page for joining sails; there from the second sail on. */
@Composable
internal fun CombineSailsRow(
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    onOpen: () -> Unit,
) {
    AnimatedValue(joinedSailsText(req, presetsById)) { text ->
        Group { LinkRow(stringResource(Res.string.combine_sails), text, onOpen) }
    }
}

/** How the sails are joined: a tap on a seam opens or closes it, the pictures below change how they lie. */
@Composable
internal fun CombineSails(
    req: AutoSetupRequest,
    presetsById: Map<String, TentPreset>,
    onChange: (AutoSetupRequest) -> Unit,
) {
    val sails = req.sails(presetsById)
    val joinable = sails.filter(SailCloth::isJoinable)
    val open = req.openSeams(joinable.size)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (joinable.isNotEmpty()) {
            SailPicture(joinable, open, req.sailLayout, presetsById) { seam ->
                onChange(req.copy(joinSails = true, sailCuts = if (seam in open) open - seam else open + seam, clusterPins = emptyList()))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            joinedSailsText(req, presetsById)?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            val places = SailCloth.groups(sails, req.joinSails, req.sailCuts).size
            Text(
                if (places == 1) stringResource(Res.string.sails_one_ring) else stringResource(Res.string.sails_rings, places),
                style = MaterialTheme.typography.bodyMedium,
                color = muted,
            )
        }
        if (joinable.size > 1) {
            Text(stringResource(Res.string.seam_hint), style = MaterialTheme.typography.bodyMedium, color = muted)
            LayoutChoice(req, joinable, open, presetsById, onChange)
        }
        DiamondsNote(req, sails, presetsById, onChange)
    }
}

@Composable
private fun LayoutChoice(
    req: AutoSetupRequest,
    joinable: List<TentPreset>,
    open: List<Int>,
    presetsById: Map<String, TentPreset>,
    onChange: (AutoSetupRequest) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val block = open.isEmpty() && SailCloth.canBeBlock(joinable)
    val options =
        listOfNotNull(
            SailLayout.ROW to Res.string.sails_row,
            SailLayout.DEEP to Res.string.sails_deep,
            (SailLayout.BLOCK to Res.string.sails_block).takeIf { block },
        )
    val chosen = req.sailLayout.takeIf { it != SailLayout.BLOCK || block } ?: SailLayout.DEEP
    AnimatedVisibility(open.size < joinable.size - 1, enter = Motion.unfold, exit = Motion.fold) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (layout, label) ->
                Surface(
                    selected = layout == chosen,
                    onClick = { onChange(req.copy(sailLayout = layout, clusterPins = emptyList())) },
                    shape = MaterialTheme.shapes.medium,
                    color = animateColorAsState(if (layout == chosen) colors.secondaryContainer else colors.surfaceContainerHigh).value,
                    border = BorderStroke(2.dp, animateColorAsState(if (layout == chosen) colors.secondary else Color.Transparent).value),
                    modifier = Modifier.weight(1f).bounce(layout == chosen) { _, now -> now },
                ) {
                    Column(
                        modifier = Modifier.padding(4.dp, 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val scene = remember(joinable, open, layout) { SailScene.of(joinable, open, layout) }
                        Canvas(
                            Modifier.fillMaxWidth().height(72.dp),
                        ) { drawSails(scene.view(size), scene.sails, presetsById, details = 0f) }
                        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Diamonds have no edge that fits another sail; most can be pitched flat instead. */
@Composable
private fun DiamondsNote(
    req: AutoSetupRequest,
    sails: List<TentPreset>,
    presetsById: Map<String, TentPreset>,
    onChange: (AutoSetupRequest) -> Unit,
) {
    val single = sails.count { !SailCloth.isJoinable(it) }
    if (single == 0) return
    val flat = req.sailPresetIds.map { id -> id.replace("_diamond", "_flat").takeIf { it in presetsById } ?: id }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 4.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (single == 1) stringResource(Res.string.sail_stands_alone) else stringResource(Res.string.sails_stand_alone, single),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (flat != req.sailPresetIds) {
                TextButton(
                    onClick = {
                        onChange(
                            req.copy(sailPresetIds = flat, joinSails = true, sailCuts = emptyList(), clusterPins = emptyList()),
                        )
                    },
                ) { Text(stringResource(Res.string.pitch_flat)) }
            }
        }
    }
}

/** One seam in the picture; it is seam [index] of [SailCloth.groups]. */
private class PictureSeam(
    val index: Int,
    val at: Vec2,
    val isOpen: Boolean,
)

/** Where the sails lie in the picture, visitors at the bottom, in metres. */
private class SailScene(
    val sails: List<PlacedAsset>,
    val seams: List<PictureSeam>,
    val frame: Rect,
) {
    fun view(size: Size) = PictureView(frame, size)

    companion object {
        fun of(
            sails: List<TentPreset>,
            open: List<Int>,
            layout: SailLayout,
        ): SailScene {
            val placed = mutableListOf<PlacedAsset>()
            val seams = mutableListOf<PictureSeam>()
            var x = 0f
            var frame: Rect? = null
            SailCloth.groups(sails, true, open).forEach { group ->
                val pieces = SailCloth.arrange(group.map(sails::get), layout)
                val b = SailCloth.bounds(pieces)
                val dx = x - b.left
                if (placed.isNotEmpty()) seams += PictureSeam(placed.size - 1, Vec2(-(x - PICTURE_GAP / 2f), 0f), true)
                pieces.forEachIndexed { i, piece ->
                    if (i > 0) {
                        val (from, to) = SailCloth.seam(pieces[i - 1].box, piece.box)
                        seams += PictureSeam(placed.size - 1, Vec2(-(dx + (from.x + to.x) / 2f), -(from.y + to.y) / 2f), false)
                    }
                    // The app lays them out with the visitors at the top; half a turn brings them to the bottom.
                    placed += asset("${group[i]}", piece, Vec2(-(dx + piece.box.center.x), -piece.box.center.y))
                }
                val box = Rect(-(dx + b.right), -b.bottom, -(dx + b.left), -b.top)
                frame =
                    frame?.let {
                        Rect(
                            minOf(it.left, box.left),
                            minOf(it.top, box.top),
                            maxOf(it.right, box.right),
                            maxOf(it.bottom, box.bottom),
                        )
                    }
                        ?: box
                x += b.width + PICTURE_GAP
            }
            return SailScene(placed, seams, (frame ?: Rect(0f, 0f, 1f, 1f)).inflate(PICTURE_MARGIN))
        }

        private fun asset(
            id: String,
            piece: SailCloth.Piece,
            centre: Vec2,
        ): PlacedAsset {
            val rotation = if (piece.turned) 270f else 180f
            val middle = Polygons.boundsOf(GeometryEngine.localOutlinePoints(piece.preset)).center
            val offset = GeometryEngine.rotatePoint(Vec2(middle.x, middle.y), rotation)
            return PlacedAsset(
                id = id,
                presetId = piece.preset.id,
                position = Vec2(centre.x - offset.x, centre.y - offset.y),
                rotationDeg = rotation,
                ropes = PlannerDomainOps.defaultRopes(piece.preset),
            )
        }
    }
}

private val clothEdge = Color(0xFF7A5C3E)
private val sailCloth = Color(0xFFD9B97A)

/** Fits [frame] (metres) into [size] (pixels). */
private class PictureView(
    private val frame: Rect,
    private val size: Size,
) {
    val scale = min(size.width / frame.width, size.height / frame.height)

    fun px(p: Vec2) = Offset(size.width / 2f + (p.x - frame.center.x) * scale, size.height / 2f + (p.y - frame.center.y) * scale)
}

/** Ropes and poles fade in with [details]; at 0 only the cloth is drawn. */
private fun DrawScope.drawSails(
    view: PictureView,
    sails: List<PlacedAsset>,
    presetsById: Map<String, TentPreset>,
    details: Float,
    ropeColor: Color = Color.Unspecified,
) {
    if (details > 0f) {
        val hidden = SailJoins.hiddenRopeIndices(PlannerProject(assets = sails), presetsById.values.toList())
        sails.forEach { sail ->
            GeometryEngine.visibleRopeSegments(sail, hidden[sail.id].orEmpty()).forEach { (_, rope) ->
                drawLine(ropeColor.copy(alpha = details), view.px(rope.start), view.px(rope.end), strokeWidth = 1.dp.toPx())
            }
        }
    }
    sails.forEach { sail ->
        val preset = presetsById[sail.presetId] ?: return@forEach
        val path =
            Path().apply {
                GeometryEngine.assetWorldOutline(sail, preset).forEachIndexed { i, p ->
                    view.px(p).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
                }
                close()
            }
        drawPath(path, sailCloth)
        drawPath(path, clothEdge, style = Stroke(1.dp.toPx()))
    }
    if (details > 0f) drawSeamPoles(SailJoins.poles(sails, presetsById), view.scale, alpha = details, toPx = view::px)
}

/** The sails with a button on every seam. They glide to their new places when a seam opens or closes. */
@Composable
private fun SailPicture(
    sails: List<TentPreset>,
    open: List<Int>,
    layout: SailLayout,
    presetsById: Map<String, TentPreset>,
    onSeam: (Int) -> Unit,
) {
    val scene = remember(sails, open, layout) { SailScene.of(sails, open, layout) }
    var from by remember { mutableStateOf(scene) }
    var to by remember { mutableStateOf(scene) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(scene) {
        if (scene === to) return@LaunchedEffect
        // Interrupted on the way: go on from where the sails are now.
        from = between(from, to, progress.value)
        to = scene
        progress.snapTo(if (from.sails.map { it.id to it.presetId }.toSet() == to.sails.map { it.id to it.presetId }.toSet()) 0f else 1f)
        progress.animateTo(1f, tween(GLIDE_MS, easing = FastOutSlowInEasing))
    }
    val now = between(from, to, progress.value)
    // Ropes and poles go while the sails move and come back at the end.
    val details = ((progress.value - 0.7f) / 0.3f).coerceIn(0f, 1f)
    val colors = MaterialTheme.colorScheme
    Surface(shape = MaterialTheme.shapes.medium, color = colors.surfaceVariant, modifier = Modifier.fillMaxWidth().height(280.dp)) {
        BoxWithConstraints(modifier = Modifier.padding(4.dp)) {
            val density = LocalDensity.current
            val view = with(density) { now.view(Size(maxWidth.toPx(), maxHeight.toPx())) }
            Canvas(Modifier.fillMaxSize()) { drawSails(now.view(size), now.sails, presetsById, details, colors.onSurfaceVariant) }
            now.seams.forEach { seam ->
                val at = with(density) { view.px(seam.at).let { DpOffset(it.x.toDp(), it.y.toDp()) } }
                val label = stringResource(if (seam.isOpen) Res.string.seam_close else Res.string.seam_open, seam.index + 1, seam.index + 2)
                Surface(
                    onClick = { onSeam(seam.index) },
                    shape = CircleShape,
                    color = if (seam.isOpen) colors.surfaceContainerLowest else colors.secondary,
                    contentColor = if (seam.isOpen) colors.onSurface else colors.onSecondary,
                    modifier = Modifier.offset(at.x - 22.dp, at.y - 22.dp).size(44.dp).semantics { contentDescription = label },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(if (seam.isOpen) Res.drawable.ic_add else Res.drawable.ic_link), null)
                    }
                }
            }
        }
    }
}

private fun between(
    from: SailScene,
    to: SailScene,
    progress: Float,
): SailScene {
    if (progress >= 1f || from === to) return to
    val seams =
        to.seams.map { seam ->
            val start = from.seams.firstOrNull { it.index == seam.index } ?: return@map seam
            PictureSeam(seam.index, lerp(start.at, seam.at, progress), seam.isOpen)
        }
    return SailScene(assetsBetween(from.sails, to.sails, progress), seams, lerp(from.frame, to.frame, progress))
}

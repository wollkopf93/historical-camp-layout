package de.voculupo.historicalcamplayout.app

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.voculupo.historicalcamplayout.BlockZone
import de.voculupo.historicalcamplayout.FreeAreaKind
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.defaultPresets
import de.voculupo.historicalcamplayout.features.planner.canvas.drawCampPlan
import de.voculupo.historicalcamplayout.features.planner.canvas.drawMeasurement
import de.voculupo.historicalcamplayout.features.planner.canvas.grassTexture
import de.voculupo.historicalcamplayout.features.planner.canvas.rememberPlanText
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.rememberPresetNames
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.area_fire
import org.jetbrains.compose.resources.stringResource

/** Largest share of the window's height the example site takes; a narrower window makes it smaller, so all of it shows. */
private const val SITE_HEIGHT_SHARE = 0.8f
private val END_MARGIN = 40.dp
private const val SAIL_ID = "intro-sail"

/** An example camp as the planner draws it, filling the intro's window; [start] is the site's left edge. */
@Composable
internal fun IntroCamp(
    start: Dp,
    modifier: Modifier = Modifier,
) {
    val presets = remember { defaultPresets().associateBy { it.id } }
    val presetNames = rememberPresetNames(presets.values.toList())
    val fireLabel = stringResource(Res.string.area_fire)
    val camp = remember(fireLabel) { exampleCamp(presets, fireLabel) }
    val grassBrush = remember { ShaderBrush(ImageShader(grassTexture(), TileMode.Repeated, TileMode.Repeated)) }
    val planText = rememberPlanText()
    Canvas(modifier.clipToBounds()) {
        val freeWidth = size.width - start.toPx() - END_MARGIN.toPx()
        val scaled =
            camp.copy(
                pixelsPerMeter =
                    minOf(size.height * SITE_HEIGHT_SHARE / camp.parcel.heightMeters, freeWidth / camp.parcel.widthMeters),
            )
        val origin = Offset(start.toPx(), (size.height - camp.parcel.heightMeters * scaled.pixelsPerMeter) / 2f)
        drawCampPlan(
            project = scaled,
            presetsById = presets,
            presetNames = presetNames,
            hiddenRopeIndices = emptyMap(),
            origin = origin,
            grassBrush = grassBrush,
            planText = planText,
            selectedAssetIds = setOf(SAIL_ID),
            showNames = false,
        )
        // From the round tent to the Saxon tent next to it.
        drawMeasurement(scaled.pixelsPerMeter, Vec2(9.45f, 3.4f), Vec2(14.7f, 3.4f), origin, planText)
    }
}

private fun exampleCamp(
    presets: Map<String, TentPreset>,
    fireLabel: String,
): PlannerProject {
    fun tent(
        presetId: String,
        x: Float,
        y: Float,
        rotationDeg: Float,
        id: String = "intro-$presetId",
    ): PlacedAsset {
        val preset = presets.getValue(presetId)
        return PlacedAsset(
            id = id,
            presetId = presetId,
            position = Vec2(x, y),
            rotationDeg = rotationDeg,
            safetyMarginMeters = preset.defaultSafetyMarginMeters,
            heightRange = preset.defaultHeightRange,
            ropes = PlannerDomainOps.defaultRopes(preset),
        )
    }
    return PlannerProject(
        parcel = Parcel(widthMeters = 30f, heightMeters = 22f),
        assets =
            listOf(
                tent("sun_sail_6x6_flat", 16.4f, 12f, 180f, id = SAIL_ID),
                tent("saxon_4x6", 17.3f, 2.1f, 180f),
                tent("round_5", 6.9f, 3.1f, 135f),
                tent("saxon_3x5", 25.7f, 4.2f, 225f),
                tent("a_tent_3x4_frame", 27f, 10.8f, 270f),
                tent("round_4", 4.2f, 12.3f, 90f),
                tent("saxon_2x4", 26.8f, 17.5f, 270f),
            ),
        blockZones =
            listOf(
                BlockZone(
                    id = "intro-fire",
                    points = listOf(Vec2(15.5f, 18f), Vec2(17.5f, 18f), Vec2(17.5f, 20f), Vec2(15.5f, 20f)),
                    label = fireLabel,
                    kind = FreeAreaKind.FIRE,
                ),
            ),
    )
}

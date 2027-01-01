package de.voculupo.historicalcamplayout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import lagerplaner.composeapp.generated.resources.Res
import lagerplaner.composeapp.generated.resources.allStringResources
import lagerplaner.composeapp.generated.resources.tent_of
import lagerplaner.composeapp.generated.resources.tent_of_s
import org.jetbrains.compose.resources.stringResource

// The German names in defaultPresets() are the stored data; the preset_<id> strings translate them for display.
private val builtInNames: Map<String, String> = defaultPresets().associate { it.id to it.name }

/** What built-in presets used to be called: saved camps carry these names as labels, and the search still finds them. */
internal val formerPresetNames: Map<String, String> =
    mapOf(
        "saxon_2x4" to "Sachsenzelt 2x4",
        "saxon_3x5" to "Sachsenzelt 3x5",
        "saxon_4x6" to "Sachsenzelt 4x6",
        "saxon_2x4_closed" to "Sachsenzelt 2x4 (Geschlossen)",
        "saxon_3x5_closed" to "Sachsenzelt 3x5 (Geschlossen)",
        "saxon_4x6_closed" to "Sachsenzelt 4x6 (Geschlossen)",
        "saxon_niord_6" to "Sachsenzelt Niord 6m",
        "a_tent_2x3_basic" to "Keilzelt 2x3 (Minimal)",
        "a_tent_2_5x3_full" to "Keilzelt 2.5x3 (Sturm-Setup)",
        "a_tent_3x4_frame" to "Keilzelt 3x4 (Holzgestell)",
        "a_tent_4x5_pro" to "Keilzelt 4x5 (V-Abspannung)",
        "oval_6x4" to "Speichenrad 6x4",
        "round_4" to "Rundzelt 4m",
        "round_3x3" to "Rundzelt 3x3",
        "round_5" to "Rundzelt 5m",
        "sun_sail_6x6_flat" to "Sonnensegel 6x6 (Flach/Dach)",
        "sun_sail_6x6_diamond" to "Sonnensegel 6x6 (Diagonal/Raute)",
        "sun_sail_6x2_flat" to "Sonnensegel 6x2 (Flach aufgebaut)",
        "sun_sail_6x2_folded" to "Sonnensegel 6x2 (als 4x2, Seiten geklappt)",
        "sun_sail_5x5_flat" to "Sonnensegel 5x5 (Flach/Dach)",
        "sun_sail_5x5_diamond" to "Sonnensegel 5x5 (Diagonal/Raute)",
        "sun_sail_5x3_flat" to "Sonnensegel 5x3 (Flach/Dach)",
        "sun_sail_4x6" to "Sonnensegel 4x6",
        "sun_sail_4x4_flat" to "Sonnensegel 4x4 (Flach/Dach)",
        "sun_sail_4x4_diamond" to "Sonnensegel 4x4 (Diagonal/Raute)",
        "sun_sail_3x3_flat" to "Sonnensegel 3x3 (Flach/Dach)",
        "sun_sail_3x3_diamond" to "Sonnensegel 3x3 (Diagonal/Raute)",
        "sun_sail_3x3_lean_to" to "Sonnensegel 3x3 (Schrägdach/Kröte)",
    )

private fun isBuiltInName(
    presetId: String,
    name: String,
) = name == builtInNames[presetId] || name == formerPresetNames[presetId]

/** Name to show for [preset]: built-in presets follow the app language, user-edited ones keep their own name. */
@Composable
fun presetDisplayName(preset: TentPreset): String {
    val res = Res.allStringResources["preset_${preset.id}"]
    return if (res != null && isBuiltInName(preset.id, preset.name)) stringResource(res) else preset.name
}

/** Preset id to display name, for drawing code that can't read resources itself. */
@Composable
fun rememberPresetNames(presets: List<TentPreset>): Map<String, String> {
    val names = presets.map { presetDisplayName(it) }
    return remember(presets, names) { presets.map { it.id }.zip(names).toMap() }
}

/** "Julians Zelt" or "Julian & Mara" for each tent without a name of its own, after its owners or else its people, by the tent's id. */
@Composable
fun rememberTentNames(
    camp: PlannerProject,
    presets: List<TentPreset>,
): Map<String, String> {
    val namesakes = remember(camp.campers, camp.assets, camp.startDate, camp.endDate, presets) { CampPeople.namesakes(camp, presets) }
    val owners = remember(camp.assets, presets) { CampPeople.ownerNames(camp, presets) }
    val single = namesakes + owners.filterValues { it.size == 1 }.mapValues { (_, names) -> names.single() }
    val shared = owners.filterValues { it.size > 1 }.mapValues { (_, names) -> listedNames(names) }
    return shared + single.mapValues { (_, name) -> tentOf(name) }
}

/** "Julian & Mara". */
internal fun listedNames(names: List<String>): String =
    if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString(", ") + " & " + names.last()

/** What one of the group's tents is called where it is not on a plan. */
@Composable
internal fun ownTentName(
    tent: OwnTent,
    presetNames: Map<String, String>,
): String =
    when {
        tent.name.isNotBlank() -> tent.name
        tent.ownerNames.size == 1 -> tentOf(tent.ownerNames.single())
        tent.owners.isNotEmpty() -> listedNames(tent.ownerNames)
        else -> presetNames[tent.presetId].orEmpty()
    }

@Composable
private fun tentOf(name: String): String =
    // "Max’ Zelt": German has no second s after one that is heard already.
    stringResource(if (name.last().lowercaseChar() in "sßxz") Res.string.tent_of_s else Res.string.tent_of, name)

/** What every tent and sail of [camp] is called, by id: its own name, else that of its people, else its type. */
@Composable
fun rememberAssetNames(
    camp: PlannerProject,
    presets: List<TentPreset>,
): Map<String, String> {
    val presetNames = rememberPresetNames(presets)
    val tentNames = rememberTentNames(camp, presets)
    return camp.assets.associate { asset ->
        val typed = { presetNames[asset.presetId]?.let { assetDisplayLabel(asset, it) } ?: asset.label }
        asset.id to (tentNames[asset.id] ?: typed())
    }
}

/** The type, "Sachsenzelt 2×4 mit Vordach", by id for everything in [camp] that is called something else. */
@Composable
fun rememberHiddenTypes(
    camp: PlannerProject,
    presets: List<TentPreset>,
): Map<String, String> {
    val presetNames = rememberPresetNames(presets)
    val names = rememberAssetNames(camp, presets)
    return camp.assets
        .mapNotNull { asset -> presetNames[asset.presetId]?.takeIf { it != names[asset.id] }?.let { asset.id to it } }
        .toMap()
}

/** True when [asset] still carries its preset's built-in name, which placing a tent stores as its label. */
fun hasDefaultLabel(asset: PlacedAsset): Boolean = asset.label.isBlank() || isBuiltInName(asset.presetId, asset.label.trim())

/** Label to show for [asset]: a name the user typed, else the preset's [presetName] in the app language. */
fun assetDisplayLabel(
    asset: PlacedAsset,
    presetName: String,
): String = if (hasDefaultLabel(asset)) presetName else asset.label

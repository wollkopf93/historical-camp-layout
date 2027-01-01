package de.voculupo.historicalcamplayout

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.navigation3.runtime.NavKey
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable
enum class TentShapeType {
    RECTANGLE,
    CIRCLE,
    CAPSULE,
    POLYGON,
    SAXON,
    A_FRAME,
}

@Serializable
enum class PlannerToolMode {
    Select,
    PlaceTent,
    Measure,
    BlockZone,

    /** Taps add tents to the selection, a drag frames several. */
    MultiSelect,

    /** Drags the corners of the site. */
    SiteShape,
}

@Serializable
data class Vec2(
    val x: Float,
    val y: Float,
)

@Serializable
data class Parcel(
    val widthMeters: Float = 25f,
    val heightMeters: Float = 15f,
    /** Corners of a site that is no rectangle, in order; they reach to all four sides of width × height. Empty for a rectangle. */
    val corners: List<Vec2> = emptyList(),
) {
    val isRectangle: Boolean get() = corners.size < 3

    val outline: List<Vec2>
        get() =
            if (isRectangle) {
                listOf(Vec2(0f, 0f), Vec2(widthMeters, 0f), Vec2(widthMeters, heightMeters), Vec2(0f, heightMeters))
            } else {
                corners
            }

    companion object {
        /**
         * Largest side the app accepts. Far beyond any camp pitch; the auto setup scans the parcel, so a typo
         * like 99999 would otherwise keep it busy for minutes.
         */
        const val MAX_METERS = 500f
    }
}

@Serializable
data class RopeAnchor(
    val localX: Float,
    val localY: Float,
    val lengthMeters: Float,
    val outwardAngleDeg: Float? = null,
)

@Serializable
data class AssetRope(
    val localX: Float,
    val localY: Float,
    val lengthMeters: Float,
    val outwardAngleDeg: Float = 0f,
)

@Serializable
data class HeightRange(
    val minMeters: Float = 0f,
    val maxMeters: Float = 2f,
)

@Serializable
data class TentPreset(
    val id: String,
    val name: String,
    val shape: TentShapeType,
    val widthMeters: Float,
    val heightMeters: Float,
    val polygonPoints: List<Vec2> = emptyList(),
    val ropeAnchors: List<RopeAnchor> = emptyList(),
    val defaultSafetyMarginMeters: Float = 1f,
    val defaultHeightRange: HeightRange = HeightRange(),
    /** Lets custom presets take part in sun-sail edge joining (built-in sails are detected by id). */
    val isSunSail: Boolean = false,
    /** Set when the user edited this preset, so newer built-in defaults with the same id don't overwrite it. */
    val userModified: Boolean = false,
    /** Gaps this tent type wants instead of the camp's [SpacingRules]. */
    val spacing: SpacingOverride = SpacingOverride(),
)

/** Per tent type gaps that replace the camp's rules; null = use the camp's value. */
@Serializable
data class SpacingOverride(
    /** To sleeping tents (for a sail: to the tents around it). */
    val toTents: Float? = null,
    /** To sun sails. */
    val toSails: Float? = null,
    val toPath: Float? = null,
)

@Serializable
data class PlacedAsset(
    val id: String,
    val presetId: String,
    val label: String = "",
    val position: Vec2,
    val rotationDeg: Float = 0f,
    val groupId: String? = null,
    val safetyMarginMeters: Float = 1f,
    val heightRange: HeightRange = HeightRange(),
    val showRopes: Boolean = true,
    val ropes: List<AssetRope> = emptyList(),
    val isLocked: Boolean = false,
    val color: ClothColor = ClothColor.LINEN,
    /** Second color of striped cloth; null = plain. */
    val stripes: ClothColor? = null,
    /** How many can sleep in it; null takes what its size allows, see [CampPeople.placesIn]. */
    val sleeps: Int? = null,
    /** Which of the group's tents this is, as it was last known; see [OwnTents]. Null for any tent of the type. */
    val own: OwnTent? = null,
    /** [heightRange] was set by hand; otherwise it is the one of the type, also when that changes. */
    val ownHeight: Boolean = false,
)

/** Cloth of a tent or sail. Saved by name. */
@Serializable
enum class ClothColor { LINEN, WHITE, BLACK, BLUE, RED, GREEN, YELLOW, BROWN }

@Serializable
data class BlockZone(
    val id: String,
    val points: List<Vec2>,
    val label: String = "",
    /** What a free area is for; null for a no-go zone. FIRE zones are drawn as a fire pit. */
    val kind: FreeAreaKind? = null,
    /** Every corner moves on its own; otherwise the zone stays the rectangle it was drawn as. */
    val freeForm: Boolean = false,
) {
    /** Made by the auto setup: regenerating replaces it, and in the app it only warns. */
    val isAuto: Boolean
        get() = id.startsWith(AUTO_ZONE_PREFIX)

    /** Belongs to the site (a tree, a neighbour's space) and not to the camp: tents in it are an error, not a warning. */
    val isNoGo: Boolean
        get() = !isAuto && kind == null

    companion object {
        /** Id prefix of zones the auto setup owns; hand-drawn zones never have it. */
        const val AUTO_ZONE_PREFIX = "auto-"
    }
}

@Serializable
enum class VisitorSide { TOP, RIGHT, BOTTOM, LEFT }

@Serializable
enum class RingShape(
    val arcDeg: Float,
) {
    HORSESHOE(240f),
    FULL_CIRCLE(360f),
    HALF_CIRCLE(180f),

    /** Straight back row plus two side rows, square to the parcel: how most groups actually pitch. */
    U_SHAPE(0f),

    /** Tents with their backs to the back and side edges of the parcel: the largest open area stays free. */
    EDGE(0f),

    /** Tents spread over the whole parcel, each as far as possible from everything else. */
    SPREAD(0f),
}

/** How joined sun sails lie, seen from the visitors: next to each other, behind each other, or two by two (four alike). */
@Serializable
enum class SailLayout { ROW, DEEP, BLOCK }

@Serializable
enum class FreeAreaKind { ARENA, FIRE, LANE, CUSTOM }

/** Space the auto setup keeps free. FIRE: [widthMeters] is the diameter; LANE: the width (runs the whole depth). */
@Serializable
data class FreeArea(
    val kind: FreeAreaKind,
    val label: String = "",
    val widthMeters: Float,
    val depthMeters: Float = widthMeters,
    /** Centre the user dragged it to in the preview; null = placed automatically. */
    val position: Vec2? = null,
)

/**
 * Wanted gaps in metres, measured between safety margins like the walkway warning. "Path" is a lane
 * (free area of kind LANE). Tents around a sail warn when closer than [tentToSail] or, if set,
 * farther than [tentToSailMax]. Only [fireToTent] is measured from the cloth itself, as fire rules are.
 */
@Serializable
data class SpacingRules(
    val tentToTent: Float = 1.5f,
    val tentToSail: Float = 1.5f,
    val tentToSailMax: Float? = null,
    val tentToPath: Float = 1.5f,
    val sailToPath: Float = 1.5f,
    /** From a fire pit to every tent and sail. */
    val fireToTent: Float = 2f,
    /** Auto setup only: walkway the draft is squeezed to when space runs out; caps tent overrides too. */
    @Transient val cap: Float = Float.MAX_VALUE,
)

/** Everything the auto setup sheet asks for; stored on the project so it can be reopened and edited. */
@Serializable
data class AutoSetupRequest(
    val parcel: Parcel,
    /** In priority order: the first tent gets the back-centre spot; the last ones are dropped first. */
    val tentPresetIds: List<String>,
    val sailPresetIds: List<String>,
    val visitorSide: VisitorSide,
    val shape: RingShape = RingShape.HORSESHOE,
    val joinSails: Boolean = false,
    /** With [joinSails]: how the joined ones lie. */
    val sailLayout: SailLayout = SailLayout.DEEP,
    /** With [joinSails]: seams left open, counted in the order of [SailCloth.groups]; each part is its own area. */
    val sailCuts: List<Int> = emptyList(),
    val replaceExisting: Boolean = true,
    val freeAreas: List<FreeArea> = emptyList(),
    /** Per sail ring: centre the user dragged it to; null = automatic. */
    val clusterPins: List<Vec2?> = emptyList(),
    /** Parallel to [tentPresetIds]: ring index the tent must go to; null = automatic. */
    val tentRings: List<Int?> = emptyList(),
    /** Gaps the draft keeps; copied to [PlannerProject.spacing] when the draft is applied. */
    val spacing: SpacingRules = SpacingRules(),
    /** Fine-tune the rule-based draft with an optimizer (spacing, doors, staying near the sail). */
    val optimize: Boolean = true,
)

/** How far a camp is on its way from an idea to a settled date. */
enum class CampStatus { DRAFT, APPLIED, SETTLED, DECLINED }

/** What became of applying for a camp that is not settled. */
@Serializable
enum class CampApplication { SENT, DECLINED }

@Serializable
data class PlannerProject(
    /** Names the camp's file; empty in files from before there were several camps. */
    val id: String = "",
    val name: String = "Neues Lager",
    val parcel: Parcel = Parcel(),
    val assets: List<PlacedAsset> = emptyList(),
    val blockZones: List<BlockZone> = emptyList(),
    val pixelsPerMeter: Float = 50f,
    val gridMeters: Float = 0.5f,
    val autoSetup: AutoSetupRequest? = null,
    /** Gaps the warnings check (and the auto setup keeps). */
    val spacing: SpacingRules = SpacingRules(),
    /** Only in exported files: the user's own tent types the plan needs, so it opens complete on another device. */
    val customPresets: List<TentPreset> = emptyList(),
    val place: String = "",
    val startDate: LocalDate? = null,
    /** Last day; null for a camp of one day. */
    val endDate: LocalDate? = null,
    val draft: Boolean = false,
    val notes: String = "",
    /** A plan kept to start new camps from; it has no place and no dates. */
    val template: Boolean = false,
    /** Beside [draft], not instead of it: older versions of the app read the file as a draft. */
    val application: CampApplication? = null,
    /** How many come along; null when not known yet. */
    val people: Int? = null,
    /** Who comes along, in the order they are listed. */
    val campers: List<Camper> = emptyList(),
    /** Only in exported files: [campers] were taken out, so an import doesn't mistake that for nobody coming. */
    val withoutNames: Boolean = false,
) {
    val lastDay: LocalDate? get() = endDate ?: startDate

    /** Without a date nothing is settled yet. */
    val isDraft: Boolean get() = !template && (draft || startDate == null)

    val status: CampStatus
        get() =
            when {
                !isDraft -> CampStatus.SETTLED
                application == CampApplication.SENT -> CampStatus.APPLIED
                application == CampApplication.DECLINED -> CampStatus.DECLINED
                else -> CampStatus.DRAFT
            }

    fun withStatus(status: CampStatus) =
        copy(
            draft = status != CampStatus.SETTLED,
            application =
                when (status) {
                    CampStatus.APPLIED -> CampApplication.SENT
                    CampStatus.DECLINED -> CampApplication.DECLINED
                    CampStatus.DRAFT, CampStatus.SETTLED -> null
                },
        )
}

/** Somebody of the fixed group. */
@Serializable
data class CrewMember(
    val id: String,
    val name: String,
    val child: Boolean = false,
)

/** Somebody at one camp; the [id] is the same at all camps the person is at. */
@Serializable
data class Camper(
    val id: String,
    val name: String,
    /** Comes along this once and is not in the fixed group. */
    val guest: Boolean = false,
    /** The nights the person stays, counted from the first night as 0; null for all of them, empty when not coming. */
    val nights: Set<Int>? = null,
    val tentId: String? = null,
    /** Nights in another tent than [tentId]; null for a night without one. */
    val moves: Map<Int, String?> = emptyMap(),
    /** Goes up with each tent given out: a tent is named after whoever got it first. */
    val tentSince: Int = 0,
    val child: Boolean = false,
) {
    fun tentOn(night: Int): String? = if (night in moves) moves[night] else tentId

    fun staysOn(night: Int): Boolean = nights == null || night in nights

    /** False for somebody of the group who stays at home this time. */
    val comes: Boolean get() = nights == null || nights.isNotEmpty()
}

/** Which night the plan shows; null for all at once. */
data class NightView(
    val night: Int? = null,
)

/** An import that waits for the user: these camps (names) and tent types (ids) are here with other content. */
data class PendingImport(
    val file: CampSetup,
    val camps: List<String>,
    val typeIds: List<String>,
)

/** Something happened with a file; the UI tells the user until [PlannerViewModel] dismisses it. */
enum class Notice {
    IMPORT_DONE,
    IMPORT_FAILED,
    IMPORT_MISSING_TYPES,
    EXPORT_FAILED,
    SAVE_FAILED,
    DELETE_FAILED,

    /** In a group the user may only look at the camp. */
    VIEW_ONLY,
    CHANGED_PART_REMOVED,
    NO_LONGER_SHARED,
}

/** The app's screens, as keys for Navigation 3. The overview is always at the bottom, so Back leads there. */
@Serializable
sealed interface Screen : NavKey {
    @Serializable
    data object Camps : Screen

    @Serializable
    data object Plan : Screen

    companion object {
        val CAMPS_ONLY: List<Screen> = listOf(Camps)
        val WITH_PLAN: List<Screen> = listOf(Camps, Plan)
    }
}

/** The shortest way between a moved tent and a neighbour, cloth to cloth. */
data class Gap(
    val from: Vec2,
    val to: Vec2,
) {
    val meters: Float get() = GeometryEngine.distance(from, to)
}

/** Shown while the selection is moved: where it lines up with others, and the gaps to its nearest neighbours. */
data class DragHints(
    /** Position of the vertical (x) and horizontal (y) line it is about to align with, in metres. */
    val guideX: Float? = null,
    val guideY: Float? = null,
    /** What is missing to stand exactly on the lines. */
    val shiftX: Float = 0f,
    val shiftY: Float = 0f,
    val gaps: List<Gap> = emptyList(),
)

data class PlannerUiState(
    /** Every saved camp; the open one may be newer in [project]. */
    val camps: List<PlannerProject> = emptyList(),
    /** The screens from the bottom up; the last one shows. */
    val backStack: List<Screen> = Screen.WITH_PLAN,
    val project: PlannerProject = PlannerProject(),
    val presets: List<TentPreset> = defaultPresets(),
    val selectedAssetIds: Set<String> = emptySet(),
    val selectedRopeIndex: Int? = null,
    val currentTool: PlannerToolMode = PlannerToolMode.Select,
    val activePresetId: String? = null,
    val recentPresetIds: List<String> = emptyList(),
    val warnings: List<CollisionIssue> = emptyList(),
    val warningAssetIds: Set<String> = emptySet(),
    val hardCollisionAssetIds: Set<String> = emptySet(),
    val hiddenRopeIndices: Map<String, Set<Int>> = emptyMap(),
    val measurementStart: Vec2? = null,
    val measurementEnd: Vec2? = null,
    val pendingBlockZoneStart: Vec2? = null,
    /** See [selectedZone]. */
    val selectedZoneId: String? = null,
    val dragHints: DragHints? = null,
    /** Goes up each time the user wants the whole site in view; only the canvas knows its size. */
    val fitRequests: Int = 0,
    /** Where zooming out ends; set by the canvas, as it depends on the site and the window. */
    val minPixelsPerMeter: Float = PlannerDomainOps.MIN_PIXELS_PER_METER,
    /** The user's choice; null follows the system. */
    val darkTheme: Boolean? = null,
    /** For applications; see [AppSettings]. */
    val contact: Contact = Contact(),
    /** The group that comes to every camp; see [AppSettings]. */
    val crew: List<CrewMember> = emptyList(),
    /** The tents the group has; see [AppSettings]. */
    val ownTents: List<OwnTent> = emptyList(),
    /** The plan shows who sleeps where. */
    val nightView: NightView? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val notice: Notice? = null,
    val pendingImport: PendingImport? = null,
    /** Camps of a group in which the user may look but not plan. */
    val viewOnlyCampIds: Set<String> = emptySet(),
    /** Plan labels: tent names on every tent, or numbered badges with the name only on the selection. */
    val showNames: Boolean = false,
    /** First-start screen; see [OnboardingHint]. */
    val showIntro: Boolean = false,
    val showWarningLegend: Boolean = false,
    val startCardDismissed: Boolean = false,
    /** The site got smaller and pushed tents into each other: the app offers to arrange them anew. */
    val siteTooTight: Boolean = false,
) {
    /** The open camp belongs to a group in which the user only watches. */
    val viewOnly: Boolean get() = project.id in viewOnlyCampIds

    /** The camp overview instead of the plan. */
    val showCamps: Boolean get() = backStack.last() == Screen.Camps

    /** Tents and a zone are never selected at the same time; the tents win. */
    val selectedZone: BlockZone?
        get() = project.blockZones.firstOrNull { it.id == selectedZoneId }?.takeIf { selectedAssetIds.isEmpty() }

    val selectedAssets: List<PlacedAsset>
        get() = project.assets.filter { it.id in selectedAssetIds }

    /** True when something is selected and every selected asset is locked. */
    val selectionAllLocked: Boolean
        get() = selectedAssets.let { it.isNotEmpty() && it.all { asset -> asset.isLocked } }

    /** [pixelsPerMeter] or the nearest zoom allowed. A plan already farther out stays so, it only gets no smaller. */
    fun zoomWithinLimits(pixelsPerMeter: Float): Float =
        pixelsPerMeter.coerceIn(minOf(minPixelsPerMeter, project.pixelsPerMeter), PlannerDomainOps.MAX_PIXELS_PER_METER)
}

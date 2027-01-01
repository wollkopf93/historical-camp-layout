package de.voculupo.historicalcamplayout.features.planner.state

import de.voculupo.historicalcamplayout.AssetRope
import de.voculupo.historicalcamplayout.AutoSetupRequest
import de.voculupo.historicalcamplayout.ClothColor
import de.voculupo.historicalcamplayout.GeometryEngine
import de.voculupo.historicalcamplayout.OutlineFit
import de.voculupo.historicalcamplayout.Parcel
import de.voculupo.historicalcamplayout.PlacedAsset
import de.voculupo.historicalcamplayout.PlannerProject
import de.voculupo.historicalcamplayout.Polygons
import de.voculupo.historicalcamplayout.RingShape
import de.voculupo.historicalcamplayout.SailJoins
import de.voculupo.historicalcamplayout.TentPreset
import de.voculupo.historicalcamplayout.Vec2
import de.voculupo.historicalcamplayout.VisitorSide
import de.voculupo.historicalcamplayout.formerRopeAnchors
import de.voculupo.historicalcamplayout.hasDefaultLabel
import de.voculupo.historicalcamplayout.withSettledSite
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.tan
import kotlin.random.Random

internal object PlannerDomainOps {
    fun rememberRecentPreset(
        current: List<String>,
        id: String,
    ): List<String> = (listOf(id) + current.filterNot { it == id }).take(8)

    fun mergePresets(
        stored: List<TentPreset>?,
        defaults: List<TentPreset>,
    ): List<TentPreset> {
        if (stored == null) return defaults
        val byId = stored.associateBy { it.id }.toMutableMap()
        // Built-in presets win over stale stored copies so fixes reach existing installs;
        // only presets explicitly marked as user-edited keep their stored version.
        defaults.forEach { preset ->
            if (byId[preset.id]?.userModified != true) byId[preset.id] = preset
        }
        return byId.values.sortedBy { it.name }
    }

    fun defaultRopes(preset: TentPreset): List<AssetRope> =
        preset.ropeAnchors.map { anchor ->
            AssetRope(
                localX = anchor.localX,
                localY = anchor.localY,
                lengthMeters = anchor.lengthMeters,
                outwardAngleDeg = anchor.outwardAngleDeg ?: 0f,
            )
        }

    /** Tents in [project] still on the defaults of [old] follow the type to [new]; ones the user tuned keep their own values. */
    fun withEditedType(
        project: PlannerProject,
        old: TentPreset,
        new: TentPreset,
    ): PlannerProject {
        val oldRopes = defaultRopes(old)
        val newRopes = defaultRopes(new)
        val formerRopes = formerRopeAnchors[old.id]?.let { defaultRopes(old.copy(ropeAnchors = it)) }

        // Untouched tents of older camps still have the ropes their type had then.
        fun follows(ropes: List<AssetRope>) = ropes == oldRopes || (newRopes != oldRopes && ropes == formerRopes)
        return project.copy(
            assets =
                project.assets.map { a ->
                    if (a.presetId != old.id) return@map a
                    val margin = a.safetyMarginMeters
                    a.copy(
                        ropes = if (follows(a.ropes)) newRopes else a.ropes,
                        safetyMarginMeters = if (margin == old.defaultSafetyMarginMeters) new.defaultSafetyMarginMeters else margin,
                    )
                },
        )
    }

    /** [project] as it goes into an exported file: with the user's own and edited tent types it uses. */
    fun withCustomPresets(
        project: PlannerProject,
        presets: List<TentPreset>,
    ): PlannerProject {
        val setup = project.autoSetup
        val used = project.assets.map { it.presetId } + setup?.tentPresetIds.orEmpty() + setup?.sailPresetIds.orEmpty()
        return project.copy(customPresets = presets.filter { it.userModified && it.id in used })
    }

    /** A tent type from a file as it is kept here; null when it can't be used. */
    fun importedPreset(preset: TentPreset): TentPreset? =
        preset
            .takeIf { it.widthMeters > 0f && it.heightMeters > 0f }
            // Sails are partly recognized by their id, which may change here.
            ?.copy(userModified = true, isSunSail = GeometryEngine.isSunSailPreset(preset))

    /** The type in [known] that looks like [own], the one with its id first. */
    fun sameType(
        known: List<TentPreset>,
        own: TentPreset,
    ): TentPreset? =
        known
            .filter { it.copy(id = own.id, isSunSail = GeometryEngine.isSunSailPreset(it)) == own }
            .let { same -> same.firstOrNull { it.id == own.id } ?: same.firstOrNull() }

    /**
     * Takes the tent types out of an imported [project]: returns the project and the types to add to [known].
     * A type that is known under the same id but looks different here gets a new id, so neither side's version
     * is overwritten.
     */
    fun adoptCustomPresets(
        project: PlannerProject,
        known: List<TentPreset>,
        newId: () -> String,
    ): Pair<PlannerProject, List<TentPreset>> {
        val added = mutableListOf<TentPreset>()
        val renamed = mutableMapOf<String, String>()
        project.customPresets.mapNotNull(::importedPreset).forEach { own ->
            val same = sameType(known, own)
            when {
                same != null -> renamed[own.id] = same.id
                known.none { it.id == own.id } -> added += own
                else -> added += own.copy(id = newId()).also { renamed[own.id] = it.id }
            }
        }

        fun id(old: String) = renamed[old] ?: old
        val setup = project.autoSetup
        return project.copy(
            assets = project.assets.map { it.copy(presetId = id(it.presetId), own = it.own?.copy(presetId = id(it.own.presetId))) },
            autoSetup = setup?.copy(tentPresetIds = setup.tentPresetIds.map(::id), sailPresetIds = setup.sailPresetIds.map(::id)),
            customPresets = emptyList(),
        ) to added
    }

    /**
     * Where a new rope of [asset] goes: the first anchor point without a rope, else the spot on the outline
     * farthest from all ropes; pointing away from the tent.
     */
    fun newRope(
        asset: PlacedAsset,
        preset: TentPreset,
    ): AssetRope {
        val taken = asset.ropes.map { Vec2(it.localX, it.localY) }

        fun room(p: Vec2) = taken.minOfOrNull { GeometryEngine.distance(it, p) } ?: Float.MAX_VALUE
        val outline = GeometryEngine.localOutlinePoints(preset)
        val edgeSpots =
            outline.zip(outline.drop(1) + outline.first()).flatMap { (a, b) ->
                (0 until 8).map { i -> Vec2(a.x + (b.x - a.x) * i / 8f, a.y + (b.y - a.y) * i / 8f) }
            }
        val spot =
            GeometryEngine.anchorSlotsForPreset(preset).firstOrNull { room(it) > SAME_ANCHOR_METERS }
                ?: edgeSpots.maxBy(::room)
        val centre = Polygons.boundsOf(outline).center
        return AssetRope(
            localX = spot.x,
            localY = spot.y,
            lengthMeters = 1.8f,
            outwardAngleDeg = GeometryEngine.radToDeg(atan2((spot.y - centre.y).toDouble(), (spot.x - centre.x).toDouble())),
        )
    }

    private const val SAME_ANCHOR_METERS = 0.05f

    /** Same content; the zoom is only a view setting. */
    fun sameIgnoringZoom(
        a: PlannerProject,
        b: PlannerProject,
    ): Boolean = a == b || a.copy(pixelsPerMeter = 0f) == b.copy(pixelsPerMeter = 0f)

    /** The tent type at a new size: outline and rope anchors are stretched along with it. */
    fun resized(
        preset: TentPreset,
        widthMeters: Float,
        heightMeters: Float,
    ): TentPreset {
        if (widthMeters == preset.widthMeters && heightMeters == preset.heightMeters) return preset
        val sx = widthMeters / preset.widthMeters
        val sy = heightMeters / preset.heightMeters
        return preset.copy(
            widthMeters = widthMeters,
            heightMeters = heightMeters,
            polygonPoints = preset.polygonPoints.map { Vec2(it.x * sx, it.y * sy) },
            ropeAnchors = preset.ropeAnchors.map { it.copy(localX = it.localX * sx, localY = it.localY * sy) },
        )
    }

    /**
     * How far from the attachment point the peg goes (seen from above) for a rope tied [heightMeters] up
     * that should meet the ground at [slopeDeg] (45 = as far out as high; flatter = farther).
     */
    fun stakeDistance(
        heightMeters: Float,
        slopeDeg: Float,
    ): Float = heightMeters / tan(slopeDeg * PI.toFloat() / 180f)

    fun normalizeDegrees(value: Float): Float {
        var d = value % 360f
        if (d > 180f) d -= 360f
        if (d < -180f) d += 360f
        return d
    }

    /**
     * A project read from a file (autosave or import), made safe to use: parcel and zoom inside the limits
     * the app itself allows, then every asset moved onto the parcel. A hand-edited or broken file could
     * otherwise crash the clamping (empty range) or keep the auto setup busy for minutes.
     */
    fun sanitized(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
    ): PlannerProject {
        fun side(v: Float) = v.coerceIn(MIN_PARCEL_METERS, Parcel.MAX_METERS)
        val settled = project.withSettledSite()
        val site = settled.parcel
        val safe =
            settled.copy(
                parcel = Parcel(side(site.widthMeters), side(site.heightMeters), site.corners),
                pixelsPerMeter = project.pixelsPerMeter.coerceIn(MIN_PIXELS_PER_METER, MAX_PIXELS_PER_METER),
                endDate = project.endDate?.takeIf { end -> project.startDate?.let { end > it } == true },
                // Older camps still have the heights the types had then.
                assets =
                    project.assets.map { a ->
                        val type = presetsById[a.presetId]?.takeUnless { a.ownHeight } ?: return@map a
                        a.copy(heightRange = type.defaultHeightRange)
                    },
            )
        // Opening a camp moves nothing that stands beyond a slanted line; the plan marks it red instead.
        return clampAssetsToParcel(safe, presetsById, toOutline = false)
    }

    /** Smallest parcel side the app accepts (see PlannerViewModel.updateParcel). */
    const val MIN_PARCEL_METERS = 0.5f

    /** Small enough that the largest site ([Parcel.MAX_METERS]) still fits a small window. */
    const val MIN_PIXELS_PER_METER = 0.4f
    const val MAX_PIXELS_PER_METER = 180f
    const val DEFAULT_PIXELS_PER_METER = 50f

    fun newId(prefix: String = ""): String = prefix + Random.nextLong().toULong().toString(36)

    /** Arranging anew leaves these where they are: locked ones, and types this device can't measure. */
    private fun staysPut(
        asset: PlacedAsset,
        presetsById: Map<String, TentPreset>,
    ) = asset.isLocked || asset.presetId !in presetsById

    /**
     * What an auto setup plans around: everything, or when it replaces the camp only what the user locked.
     * [rearrange]: it moves the tents of the plan instead of replacing them.
     */
    fun keptInAutoSetup(
        project: PlannerProject,
        request: AutoSetupRequest,
        rearrange: Boolean,
        presetsById: Map<String, TentPreset>,
    ): List<PlacedAsset> =
        when {
            !request.replaceExisting -> project.assets
            rearrange -> project.assets.filter { staysPut(it, presetsById) }
            else -> project.assets.filter { it.isLocked }
        }

    /** The new spots of [placed] for the tents of [from] with the same type, which keep label, ropes and all else. */
    fun moveToSpots(
        placed: List<PlacedAsset>,
        from: List<PlacedAsset>,
    ): List<PlacedAsset> {
        val waiting = from.groupBy { it.presetId }.mapValues { ArrayDeque(it.value) }
        return placed.map { spot ->
            waiting[spot.presetId]?.removeFirstOrNull()?.copy(position = spot.position, rotationDeg = spot.rotationDeg) ?: spot
        }
    }

    /**
     * The new [drafted] tents take the place of the [replaced] ones of the same type: their names, colors, sleeping places
     * and the people in them, who know their tent by its id. [inUse] are the tents with people; they go first.
     */
    fun withLooksOf(
        replaced: List<PlacedAsset>,
        drafted: List<PlacedAsset>,
        inUse: Set<String> = emptySet(),
    ): List<PlacedAsset> {
        val looks =
            replaced
                .filter {
                    it.id in inUse || it.own != null || it.sleeps != null || !hasDefaultLabel(it) || it.color != ClothColor.LINEN ||
                        it.stripes != null
                }.sortedBy { it.id !in inUse && it.own == null }
                .groupBy { it.presetId }
                .mapValues { it.value.toMutableList() }
        return drafted.map { asset ->
            val old = looks[asset.presetId]?.removeFirstOrNull() ?: return@map asset
            asset.copy(
                id = if (old.id in inUse) old.id else asset.id,
                label = if (hasDefaultLabel(old)) asset.label else old.label,
                color = old.color,
                stripes = old.stripes,
                sleeps = old.sleeps,
                own = old.own,
            )
        }
    }

    /** An auto setup of what stands on the plan now, locked tents included, for the site as it is now. */
    fun rearrangeRequest(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
    ): AutoSetupRequest {
        val (sails, tents) =
            project.assets
                .mapNotNull { presetsById[it.presetId] }
                .partition(GeometryEngine::isSunSailPreset)
        val last = project.autoSetup ?: AutoSetupRequest(project.parcel, emptyList(), emptyList(), VisitorSide.BOTTOM, RingShape.U_SHAPE)
        return last.copy(
            parcel = project.parcel,
            tentPresetIds = tents.map { it.id },
            sailPresetIds = sails.map { it.id },
            replaceExisting = true,
            // Spots picked for the old site and the old list of tents.
            clusterPins = emptyList(),
            tentRings = emptyList(),
            freeAreas = last.freeAreas.map { it.copy(position = null) },
            spacing = project.spacing,
        )
    }

    /** The tents whose footprint reaches into the rectangle between [a] and [b]. */
    fun assetsInFrame(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
        a: Vec2,
        b: Vec2,
    ): Set<String> {
        val frame = ZoneOps.rectangle(a, b)
        return project.assets
            .filter { asset ->
                val preset = presetsById[asset.presetId] ?: return@filter false
                Polygons.polygonsIntersect(GeometryEngine.assetWorldOutline(asset, preset), frame)
            }.map { it.id }
            .toSet()
    }

    /** @param toOutline false keeps tents only within width and depth, not within the lines of a site that is no rectangle. */
    fun clampAssetsToParcel(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
        toOutline: Boolean = true,
    ): PlannerProject {
        val site = if (toOutline) project.parcel else project.parcel.copy(corners = emptyList())
        return project.copy(
            assets =
                project.assets.map { asset ->
                    val preset = presetsById[asset.presetId] ?: return@map asset
                    asset.copy(position = constrainAssetCenterToParcel(asset.position, preset, site, asset.rotationDeg))
                },
        )
    }

    /** The nearest place where the body stands on the site; where a bent site has no room for it, only within width and depth. */
    fun constrainAssetCenterToParcel(
        position: Vec2,
        preset: TentPreset,
        parcel: Parcel,
        rotationDeg: Float = 0f,
    ): Vec2 {
        // Far-off points first come roughly inside: at huge coordinates floats are too coarse for the exact shift.
        val rough = Vec2(position.x.coerceIn(0f, parcel.widthMeters), position.y.coerceIn(0f, parcel.heightMeters))
        val probe = PlacedAsset(id = "probe", presetId = preset.id, position = rough, rotationDeg = rotationDeg)
        val body = GeometryEngine.assetBodyAabb(probe, preset)
        val boxed =
            Vec2(
                rough.x + shiftInside(body.left, body.right, parcel.widthMeters),
                rough.y + shiftInside(body.top, body.bottom, parcel.heightMeters),
            )
        if (parcel.isRectangle) return boxed
        val shift = OutlineFit.shiftInside(parcel.corners, listOf(GeometryEngine.assetWorldOutline(probe.copy(position = boxed), preset)))
        return if (shift == null) boxed else Vec2(boxed.x + shift.x, boxed.y + shift.y)
    }

    /** [assets] that were moved together, back on the site and, if it has room for that, with the same places among each other. */
    fun constrainTogether(
        assets: List<PlacedAsset>,
        presetsById: Map<String, TentPreset>,
        parcel: Parcel,
    ): List<PlacedAsset> {
        fun each(site: Parcel) =
            assets.map { asset ->
                val preset = presetsById[asset.presetId] ?: return@map asset
                asset.copy(position = constrainAssetCenterToParcel(asset.position, preset, site, asset.rotationDeg))
            }
        if (parcel.isRectangle || assets.size == 1) return each(parcel)
        val boxed = each(parcel.copy(corners = emptyList()))
        val bodies = boxed.mapNotNull { asset -> presetsById[asset.presetId]?.let { GeometryEngine.assetWorldOutline(asset, it) } }
        val shift = OutlineFit.shiftInside(parcel.corners, bodies) ?: return each(parcel)
        return boxed.map { it.copy(position = Vec2(it.position.x + shift.x, it.position.y + shift.y)) }
    }

    /** Shift that moves the span [low, high] into [0, size]; a span larger than size is aligned to 0. */
    private fun shiftInside(
        low: Float,
        high: Float,
        size: Float,
    ): Float =
        when {
            low < 0f -> -low
            high > size -> (size - high).coerceAtLeast(-low)
            else -> 0f
        }

    /**
     * Each selected, unlocked sun sail in [assets] that ends a move close to another sail's edge snaps onto it
     * (the nearest snap wins). Their hidden join ropes follow from the geometry, so only positions change.
     */
    fun snapSailsToNeighbors(
        assets: List<PlacedAsset>,
        selectedIds: Set<String>,
        presetsById: Map<String, TentPreset>,
        parcel: Parcel,
    ): List<PlacedAsset> {
        fun isSail(asset: PlacedAsset) = presetsById[asset.presetId]?.let(GeometryEngine::isSunSailPreset) == true
        val updated = assets.toMutableList()
        updated.indices
            .filter { updated[it].id in selectedIds && !updated[it].isLocked && isSail(updated[it]) }
            .forEach { i ->
                val moving = updated[i]
                val movingPreset = presetsById.getValue(moving.presetId)
                val best =
                    updated
                        .filter { it.id != moving.id && isSail(it) }
                        .mapNotNull { target ->
                            SailJoins.snapToNeighbor(moving, movingPreset, target, presetsById.getValue(target.presetId))
                        }.minByOrNull { GeometryEngine.distance(moving.position, it) } ?: return@forEach
                updated[i] = moving.copy(position = constrainAssetCenterToParcel(best, movingPreset, parcel, moving.rotationDeg))
            }
        return updated
    }

    fun clampDeltaForAssetsInParcel(
        project: PlannerProject,
        presetsById: Map<String, TentPreset>,
        assetIds: Set<String>,
        requestedDelta: Vec2,
    ): Vec2 {
        if (assetIds.isEmpty()) return requestedDelta
        var minDx = Float.NEGATIVE_INFINITY
        var maxDx = Float.POSITIVE_INFINITY
        var minDy = Float.NEGATIVE_INFINITY
        var maxDy = Float.POSITIVE_INFINITY

        project.assets.forEach { asset ->
            if (asset.id !in assetIds) return@forEach
            val preset = presetsById[asset.presetId] ?: return@forEach
            val body = GeometryEngine.assetBodyAabb(asset, preset)
            minDx = maxOf(minDx, 0f - body.left)
            maxDx = minOf(maxDx, project.parcel.widthMeters - body.right)
            minDy = maxOf(minDy, 0f - body.top)
            maxDy = minOf(maxDy, project.parcel.heightMeters - body.bottom)
        }

        // min > max when the moved set is larger than the parcel; coerceIn would throw, so align to the top-left.
        return Vec2(
            x = if (minDx > maxDx) minDx else requestedDelta.x.coerceIn(minDx, maxDx),
            y = if (minDy > maxDy) minDy else requestedDelta.y.coerceIn(minDy, maxDy),
        )
    }
}

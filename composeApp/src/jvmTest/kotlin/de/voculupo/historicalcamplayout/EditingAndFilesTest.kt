package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.AutoLayout
import de.voculupo.historicalcamplayout.features.planner.state.PlannerDomainOps
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Import/export, failing storage, groups and ropes: what the ViewModel must get right for the user. */
class EditingAndFilesTest {
    private fun PlannerViewModel.assets() = uiState.value.project.assets

    private fun PlannerViewModel.preset(id: String) = uiState.value.presets.first { it.id == id }

    /** Storage whose exported file can be handed to another ViewModel, as a real file would be. */
    private class FileStorage(
        private val memory: InMemoryStorage = InMemoryStorage(),
    ) : ProjectStorage by memory {
        var exported = ""

        override fun exportProjectFile(
            project: PlannerProject,
            onFailed: () -> Unit,
        ) {
            exported = PlannerJson.json.encodeToString(project)
        }
    }

    private fun deviceImporting(file: String) =
        PlannerViewModel(InMemoryStorage().apply { importResult = Result.success(PlannerJson.json.decodeFromString(file)) })

    private fun exportWithOwnType(width: Float): String {
        val storage = FileStorage()
        val vm = PlannerViewModel(storage)
        vm.savePreset(vm.preset("round_4").copy(id = "custom_x", name = "Mine", widthMeters = width))
        vm.placePresetAt("custom_x", Vec2(5f, 5f))
        vm.camps.exportFile()
        return storage.exported
    }

    @Test
    fun editingATypeReachesTentsOfOlderCamps_withTheRopesOfThatTime() {
        val type = PlannerViewModel(InMemoryStorage()).preset("round_4")
        val former = PlannerDomainOps.defaultRopes(type.copy(ropeAnchors = formerRopeAnchors.getValue("round_4")))
        val tent = PlacedAsset("old", "round_4", position = Vec2(5f, 5f), heightRange = HeightRange(0f, 2f), ropes = former)
        val camp = PlannerProject(assets = listOf(tent, tent.copy(id = "tuned", ropes = former.drop(1))))
        val longer = type.copy(ropeAnchors = type.ropeAnchors.map { it.copy(lengthMeters = 3f) })

        val after = PlannerDomainOps.withEditedType(camp, type, longer).assets
        assertEquals(PlannerDomainOps.defaultRopes(longer), after[0].ropes)
        assertEquals(former.drop(1), after[1].ropes, "the user's own")
        assertEquals(camp, PlannerDomainOps.withEditedType(camp, type, type.copy(name = "Mine")), "a new name changes no ropes")
    }

    @Test
    fun ownTentType_travelsWithTheExportedFile() {
        val vm = deviceImporting(exportWithOwnType(width = 3.5f))
        vm.camps.importFile()

        assertEquals(3.5f, vm.preset(vm.assets().single().presetId).widthMeters)
        assertTrue(
            vm.uiState.value.project.customPresets
                .isEmpty(),
        )
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun importedType_neverOverwritesADifferentOneWithTheSameId() {
        val vm = deviceImporting(exportWithOwnType(width = 3.5f))
        vm.savePreset(vm.preset("round_4").copy(id = "custom_x", name = "Mine", widthMeters = 2f))
        vm.camps.importFile()

        assertEquals(2f, vm.preset("custom_x").widthMeters)
        assertEquals(3.5f, vm.preset(vm.assets().single().presetId).widthMeters)
        // Importing the same file again finds the type instead of adding it once more.
        val types = vm.uiState.value.presets.size
        val again = deviceImporting(exportWithOwnType(width = 3.5f))
        again.camps.importFile()
        val once = again.uiState.value.presets.size
        again.camps.importFile()
        assertEquals(once, again.uiState.value.presets.size)
        assertEquals(once + 1, types)
    }

    @Test
    fun fileWithUnknownType_tellsTheUser() {
        val file = PlannerProject(assets = listOf(PlacedAsset(id = "a", presetId = "custom_gone", position = Vec2(2f, 2f))))
        val vm = deviceImporting(PlannerJson.json.encodeToString(file))
        vm.camps.importFile()

        assertEquals(Notice.IMPORT_MISSING_TYPES, vm.uiState.value.notice)
    }

    @Test
    fun import_keepsTheOpenCamp() {
        val vm = deviceImporting(PlannerJson.json.encodeToString(PlannerProject()))
        vm.placePresetAt("round_4", Vec2(5f, 5f))
        val before = vm.uiState.value.project
        vm.camps.importFile()
        assertTrue(vm.assets().isEmpty())
        vm.camps.open(before.id)

        assertEquals(before.assets, vm.assets())
    }

    @Test
    fun autosave_goesOnAfterAFailedSave() {
        val memory = InMemoryStorage()
        var diskFull = true
        val storage =
            object : ProjectStorage by memory {
                override fun saveProject(project: PlannerProject) =
                    if (diskFull) throw IOException("disk full") else memory.saveProject(project)
            }
        val vm = PlannerViewModel(storage)

        fun waitFor(condition: () -> Boolean) {
            val end = System.currentTimeMillis() + 15_000
            while (!condition() && System.currentTimeMillis() < end) Thread.sleep(20)
            assertTrue(condition())
        }
        Thread.sleep(500) // the autosave job starts in the background and skips the state it starts with
        vm.placePresetAt("round_4", Vec2(5f, 5f))
        waitFor { vm.uiState.value.notice == Notice.SAVE_FAILED }
        assertFalse(vm.saveProject())
        diskFull = false
        vm.placePresetAt("round_4", Vec2(12f, 5f))
        waitFor { memory.saved?.assets?.size == 2 }
    }

    @Test
    fun failedSave_keepsTheEditsWhenSwitchingCamps() {
        val memory = InMemoryStorage()
        listOf("a", "b").forEach { memory.saveProject(PlannerProject(id = it, name = it)) }
        val storage =
            object : ProjectStorage by memory {
                override fun saveProject(project: PlannerProject) = throw IOException("disk full")
            }
        val vm = PlannerViewModel(storage)
        vm.camps.open("a")
        vm.placePresetAt("round_4", Vec2(5f, 5f))
        vm.camps.open("b")
        assertEquals(Notice.SAVE_FAILED, vm.uiState.value.notice)
        vm.camps.open("a")

        assertEquals(1, vm.assets().size)
    }

    @Test
    fun failedDelete_keepsTheCamp_andTheUserIsTold() {
        val memory = InMemoryStorage()
        listOf("a", "b").forEach { memory.saveProject(PlannerProject(id = it, name = it)) }
        val storage =
            object : ProjectStorage by memory {
                override fun deleteProject(id: String) = throw IOException("disk full")

                override fun saveSeenHints(hints: Set<String>) = throw IOException("disk full")
            }
        val vm = PlannerViewModel(storage)
        vm.finishIntro()
        vm.camps.open("a")
        vm.camps.delete("a")
        assertEquals(Notice.DELETE_FAILED, vm.uiState.value.notice)
        vm.placePresetAt("round_4", Vec2(5f, 5f))
        assertTrue(vm.saveProject())
        assertEquals(
            setOf("a", "b"),
            vm.uiState.value.camps
                .map { it.id }
                .toSet(),
        )
        assertEquals(
            1,
            memory.camps
                .getValue("a")
                .assets.size,
        )
    }

    @Test
    fun editedTentType_reachesTheOtherCamps_andUndoLeavesItsRopes() {
        val storage = InMemoryStorage()
        val vm = PlannerViewModel(storage)
        vm.placePresetAt("round_4", Vec2(5f, 5f))
        val first = vm.uiState.value.project.id
        vm.camps.saveAsTemplate(first, "Vorlage")
        vm.saveProject()
        vm.camps.saveAsTemplate(first, "Vorlage")
        vm.camps.duplicate(first, "(2)")
        vm.placePresetAt("round_4", Vec2(12f, 5f))

        val type = vm.preset("round_4")
        vm.savePreset(type.copy(ropeAnchors = type.ropeAnchors.map { it.copy(lengthMeters = 3f) }))

        val others = storage.camps.values.filter { it.id != first }
        assertEquals(2, others.size)
        others.forEach { camp ->
            assertTrue(
                camp.assets
                    .single()
                    .ropes
                    .all { it.lengthMeters == 3f },
                camp.name,
            )
        }
        vm.undo()
        assertEquals(1, vm.assets().size, "undo takes back the last tent, not the type")
        assertTrue(
            vm
                .assets()
                .single()
                .ropes
                .all { it.lengthMeters == 3f },
        )
        vm.redo()
        assertTrue(vm.assets().flatMap { it.ropes }.all { it.lengthMeters == 3f })
    }

    @Test
    fun duplicatedGroup_movesWithoutTheOriginal() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.placePresetAt("round_4", Vec2(5f, 5f))
        vm.placePresetAt("round_4", Vec2(12f, 5f))
        vm.setSelection(vm.assets().map { it.id }.toSet())
        vm.groupSelection()
        val originals = vm.assets()
        vm.duplicateSelection("(copy)")
        vm.dragSelection(Vec2(0f, 4f))
        vm.finishInteractionWithGridSnap()

        assertEquals(originals, vm.assets().take(2))
        val copies = vm.assets().drop(2)
        assertEquals(1, copies.map { it.groupId }.toSet().size)
        assertNotEquals(originals.first().groupId, copies.first().groupId)
    }

    @Test
    fun removeRope_removesTheSelectedOne() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.placePresetAt("saxon_2x4", Vec2(8f, 8f))
        val ropes = vm.assets().single().ropes
        vm.selectRopeIndex(0)
        vm.removeRopeFromSelected()

        assertEquals(ropes.drop(1), vm.assets().single().ropes)
    }

    @Test
    fun addedRope_pointsAwayFromTheTent_atAFreeSpot() {
        defaultPresets().forEach { preset ->
            val vm = PlannerViewModel(InMemoryStorage())
            vm.placePresetAt(preset.id, Vec2(12f, 8f))
            val before = vm.assets().single().ropes
            vm.addRopeToSelected()
            val asset = vm.assets().single()
            val new = asset.ropes.last()
            val rope = GeometryEngine.ropeSegments(asset).last()
            val justOutside = Vec2(rope.start.x + (rope.end.x - rope.start.x) * 0.3f, rope.start.y + (rope.end.y - rope.start.y) * 0.3f)

            assertEquals(before.size + 1, asset.ropes.size, preset.id)
            assertFalse(GeometryEngine.isPointInAsset(justOutside, asset, preset), "${preset.id}: rope lies in its own tent")
            assertTrue(before.none { it.localX == new.localX && it.localY == new.localY }, "${preset.id}: spot already has a rope")
        }
    }

    @Test
    fun redAndOrange_matchBetweenListAndPlan() {
        val square = listOf(Vec2(9f, 9f), Vec2(11f, 9f), Vec2(11f, 11f), Vec2(9f, 11f))

        fun check(zoneId: String) =
            PlanChecker.evaluate(
                PlannerProject(
                    parcel = Parcel(30f, 30f),
                    assets = listOf(PlacedAsset(id = "a", presetId = "round_3x3", position = Vec2(10f, 10f), showRopes = false)),
                    blockZones = listOf(BlockZone(zoneId, square)),
                ),
                defaultPresets(),
            )
        assertTrue(check("user-1").issues.single().isError)
        assertFalse(check("auto-1").issues.single().isError)
    }

    @Test
    fun autoSetup_keepsExistingTentsWhereThePreviewShowsThem() {
        val vm = PlannerViewModel(InMemoryStorage())
        vm.updateParcel(60f, 50f)
        vm.placePresetAt("round_4", Vec2(55f, 45f))
        val request = AutoSetupRequest(Parcel(20f, 15f), listOf("round_3x3"), emptyList(), VisitorSide.TOP, replaceExisting = false)
        val preview =
            AutoLayout
                .generate(
                    request,
                    vm.uiState.value.presets
                        .associateBy { it.id },
                    emptyList(),
                    vm.assets(),
                ) { it }
        vm.autoSetup(request)

        assertEquals(preview.kept.single().position, vm.assets().first().position)
        assertTrue(
            vm
                .assets()
                .first()
                .position.x < 20f,
        )
    }
}

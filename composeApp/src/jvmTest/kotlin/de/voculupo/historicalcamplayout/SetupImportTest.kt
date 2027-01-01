package de.voculupo.historicalcamplayout

import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Files between two devices: nothing twice, nothing lost, nothing replaced without asking. */
class SetupImportTest {
    private class Device(
        vararg camps: PlannerProject,
    ) {
        val storage = InMemoryStorage().apply { camps.forEach(::saveProject) }
        val vm = PlannerViewModel(storage)
        val state get() = vm.uiState.value
        val names get() =
            storage.camps.values
                .map { it.name }
                .sorted()

        fun type(id: String) = state.presets.first { it.id == id }

        fun importFrom(other: Device) {
            storage.importFrom(other.storage)
            vm.camps.importFile()
        }

        fun importSetupFrom(other: Device) {
            other.vm.camps.exportSetup()
            importFrom(other)
        }

        fun rename(
            id: String,
            name: String,
        ) = vm.camps.saveDetails(storage.camps.getValue(id).copy(name = name))
    }

    private val tent = PlacedAsset("t", "round_4", position = Vec2(5f, 5f))
    private val camp = PlannerProject(id = "a", name = "A", assets = listOf(tent))
    private val template = PlannerProject(id = "v", name = "V", template = true)

    @Test
    fun exportedAndImportedAgain_isOneCamp() {
        val device = Device(camp)
        device.vm.placePresetAt("round_4", Vec2(12f, 5f))
        device.vm.camps.exportFile()
        device.importFrom(device)
        assertEquals(
            listOf("a"),
            device.storage.camps.keys
                .toList(),
        )
        assertEquals(2, device.state.project.assets.size)
        assertNull(device.state.pendingImport)
    }

    @Test
    fun aTentOfTheGroup_keepsItsTypeWhenBothVersionsStay() {
        val laptop = Device(camp)
        val phone = Device()
        val type = laptop.type("round_4").copy(id = "custom_x", name = "Weber")
        laptop.vm.savePreset(type.copy(widthMeters = 7f))
        phone.vm.savePreset(type.copy(widthMeters = 2f))
        laptop.vm.campers.saveTent(OwnTent("own-1", "custom_x"))
        phone.importSetupFrom(laptop)
        phone.vm.camps.resolveImport(replace = false, copySuffix = "Kopie")
        assertEquals(2f, phone.type("custom_x").widthMeters)
        assertEquals(
            7f,
            phone
                .type(
                    phone.state.ownTents
                        .single()
                        .presetId,
                ).widthMeters,
        )
    }

    @Test
    fun aSetup_canBeImportedAgainAndAgain() {
        val laptop = Device(camp, template)
        laptop.vm.savePreset(laptop.type("round_4").copy(id = "custom_x", name = "Unused"))
        laptop.vm.savePreset(laptop.type("round_4").copy(widthMeters = 4.4f))
        val phone = Device(PlannerProject(id = "p", name = "P", assets = listOf(tent)))
        val types = phone.state.presets.size
        repeat(3) {
            phone.importSetupFrom(laptop)
            assertNull(phone.state.pendingImport)
            assertEquals(Notice.IMPORT_DONE, phone.state.notice)
            phone.vm.dismissNotice()
        }
        assertEquals(
            setOf("a", "v", "p"),
            phone.storage.camps.keys
                .toSet(),
        )
        assertTrue(
            phone.storage.camps
                .getValue("v")
                .template,
        )
        assertEquals(types + 1, phone.state.presets.size)
        assertEquals(4.4f, phone.type("round_4").widthMeters)

        laptop.importSetupFrom(phone)
        assertNull(laptop.state.pendingImport)
        assertEquals(
            setOf("a", "v", "p"),
            laptop.storage.camps.keys
                .toSet(),
        )
        assertEquals(types + 1, laptop.state.presets.size)
    }

    @Test
    fun aDifferentCamp_waitsForTheUser() {
        val laptop = Device(camp)
        val phone = Device(camp.copy(name = "Mine"), template)
        phone.importSetupFrom(laptop)
        assertEquals(listOf("Mine"), phone.state.pendingImport?.camps)
        assertEquals(listOf("Mine", "V"), phone.names)
        phone.vm.camps.cancelImport()
        assertNull(phone.state.pendingImport)
        assertEquals(listOf("Mine", "V"), phone.names)
    }

    @Test
    fun replace_alsoReplacesTheOpenCamp() {
        val laptop = Device(camp)
        val phone = Device(camp)
        phone.vm.placePresetAt("round_4", Vec2(12f, 5f))
        phone.importSetupFrom(laptop)
        phone.vm.camps.resolveImport(replace = true, copySuffix = "(2)")
        assertEquals(1, phone.state.project.assets.size)
        phone.vm.saveProject()
        assertEquals(
            1,
            phone.storage.camps
                .getValue("a")
                .assets.size,
        )
    }

    @Test
    fun keepBoth_keepsBoth_andTheSameFileAddsNoThird() {
        val laptop = Device(camp)
        val phone = Device(camp)
        phone.rename("a", "A2")
        phone.importSetupFrom(laptop)
        phone.vm.camps.resolveImport(replace = false, copySuffix = "(2)")
        assertEquals(listOf("A (2)", "A2"), phone.names)
        phone.importSetupFrom(laptop)
        assertNull(phone.state.pendingImport)
        assertEquals(listOf("A (2)", "A2"), phone.names)
    }

    @Test
    fun tentTypesChangedOnBothSides_waitForTheUserToo() {
        fun device(width: Float) = Device(camp).apply { vm.savePreset(type("round_4").copy(widthMeters = width)) }
        val laptop = device(4.4f)
        val phone = device(3.6f)
        phone.importSetupFrom(laptop)
        assertEquals(listOf("round_4"), phone.state.pendingImport?.typeIds)
        assertEquals(3.6f, phone.type("round_4").widthMeters)

        phone.vm.camps.resolveImport(replace = false, copySuffix = "(2)")
        assertEquals(3.6f, phone.type("round_4").widthMeters)
        assertTrue(phone.state.presets.any { it.widthMeters == 4.4f && it.userModified })
        val before = phone.state.presets.size to phone.names
        phone.importSetupFrom(laptop)
        assertNull(phone.state.pendingImport)
        assertEquals(before, phone.state.presets.size to phone.names)

        val other = device(3.6f)
        other.importSetupFrom(laptop)
        other.vm.camps.resolveImport(replace = true, copySuffix = "(2)")
        assertEquals(4.4f, other.type("round_4").widthMeters)
        assertEquals(listOf("A"), other.names)
    }

    @Test
    fun aDeletedCamp_comesBackFromItsFile() {
        val device = Device(camp, template)
        device.vm.camps.exportSetup()
        device.vm.camps.delete("a")
        device.importFrom(device)
        assertEquals(
            setOf("a", "v"),
            device.storage.camps.keys
                .toSet(),
        )
    }

    @Test
    fun copiesAndTemplates_stayCampsOfTheirOwn() {
        val device = Device(camp)
        device.vm.camps.duplicate("a", "(copy)")
        device.vm.camps.saveAsTemplate("a", "A")
        val phone = Device()
        phone.importSetupFrom(device)
        assertEquals(device.storage.camps, phone.storage.camps)
        assertEquals(3, phone.storage.camps.size)
    }

    @Test
    fun oldFiles_stillOpen_andOneWithoutAnIdIsAddedOnce() {
        val device = Device(template)
        val old = """{"name":"Altes Lager","parcel":{"widthMeters":30.0,"heightMeters":22.0}}"""
        repeat(2) {
            device.storage.importText = old
            device.vm.camps.importFile()
        }
        assertEquals(listOf("Altes Lager", "V"), device.names)
        assertNotEquals("", device.state.project.id)
        assertEquals("Altes Lager", device.state.project.name)
    }

    @Test
    fun theFileKinds_areToldApart() {
        assertTrue(assertNotNull(readCampFile(CampSetup(emptyList()).toJson())).isSetup)
        assertFalse(assertNotNull(readCampFile(camp.toJson())).isSetup)
        assertNull(readCampFile("[]"))
        assertNull(readCampFile("no json"))
    }
}

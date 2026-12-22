package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.files.AzaharData
import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.files.StorageRoot
import dev.catzeyea.thorbro.android.saves.RomHeaders.DiscHeader
import dev.catzeyea.thorbro.android.saves.RomHeaders.N3dsHeader
import dev.catzeyea.thorbro.android.saves.RomHeaders.Platform
import dev.catzeyea.thorbro.android.ui.Console
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Azahar (3DS) and Dolphin (Wii) saves with their real [Emulators.ALL] specs, on a fake SD card and
 * internal storage in a temporary folder (never on a device). Folder layout as on the Thor:
 * Azahar's user folder is ROMs/n3ds on the SD card, Dolphin keeps its NAND in Android/data.
 */
class AzaharDolphinSavesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val sd get() = File(tmp.root, "sd")
    private val internal get() = File(tmp.root, "internal")
    private val androidData get() = File(internal, "Android/data")
    private val store get() = SaveBackups(File(internal, "ThorBro/SaveBackups"))

    private val azahar get() = Emulators.ALL.single { it.packageName == Emulators.AZAHAR_PACKAGE }
    private val dolphin get() = Emulators.ALL.single { it.packageName == Emulators.DOLPHIN_PACKAGE }

    private val storages get() = listOf(StorageRoot("Internal storage", internal, false), StorageRoot("SD card", sd, true))

    private val zeros = "0".repeat(32)

    /** An Azahar user folder: nand and sdmc. */
    private fun userFolder(dir: File) = dir.apply { File(this, "nand").mkdirs(); File(this, "sdmc").mkdirs() }

    /** A 3DS save in [user]: `sdmc/Nintendo 3DS/<id0>/<id1>/title/00040000/<low>/data/00000001/main`. */
    private fun n3dsSave(user: File, low: String, id0: String = zeros, id1: String = zeros): File {
        val data = File(user, "sdmc/Nintendo 3DS/$id0/$id1/title/00040000/$low/data")
        File(data, "00000001").apply { mkdirs() }.resolve("main").writeText(low)
        File(data, "00000001.metadata").writeText("meta")
        return data
    }

    private fun wiiSave(high: String, low: String): File =
        File(androidData, "${Emulators.DOLPHIN_PACKAGE}/files/Wii/title/$high/$low/data").apply { mkdirs(); resolve("save.bin").writeText(low) }

    private fun places(chosen: File? = null, installed: Set<String> = setOf(Emulators.AZAHAR_PACKAGE)) =
        SavePlaces(storages, Libraries.find(storages), chosen?.let { mapOf(Emulators.AZAHAR_PACKAGE to it) }.orEmpty(), installed)

    /** Fake ROM headers by file name, as [RomHeaderNames] would read them. */
    private val headerNames = RomHeaderNames(
        readN3ds = { mapOf("Pokemon X.3ds" to N3dsHeader("0004000000055D00", "Pokémon X"))[it.name] },
        readDisc = { mapOf("Kirby's Epic Yarn.rvz" to DiscHeader("RK5P01", "Kirby's Epic Yarn", Platform.Wii))[it.name] },
    )

    /** Names as SavesController builds them for the header rules. */
    private fun names(): Map<String, String> {
        val libraries = Libraries.find(storages)
        return listOf(azahar, dolphin).flatMap { emulator ->
            val folders = libraries.flatMap { library -> library.foldersFor(emulator.system).map { File(library.path, it) } }
            headerNames.index(emulator.names, folders).entries.map { it.key to it.value.name }
        }.toMap()
    }

    private fun scan(places: SavePlaces = places()) = SaveFinder(store).find(androidData, names(), places)

    private fun rom(path: String) = File(sd, "ROMs/$path").apply { parentFile!!.mkdirs(); writeText("x") }

    // --- Specs -------------------------------------------------------------------------------------

    @Test
    fun `Azahar and Dolphin are known, on the 3DS and the Wii-GameCube cards, after melonDS`() {
        val labels = Emulators.ALL.map { it.label }
        // AetherSX2 / NetherSX2 (PS2) and Cemu (Wii U) come after them.
        assertEquals(listOf("melonDS", "Azahar", "Dolphin", "AetherSX2 / NetherSX2", "Cemu"), labels.takeLast(5))
        assertEquals(Console.N3ds, Console.forSystem(azahar.system))
        assertEquals(Console.WiiGameCube, Console.forSystem(dolphin.system))
        assertTrue(azahar.askPackageManager)
        assertEquals(UnitRule.FolderPerId(IdRule.N3dsTitleId, inner = "data"), azahar.unit)
        assertEquals(UnitRule.FolderPerId(IdRule.WiiTitleId, inner = "data"), dolphin.unit)
    }

    @Test
    fun `Dolphin and Azahar restore without any note or warning, Peanuts restores with a warning`() {
        for (emulator in listOf(dolphin, azahar)) {
            assertTrue(emulator.canRestore)
            assertNull(emulator.restoreNote)
            assertNull(emulator.restoreWarning)
        }
        val peanuts = Emulators.ALL.single { it.label == "Peanuts" }
        assertTrue(peanuts.canRestore)
        assertNotNull(peanuts.restoreWarning)
    }

    // --- Azahar ------------------------------------------------------------------------------------

    @Test
    fun `Azahar counts as installed only when Android says so`() {
        n3dsSave(userFolder(File(sd, "ROMs/n3ds")), "00055d00")
        assertTrue(scan(places(installed = emptySet())).installed.none { it == azahar })
        assertTrue(azahar in scan().installed)
    }

    @Test
    fun `an Azahar save in the 3DS ROM folder is listed with its 16 digit ID, its data folder and the ROM's name`() {
        val user = userFolder(File(sd, "ROMs/n3ds"))
        val data = n3dsSave(user, "00055d00")
        File(data.parentFile, "content").mkdirs()
        rom("n3ds/Pokemon X.3ds")
        val save = scan().saves.single()
        assertEquals("Azahar", save.emulator.label)
        assertEquals("0004000000055D00", save.titleId)
        assertEquals(data, save.path)
        assertEquals("Pokémon X", save.name)
    }

    @Test
    fun `every id0 and id1 pair is read, other folders in Nintendo 3DS are not`() {
        val user = userFolder(File(sd, "ROMs/n3ds"))
        n3dsSave(user, "00055d00")
        n3dsSave(user, "000ee000", id0 = "1".repeat(32), id1 = "a".repeat(32))
        File(user, "sdmc/Nintendo 3DS/Private/00020400").mkdirs()
        File(user, "sdmc/Nintendo 3DS/$zeros/not-an-id/title/00040000/000d5a00/data").mkdirs()
        assertEquals(setOf("0004000000055D00", "00040000000EE000"), scan().saves.map { it.titleId }.toSet())
    }

    @Test
    fun `the same title in two id pairs is shown once, with a note`() {
        val user = userFolder(File(sd, "ROMs/n3ds"))
        n3dsSave(user, "00055d00")
        n3dsSave(user, "00055d00", id1 = "b".repeat(32))
        val scan = scan()
        assertEquals(1, scan.saves.size)
        assertEquals(1, scan.notes.size)
    }

    @Test
    fun `a user folder of its own inside the 3DS folder and another folder spelling are found`() {
        n3dsSave(userFolder(File(sd, "ROMs/n3ds/azahar")), "00055d00")
        n3dsSave(userFolder(File(internal, "ROMs/3ds")), "000ee000")
        assertEquals(setOf("0004000000055D00", "00040000000EE000"), scan().saves.map { it.titleId }.toSet())
    }

    @Test
    fun `a 3DS folder without nand is no user folder, Azahar's save location counts as not found`() {
        File(sd, "ROMs/n3ds/sdmc").mkdirs()
        n3dsSave(File(sd, "ROMs/n3ds"), "00055d00")
        val scan = scan()
        assertTrue(scan.saves.isEmpty())
        assertTrue(azahar in scan.missing)
        assertTrue(azahar in scan.folderChoice)
    }

    @Test
    fun `the chosen folder is read too, as the user folder or as its sdmc, after the known ones`() {
        n3dsSave(userFolder(File(sd, "ROMs/n3ds")), "00055d00")
        val other = userFolder(File(internal, "Azahar"))
        n3dsSave(other, "000ee000")
        assertEquals(setOf("0004000000055D00", "00040000000EE000"), scan(places(chosen = other)).saves.map { it.titleId }.toSet())
        assertEquals(setOf("0004000000055D00", "00040000000EE000"), scan(places(chosen = File(other, "sdmc"))).saves.map { it.titleId }.toSet())
        val missing = scan(places(chosen = File(internal, "nothing here")))
        assertEquals(listOf("0004000000055D00"), missing.saves.map { it.titleId })
        assertFalse(azahar in missing.missing)
    }

    @Test
    fun `AzaharData finds the 3DS folder itself and user folders directly in it`() {
        val n3ds = userFolder(File(sd, "ROMs/n3ds"))
        val inner = userFolder(File(n3ds, "second"))
        userFolder(File(n3ds, "second/deeper"))
        assertEquals(listOf(n3ds, inner), AzaharData.userFolders(n3ds))
        assertEquals(emptyList<File>(), AzaharData.userFolders(File(sd, "ROMs/missing")))
    }

    @Test
    fun `an Azahar backup and restore work on data only, content stays`() {
        val data = n3dsSave(userFolder(File(sd, "ROMs/n3ds")), "00055d00")
        File(data.parentFile, "content").apply { mkdirs() }.resolve("00000000.app").writeText("game")
        val save = scan().saves.single()
        store.backUp(save, time = 1_000)
        File(data, "00000001/main").writeText("broken")
        store.restore(save, scan().saves.single().backups.single(), time = 2_000)
        assertEquals("00055d00", File(data, "00000001/main").readText())
        assertEquals("game", File(data.parentFile, "content/00000000.app").readText())
        assertEquals(listOf("content", "data"), data.parentFile!!.list()!!.sorted())
    }

    /** The extdata of the 3DS save [data] (`…/<id1>/extdata/00000000/<id>`), with one file. */
    private fun extdata(data: File, id: String, text: String = "photos"): File =
        File(data.parentFile!!.parentFile!!.parentFile!!.parentFile!!, "extdata/00000000/$id")
            .apply { mkdirs(); resolve("00000001").writeText(text) }

    @Test
    fun `the extdata folder of a 3DS save is its unique ID below extdata`() {
        val data = n3dsSave(userFolder(File(sd, "ROMs/n3ds")), "00055d00")
        val save = scan().saves.single()
        assertEquals(File(data, "../../../../extdata/00000000/0000055d").normalize(), save.extdata)
        assertNull(IdRule.N3dsTitleId.extdataFolder(File(tmp.root, "data")))
    }

    @Test
    fun `a 3DS backup holds the extdata, a restore puts it back`() {
        val data = n3dsSave(userFolder(File(sd, "ROMs/n3ds")), "00055d00")
        val ext = extdata(data, "0000055d")
        val save = scan().saves.single()
        val dir = store.backUp(save, time = 1_000)
        assertEquals("photos", File(dir, "extdata/00000001").readText())
        assertTrue(File(dir, SaveBackups.META).readText().contains("extdataSource"))
        File(ext, "00000001").writeText("broken")
        File(data, "00000001/main").writeText("broken")
        store.restore(save, scan().saves.single().backups.single { it.time == 1_000L }, time = 2_000)
        assertEquals("photos", File(ext, "00000001").readText())
        assertEquals("00055d00", File(data, "00000001/main").readText())
        assertEquals(listOf("0000055d"), ext.parentFile!!.list()!!.toList())
        // The copy before the restore has the broken extdata.
        val before = scan().saves.single().backups.single { it.note == "before restore" }
        assertEquals("broken", File(before.extdataDir, "00000001").readText())
    }

    @Test
    fun `a 3DS restore makes missing extdata, a backup without extdata leaves the current one`() {
        val data = n3dsSave(userFolder(File(sd, "ROMs/n3ds")), "00055d00")
        val ext = extdata(data, "0000055d")
        store.backUp(scan().saves.single(), time = 1_000)
        ext.deleteRecursively()
        store.restore(scan().saves.single(), scan().saves.single().backups.single(), time = 2_000)
        assertEquals("photos", File(ext, "00000001").readText())

        val other = n3dsSave(userFolder(File(sd, "ROMs/n3ds")), "000ee000")
        val otherSave = scan().saves.single { it.titleId == "00040000000EE000" }
        store.backUp(otherSave, time = 3_000)
        assertFalse(scan().saves.single { it.titleId == "00040000000EE000" }.backups.single().extdataDir.exists())
        val otherExt = extdata(other, "00000ee0", "new")
        store.restore(otherSave, scan().saves.single { it.titleId == "00040000000EE000" }.backups.single { it.time == 3_000L }, time = 4_000)
        assertEquals("new", File(otherExt, "00000001").readText())
    }

    // --- Dolphin -----------------------------------------------------------------------------------

    @Test
    fun `Dolphin Wii saves below 00010000 and 00010001 are listed, named by ROM, banner or game ID`() {
        wiiSave("00010000", "524b3550")
        wiiSave("00010000", "53374450")
        File(wiiSave("00010001", "57414545"), "banner.bin").writeBytes(
            ByteArray(0x100).also { bytes ->
                "WIBN".toByteArray(Charsets.ISO_8859_1).copyInto(bytes)
                "Some WiiWare Game".toByteArray(Charsets.UTF_16BE).copyInto(bytes, 0x20)
            },
        )
        File(androidData, "${Emulators.DOLPHIN_PACKAGE}/files/Wii/title/00000001/00000002/data").mkdirs()
        rom("wii/Kirby's Epic Yarn.rvz")
        val saves = scan(places(installed = emptySet())).saves.filter { it.emulator == dolphin }.associateBy { it.titleId }
        assertEquals(setOf("00010000524B3550", "0001000053374450", "0001000157414545"), saves.keys)
        assertEquals("Kirby's Epic Yarn", saves.getValue("00010000524B3550").name)
        assertEquals("S7DP", saves.getValue("0001000053374450").name)
        assertEquals("Some WiiWare Game", saves.getValue("0001000157414545").name)
    }

    @Test
    fun `Dolphin counts as installed by its Android data folder and has no folder choice`() {
        File(androidData, "${Emulators.DOLPHIN_PACKAGE}/files").mkdirs()
        val scan = scan(places(installed = emptySet()))
        assertTrue(dolphin in scan.installed)
        assertFalse(dolphin in scan.folderChoice)
        assertFalse(dolphin in scan.missing)
    }

    @Test
    fun `a Dolphin restore is not blocked`() {
        val data = wiiSave("00010000", "524b3550")
        val save = scan(places(installed = emptySet())).saves.single()
        store.backUp(save, time = 1_000)
        File(data, "save.bin").writeText("broken")
        store.restore(save, scan(places(installed = emptySet())).saves.single().backups.single(), time = 2_000)
        assertEquals("524b3550", File(data, "save.bin").readText())
    }
}

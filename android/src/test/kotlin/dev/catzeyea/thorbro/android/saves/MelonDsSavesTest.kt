package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.art.ArtIndex
import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.files.StorageRoot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** melonDS saves on a fake SD card and internal storage in a temporary folder (never on a device). */
class MelonDsSavesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val sd get() = File(tmp.root, "sd")
    private val internal get() = File(tmp.root, "internal")
    private val androidData get() = File(internal, "Android/data")
    private val store get() = SaveBackups(File(internal, "ThorBro/SaveBackups"))

    private val melonDs get() = Emulators.ALL.single { it.packageName == Emulators.MELONDS_PACKAGE }

    /** Internal storage first, as Storages.list gives them. */
    private val storages get() = listOf(StorageRoot("Internal storage", internal, false), StorageRoot("SD card", sd, true))

    /** As on the Thor (ROMs/nds/systeminfo.txt, shortened). */
    private val systemInfo = "System name:\nnds\n\nFull system name:\nNintendo DS\n\nSupported file extensions:\n.app .APP .bin .BIN .nds .NDS .7z .7Z .zip .ZIP\n"

    /** As on the Thor. */
    private val zelda = "Legend of Zelda_ The - Phantom Hourglass (Europe) (En_Fr_De_Es_It)"

    private fun nds(storage: File) = File(storage, "ROMs/nds").apply { mkdirs(); resolve("systeminfo.txt").writeText(systemInfo) }

    private fun file(dir: File, name: String, content: String = "x") = File(dir, name).apply { parentFile!!.mkdirs(); writeText(content) }

    private fun places(chosen: File? = null, installed: Set<String> = setOf(Emulators.MELONDS_PACKAGE)) =
        SavePlaces(storages, Libraries.find(storages), chosen?.let { mapOf(Emulators.MELONDS_PACKAGE to it) }.orEmpty(), installed)

    private fun scan(places: SavePlaces = places()) = SaveFinder(store).find(androidData, emptyMap(), places)

    private fun find(places: SavePlaces = places()) = scan(places).saves

    // --- Saves and names -------------------------------------------------------------------------

    @Test
    fun `X zip next to X sav gives a melonDS save named X`() {
        val dir = nds(sd)
        file(dir, "X.zip")
        val sav = file(dir, "X.sav", "save")
        val save = find().single()
        assertEquals("melonDS", save.emulator.label)
        assertEquals("X", save.titleId)
        assertEquals("X", save.name)
        assertEquals(sav, save.path)
        assertEquals("X.zip", save.rom)
    }

    @Test
    fun `the name is the ROM name before the first bracket`() {
        val dir = nds(sd)
        file(dir, "$zelda.zip")
        file(dir, "$zelda.sav")
        val save = find().single()
        assertEquals("Legend of Zelda_ The - Phantom Hourglass", save.name)
        assertEquals(zelda, save.titleId)
    }

    @Test
    fun `a sav without a ROM is listed with its file name without sav, like its ID`() {
        val dir = nds(sd)
        file(dir, "Lonely (Japan).sav")
        file(dir, "Other (Japan).zip")
        File(dir, "Lonely (Japan).zip").mkdirs() // a folder, not a ROM file
        val save = find().single()
        assertEquals("Lonely (Japan)", save.name)
        assertEquals("Lonely (Japan)", save.titleId)
        assertNull(save.rom)
    }

    @Test
    fun `only files ending in sav are melonDS saves`() {
        val dir = nds(sd)
        file(dir, "X.sav")
        file(dir, "X.zip")
        file(dir, "Y.sav.thorbro-old")
        file(dir, "Y.sav.thorbro-new")
        file(dir, "notes.txt")
        File(dir, "Z.sav").mkdirs()
        assertEquals(listOf("X"), find().map { it.titleId })
    }

    @Test
    fun `the melonDS ID keeps the case of the file name, also in backup json`() {
        file(nds(sd), "mixedCase Game (Europe).sav")
        val save = find().single()
        assertEquals("mixedCase Game (Europe)", save.titleId)
        val dir = store.backUp(save, time = 1_000)
        assertTrue(File(dir, "backup.json").readText().contains("\"titleId\":\"mixedCase Game (Europe)\""))
        assertEquals(listOf(1_000L), find().single().backups.map { it.time })
    }

    @Test
    fun `melonDS covers come from the nds art of the ROM next to the save`() {
        val dir = nds(sd)
        file(dir, "Game (Europe).zip")
        file(dir, "Game (Europe).sav")
        val consoles = File(tmp.root, ArtIndex.CONSOLES)
        val icon = File(consoles, "nds/Game (Europe)/icon.png")
        val art = ArtIndex.fromIcons(listOf(consoles to icon))
        val save = find().single()
        assertEquals(icon, art.find(listOf(save.emulator.system), save.rom, save.titleId))
    }

    // --- Back up and restore ---------------------------------------------------------------------

    @Test
    fun `a melonDS save in the nds folder is backed up and restored in place`() {
        val dir = nds(sd)
        val rom = file(dir, "Game (Europe).zip", "rom")
        val sav = file(dir, "Game (Europe).sav", "old save")

        val backup = store.backUp(find().single(), time = 1_000)
        assertEquals("Game", backup.parentFile!!.name)
        assertEquals(listOf("Game (Europe).sav"), File(backup, "save").list()!!.toList())
        assertEquals("old save", File(backup, "save/Game (Europe).sav").readText())

        sav.writeText("broken")
        val save = find().single()
        store.restore(save, save.backups.single(), time = 2_000)

        assertEquals("old save", sav.readText())
        assertEquals("rom", rom.readText())
        assertEquals(listOf("Game (Europe).sav", "Game (Europe).zip", "systeminfo.txt"), dir.list()!!.sorted()) // nothing of ours is left
        val backups = find().single().backups
        assertEquals(listOf(2_000L, 1_000L), backups.map { it.time })
        assertEquals("before restore", backups.first().note)
        assertEquals("broken", File(backups.first().saveDir, "Game (Europe).sav").readText())
    }

    @Test
    fun `a melonDS save that is gone is neither backed up nor restored`() {
        val dir = nds(sd)
        file(dir, "Game (Europe).zip")
        val sav = file(dir, "Game (Europe).sav", "save")
        val save = find().single()
        store.backUp(save, time = 1_000)
        val backup = find().single().backups.single()
        sav.delete()

        assertTrue(runCatching { store.backUp(save, time = 2_000) }.isFailure)
        assertTrue(runCatching { store.restore(save, backup, time = 3_000) }.isFailure)
        assertFalse(sav.exists())
        assertEquals(listOf("Game (Europe).zip", "systeminfo.txt"), dir.list()!!.sorted())
        assertEquals(listOf(1_000L), store.backupIndex().values.single().map { it.time })
    }

    // --- Where melonDS saves are looked for -----------------------------------------------------

    @Test
    fun `save folders - nds on the SD card before internal storage, then the fixed folder, then the chosen one`() {
        val sdNds = nds(sd)
        val internalNds = nds(internal)
        repeat(5) { file(File(internal, "ROMs/switch"), "Game $it.nsp") } // internal has more games, so Libraries.find puts it first
        val fixed = File(androidData, "me.magnum.melonds/files/saves").apply { mkdirs() }
        val chosen = File(internal, "DS saves").apply { mkdirs() }
        assertEquals("Internal storage", Libraries.find(storages).first().label)
        assertEquals(listOf(sdNds, internalNds, fixed, chosen), SaveFinder(store).roots(melonDs, androidData, places(chosen)))
    }

    @Test
    fun `saves on the SD card, internal storage, the fixed folder and the chosen folder are all listed`() {
        val a = file(nds(sd), "A.sav")
        val b = file(nds(internal), "B.sav")
        val d = file(File(androidData, "me.magnum.melonds/files/saves"), "D.sav")
        val chosen = File(internal, "DS saves")
        val c = file(chosen, "C.sav")
        assertEquals(listOf(a, b, c, d), find(places(chosen)).map { it.path })
    }

    @Test
    fun `a chosen folder that is also a library folder counts once`() {
        val dir = nds(sd)
        file(dir, "X.sav")
        assertEquals(listOf(dir), SaveFinder(store).roots(melonDs, androidData, places(File(sd, "ROMs/../ROMs/nds"))))
        assertEquals(listOf("X"), find(places(dir)).map { it.titleId })
    }

    @Test
    fun `a save with the same name on the SD card and internal storage is listed once, the SD one, with a note`() {
        file(nds(sd), "X.sav", "sd")
        file(nds(internal), "X.sav", "internal")
        val scan = scan()
        assertEquals("sd", scan.saves.single().path.readText())
        assertEquals(1, scan.notes.size)
        assertTrue(scan.notes.single().contains("X.sav"))
    }

    @Test
    fun `without any save folder melonDS is reported as not found, a chosen folder fixes that`() {
        file(File(internal, "ROMs/switch"), "Game.nsp")
        File(androidData, "me.magnum.melonds/cache").mkdirs() // installed, no files/saves
        val missing = scan()
        assertEquals(listOf(melonDs), missing.missing)
        assertTrue(missing.saves.isEmpty())

        assertEquals(listOf(melonDs), scan(places(File(internal, "gone"))).missing) // a chosen folder that isn't there

        val chosen = File(internal, "DS saves")
        file(chosen, "Game.sav")
        val found = scan(places(chosen))
        assertTrue(found.missing.isEmpty())
        assertEquals(listOf("Game"), found.saves.map { it.name })
    }

    @Test
    fun `melonDS can always get another save folder, found or not, Switch and Vita3K never`() {
        File(androidData, "dev.eden.eden_emulator/files").mkdirs()
        File(androidData, "org.vita3k.emulator/files").mkdirs()
        assertEquals(listOf(melonDs), scan().folderChoice) // nothing found
        val dir = nds(sd)
        assertEquals(listOf(melonDs), scan().folderChoice) // found, no saves
        file(dir, "X.sav")
        val found = scan()
        assertEquals(listOf(melonDs), found.folderChoice) // found, with saves
        assertTrue(found.missing.isEmpty())
        assertTrue(scan(places(installed = emptySet())).folderChoice.isEmpty()) // melonDS not installed
    }

    // --- Installed --------------------------------------------------------------------------------

    @Test
    fun `melonDS counts as installed when Android knows it, even without its Android data folder`() {
        file(nds(sd), "X.sav")
        assertFalse(File(androidData, Emulators.MELONDS_PACKAGE).exists())
        val notInstalled = scan(places(installed = emptySet()))
        assertTrue(notInstalled.saves.isEmpty())
        assertTrue(notInstalled.missing.isEmpty())
        assertEquals(listOf("X"), find(places(installed = setOf(Emulators.MELONDS_PACKAGE))).map { it.titleId })
    }

    @Test
    fun `only melonDS and Azahar ask the package manager, the other emulators still need their Android data folder`() {
        assertEquals(listOf(Emulators.MELONDS_PACKAGE, Emulators.AZAHAR_PACKAGE), Emulators.ALL.filter { it.askPackageManager }.map { it.packageName })
        val everything = Emulators.ALL.map { it.packageName }.toSet()
        val scan = scan(places(installed = everything))
        assertTrue(scan.saves.isEmpty())
        // Only melonDS and Azahar are installed by package (no save location here); nothing else shows up.
        assertEquals(listOf(Emulators.MELONDS_PACKAGE, Emulators.AZAHAR_PACKAGE), scan.missing.map { it.packageName })
    }
}

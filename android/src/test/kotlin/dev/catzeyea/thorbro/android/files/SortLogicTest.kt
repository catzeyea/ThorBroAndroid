package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Sorting fixes: mods and patches get their own group, .pnach / .sbi / .nfs / .cia stay unclear
 * with their own reason, .mds / .mdf belong to PS1, and a CSO is not taken for PSP by its header.
 */
class SortLogicTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val later = System.currentTimeMillis() + 10 * ScanPlanner.RECENT_MILLIS
    private fun plan(dl: File, lib: GameLibrary?) = ScanPlanner.plan(dl, lib, later, stillGrowing = { _, _, _ -> false })
    private fun ScanResult.item(name: String) = items.single { it.file.name == name }
    private val dl get() = File(tmp.root, "Download")

    /** A library whose system folders have no systeminfo.txt (matched by name via KnownSystems). */
    private fun libByName(vararg folders: String): GameLibrary {
        val roms = File(tmp.root, "lib/ROMs")
        folders.forEach { TestFiles.file(File(roms, it), "Some game.bin") }
        return Libraries.read(roms, "SD card")!!
    }

    /** A system folder with an ES-DE systeminfo.txt that lists [exts]. */
    private fun libWithInfo(folder: String, exts: String): GameLibrary {
        val roms = File(tmp.root, "info/ROMs")
        TestFiles.file(File(roms, folder), "systeminfo.txt", "Full system name:\n$folder\n\nSupported file extensions:\n$exts\n".toByteArray())
        return Libraries.read(roms, "SD card")!!
    }

    @Test
    fun `mods and patches get their own group and are never moved`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val names = listOf("main.pchtxt", "hack.ips", "hack.bps", "hack.ups", "fix.ppf", "botw-cheats.pchtxt")
        names.forEach { TestFiles.file(dl, it) }
        val result = plan(dl, lib)
        names.forEach { name ->
            val item = result.item(name)
            assertEquals(name, ScanGroup.Mods, item.group)
            assertNull(name, item.target)
            assertFalse(name, item.onByDefault)
            assertTrue(name, item.reason.startsWith("Mod or patch"))
        }
        assertTrue(result.toMove.isEmpty())
    }

    @Test
    fun `pnach, sbi and nfs stay unclear with their own reason`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        listOf("SCES-50916_6A8F18B9.pnach", "Spyro3.sbi", "hif_000000.nfs").forEach { TestFiles.file(dl, it) }
        val result = plan(dl, lib)
        assertEquals("Cheats or patches for PCSX2", result.item("SCES-50916_6A8F18B9.pnach").reason)
        assertTrue(result.item("Spyro3.sbi").reason.startsWith("LibCrypt data (.sbi)"))
        assertTrue(result.item("hif_000000.nfs").reason.startsWith("Wii U eShop image (.nfs)"))
        result.items.forEach {
            assertEquals(it.file.name, ScanGroup.Review, it.group)
            assertNull(it.target)
        }
    }

    @Test
    fun `nfs stays unclear even if a wii folder lists it`() {
        TestFiles.file(dl, "hif_000000.nfs")
        val item = plan(dl, libWithInfo("wii", ".nfs .wbfs")).item("hif_000000.nfs")
        assertEquals(ScanGroup.Review, item.group)
        assertNull(item.target)
    }

    @Test
    fun `cia is never sorted as a game`() {
        TestFiles.file(dl, "Game.cia")
        TestFiles.zip(dl, "Game Update.zip", mapOf("Game Update.cia" to 100))
        // n3ds folder without systeminfo.txt: the built-in list used to say .cia.
        val byName = libByName("n3ds")
        assertNull(Classifier.classify(File(dl, "Game.cia"), byName).system)
        assertNull(Classifier.classify(File(dl, "Game Update.zip"), byName).system)
        // Even if an ES-DE folder lists .cia.
        val listed = libWithInfo("n3ds", ".3ds .cci .cia .zip")
        val guess = Classifier.classify(File(dl, "Game.cia"), listed)
        assertNull(guess.system)
        assertTrue(guess.reason.startsWith("3DS install file (.cia)"))
        val item = plan(dl, listed).item("Game.cia")
        assertEquals(ScanGroup.Review, item.group)
        assertNull(item.target)
    }

    @Test
    fun `mds and mdf belong to PS1 in folders without systeminfo`() {
        val lib = libByName("psx")
        for (name in listOf("Game.mds", "Game.mdf")) {
            val guess = Classifier.classify(TestFiles.file(dl, name), lib)
            assertEquals(name, "psx", guess.system)
            assertTrue(name, guess.sure)
        }
    }

    @Test
    fun `a cso is decided by its extension, unsure between ps2 and psp`() {
        val ciso = ByteArray(0x200).also { "CISO".toByteArray().copyInto(it) }
        assertNull(Classifier.sniffConsoleHeader(ciso))
        val lib = libByName("ps2", "psp")
        TestFiles.file(dl, "Game.cso", ciso)
        val guess = Classifier.classify(File(dl, "Game.cso"), lib)
        assertFalse(guess.sure)
        assertEquals(setOf("ps2", "psp"), guess.candidates.toSet())
        val item = plan(dl, lib).item("Game.cso")
        assertFalse(item.onByDefault)
    }
}

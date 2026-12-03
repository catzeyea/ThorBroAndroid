package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.saves.RomHeaders.DiscHeader
import dev.catzeyea.thorbro.android.saves.RomHeaders.N3dsHeader
import dev.catzeyea.thorbro.android.saves.RomHeaders.Platform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Names and ROMs for 3DS and Wii saves from ROM headers, on fake folders in a temporary folder
 * (never on a device). The header readers are fakes that answer by file name and count their reads;
 * the emulators are test specs (the real Azahar and Dolphin entries come in a later step).
 */
class RomHeaderNamesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val roms get() = File(tmp.root, "ROMs")
    private val androidData get() = File(tmp.root, "Android/data")
    private val store get() = SaveBackups(File(tmp.root, "ThorBro/SaveBackups"))

    /** Fake headers by file name; every read is recorded. */
    private val n3dsHeaders = mutableMapOf<String, N3dsHeader>()
    private val discHeaders = mutableMapOf<String, DiscHeader>()
    private val reads = mutableListOf<String>()
    private val failing = mutableSetOf<String>()

    private fun fakeRead(file: File) {
        reads += file.name
        if (file.name in failing) throw IllegalStateException("broken ${file.name}")
    }

    private val names = RomHeaderNames(
        readN3ds = { fakeRead(it); n3dsHeaders[it.name] },
        readDisc = { fakeRead(it); discHeaders[it.name] },
    )

    private fun rom(path: String, content: String = "x") = File(roms, path).apply { parentFile!!.mkdirs(); writeText(content) }

    private fun folders(system: String): List<File> {
        val library = Libraries.read(roms, "SD card") ?: return emptyList()
        return library.foldersFor(system).map { File(library.path, it) }
    }

    // --- 3DS ------------------------------------------------------------------------------------

    @Test
    fun `a 3DS ROM is matched by the title ID in its header, the name comes from its SMDH`() {
        rom("n3ds/Pokemon X.3ds")
        n3dsHeaders["Pokemon X.3ds"] = N3dsHeader("0004000000055D00", "Pokémon X")
        val index = names.index(NameRule.N3dsRomHeader, folders("n3ds"))
        assertEquals(mapOf("0004000000055D00" to RomMatch("Pokemon X.3ds", "Pokémon X")), index)
    }

    @Test
    fun `a 3DS ROM without a readable name is named after its file, without the bracketed parts`() {
        rom("n3ds/Mario & Luigi - Dream Team (USA) (En,Fr,Es).3ds")
        n3dsHeaders["Mario & Luigi - Dream Team (USA) (En,Fr,Es).3ds"] = N3dsHeader("00040000000D5A00", "")
        val match = names.index(NameRule.N3dsRomHeader, folders("n3ds")).getValue("00040000000D5A00")
        assertEquals("Mario & Luigi - Dream Team", match.name)
    }

    @Test
    fun `ROMs one folder deep are found with their path, deeper ones and other extensions are not read`() {
        rom("n3ds/Super Smash Bros (Europe)/Super Smash Bros (Europe).3ds")
        rom("n3ds/Super Smash Bros (Europe)/Super Smash Bros (Europe).m3u")
        rom("n3ds/Ninjago (USA).cci")
        rom("n3ds/Ninjago (USA).7z")
        rom("n3ds/Some Game.cia")
        rom("n3ds/systeminfo.txt")
        rom("n3ds/sdmc/Nintendo 3DS/deep.3ds")
        n3dsHeaders["Super Smash Bros (Europe).3ds"] = N3dsHeader("00040000000EE000", "Super Smash Bros. for Nintendo 3DS")
        n3dsHeaders["Ninjago (USA).cci"] = N3dsHeader("000400000014EB00", "LEGO Ninjago")
        val index = names.index(NameRule.N3dsRomHeader, folders("n3ds"))
        assertEquals("Super Smash Bros (Europe)/Super Smash Bros (Europe).3ds", index.getValue("00040000000EE000").rom)
        assertEquals("Ninjago (USA).cci", index.getValue("000400000014EB00").rom)
        assertEquals(listOf("Ninjago (USA).cci", "Super Smash Bros (Europe).3ds"), reads.sorted())
    }

    @Test
    fun `the 3DS ROMs of every folder spelling are read, also a 3ds folder with its own systeminfo`() {
        rom("n3ds/A.3ds")
        rom("3ds/B.3ds")
        rom("3ds/systeminfo.txt", "Full system name\nNintendo 3DS\nSupported file extensions\n.3ds .cci\n")
        rom("nds/C.3ds") // another system: not read
        n3dsHeaders["A.3ds"] = N3dsHeader("0004000000000100", "A")
        n3dsHeaders["B.3ds"] = N3dsHeader("0004000000000200", "B")
        assertEquals(listOf("n3ds", "3ds"), Libraries.read(roms, "SD card")!!.foldersFor("n3ds"))
        assertEquals(setOf("0004000000000100", "0004000000000200"), names.index(NameRule.N3dsRomHeader, folders("n3ds")).keys)
        assertEquals(listOf("A.3ds", "B.3ds"), reads.sorted())
    }

    @Test
    fun `when two ROMs have the same ID, the first one wins`() {
        rom("n3ds/Pokemon X (Europe).3ds")
        rom("n3ds/Pokemon X (USA).3ds")
        n3dsHeaders["Pokemon X (Europe).3ds"] = N3dsHeader("0004000000055D00", "Pokémon X")
        n3dsHeaders["Pokemon X (USA).3ds"] = N3dsHeader("0004000000055D00", "Pokémon X")
        assertEquals("Pokemon X (Europe).3ds", names.index(NameRule.N3dsRomHeader, folders("n3ds")).getValue("0004000000055D00").rom)
    }

    // --- Wii and GameCube --------------------------------------------------------------------------

    @Test
    fun `a Wii disc is matched by its game ID as hex below 00010000, a GameCube disc by the 8 digit hex`() {
        rom("wii/Kirby's Epic Yarn.rvz")
        rom("wii/Angry Birds Star Wars (axekin.com).wbfs")
        rom("wii/Melee.iso")
        rom("wii/Wind Waker.wia")
        discHeaders["Kirby's Epic Yarn.rvz"] = DiscHeader("RK5P01", "Kirby's Epic Yarn", Platform.Wii)
        discHeaders["Angry Birds Star Wars (axekin.com).wbfs"] = DiscHeader("S7DP52", "Angry Birds Star Wars", Platform.Wii)
        discHeaders["Melee.iso"] = DiscHeader("GALE01", "Super Smash Bros Melee", Platform.GameCube)
        val index = names.index(NameRule.DiscRomHeader, folders("wii"))
        assertEquals(RomMatch("Kirby's Epic Yarn.rvz", "Kirby's Epic Yarn"), index["00010000524B3550"])
        assertEquals(RomMatch("Angry Birds Star Wars (axekin.com).wbfs", "Angry Birds Star Wars"), index["0001000053374450"])
        assertEquals(RomMatch("Melee.iso", "Super Smash Bros Melee"), index["47414C45"])
        assertEquals(3, index.size)
        assertEquals(4, reads.size)
    }

    @Test
    fun `a disc with an empty title is named after its file`() {
        rom("gamecube/Some Game (Europe).iso")
        discHeaders["Some Game (Europe).iso"] = DiscHeader("GSGP01", "", Platform.GameCube)
        assertEquals("Some Game", names.index(NameRule.DiscRomHeader, folders("gc")).getValue("47534750").name)
    }

    // --- Cache and errors ------------------------------------------------------------------------

    @Test
    fun `each ROM header is read once, again only when the file's size or time changed`() {
        val kirby = rom("wii/Kirby.rvz", "v1")
        rom("wii/Birds.rvz")
        discHeaders["Kirby.rvz"] = DiscHeader("RK5P01", "Kirby's Epic Yarn", Platform.Wii)
        names.index(NameRule.DiscRomHeader, folders("wii"))
        names.index(NameRule.DiscRomHeader, folders("wii"))
        assertEquals(listOf("Birds.rvz", "Kirby.rvz"), reads.sorted())
        kirby.writeText("version 2")
        assertEquals("Kirby's Epic Yarn", names.index(NameRule.DiscRomHeader, folders("wii")).getValue("00010000524B3550").name)
        assertEquals(listOf("Birds.rvz", "Kirby.rvz", "Kirby.rvz"), reads.sorted())
    }

    @Test
    fun `a ROM whose header can't be read is left out, the others are still found`() {
        rom("n3ds/Broken.3ds")
        rom("n3ds/Unknown.3ds")
        rom("n3ds/Pokemon X.3ds")
        failing += "Broken.3ds"
        n3dsHeaders["Pokemon X.3ds"] = N3dsHeader("0004000000055D00", "Pokémon X")
        assertEquals(setOf("0004000000055D00"), names.index(NameRule.N3dsRomHeader, folders("n3ds")).keys)
    }

    @Test
    fun `rules that don't read headers, and missing folders, give nothing and read nothing`() {
        rom("n3ds/Pokemon X.3ds")
        assertEquals(emptyMap<String, RomMatch>(), names.index(NameRule.SwitchTitleIdInRomName, folders("n3ds")))
        assertEquals(emptyMap<String, RomMatch>(), names.index(NameRule.N3dsRomHeader, listOf(File(roms, "missing"))))
        assertTrue(reads.isEmpty())
    }

    // --- Through the finder ----------------------------------------------------------------------

    private val n3ds = EmulatorSpec(
        "test.n3ds", "3DS test", "n3ds",
        RootRule.AppData("sdmc/title"), UnitRule.FolderPerId(IdRule.N3dsTitleId, inner = "data"), NameRule.N3dsRomHeader,
    )
    private val wii = EmulatorSpec(
        "test.wii", "Wii test", "wii",
        RootRule.AppData("files/Wii/title"), UnitRule.FolderPerId(IdRule.WiiTitleId, inner = "data"), NameRule.DiscRomHeader,
    )

    private fun saveData(emulator: EmulatorSpec, high: String, low: String) =
        File(androidData, "${emulator.packageName}/${(emulator.root as RootRule.AppData).path}/$high/$low/data").apply { mkdirs() }

    /** A Wii save banner: magic WIBN, the name at 0x20 in UTF-16BE. */
    private fun banner(data: File, name: String) = File(data, "banner.bin").writeBytes(
        ByteArray(0x100).also { bytes ->
            "WIBN".toByteArray(Charsets.ISO_8859_1).copyInto(bytes)
            name.toByteArray(Charsets.UTF_16BE).copyInto(bytes, 0x20)
        },
    )

    /** Names as SavesController builds them for the header rules: from [RomHeaderNames.index]. */
    private fun find(emulator: EmulatorSpec): Map<String, SaveEntry> {
        val byId = names.index(emulator.names, folders(emulator.system))
        return SaveFinder(store, listOf(emulator)).find(androidData, byId.mapValues { it.value.name }).saves.associateBy { it.titleId }
    }

    @Test
    fun `3DS saves get the name of their ROM, without a ROM their ID`() {
        saveData(n3ds, "00040000", "00055d00")
        saveData(n3ds, "00040000", "000ee000")
        rom("n3ds/Pokemon X.3ds")
        n3dsHeaders["Pokemon X.3ds"] = N3dsHeader("0004000000055D00", "Pokémon X")
        val saves = find(n3ds)
        assertEquals("Pokémon X", saves.getValue("0004000000055D00").name)
        assertEquals("00040000000EE000", saves.getValue("00040000000EE000").name)
    }

    @Test
    fun `Wii saves get the ROM's title, without a ROM the banner's name, without both the game ID`() {
        banner(saveData(wii, "00010000", "524b3550"), "Banner name, not used")
        banner(saveData(wii, "00010001", "57414545"), "Some WiiWare Game")
        saveData(wii, "00010000", "53374450")
        rom("wii/Kirby.rvz")
        discHeaders["Kirby.rvz"] = DiscHeader("RK5P01", "Kirby's Epic Yarn", Platform.Wii)
        val saves = find(wii)
        assertEquals("Kirby's Epic Yarn", saves.getValue("00010000524B3550").name)
        assertEquals("Some WiiWare Game", saves.getValue("0001000157414545").name)
        assertEquals("S7DP", saves.getValue("0001000053374450").name)
    }

    @Test
    fun `a Wii save whose banner is broken shows its game ID and the scan goes on`() {
        File(saveData(wii, "00010000", "524b3550"), "banner.bin").writeText("not a banner")
        File(saveData(wii, "00010000", "53374450"), "banner.bin").mkdirs() // a folder, not a file
        val saves = find(wii)
        assertEquals("RK5P", saves.getValue("00010000524B3550").name)
        assertEquals("S7DP", saves.getValue("0001000053374450").name)
    }
}

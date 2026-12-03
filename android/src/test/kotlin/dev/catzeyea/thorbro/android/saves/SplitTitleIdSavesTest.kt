package dev.catzeyea.thorbro.android.saves

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Saves kept as `<high>/<low>/data` (Azahar's 3DS and Dolphin's Wii layout) on fake folders in a
 * temporary folder (never on a device). The emulators here are test specs: the real Azahar and
 * Dolphin entries come in a later step.
 */
class SplitTitleIdSavesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val androidData get() = File(tmp.root, "Android/data")
    private val store get() = SaveBackups(File(tmp.root, "ThorBro/SaveBackups"))

    // Names are looked up by ID ([NameRule] other than RomNextToSave); which one does not matter here.
    private val n3ds = EmulatorSpec(
        "test.n3ds", "3DS test", "n3ds",
        RootRule.AppData("sdmc/title"), UnitRule.FolderPerId(IdRule.N3dsTitleId, inner = "data"), NameRule.SwitchTitleIdInRomName,
    )
    private val wii = EmulatorSpec(
        "test.wii", "Wii test", "wii",
        RootRule.AppData("files/Wii/title"), UnitRule.FolderPerId(IdRule.WiiTitleId, inner = "data"), NameRule.SwitchTitleIdInRomName,
    )

    private fun title(emulator: EmulatorSpec, high: String, low: String) =
        File(androidData, "${emulator.packageName}/${(emulator.root as RootRule.AppData).path}/$high/$low").apply { mkdirs() }

    /** A 3DS save as Azahar writes it: `data/00000001/<files>` and `data/00000001.metadata`. */
    private fun n3dsSave(low: String, content: String = low): File {
        val data = File(title(n3ds, "00040000", low), "data")
        File(data, "00000001").apply { mkdirs() }.resolve("main").writeText(content)
        File(data, "00000001.metadata").writeText("meta")
        return data
    }

    private fun wiiSave(high: String, low: String, content: String = low): File =
        File(title(wii, high, low), "data").apply { mkdirs() }.also { it.resolve("save.bin").writeText(content) }

    private fun find(emulator: EmulatorSpec, names: Map<String, String> = emptyMap()) =
        SaveFinder(store, listOf(emulator)).find(androidData, names).saves

    // --- 3DS ------------------------------------------------------------------------------------

    @Test
    fun `3DS saves are the data folders below 00040000, the ID is the 16 digit title ID in upper case`() {
        val pokemon = n3dsSave("00055d00")
        val smash = n3dsSave("000ee000")
        val saves = find(n3ds).sortedBy { it.titleId }
        assertEquals(listOf("0004000000055D00", "00040000000EE000"), saves.map { it.titleId })
        assertEquals(listOf(pokemon, smash), saves.map { it.path })
    }

    @Test
    fun `a 3DS title folder without data, with a name that is not 8 hex digits, or below another high folder is skipped`() {
        n3dsSave("00055d00")
        File(title(n3ds, "00040000", "0014eb00"), "content").mkdirs() // installed, never played: no data
        File(title(n3ds, "00040000", "000d5a00"), "data").apply { parentFile!!.mkdirs() }.writeText("a file, not a folder")
        File(title(n3ds, "00040000", "0005xd00"), "data").mkdirs()
        File(title(n3ds, "00040000", "00055d000"), "data").mkdirs()
        File(title(n3ds, "0004000e", "00055d00"), "data").mkdirs() // an update, has no save
        File(title(n3ds, "00040000", "").parentFile, "notes.txt").writeText("x")
        assertEquals(listOf("0004000000055D00"), find(n3ds).map { it.titleId })
    }

    @Test
    fun `a 3DS save gets its name by the 16 digit title ID, without a name it shows that ID`() {
        n3dsSave("00055d00")
        n3dsSave("000ee000")
        val saves = find(n3ds, mapOf("0004000000055D00" to "Pokemon X")).associateBy { it.titleId }
        assertEquals("Pokemon X", saves.getValue("0004000000055D00").name)
        assertEquals("00040000000EE000", saves.getValue("00040000000EE000").name)
        assertEquals("00040000000EE000", saves.getValue("00040000000EE000").displayId)
    }

    @Test
    fun `a 3DS backup holds the content of data, backup json has the 16 digit title ID and is found again`() {
        val data = n3dsSave("00055d00", "progress")
        val save = find(n3ds, mapOf("0004000000055D00" to "Pokemon X")).single()
        val dir = store.backUp(save, time = 1_000)
        assertEquals("progress", File(dir, "save/00000001/main").readText())
        assertEquals("meta", File(dir, "save/00000001.metadata").readText())
        val meta = Json.parseToJsonElement(File(dir, "backup.json").readText()).jsonObject
        assertEquals(listOf("titleId", "name", "emulator", "source", "time", "note"), meta.keys.toList())
        assertEquals("0004000000055D00", meta.getValue("titleId").jsonPrimitive.content)
        assertEquals(data.path, meta.getValue("source").jsonPrimitive.content)
        assertEquals(listOf(1_000L), find(n3ds).single().backups.map { it.time })
    }

    @Test
    fun `a 3DS restore replaces only data, the title folder's other content stays, nothing of ours is left`() {
        val data = n3dsSave("00055d00", "old")
        val titleDir = data.parentFile!!
        File(titleDir, "content").apply { mkdirs() }.resolve("00000000.app").writeText("game")
        val save = find(n3ds).single()
        store.backUp(save, time = 1_000)
        File(data, "00000001/main").writeText("broken")
        File(data, "00000001/extra").writeText("new file")
        val backup = find(n3ds).single().backups.single()
        store.restore(save, backup, time = 2_000)
        assertEquals("old", File(data, "00000001/main").readText())
        assertFalse(File(data, "00000001/extra").exists())
        assertEquals("game", File(titleDir, "content/00000000.app").readText())
        assertEquals(listOf("content", "data"), titleDir.list()!!.sorted())
        val newest = find(n3ds).single().backups.first()
        assertEquals("before restore", newest.note)
        assertEquals("broken", File(newest.saveDir, "00000001/main").readText())
    }

    // --- Wii ------------------------------------------------------------------------------------

    @Test
    fun `Wii saves below 00010000 and 00010001 are listed, other high folders are not`() {
        val kirby = wiiSave("00010000", "524b3550")
        val wiiware = wiiSave("00010001", "57414545")
        wiiSave("00010002", "48414241") // a system channel
        wiiSave("00000001", "00000002") // the system menu
        File(title(wii, "00010000", "53374450"), "content").mkdirs() // played never: only content/title.tmd
        val saves = find(wii).sortedBy { it.titleId }
        assertEquals(listOf("00010000524B3550", "0001000157414545"), saves.map { it.titleId })
        assertEquals(listOf(kirby, wiiware), saves.map { it.path })
    }

    @Test
    fun `a Wii save without a name shows its game ID, with a name the name`() {
        wiiSave("00010000", "524b3550")
        wiiSave("00010001", "57414545")
        val saves = find(wii, mapOf("0001000157414545" to "Some WiiWare Game")).associateBy { it.titleId }
        assertEquals("RK5P", saves.getValue("00010000524B3550").name)
        assertEquals("RK5P", saves.getValue("00010000524B3550").displayId)
        assertEquals("Some WiiWare Game", saves.getValue("0001000157414545").name)
        assertEquals("WAEE", saves.getValue("0001000157414545").displayId)
    }

    @Test
    fun `the Wii game ID is the low half as text, only capital letters and digits`() {
        assertEquals("RK5P", IdRule.WiiTitleId.gameId("00010000524B3550"))
        assertEquals("S7DP", IdRule.WiiTitleId.gameId("0001000053374450"))
        assertNull(IdRule.WiiTitleId.gameId("0001000000000002"))
        assertNull(IdRule.WiiTitleId.gameId("00010000726B3550")) // "rk5P": lower case
        assertNull(IdRule.WiiTitleId.gameId("00010000524B355"))
        assertEquals("0001000000000002", IdRule.WiiTitleId.displayId("0001000000000002"))
    }

    @Test
    fun `the 16 digit title ID is built from two 8 digit hex folder names`() {
        assertEquals("00010000524B3550", IdRule.WiiTitleId.titleId("00010000", "524b3550"))
        assertEquals("0004000000055D00", IdRule.N3dsTitleId.titleId("00040000", "00055D00"))
        assertNull(IdRule.N3dsTitleId.titleId("00040000", "0005xd00"))
        assertNull(IdRule.N3dsTitleId.titleId("0004000", "00055d00"))
    }

    @Test
    fun `a Wii backup and restore work on data, backup json has the 16 digit title ID`() {
        val data = wiiSave("00010000", "524b3550", "old")
        val save = find(wii).single()
        val dir = store.backUp(save, time = 1_000)
        val meta = Json.parseToJsonElement(File(dir, "backup.json").readText()).jsonObject
        assertEquals("00010000524B3550", meta.getValue("titleId").jsonPrimitive.content)
        assertEquals("RK5P", dir.parentFile!!.name)
        File(data, "save.bin").writeText("broken")
        store.restore(save, find(wii).single().backups.single(), time = 2_000)
        assertEquals("old", File(data, "save.bin").readText())
        assertEquals(listOf("data"), data.parentFile!!.list()!!.toList())
    }

    // --- backup.json stays open for later fields -------------------------------------------------

    @Test
    fun `a backup json with an extra field (as extdata will add later) is still found`() {
        n3dsSave("00055d00")
        val dir = File(tmp.root, "ThorBro/SaveBackups/Pokemon X/2026-12-03_18-00-00").apply { mkdirs() }
        File(dir, "save").mkdirs()
        File(dir, "backup.json").writeText(
            """{"titleId":"0004000000055D00","name":"Pokemon X","emulator":"test.n3ds","source":"-","time":"1000","note":"","extdata":"extdata"}""",
        )
        assertEquals(listOf(1_000L), find(n3ds).single().backups.map { it.time })
        assertTrue(File(dir, "backup.json").isFile)
    }
}

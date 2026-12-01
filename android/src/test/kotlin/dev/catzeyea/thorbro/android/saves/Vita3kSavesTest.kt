package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.art.ArtIndex
import dev.catzeyea.thorbro.android.files.Libraries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Vita3K saves on fake folders in a temporary folder (never on a device). */
class Vita3kSavesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val androidData get() = File(tmp.root, "Android/data")
    private val roms get() = File(tmp.root, "ROMs")
    private val store get() = SaveBackups(File(tmp.root, "ThorBro/SaveBackups"))

    private val vita3k get() = Emulators.ALL.single { it.packageName == "org.vita3k.emulator" }

    /** As on the Thor. */
    private val scourgeBringer = "ScourgeBringer [PCSE01505](axekin.com).psvita"

    private fun saveFolder(name: String, user: String = "00") =
        File(androidData, "org.vita3k.emulator/files/vita/ux0/user/$user/savedata/$name").apply { mkdirs() }

    private fun rom(system: String, name: String) = File(roms, "$system/$name").apply { parentFile!!.mkdirs(); writeText("x") }

    /** Names as SavesController builds them: per system and name rule of the known emulators, from that system's ROM folder. */
    private fun romNames(): Map<String, String> {
        val library = Libraries.read(roms, "SD card") ?: return emptyMap()
        return Emulators.ALL.map { it.system to it.names }.distinct().flatMap { (system, rule) ->
            val files = library.folderFor(system)?.let { File(library.path, it).list().orEmpty().toList() }.orEmpty()
            GameNames.namesFromRoms(rule, GameNames.romsById(rule, files)).entries
        }.associate { it.toPair() }
    }

    private fun find() = SaveFinder(store).find(androidData, romNames()).saves

    @Test
    fun `a Vita3K save is listed, its name comes from the ROM file in the psvita folder`() {
        val folder = saveFolder("PCSE01505")
        rom("psvita", scourgeBringer)
        rom("psvita", "systeminfo.txt")
        val save = find().single()
        assertEquals("Vita3K", save.emulator.label)
        assertEquals("PCSE01505", save.titleId)
        assertEquals("ScourgeBringer", save.name)
        assertEquals(folder, save.path)
    }

    @Test
    fun `a Vita3K save without a ROM file shows the raw ID, param sfo is not read`() {
        File(saveFolder("PCSB01467"), "sce_sys").apply { mkdirs() }.resolve("param.sfo").writeText("TITLE=Some Game")
        rom("psvita", scourgeBringer)
        assertEquals("PCSB01467", find().single().name)
    }

    @Test
    fun `only an ID in square brackets names a Vita save`() {
        saveFolder("PCSE01505")
        rom("psvita", "Wrong Round (PCSE01505).vpk")
        rom("psvita", "PCSE01505.psvita")
        assertEquals("PCSE01505", find().single().name)
    }

    @Test
    fun `only folders named like a Vita title ID are listed`() {
        saveFolder("PCSE01505")
        listOf("pcse01506", "PCSE0150", "PCSE015050", "PCS101505", "PCSE01505.thorbro-old", "sce_sys").forEach { saveFolder(it) }
        File(saveFolder("PCSE01505").parentFile, "PCSG00001").writeText("a file, not a save folder")
        assertEquals(listOf("PCSE01505"), find().map { it.titleId })
    }

    @Test
    fun `only the saves of user 00 are listed`() {
        saveFolder("PCSE01505")
        saveFolder("PCSB01467", user = "01")
        assertEquals(listOf("PCSE01505"), find().map { it.titleId })
    }

    @Test
    fun `a Vita3K save is backed up and restored, the current one is backed up first`() {
        val folder = saveFolder("PCSE01505")
        File(folder, "slot0.dat").writeText("old")
        File(folder, "sce_sys").apply { mkdirs() }.resolve("param.sfo").writeText("sfo")
        rom("psvita", scourgeBringer)

        val dir = store.backUp(find().single(), time = 1_000)
        assertEquals("ScourgeBringer", dir.parentFile!!.name)
        assertEquals("old", File(dir, "save/slot0.dat").readText())
        assertEquals("sfo", File(dir, "save/sce_sys/param.sfo").readText())

        File(folder, "slot0.dat").writeText("broken")
        File(folder, "extra.dat").writeText("new file")
        val save = find().single()
        store.restore(save, save.backups.single(), time = 2_000)

        assertEquals("old", File(folder, "slot0.dat").readText())
        assertEquals("sfo", File(folder, "sce_sys/param.sfo").readText())
        assertEquals(listOf("sce_sys", "slot0.dat"), folder.list()!!.sorted())
        assertEquals(listOf("PCSE01505"), folder.parentFile!!.list()!!.toList()) // nothing of ours is left
        val backups = find().single().backups
        assertEquals(listOf(2_000L, 1_000L), backups.map { it.time })
        assertEquals("before restore", backups.first().note)
        assertEquals("broken", File(backups.first().saveDir, "slot0.dat").readText())
        assertTrue(File(backups.first().saveDir, "extra.dat").isFile)
    }

    @Test
    fun `Vita3K covers come from the psvita art of the ROM file`() {
        val files = listOf(scourgeBringer)
        val consoles = File(tmp.root, ArtIndex.CONSOLES)
        val icon = File(consoles, "psvita/ScourgeBringer [PCSE01505](axekin.com)/icon.png")
        val art = ArtIndex.fromIcons(listOf(consoles to icon))
        val romFile = GameNames.romsById(vita3k.names, files)["PCSE01505"]
        assertEquals(scourgeBringer, romFile)
        assertEquals(icon, art.find(listOf(vita3k.system), romFile, "PCSE01505"))
    }
}

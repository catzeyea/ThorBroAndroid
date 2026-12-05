package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.ui.Console
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Cemu (Wii U) saves with the real [Emulators.ALL] spec, in a temporary Android/data folder. */
class CemuSavesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val androidData get() = File(tmp.root, "Android/data")
    private val cemuFiles get() = File(androidData, "${Emulators.CEMU_PACKAGE}/files")
    private val store get() = SaveBackups(File(tmp.root, "ThorBro/SaveBackups"))
    private val cemu get() = Emulators.ALL.single { it.packageName == Emulators.CEMU_PACKAGE }

    /** A Wii U save as Cemu writes it: `mlc01/usr/save/<high>/<LOW>/user/80000001/` and `meta/`. */
    private fun save(low: String, high: String = "00050000"): File =
        File(cemuFiles, "mlc01/usr/save/$high/$low").apply {
            File(this, "user/80000001").mkdirs()
            File(this, "user/80000001/game.dat").writeText(low)
            File(this, "meta").mkdirs()
            File(this, "meta/saveinfo.xml").writeText("<info/>")
        }

    private fun titleList(xml: String) = File(cemuFiles, "title_list_cache.xml").apply { parentFile!!.mkdirs(); writeText(xml) }

    private fun scan() = SaveFinder(store).find(androidData, emptyMap())

    @Test
    fun `Cemu is on the Wii U card and comes last`() {
        assertEquals("Cemu", Emulators.ALL.last().label)
        assertEquals(Console.WiiU, Console.forSystem(cemu.system))
        assertTrue(cemu.canRestore)
    }

    @Test
    fun `Wii U saves below 00050000 are listed with their title ID and their name from Cemu's game list`() {
        val folder = save("101C9500")
        save("101D7500")
        save("10000000", high = "0005000E")
        titleList(
            """<?xml version="1.0" encoding="UTF-8"?>
            <title_list>
             <title titleId="00050000101c9500" version="208" sdk_version="21213" group_id="000101c9" app_type="80000000">
              <region>2</region>
              <name>The Legend of Zelda
Breath of the Wild</name>
              <format>1</format>
             </title>
            </title_list>""",
        )
        val saves = scan().saves
        assertEquals(listOf("00050000101C9500", "00050000101D7500"), saves.map { it.titleId }.sorted())
        val zelda = saves.single { it.titleId == "00050000101C9500" }
        assertEquals("The Legend of Zelda Breath of the Wild", zelda.name)
        assertEquals(folder, zelda.path)
        assertEquals("00050000101D7500", saves.single { it.titleId == "00050000101D7500" }.name)
    }

    @Test
    fun `a broken game list gives no names, the saves are still listed`() {
        save("101C9500")
        titleList("<title_list><title")
        assertEquals("00050000101C9500", scan().saves.single().name)
    }

    @Test
    fun `a Wii U backup and restore cover the whole save folder`() {
        val folder = save("101C9500")
        store.backUp(scan().saves.single(), time = 1_000)
        File(folder, "user/80000001/game.dat").writeText("broken")
        File(folder, "meta/saveinfo.xml").delete()
        store.restore(scan().saves.single(), scan().saves.single().backups.single(), time = 2_000)
        assertEquals("101C9500", File(folder, "user/80000001/game.dat").readText())
        assertEquals("<info/>", File(folder, "meta/saveinfo.xml").readText())
        assertEquals(listOf("101C9500"), folder.parentFile!!.list()!!.toList())
    }
}

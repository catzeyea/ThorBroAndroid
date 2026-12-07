package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class EsdeInfoTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `the info file has ES-DE's layout, same as the PC app`() {
        val gba = KnownSystems.byId("gba")!!
        assertEquals(
            "System name:\ngba\n\n" +
                "Full system name:\nNintendo Game Boy Advance\n\n" +
                "Supported file extensions:\n.gba .GBA .zip .ZIP .7z .7Z\n\n" +
                "Launch command:\nNone defined\n\n" +
                "Platform (for scraping):\nNone defined\n\n" +
                "Theme folder:\ngba\n",
            EsdeInfo.content(gba),
        )
    }

    @Test
    fun `the plan creates for known folders, keeps existing files and leaves unknown folders alone`() {
        val roms = tmp.newFolder("ROMs")
        File(roms, "Wii").mkdirs()
        TestFiles.file(File(roms, "snes"), EsdeInfo.INFO_FILE, "mine".toByteArray())
        File(roms, "My hacks").mkdirs()
        File(roms, ".hidden").mkdirs()
        TestFiles.file(roms, "readme.txt")

        val plan = EsdeInfo.plan(roms)

        assertEquals(listOf("My hacks", "snes", "Wii"), plan.map { it.folder.name })
        assertEquals(listOf(EsdeInfo.Action.Unknown, EsdeInfo.Action.Exists, EsdeInfo.Action.Create), plan.map { it.action })
        assertEquals("wii", plan.last().system?.id)
    }

    @Test
    fun `write only adds missing files and the library then reads them`() {
        val roms = tmp.newFolder("ROMs")
        TestFiles.file(File(roms, "Wii"), "game.wbfs")
        TestFiles.file(File(roms, "snes"), EsdeInfo.INFO_FILE, "mine".toByteArray())

        val outcomes = EsdeInfo.write(EsdeInfo.plan(roms))

        assertEquals(listOf(EsdeInfo.Outcome.Written("Wii")), outcomes)
        assertEquals("mine", File(roms, "snes/${EsdeInfo.INFO_FILE}").readText())
        assertTrue(File(roms, "Wii/game.wbfs").exists())
        assertFalse(File(roms, "Wii/${EsdeInfo.INFO_FILE}.thorbro-tmp").exists())
        val wii = Libraries.read(roms, "SD card")!!.systems.getValue("Wii")
        assertEquals("systeminfo", wii.origin)
        assertEquals("Nintendo Wii", wii.full)
        assertTrue(".wbfs" in wii.exts)
    }

    @Test
    fun `create makes the folders, skips unknown ids and keeps what is there`() {
        val roms = File(tmp.root, "ROMs")
        TestFiles.file(File(roms, "gba"), EsdeInfo.INFO_FILE, "mine".toByteArray())

        val outcomes = EsdeInfo.create(roms, listOf("switch", "gba", "not-a-system"))

        assertEquals(listOf(EsdeInfo.Outcome.Written("switch"), EsdeInfo.Outcome.Kept("gba")), outcomes)
        assertTrue(File(roms, "switch/${EsdeInfo.INFO_FILE}").isFile)
        assertEquals("mine", File(roms, "gba/${EsdeInfo.INFO_FILE}").readText())
        assertEquals("Wrote 1, 1 already there", EsdeInfo.summary(outcomes, "Wrote"))
        assertEquals(listOf("gba", "switch"), Libraries.read(roms, "Internal storage")!!.systems.keys.toList())
    }

    @Test
    fun `every common system is known`() {
        assertTrue(EsdeInfo.COMMON_SYSTEMS.all { KnownSystems.byId(it) != null })
    }
}

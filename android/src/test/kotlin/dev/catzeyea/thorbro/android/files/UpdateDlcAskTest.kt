package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Switch files without a title ID are asked (game, update or DLC), one question per game; title IDs
 * are accepted in the whole application range; the Eden hint shows with updates or DLC.
 */
class UpdateDlcAskTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val later = System.currentTimeMillis() + 10 * ScanPlanner.RECENT_MILLIS
    private fun plan(dir: File, lib: GameLibrary?) = ScanPlanner.plan(dir, lib, later, stillGrowing = { _, _, _ -> false })
    private fun ScanResult.item(name: String) = items.single { it.file.name == name }
    private val dl get() = File(tmp.root, "Download")

    @Test
    fun `title IDs are recognized in the whole application range`() {
        // ApplicationId::Start..End in Atmosphère ncm_content_meta_id.hpp: 0x0100000000010000..0x01FFFFFFFFFFFFFF.
        assertEquals("0101ABCD12345000", Classifier.switchId("Game [0101ABCD12345000].nsp"))
        assertEquals("01FFFFFFFFFFE800", Classifier.switchId("Game (01ffffffffffe800).nsp"))
        assertEquals("0100000000010000", Classifier.switchId("Game [0100000000010000].nsp"))
        assertNull(Classifier.switchId("System [0100000000001000].nsp"))
        val update = Classifier.classify(TestFiles.file(dl, "Game [0104ABCD12345800][v1].nsp"), TestFiles.library(tmp.newFolder("sd")))
        assertEquals("switch", update.system)
        assertEquals("update", update.sub)
        assertEquals(SwitchKind.Update, update.switchKind)
    }

    @Test
    fun `switch files without a title ID are asked and never moved by themselves`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val names = listOf("Mario Odyssey.nsp", "Mario Odyssey [v0].xci", "Zelda.nsz", "Zelda (US).xcz", "renamed.bin")
        names.dropLast(1).forEach { TestFiles.file(dl, it) }
        TestFiles.file(dl, "renamed.bin", TestFiles.nspBytes()) // Switch header, no title ID
        val result = plan(dl, lib)
        names.forEach { name ->
            val item = result.item(name)
            assertEquals(name, ScanGroup.Ask, item.group)
            assertNull(name, item.target)
            assertFalse(name, item.onByDefault)
            assertEquals(name, "Switch file without title ID: game, update or DLC?", item.reason)
        }
        assertTrue(result.toMove.isEmpty())
    }

    @Test
    fun `files of the same game share one question`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        listOf("Mario Odyssey.nsp", "Mario Odyssey [v0].xci", "mario odyssey (US).nsp", "Zelda.nsz").forEach { TestFiles.file(dl, it) }
        val result = plan(dl, lib)
        val mario = result.item("Mario Odyssey.nsp").askGroup
        assertNotNull(mario)
        assertEquals(mario, result.item("Mario Odyssey [v0].xci").askGroup)
        assertEquals(mario, result.item("mario odyssey (US).nsp").askGroup)
        assertNotEquals(mario, result.item("Zelda.nsz").askGroup)
    }

    @Test
    fun `the question takes the spelling of a file with capital letters`() {
        assertEquals("Mario Odyssey", ScanPlanner.askTitle(listOf("mario odyssey (US).nsp", "Mario Odyssey.nsp")))
        assertEquals("Mario Odyssey", ScanPlanner.askTitle(listOf("mario odyssey.nsp", "mario odyssey [v0].xci", "Mario Odyssey [v1].nsp")))
        // The first file with capital letters wins; only the game name, not the brackets.
        assertEquals("Zelda BOTW", ScanPlanner.askTitle(listOf("zelda botw.nsz", "Zelda BOTW (EU).xcz", "ZELDA BOTW.nsp")))
        // No file with capital letters: the first name as it is.
        assertEquals("celeste", ScanPlanner.askTitle(listOf("celeste.nsp", "celeste [v0].nsp")))
        // A capital letter only inside the brackets does not count.
        assertEquals("Hades", ScanPlanner.askTitle(listOf("hades [US].nsp", "Hades.nsp")))
    }

    @Test
    fun `an answer gives the whole group its target, don't know takes it back`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        listOf("Mario Odyssey.nsp", "Mario Odyssey [v0].xci", "Zelda.nsz").forEach { TestFiles.file(dl, it) }
        val asked = plan(dl, lib)
        val key = asked.item("Mario Odyssey.nsp").askGroup!!
        val switch = File(lib.path, "switch")

        val update = ScanPlanner.answer(asked, key, SwitchKind.Update)
        for (name in listOf("Mario Odyssey.nsp", "Mario Odyssey [v0].xci")) {
            val item = update.item(name)
            assertEquals(name, ScanGroup.Updates, item.group)
            assertEquals(name, File(switch, "update"), item.target)
            assertTrue(name, item.onByDefault)
            assertEquals(name, key, item.askGroup)
        }
        assertEquals(ScanGroup.Ask, update.item("Zelda.nsz").group) // other game untouched

        assertEquals(ScanGroup.Dlc, ScanPlanner.answer(asked, key, SwitchKind.Dlc).item("Mario Odyssey.nsp").group)
        assertEquals(File(switch, "update"), ScanPlanner.answer(asked, key, SwitchKind.Dlc).item("Mario Odyssey.nsp").target)
        val game = ScanPlanner.answer(update, key, SwitchKind.Game).item("Mario Odyssey.nsp")
        assertEquals(ScanGroup.Games, game.group)
        assertEquals(switch, game.target)

        val back = ScanPlanner.answer(update, key, null)
        assertEquals(ScanGroup.Ask, back.item("Mario Odyssey.nsp").group)
        assertNull(back.item("Mario Odyssey.nsp").target)
        assertTrue(back.toMove.isEmpty())
    }

    @Test
    fun `game for a file that already is in the switch folder means already in place`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val switch = File(lib.path, "switch")
        TestFiles.file(switch, "NoId.nsp")
        val asked = plan(switch, lib)
        assertEquals(ScanGroup.Ask, asked.item("NoId.nsp").group)
        val answered = ScanPlanner.answer(asked, asked.item("NoId.nsp").askGroup!!, SwitchKind.Game)
        assertEquals(ScanGroup.InPlace, answered.item("NoId.nsp").group)
        assertNull(answered.item("NoId.nsp").target)
    }

    @Test
    fun `the Eden hint shows only when updates or DLC are in the preview`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        TestFiles.file(dl, "Celeste [0100ABCD12345000].nsp")
        TestFiles.file(dl, "Mario Odyssey.nsp")
        val gamesOnly = plan(dl, lib)
        assertFalse(gamesOnly.showsEdenHint)
        assertTrue(ScanPlanner.answer(gamesOnly, gamesOnly.item("Mario Odyssey.nsp").askGroup ?: "mario odyssey", SwitchKind.Dlc).showsEdenHint)
        TestFiles.file(dl, "Celeste [0100ABCD12345800][v1].nsp")
        assertTrue(plan(dl, lib).showsEdenHint)
    }
}

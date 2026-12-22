package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.saves.Backup
import dev.catzeyea.thorbro.android.saves.EmulatorSpec
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.saves.SaveEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Level, focus and marks of the Saves tab, as plain state. */
class SavesBrowseTest {

    private fun emulator(label: String) = Emulators.ALL.single { it.label == label }
    private val eden = emulator("Eden")
    private val edenDuo = emulator("Eden Duo")
    private val peanuts = emulator("Peanuts")
    private val vita3k = emulator("Vita3K")

    private fun save(id: String, emulator: EmulatorSpec, backups: Int = 1) =
        SaveEntry(id, "Game $id", emulator, File("/x/$id"), List(backups) { Backup(File("/b/$id/$it"), it.toLong(), "") })

    private val zelda = save("0100000000010000", eden)
    private val mario = save("0100000000020000", eden)
    private val zeldaDuo = save("0100000000010000", edenDuo)
    private val kirby = save("0100000000030000", peanuts)
    private val persona = save("PCSE00001", vita3k)

    private val consoles = groupByConsole(
        listOf(
            EmulatorSaves(eden, listOf(mario, zelda)),
            EmulatorSaves(edenDuo, listOf(zeldaDuo)),
            EmulatorSaves(peanuts, listOf(kirby)),
            EmulatorSaves(vita3k, listOf(persona)),
        ),
        listOf(eden, edenDuo, peanuts, vita3k),
    )
    private val switch = consoles.single { it.console == Console.Switch }
    private val vita = consoles.single { it.console == Console.Vita }
    private val n3ds = consoles.single { it.console == Console.N3ds }

    @Test
    fun `the tab starts on level 1`() {
        val browse = SavesBrowse()
        assertNull(browse.open)
        assertEquals(Console.Switch, browse.consoleFocus)
    }

    @Test
    fun `A on a console opens level 2, B goes back with the focus on that console`() {
        val open = SavesBrowse().open(vita)
        assertEquals(Console.Vita, open.open)
        val back = open.back()
        assertNull(back.open)
        assertEquals(Console.Vita, back.consoleFocus)
    }

    @Test
    fun `consoles that are not usable do not open`() {
        val browse = SavesBrowse()
        assertSame(browse, browse.open(n3ds))
    }

    @Test
    fun `B on level 1 changes nothing`() {
        val browse = SavesBrowse().focusConsole(Console.Ds)
        assertSame(browse, browse.back())
        assertFalse(browse.canGoBack)
    }

    @Test
    fun `X marks and unmarks a game, the first B only clears the marks`() {
        val marked = SavesBrowse().open(switch).toggleMark(zelda.key).toggleMark(mario.key).toggleMark(mario.key)
        assertEquals(setOf(zelda.key), marked.marked)
        val cleared = marked.back()
        assertEquals(Console.Switch, cleared.open)
        assertTrue(cleared.marked.isEmpty())
        assertNull(cleared.back().open)
    }

    @Test
    fun `marks need an open console`() {
        assertTrue(SavesBrowse().toggleMark(zelda.key).marked.isEmpty())
    }

    @Test
    fun `opening a console starts without marks`() {
        val browse = SavesBrowse().open(switch).toggleMark(zelda.key).back().back().open(switch)
        assertTrue(browse.marked.isEmpty())
    }

    @Test
    fun `the game focus is remembered per console`() {
        val browse = SavesBrowse().open(switch).focusGame(kirby.key).back().open(vita).focusGame(persona.key).back().open(switch)
        assertEquals(kirby.key, browse.focusedGame)
        assertEquals(3, browse.focusIndex(switch)) // shown: mario, zelda (Eden), zelda (Eden Duo), kirby (Peanuts)
    }

    @Test
    fun `shown games are the console's saves in emulator order, each emulator in the finder's order`() {
        val browse = SavesBrowse().open(switch)
        assertEquals(listOf(mario.key, zelda.key, zeldaDuo.key, kirby.key), browse.shown(switch).map { it.key })
    }

    @Test
    fun `the same game in two emulators is two entries - own key, own mark, own focus`() {
        assertEquals(zelda.titleId, zeldaDuo.titleId)
        assertNotEquals(zelda.key, zeldaDuo.key)
        val marked = SavesBrowse().open(switch).toggleMark(zeldaDuo.key)
        assertEquals(setOf(zeldaDuo.key), marked.marked)
        assertEquals(listOf(zeldaDuo.key), marked.backupTargets(switch).map { it.key })
        // Back from the game detail of the Eden Duo entry: focus goes to that entry, not to Eden's.
        assertEquals(2, marked.focusGame(zeldaDuo.key).focusIndex(switch))
    }

    @Test
    fun `Back up takes all marked entries of all sections, in screen order`() {
        val browse = SavesBrowse().open(switch).toggleMark(kirby.key).toggleMark(zelda.key)
        assertEquals(listOf(zelda.key, kirby.key), browse.backupTargets(switch).map { it.key })
    }

    @Test
    fun `Mark all marks every entry of every section and is done then`() {
        val browse = SavesBrowse().open(switch)
        assertFalse(browse.allShownMarked(switch))
        val all = browse.markAll(switch)
        assertEquals(setOf(mario.key, zelda.key, zeldaDuo.key, kirby.key), all.marked)
        assertEquals(4, all.backupTargets(switch).size)
        assertTrue(all.allShownMarked(switch))
    }

    @Test
    fun `Restore targets one game - the marked one or else the focused one, never several`() {
        val open = SavesBrowse().open(switch).focusGame(mario.key)
        assertEquals(mario.key, open.restoreTarget(switch)?.key)
        assertEquals(zelda.key, open.toggleMark(zelda.key).restoreTarget(switch)?.key)
        assertNull(open.toggleMark(zelda.key).toggleMark(mario.key).restoreTarget(switch))
        assertEquals(kirby.key, open.focusGame(kirby.key).restoreTarget(switch)?.key) // Peanuts restores now
    }

    @Test
    fun `Restore needs a backup to choose from`() {
        val fresh = save("0100000000040000", eden, backups = 0)
        val console = groupByConsole(listOf(EmulatorSaves(eden, listOf(fresh))), listOf(eden)).first()
        assertNull(SavesBrowse().open(console).focusGame(fresh.key).restoreTarget(console))
    }

    @Test
    fun `after a refresh marks of games that are gone are dropped`() {
        val browse = SavesBrowse().open(switch).toggleMark(zelda.key).toggleMark(kirby.key)
        val withoutPeanuts = groupByConsole(
            listOf(EmulatorSaves(eden, listOf(mario, zelda)), EmulatorSaves(edenDuo, listOf(zeldaDuo))),
            listOf(eden, edenDuo),
        )
        assertEquals(setOf(zelda.key), browse.prune(withoutPeanuts).marked)
    }

    @Test
    fun `after a refresh a console that can no longer be opened goes back to level 1`() {
        val browse = SavesBrowse().open(vita)
        val pruned = browse.prune(groupByConsole(emptyList(), listOf(eden)))
        assertNull(pruned.open)
        assertEquals(Console.Vita, pruned.consoleFocus)
    }

    @Test
    fun `the focus index falls back to the first game when the focused one is gone`() {
        val browse = SavesBrowse().open(switch).focusGame(kirby.key)
        val withoutPeanuts = groupByConsole(listOf(EmulatorSaves(eden, listOf(mario, zelda))), listOf(eden)).first()
        assertEquals(0, browse.focusIndex(withoutPeanuts))
        assertEquals(-1, SavesBrowse().open(vita).focusIndex(groupByConsole(emptyList(), listOf(vita3k)).single { it.console == Console.Vita }))
    }
}

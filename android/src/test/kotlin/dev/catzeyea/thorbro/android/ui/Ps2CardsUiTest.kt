package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard
import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.CardSave
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.CardSaveSpec
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.DMC3
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.Time
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.card
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.iconSys
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.unformattedCard
import dev.catzeyea.thorbro.android.saves.SaveBackups
import dev.catzeyea.thorbro.android.saves.SaveEntry
import dev.catzeyea.thorbro.android.saves.SaveFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.TimeZone

/**
 * The PS2 parts of the Saves tab that are plain logic: card times, the per-game restore texts, the
 * words "cards" and "games", and which cards can be marked. Cards are built byte by byte
 * ([dev.catzeyea.thorbro.android.saves.Ps2TestCards]) on a fake storage in a temporary folder.
 */
class Ps2CardsUiTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val berlin = TimeZone.getTimeZone("Europe/Berlin")
    private val tokyo = TimeZone.getTimeZone("Asia/Tokyo")
    private val utc = TimeZone.getTimeZone("UTC")

    private val ps2 get() = Emulators.ALL.single { it.packageName == Emulators.AETHERSX2_PACKAGE }
    private val androidData get() = File(tmp.root, "internal/Android/data")
    private val memcards get() = File(androidData, "${Emulators.AETHERSX2_PACKAGE}/files/memcards")

    private fun read(vararg saves: CardSaveSpec): Ps2MemoryCard.Card =
        Ps2MemoryCard.read(File.createTempFile("card", ".ps2", tmp.root).apply { writeBytes(card(*saves)) })

    private fun readBytes(bytes: ByteArray): Ps2MemoryCard.Card =
        Ps2MemoryCard.read(File.createTempFile("card", ".ps2", tmp.root).apply { writeBytes(bytes) })

    /** The Thor's two cards (Mcd001 with Devil May Cry 3, Mcd002 never formatted), scanned as the tab does. */
    private fun thorConsole(vararg extra: Pair<String, ByteArray>): ConsoleSaves {
        memcards.mkdirs()
        File(memcards, "Mcd001.ps2").writeBytes(card(DMC3))
        File(memcards, "Mcd002.ps2").writeBytes(unformattedCard())
        extra.forEach { (name, bytes) -> File(memcards, name).writeBytes(bytes) }
        val scan = SaveFinder(SaveBackups(File(tmp.root, "internal/ThorBro/SaveBackups"))).find(androidData, emptyMap())
        return groupByConsole(groupSaves(scan), scan.installed).single { it.console == Console.Ps2 }
    }

    private fun ConsoleSaves.card(id: String): SaveEntry = saves.single { it.titleId == id }

    // --- Times ---------------------------------------------------------------------------------------

    @Test
    fun `card times are Japan time on the card and shown in the device's time zone`() {
        // Devil May Cry 3 was saved on 2026-11-08 00:37:14 Japan time: 16:37 the evening before in Berlin.
        val dmc3 = read(DMC3).saves.single()
        assertEquals(CardGameLine("Devil May Cry 3 Special Edition", "SLES-54186 · 07.11.2026, 16:37"), cardGameLine(dmc3, berlin))
        assertEquals("08.11.2026, 00:37", cardTime(dmc3.modified!!, tokyo))
        assertEquals("07.11.2026, 15:37", cardTime(dmc3.modified!!, utc))
    }

    @Test
    fun `summer time in Berlin is taken into account`() {
        val summer = read(DMC3.copy(modified = Time(2026, 7, 1, 12, 0, 0))).saves.single()
        assertEquals("01.07.2026, 05:00", cardTime(summer.modified!!, berlin))
        assertEquals("01.07.2026, 03:00", cardTime(summer.modified!!, utc))
    }

    @Test
    fun `a game without title shows its folder, and only the details there are`() {
        assertEquals(CardGameLine("ICONS", ""), cardGameLine(CardSave("ICONS", null, null, null), berlin))
        assertEquals(CardGameLine("BESLES-54186X", "SLES-54186"), cardGameLine(CardSave("BESLES-54186X", null, "SLES-54186", null), berlin))
    }

    // --- Restore dialog --------------------------------------------------------------------------------

    @Test
    fun `the restore dialog lists newer on card, only on card and only in backup, and sums up the rest`() {
        val second = CardSaveSpec("BASLUS-21050GAME", iconSys("Second Game"), modified = Time(2025, 1, 2, 3, 4, 5))
        val third = CardSaveSpec("BASLUS-30000THIRD", iconSys("Third Game"))
        val fourth = CardSaveSpec("BASLUS-40000FOURTH", iconSys("Fourth Game"))
        val older = CardSaveSpec("BASLUS-50000OLD", iconSys("Old Game"), modified = Time(2024, 5, 5, 9, 0, 0))
        val now = read(DMC3.copy(modified = Time(2026, 11, 9, 20, 0, 0)), third, fourth, CardSaveSpec("BESLES-60000NEW", null), older)
        val backup = read(DMC3, second, third, fourth, older.copy(modified = Time(2024, 6, 6, 9, 0, 0)))
        val compare = restoreCompare(now, backup, berlin)
        assertEquals(
            listOf(
                RestoreGroup("newer on card", "lost on restore", listOf(CardGameLine("Devil May Cry 3 Special Edition", "SLES-54186 · card 09.11.2026, 12:00 · backup 07.11.2026, 16:37"))),
                RestoreGroup("only on card", "lost on restore", listOf(CardGameLine("BESLES-60000NEW", "SLES-60000 · 07.11.2026, 16:37"))),
                RestoreGroup("only in backup", "comes back", listOf(CardGameLine("Second Game", "SLUS-21050 · 01.01.2025, 19:04"))),
            ),
            compare.groups,
        )
        assertEquals("2 games unchanged · 1 game newer in backup (comes back)", compare.summary)
        assertEquals(emptyList<String>(), compare.notes)
    }

    @Test
    fun `one unchanged game is a game, and identical cards have no groups`() {
        val compare = restoreCompare(read(DMC3), read(DMC3), berlin)
        assertEquals(emptyList<RestoreGroup>(), compare.groups)
        assertEquals("1 game unchanged", compare.summary)
    }

    @Test
    fun `an unreadable backup is said so and nothing is compared, restore stays possible`() {
        val compare = restoreCompare(read(DMC3), readBytes(ByteArray(100)), berlin)
        assertEquals(emptyList<RestoreGroup>(), compare.groups)
        assertNull(compare.summary)
        assertEquals(listOf("Can't read the card in this backup, so ThorBro can't show what changes. Restore still works."), compare.notes)
    }

    @Test
    fun `an empty backup card loses every game, restoring onto an empty card brings every game back`() {
        val toEmpty = restoreCompare(read(DMC3), readBytes(unformattedCard()), berlin)
        assertEquals(listOf("only on card"), toEmpty.groups.map { it.title })
        assertEquals(listOf("The card in this backup is empty (never formatted). Restore makes this card empty too."), toEmpty.notes)
        val fromEmpty = restoreCompare(readBytes(unformattedCard()), read(DMC3), berlin)
        assertEquals(listOf("only in backup"), fromEmpty.groups.map { it.title })
        assertEquals(emptyList<String>(), fromEmpty.notes)
    }

    @Test
    fun `an unreadable card now lists what the backup brings back and says it can't be read`() {
        val compare = restoreCompare(readBytes(ByteArray(100)), read(DMC3), berlin)
        assertEquals(listOf(RestoreGroup("in the backup", "comes back", listOf(CardGameLine("Devil May Cry 3 Special Edition", "SLES-54186 · 07.11.2026, 16:37")))), compare.groups)
        assertEquals(listOf("Can't read the card that is there now, so ThorBro can't show what gets lost. It is backed up before the restore."), compare.notes)
    }

    // --- Words -----------------------------------------------------------------------------------------

    @Test
    fun `the PS2 level counts and marks cards, the others games`() {
        val console = thorConsole()
        assertEquals(SaveNoun.Card, console.noun)
        assertEquals(SaveNoun.Card, ps2.noun)
        assertEquals("2 cards", console.noun.count(console.saves.size))
        assertEquals("1 card", SaveNoun.Card.count(1))
        assertEquals("1 game", SaveNoun.Game.count(1))
        assertEquals("15 games", SaveNoun.Game.count(15))
        assertEquals("Mark cards with X", markHint(console.noun))
        assertEquals("Mark games with X", markHint(SaveNoun.Game))
        assertEquals("Open card", openHint(SaveNoun.Card))
        assertEquals("Open game", openHint(SaveNoun.Game))
        val switch = groupByConsole(emptyList(), Emulators.ALL.filter { it.system == "switch" }).single { it.console == Console.Switch }
        assertEquals(SaveNoun.Game, switch.noun)
        assertEquals(SaveNoun.Game, Emulators.ALL.first().noun)
    }

    @Test
    fun `the games on a card stay games`() {
        val console = thorConsole()
        assertEquals("1 game", cardSummary(console.card("Mcd001")))
    }

    // --- Marking ---------------------------------------------------------------------------------------

    @Test
    fun `Mark all marks only the cards that can be backed up, and Back up counts exactly those`() {
        val console = thorConsole("Broken.ps2" to ByteArray(100))
        val all = SavesBrowse().open(console).markAll(console)
        assertEquals(setOf(console.card("Mcd001").key), all.marked)
        assertTrue(all.allShownMarked(console))
        assertEquals(all.marked.toList(), all.backupTargets(console).map { it.key })
    }

    @Test
    fun `X on an empty or unreadable card marks nothing and says why`() {
        val console = thorConsole("Broken.ps2" to ByteArray(100))
        val browse = SavesBrowse().open(console)
        val empty = console.card("Mcd002")
        val broken = console.card("Broken")
        assertSame(browse, browse.toggleMark(empty))
        assertSame(browse, browse.toggleMark(broken))
        assertEquals("PS2 Memory Card 2 is empty (never formatted): nothing to back up.", markRefusal(empty))
        assertEquals("Can't read Broken, so it can't be backed up.", markRefusal(broken))
        val one = browse.toggleMark(console.card("Mcd001"))
        assertEquals(setOf(console.card("Mcd001").key), one.marked)
        assertNull(markRefusal(console.card("Mcd001")))
        assertFalse(one.toggleMark(console.card("Mcd001")).marked.isNotEmpty())
    }

    @Test
    fun `a console with only an empty card has nothing to mark`() {
        memcards.mkdirs()
        File(memcards, "Mcd002.ps2").writeBytes(unformattedCard())
        val scan = SaveFinder(SaveBackups(File(tmp.root, "b"))).find(androidData, emptyMap())
        val console = groupByConsole(groupSaves(scan), scan.installed).single { it.console == Console.Ps2 }
        val browse = SavesBrowse().open(console)
        assertEquals(emptySet<String>(), browse.markAll(console).marked)
        assertFalse(browse.allShownMarked(console))
    }

    @Test
    fun `a mark of a card that can no longer be backed up is dropped after a refresh`() {
        val console = thorConsole()
        val key = console.card("Mcd001").key
        val marked = SavesBrowse().open(console).markAll(console)
        File(memcards, "Mcd001.ps2").writeBytes(unformattedCard())
        val scan = SaveFinder(SaveBackups(File(tmp.root, "internal/ThorBro/SaveBackups"))).find(androidData, emptyMap())
        val after = groupByConsole(groupSaves(scan), scan.installed)
        assertTrue(key in marked.marked)
        assertEquals(emptySet<String>(), marked.prune(after).marked)
    }

    @Test
    fun `Back up now is greyed out with a reason for empty and unreadable cards only`() {
        val console = thorConsole("Broken.ps2" to ByteArray(100))
        assertEquals(
            "This card is empty (never formatted): nothing to back up. Restore still works.",
            backUpReason(console.card("Mcd002")),
        )
        assertEquals("ThorBro can't read this card: nothing to back up. Restore still works.", backUpReason(console.card("Broken")))
        assertNull(backUpReason(console.card("Mcd001")))
    }
}

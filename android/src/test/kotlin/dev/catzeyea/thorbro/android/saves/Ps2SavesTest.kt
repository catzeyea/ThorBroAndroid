package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.Status
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.CardSaveSpec
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.DMC3
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.card
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.iconSys
import dev.catzeyea.thorbro.android.saves.Ps2TestCards.unformattedCard
import dev.catzeyea.thorbro.android.ui.Console
import dev.catzeyea.thorbro.android.ui.ConsoleState
import dev.catzeyea.thorbro.android.ui.SavesBrowse
import dev.catzeyea.thorbro.android.ui.cardSummary
import dev.catzeyea.thorbro.android.ui.groupByConsole
import dev.catzeyea.thorbro.android.ui.groupSaves
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/**
 * PS2 memory cards of AetherSX2 / NetherSX2 with the real [Emulators.ALL] spec, on a fake internal
 * storage in a temporary folder (never on a device). Layout as on the Thor:
 * `Android/data/xyz.aethersx2.android/files/memcards/Mcd001.ps2` (formatted, one game) and
 * `Mcd002.ps2` (never formatted). The cards are built byte by byte ([Ps2TestCards]).
 */
class Ps2SavesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val internal get() = File(tmp.root, "internal")
    private val androidData get() = File(internal, "Android/data")
    private val backupRoot get() = File(internal, "ThorBro/SaveBackups")
    private val store get() = SaveBackups(backupRoot)
    private val memcards get() = File(androidData, "${Emulators.AETHERSX2_PACKAGE}/files/memcards")

    private val ps2 get() = Emulators.ALL.single { it.packageName == Emulators.AETHERSX2_PACKAGE }

    private fun putCard(name: String, bytes: ByteArray): File = File(memcards.apply { mkdirs() }, name).apply { writeBytes(bytes) }

    private fun scan() = SaveFinder(store).find(androidData, emptyMap())

    private fun ps2Saves() = scan().saves.filter { it.emulator == ps2 }

    private fun save(id: String) = ps2Saves().single { it.titleId == id }

    private val card1Bytes = card(DMC3)

    /** The Thor's two cards: Mcd001 with Devil May Cry 3, Mcd002 never formatted. */
    private fun thorCards() {
        putCard("Mcd001.ps2", card1Bytes)
        putCard("Mcd002.ps2", unformattedCard())
    }

    // --- Spec --------------------------------------------------------------------------------------

    @Test
    fun `AetherSX2 - NetherSX2 is known, on the PS2 card, last in the list`() {
        assertEquals(ps2, Emulators.ALL.last())
        assertEquals("AetherSX2 / NetherSX2", ps2.label)
        assertEquals("xyz.aethersx2.android", ps2.packageName)
        assertEquals(Console.Ps2, Console.forSystem(ps2.system))
        assertEquals(RootRule.AppData("files/memcards"), ps2.root)
        assertEquals(UnitRule.MemoryCard(".ps2"), ps2.unit)
        assertFalse(ps2.askPackageManager)
    }

    @Test
    fun `a card can be restored, with the warning that it replaces every game and a note to close NetherSX2`() {
        assertTrue(ps2.canRestore)
        assertNull(ps2.restoreNote)
        assertEquals("A memory card holds the saves of all games on it. Restore replaces all of them.", ps2.restoreWarning)
        assertTrue(ps2.closeNote!!.startsWith("Close NetherSX2 completely"))
        // The other emulators keep the general close hint of the restore dialog.
        assertTrue(Emulators.ALL.filter { it != ps2 }.all { it.closeNote == null })
    }

    @Test
    fun `cards are named after their slot, other files after their name`() {
        val rule = NameRule.MemoryCardSlot("PS2 Memory Card")
        assertEquals("PS2 Memory Card 1", rule.name("Mcd001"))
        assertEquals("PS2 Memory Card 2", rule.name("Mcd002"))
        assertEquals("PS2 Memory Card 10", rule.name("Mcd010"))
        assertEquals("PS2 Memory Card 1", rule.name("MCD001"))
        assertEquals("MyCard", rule.name("MyCard"))
        assertEquals("Mcd000", rule.name("Mcd000"))
        assertEquals("Mcd001 copy", rule.name("Mcd001 copy"))
    }

    // --- Finding cards -----------------------------------------------------------------------------

    @Test
    fun `two cards - a formatted one with a game and an unformatted one`() {
        thorCards()
        val saves = ps2Saves()
        assertEquals(listOf("Mcd001", "Mcd002"), saves.map { it.titleId })
        assertEquals(listOf("PS2 Memory Card 1", "PS2 Memory Card 2"), saves.map { it.name })
        assertEquals(listOf(Status.Formatted, Status.Unformatted), saves.map { it.cardStatus })
        assertEquals(listOf(File(memcards, "Mcd001.ps2"), File(memcards, "Mcd002.ps2")), saves.map { it.path })
        val card1 = saves[0]
        assertEquals(listOf("Devil May Cry 3 Special Edition"), card1.contents.map { it.title })
        assertEquals(listOf("SLES-54186"), card1.contents.map { it.serial })
        assertTrue(card1.canBackUp)
        assertNull(card1.backUpNote)
        assertEquals(emptyList<Ps2MemoryCard.CardSave>(), saves[1].contents)
        assertFalse(saves[1].canBackUp)
        assertEquals("empty", saves[1].backUpNote)
    }

    @Test
    fun `only ps2 files are cards - text files, folders and leftovers of a restore are not`() {
        thorCards()
        File(memcards, "notes.txt").writeText("not a card")
        File(memcards, "Mcd001.ps2.bak").writeBytes(card1Bytes)
        File(memcards, "Mcd001.ps2.thorbro-old").writeBytes(card1Bytes)
        File(memcards, "Folder.ps2").mkdirs() // a PCSX2 folder card: not supported, not shown
        File(memcards, "Other.PS2").writeBytes(card(CardSaveSpec("BASLUS-21050GAME", iconSys("Other"))))
        // Slot cards first, then the others by name.
        assertEquals(listOf("Mcd001", "Mcd002", "Other"), ps2Saves().map { it.titleId })
        assertEquals("Other", save("Other").name)
    }

    @Test
    fun `slot cards come first by number (1, 2, 10), then other cards by name`() {
        for (name in listOf("zebra.ps2", "Mcd010.ps2", "Mcd002.ps2", "Alpha.ps2", "MCD001.ps2")) putCard(name, card1Bytes)
        assertEquals(listOf("MCD001", "Mcd002", "Mcd010", "Alpha", "zebra"), ps2Saves().map { it.titleId })
    }

    @Test
    fun `the slot number of a card name`() {
        val rule = NameRule.MemoryCardSlot("PS2 Memory Card")
        assertEquals(1, rule.slot("Mcd001"))
        assertEquals(10, rule.slot("mcd010"))
        assertNull(rule.slot("Mcd000"))
        assertNull(rule.slot("Other"))
        assertNull(rule.slot("Mcd001 copy"))
    }

    @Test
    fun `an unreadable card is listed, but can't be backed up`() {
        thorCards()
        putCard("Mcd003.ps2", ByteArray(100) { 7 })
        val broken = save("Mcd003")
        assertEquals(Status.Unreadable, broken.cardStatus)
        assertFalse(broken.canBackUp)
        assertEquals("can't read this card", broken.backUpNote)
        assertEquals("PS2 Memory Card 3", broken.name)
    }

    @Test
    fun `a formatted card without games can be backed up`() {
        putCard("Mcd001.ps2", card())
        val empty = save("Mcd001")
        assertEquals(Status.Formatted, empty.cardStatus)
        assertTrue(empty.contents.isEmpty())
        assertTrue(empty.canBackUp)
    }

    @Test
    fun `saves of other emulators have no card status and can be backed up as before`() {
        val vita = File(androidData, "org.vita3k.emulator/files/vita/ux0/user/00/savedata/PCSE01505").apply { mkdirs() }
        File(vita, "sce_sys").mkdirs()
        val save = scan().saves.single()
        assertNull(save.cardStatus)
        assertTrue(save.contents.isEmpty())
        assertTrue(save.canBackUp)
    }

    @Test
    fun `without the emulator's folder there are no cards, with an empty memcards folder no saves`() {
        assertTrue(scan().installed.none { it == ps2 })
        memcards.mkdirs()
        val result = scan()
        assertTrue(ps2 in result.installed)
        assertTrue(result.saves.isEmpty())
    }

    @Test
    fun `the line under a card tile says how many games are on it, or why it can't be backed up`() {
        thorCards()
        putCard("Mcd003.ps2", ByteArray(100) { 7 })
        putCard("Mcd004.ps2", card())
        putCard("Mcd005.ps2", card(DMC3, CardSaveSpec("BASLUS-21050GAME", iconSys("Second Game"))))
        val lines = ps2Saves().associate { it.titleId to cardSummary(it) }
        assertEquals("1 game", lines["Mcd001"])
        assertEquals("empty", lines["Mcd002"])
        assertEquals("can't read this card", lines["Mcd003"])
        assertEquals("no games", lines["Mcd004"])
        assertEquals("2 games", lines["Mcd005"])
        // Other saves have no such line.
        File(androidData, "org.vita3k.emulator/files/vita/ux0/user/00/savedata/PCSE01505").mkdirs()
        assertNull(cardSummary(scan().saves.single { it.emulator != ps2 }))
    }

    // --- Back up -----------------------------------------------------------------------------------

    @Test
    fun `a backup is the whole card file, in a folder named after the card, with the usual backup json`() {
        thorCards()
        val card1 = save("Mcd001")
        val dir = store.backUp(card1, time = 1_764_000_000_000)
        assertEquals(File(backupRoot, "PS2 Memory Card 1"), dir.parentFile)
        assertArrayEquals(card1Bytes, File(dir, "save/Mcd001.ps2").readBytes())
        assertEquals(listOf("Mcd001.ps2"), File(dir, "save").list()!!.toList())
        val meta = Json.parseToJsonElement(File(dir, "backup.json").readText()).jsonObject
        assertEquals(listOf("titleId", "name", "emulator", "source", "time", "note"), meta.keys.toList())
        assertEquals("Mcd001", meta.getValue("titleId").jsonPrimitive.content)
        assertEquals("PS2 Memory Card 1", meta.getValue("name").jsonPrimitive.content)
        assertEquals("xyz.aethersx2.android", meta.getValue("emulator").jsonPrimitive.content)
        assertEquals(File(memcards, "Mcd001.ps2").path, meta.getValue("source").jsonPrimitive.content)
        assertEquals("1764000000000", meta.getValue("time").jsonPrimitive.content)
        assertEquals("", meta.getValue("note").jsonPrimitive.content)
        // The next scan finds it.
        assertEquals(listOf(1_764_000_000_000), save("Mcd001").backups.map { it.time })
    }

    @Test
    fun `back up is refused for an unformatted card, and nothing is written`() {
        thorCards()
        try {
            store.backUp(save("Mcd002"))
            fail("an unformatted card must not be backed up")
        } catch (e: IOException) {
            assertEquals("empty", e.message)
        }
        assertFalse(File(backupRoot, "PS2 Memory Card 2").exists())
    }

    @Test
    fun `Back up (n) leaves out cards that can't be backed up`() {
        thorCards()
        val consoles = groupByConsole(groupSaves(scan()), scan().installed)
        val console = consoles.single { it.console == Console.Ps2 }
        val browse = SavesBrowse().open(console).markAll(console)
        assertEquals(listOf("Mcd001"), browse.backupTargets(console).map { it.titleId })
    }

    // --- Restore -----------------------------------------------------------------------------------

    @Test
    fun `restore puts the whole card back, byte for byte, after a before-restore backup of the current card`() {
        thorCards()
        val backup = store.backUp(save("Mcd001"), time = 1_000)
        // Later: a second game is saved on the card.
        val later = card(DMC3, CardSaveSpec("BASLUS-21050GAME", iconSys("Second Game")))
        putCard("Mcd001.ps2", later)
        val now = save("Mcd001")
        assertEquals(2, now.contents.size)
        store.restore(now, now.backups.single { it.dir == backup }, time = 2_000)
        assertArrayEquals(card1Bytes, File(memcards, "Mcd001.ps2").readBytes())
        val after = save("Mcd001")
        assertEquals(listOf("Devil May Cry 3 Special Edition"), after.contents.map { it.title })
        // Newest first: the card as it was before the restore, then the restored backup.
        assertEquals(listOf("before restore", ""), after.backups.map { it.note })
        assertArrayEquals(later, File(after.backups.first().saveDir, "Mcd001.ps2").readBytes())
        assertEquals(listOf("Mcd001.ps2", "Mcd002.ps2"), memcards.list()!!.sorted())
    }

    @Test
    fun `an unformatted card can still get a backup back, and is kept in a before-restore backup first`() {
        putCard("Mcd002.ps2", card(DMC3))
        val backup = store.backUp(save("Mcd002"), time = 1_000)
        putCard("Mcd002.ps2", unformattedCard())
        val empty = save("Mcd002")
        assertEquals(Status.Unformatted, empty.cardStatus)
        assertTrue(empty.emulator.canRestore)
        store.restore(empty, empty.backups.single { it.dir == backup }, time = 2_000)
        assertArrayEquals(card(DMC3), File(memcards, "Mcd002.ps2").readBytes())
        val kept = save("Mcd002").backups.first()
        assertEquals("before restore", kept.note)
        assertArrayEquals(unformattedCard(), File(kept.saveDir, "Mcd002.ps2").readBytes())
    }

    // --- Consoles ----------------------------------------------------------------------------------

    @Test
    fun `the PS2 card can be opened when the emulator is installed, and says so when it is not`() {
        val before = groupByConsole(emptyList(), emptyList()).single { it.console == Console.Ps2 }
        assertEquals(ConsoleState.NotInstalled, before.state)
        thorCards()
        val result = scan()
        val after = groupByConsole(groupSaves(result), result.installed).single { it.console == Console.Ps2 }
        assertEquals(ConsoleState.Ready, after.state)
        assertTrue(after.canOpen)
        assertEquals(listOf("PS2 Memory Card 1", "PS2 Memory Card 2"), after.saves.map { it.name })
        // A card that can't be backed up (and has no backups) doesn't count: it could never be "2 of 2".
        assertEquals("0 of 1 backed up", after.status)
        store.backUp(after.saves.first())
        val backedUp = scan().let { groupByConsole(groupSaves(it), it.installed) }.single { it.console == Console.Ps2 }
        assertEquals("1 of 1 backed up", backedUp.status)
    }
}

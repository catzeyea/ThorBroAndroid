package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.files.Classifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.Locale

/** The save engine on fake folders in a temporary folder (never on a device). */
class SaveEngineTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val androidData get() = File(tmp.root, "Android/data")
    private val backups get() = File(tmp.root, "ThorBro/SaveBackups")

    private fun peanutsSave(id: String) = File(androidData, "dev.nxnative.android.peanuts/files/saves/$id").apply { mkdirs() }.resolve("game.sav").writeText(id)

    // --- New behaviour (these failed with the Switch-only code) ---------------------------------

    @Test
    fun `save folders with title IDs from 0101 to 01FF are listed, system IDs below the application range are not`() {
        peanutsSave("0100646009FBE000")
        peanutsSave("0101000000010000")
        peanutsSave("01FF00000001E000")
        peanutsSave("010000000000100C") // below 0x0100000000010000: a system title
        val ids = SaveFinder(SaveBackups(backups)).find(androidData, emptyMap()).saves.map { it.titleId }
        assertEquals(listOf("0100646009FBE000", "0101000000010000", "01FF00000001E000"), ids)
    }

    @Test
    fun `game names are found for title IDs beyond 0100`() {
        val names = GameNames.namesFromFileNames(listOf("Some Game [0101000000010000][v0].nsp", "Other [01FF00000001E800][v1].nsp"))
        assertEquals("Some Game", names["0101000000010000"])
        assertEquals("Other", names["01FF00000001E000"])
    }

    /** A save that is one file (as melonDS keeps them next to the ROM). */
    private fun fileSave(content: String): Pair<SaveBackups, SaveEntry> {
        val file = File(tmp.root, "ROMs/nds/Game (Europe).sav").apply { parentFile!!.mkdirs(); writeText(content) }
        val emulator = EmulatorSpec(
            "test.file.emulator", "File emulator", "nds",
            RootRule.AppData("files"), UnitRule.FolderPerId(IdRule.SwitchTitleId), NameRule.SwitchTitleIdInRomName,
        )
        return SaveBackups(backups) to SaveEntry("Game (Europe)", "Game", emulator, file, emptyList())
    }

    @Test
    fun `a save that is a single file is backed up into save slash its name`() {
        val (saves, save) = fileSave("v1")
        val dir = saves.backUp(save, time = 1_000)
        assertEquals("v1", File(dir, "save/Game (Europe).sav").readText())
        val index = saves.backupIndex()
        assertEquals(listOf(1_000L), index.getValue(SaveBackups.indexKey("test.file.emulator", "Game (Europe)")).map { it.time })
    }

    @Test
    fun `a backup that fails while copying removes only its own new folder`() {
        val (saves, save) = fileSave("v1")
        val earlier = saves.backUp(save, time = 1_000)
        // A link to nothing in the extdata: the save is copied, then copying the extdata fails.
        val extdata = tmp.newFolder("extdata")
        Files.createSymbolicLink(File(extdata, "broken").toPath(), File(tmp.root, "missing").toPath())

        // Same time as the earlier backup, so the new folder gets the name next to it.
        val result = runCatching { saves.backUp(save.copy(extdata = extdata), time = 1_000) }

        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(listOf(earlier.name), earlier.parentFile!!.list()!!.toList())
        assertEquals("v1", File(earlier, "save/Game (Europe).sav").readText())
    }

    @Test
    fun `a backup of a save with an unreadable subfolder fails and leaves no new folder`() {
        val (saves, fileSave) = fileSave("unused")
        val dir = tmp.newFolder("emulator", "slot")
        File(dir, "game.sav").writeText("v1")
        val save = fileSave.copy(path = dir)
        val earlier = saves.backUp(save, time = 1_000)
        val locked = File(dir, "locked").apply { mkdirs() }
        File(locked, "more.sav").writeText("hidden")
        locked.setReadable(false, false)
        try {
            assumeFalse("permissions don't apply (root)", locked.canRead())

            val result = runCatching { saves.backUp(save, time = 1_000) }

            assertTrue(result.exceptionOrNull() is IOException)
            assertEquals(listOf(earlier.name), earlier.parentFile!!.list()!!.toList())
        } finally {
            locked.setReadable(true, false)
        }
    }

    @Test
    fun `a single file save is restored in place, the current one is backed up first, nothing of ours is left`() {
        val (saves, save) = fileSave("old")
        val file = save.path
        saves.backUp(save, time = 1_000)
        file.writeText("broken")
        val backup = saves.backupIndex().getValue(SaveBackups.indexKey("test.file.emulator", "Game (Europe)")).single()
        saves.restore(save.copy(backups = listOf(backup)), backup, time = 2_000)
        assertTrue(file.isFile)
        assertEquals("old", file.readText())
        assertEquals(listOf(file.name), file.parentFile!!.list()!!.toList())
        val newest = saves.backupIndex().getValue(SaveBackups.indexKey("test.file.emulator", "Game (Europe)")).first()
        assertEquals("before restore", newest.note)
        assertEquals("broken", File(newest.saveDir, file.name).readText())
    }

    @Test
    fun `a file restore stops if an old copy from an earlier restore is still there`() {
        val (saves, save) = fileSave("current")
        val file = save.path
        saves.backUp(save, time = 1_000)
        File(file.parentFile, file.name + ".thorbro-old").writeText("left over")
        val backup = saves.backupIndex().getValue(SaveBackups.indexKey("test.file.emulator", "Game (Europe)")).single()
        assertTrue(runCatching { saves.restore(save, backup, time = 2_000) }.isFailure)
        assertEquals("current", file.readText())
        assertFalse(File(file.parentFile, file.name + ".thorbro-new").exists())
    }

    @Test
    fun `a restore that fails while copying leaves no half copy and the current save as it was`() {
        val (saves, fileSave) = fileSave("unused")
        val dir = tmp.newFolder("emulator", "slot")
        File(dir, "game.sav").writeText("old")
        val save = fileSave.copy(path = dir)
        saves.backUp(save, time = 1_000)
        File(dir, "game.sav").writeText("current")
        val backup = saves.backupIndex().values.single().single()
        // A link to nothing in the backup: copying it fails after the new folder was made.
        Files.createSymbolicLink(File(backup.saveDir, "broken").toPath(), File(tmp.root, "missing").toPath())

        val result = runCatching { saves.restore(save, backup, time = 2_000) }

        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(listOf(dir.name), dir.parentFile!!.list()!!.toList())
        assertEquals("current", File(dir, "game.sav").readText())
        assertFalse(pending.exists())
    }

    private val pending get() = File(backups, SaveBackups.PENDING)

    /** What a restore that was cut off leaves behind: the note, and the old save under its other name. */
    private fun interrupted(file: File): File {
        val old = File(file.parentFile, file.name + SaveBackups.OLD_SUFFIX)
        assertTrue(file.renameTo(old))
        pending.apply { parentFile!!.mkdirs() }.writeText(file.absolutePath)
        return old
    }

    @Test
    fun `a restore cut off between the two moves gets the old save back`() {
        val (saves, save) = fileSave("current")
        val old = interrupted(save.path)
        saves.recover()
        assertEquals("current", save.path.readText())
        assertFalse(old.exists())
        assertFalse(pending.exists())
    }

    @Test
    fun `a restore cut off after the swap removes the old save and can be repeated`() {
        val (saves, save) = fileSave("old")
        val backup = saves.backUp(save, time = 1_000).let { saves.backupIndex().values.single().single() }
        val old = interrupted(save.path)
        save.path.writeText("new")
        saves.recover()
        assertEquals("new", save.path.readText())
        assertFalse(old.exists())
        assertFalse(pending.exists())

        saves.restore(save, backup, time = 2_000)
        assertEquals("old", save.path.readText())
        assertFalse(pending.exists())
    }

    @Test
    fun `an old copy without a note is left alone`() {
        val (saves, save) = fileSave("current")
        val old = File(save.path.parentFile, save.path.name + SaveBackups.OLD_SUFFIX).apply { writeText("left over") }
        saves.recover()
        assertEquals("current", save.path.readText())
        assertEquals("left over", old.readText())
    }

    @Test
    fun `a Peanuts restore writes the save folder and its work copy, and backs up the current one first`() {
        val id = "0100646009FBE000"
        val dir = File(androidData, "dev.nxnative.android.peanuts/files/saves/$id").apply { mkdirs() }
        val work = File(androidData, "dev.nxnative.android.peanuts/files/saves/$id.work").apply { mkdirs() }
        File(dir, "game.sav").writeText("old")
        File(work, "game.sav").writeText("old")
        val saves = SaveBackups(backups)
        val peanuts = SaveFinder(saves).find(androidData, emptyMap()).saves.single { it.emulator.label == "Peanuts" }
        assertTrue(peanuts.emulator.canRestore)
        saves.backUp(peanuts, time = 1_000)
        File(dir, "game.sav").writeText("changed")
        File(work, "game.sav").writeText("changed")
        val backup = saves.backupIndex().getValue(SaveBackups.indexKey(peanuts.emulator.packageName, peanuts.name)).single()
        saves.restore(peanuts.copy(backups = listOf(backup)), backup, time = 2_000)
        assertEquals("old", File(dir, "game.sav").readText())
        assertEquals("old", File(work, "game.sav").readText())
        assertEquals(listOf("$id", "$id.work"), dir.parentFile!!.list()!!.sorted())
    }

    // --- Kept behaviour (these hold the Switch-only code's behaviour) ---------------------------

    private fun golden(name: String): String = javaClass.getResource("/saves/$name")!!.readText()

    /** backup.json without the values that differ per run (the source path and the time). */
    private fun normalized(json: String) = json
        .replace(Regex("\"source\":\"[^\"]*\""), "\"source\":\"-\"")
        .replace(Regex("\"time\":\"[0-9]+\""), "\"time\":\"-\"")

    /** The same fake saves the golden files were made from (Eden without profiles.dat, and Peanuts). */
    private fun goldenSaves(): List<SaveEntry> {
        val nand = File(androidData, "dev.eden.eden_emulator/files/nand")
        File(nand, "user/save/0000000000000000/5D1B4CDA089A581DAA9E48BC2B43C120/0100646009FBE000").apply { mkdirs() }.resolve("progress.dat").writeText("x")
        File(androidData, "dev.nxnative.android.peanuts/files/saves/01007EF00011E000").apply { mkdirs() }.resolve("game.sav").writeText("y")
        val names = mapOf("0100646009FBE000" to "Dead Cells", "01007EF00011E000" to "The Legend of Zelda: Breath of the Wild")
        return SaveFinder(SaveBackups(backups)).find(androidData, names).saves
    }

    @Test
    fun `backup json files written by the Switch-only version are found`() {
        for ((file, game) in listOf("backup-v1-eden.json" to "Dead Cells", "backup-v1-peanuts.json" to "Zelda")) {
            File(backups, "$game/2025-12-01_15-40-00").apply { mkdirs() }.resolve("backup.json").writeText(golden(file))
            File(backups, "$game/2025-12-01_15-40-00/save").mkdirs()
        }
        val saves = goldenSaves()
        val eden = saves.single { it.emulator.label == "Eden" }
        val peanuts = saves.single { it.emulator.label == "Peanuts" }
        assertEquals(1764600000000L, eden.backups.single().time)
        assertEquals("before restore", eden.backups.single().note)
        assertEquals(1764600001000L, peanuts.backups.single().time)
        assertEquals("", peanuts.backups.single().note)
    }

    @Test
    fun `a new backup writes the same backup json as the Switch-only version, apart from source and time`() {
        val store = SaveBackups(backups)
        val saves = goldenSaves()
        val eden = store.backUp(saves.single { it.emulator.label == "Eden" }, time = 5_000, note = "before restore")
        val peanuts = store.backUp(saves.single { it.emulator.label == "Peanuts" }, time = 6_000)
        assertEquals(normalized(golden("backup-v1-eden.json")), normalized(File(eden, "backup.json").readText()))
        assertEquals(normalized(golden("backup-v1-peanuts.json")), normalized(File(peanuts, "backup.json").readText()))
        assertEquals("Dead Cells", eden.parentFile!!.name)
    }

    @Test
    fun `the title ID check sits in the Classifier and covers the whole application range`() {
        assertTrue(Classifier.isApplicationId("0100000000010000"))
        assertTrue(Classifier.isApplicationId("01FFFFFFFFFFFFFF"))
        assertTrue(Classifier.isApplicationId("0101000000010000"))
        assertFalse(Classifier.isApplicationId("010000000000FFFF"))
        assertFalse(Classifier.isApplicationId("0200000000010000"))
        assertFalse(Classifier.isApplicationId("0100646009FBE00"))
        assertFalse(Classifier.isApplicationId("0100646009FBE000.work"))
        assertEquals(Classifier.TitleIdMatch("0100646009FBE000", 11), Classifier.titleIdIn("Dead Cells [0100646009FBE000][v0].xci"))
        assertNull(Classifier.titleIdIn("Tool [010000000000100C].nsp"))
    }

    /** baseTitleId as the Switch-only code computed it (kept here as the reference). */
    private fun oldBaseTitleId(id: String, name: String): Pair<String, Int>? {
        val value = id.toLongOrNull(16) ?: return null
        return when {
            id.endsWith("000") -> id to 0
            Classifier.isTaggedBase(name) -> String.format(Locale.ROOT, "%016X", value and 0xFFFL.inv()) to 0
            id.endsWith("800") -> id.dropLast(3) + "000" to 1
            else -> String.format(Locale.ROOT, "%016X", (value and 0xFFFL.inv()) - 0x1000L) to 2
        }
    }

    @Test
    fun `baseTitleId gives the same result as before for game, update, DLC and BASE IDs`() {
        val cases = listOf(
            "0100646009FBE000" to "", "0100646009FBE800" to "", "0100646009FBF001" to "", "0100646009FBF00A" to "",
            "01007EF00011E800" to "x [BASE]", "01007EF00011E801" to "[BASE]", "0100000000010000" to "",
            "0101000000010800" to "", "01FF00000001F003" to "",
        )
        for ((id, name) in cases) assertEquals("$id $name", oldBaseTitleId(id, name), Classifier.baseTitleId(id, name))
    }

    @Test
    fun `the scan lists the installed emulators, also those without saves, in Emulators ALL order`() {
        peanutsSave("0100646009FBE000")
        File(androidData, "dev.eden.eden_emulator/files").mkdirs() // installed, no NAND, no saves
        val installed = SaveFinder(SaveBackups(backups)).find(androidData, emptyMap(), SavePlaces(installed = setOf(Emulators.MELONDS_PACKAGE))).installed
        assertEquals(listOf("Eden", "Peanuts", "melonDS"), installed.map { it.label })
    }
}

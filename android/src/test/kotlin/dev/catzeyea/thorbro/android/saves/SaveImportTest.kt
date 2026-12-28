package dev.catzeyea.thorbro.android.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Importing a save from an archive or a folder (issue #70). */
class SaveImportTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val work get() = File(tmp.root, "work")
    private val backups get() = SaveBackups(File(tmp.root, "SaveBackups"))

    private fun emulator(unit: UnitRule) = EmulatorSpec(
        "test.import.emulator", "Import emulator", "switch",
        RootRule.AppData("files"), unit, NameRule.SwitchTitleIdInRomName,
    )

    private fun folderSave(): SaveEntry {
        val dir = File(tmp.root, "saves/0100ABCD12345000").apply { mkdirs() }
        File(dir, "slot0.dat").writeText("live")
        return SaveEntry("0100ABCD12345000", "Celeste", emulator(UnitRule.FolderPerId(IdRule.SwitchTitleId)), dir, emptyList())
    }

    private fun fileSave(): SaveEntry {
        val file = File(tmp.root, "ROMs/nds/Game (Europe).sav").apply { parentFile!!.mkdirs(); writeText("live") }
        return SaveEntry("Game (Europe)", "Game", emulator(UnitRule.FolderPerId(IdRule.SwitchTitleId)), file, emptyList())
    }

    private fun zip(name: String, vararg entries: Pair<String, String>): File {
        val file = File(tmp.root, name)
        ZipOutputStream(file.outputStream()).use { out ->
            entries.forEach { (path, text) -> out.putNextEntry(ZipEntry(path)); out.write(text.toByteArray()); out.closeEntry() }
        }
        return file
    }

    private val plenty: (File) -> Long = { Long.MAX_VALUE / 2 }

    @Test
    fun `a zip with the save files becomes a new backup and the live save stays`() {
        val save = folderSave()
        val archive = zip("celeste-save.zip", "slot0.dat" to "from zip", "profile/p.dat" to "p")
        val result = SaveImport.import(archive, save, backups, work, time = 5_000, freeSpace = plenty) as SaveImport.Result.Added
        assertEquals("from zip", File(result.backup, "save/slot0.dat").readText())
        assertEquals("p", File(result.backup, "save/profile/p.dat").readText())
        assertEquals("live", File(save.path, "slot0.dat").readText())
        assertTrue(archive.exists())
        val indexed = backups.backupIndex().getValue(SaveBackups.indexKey("test.import.emulator", "0100ABCD12345000")).single()
        assertEquals("imported from celeste-save.zip", indexed.note)
        assertTrue(!work.exists() || work.list()!!.isEmpty())
    }

    @Test
    fun `a wrapper folder named like the title ID is stripped`() {
        val save = folderSave()
        val archive = zip("w.zip", "0100ABCD12345000/slot0.dat" to "wrapped")
        val result = SaveImport.import(archive, save, backups, work, time = 5_000, freeSpace = plenty) as SaveImport.Result.Added
        assertEquals("wrapped", File(result.backup, "save/slot0.dat").readText())
    }

    @Test
    fun `a folder works like an archive`() {
        val save = folderSave()
        val folder = tmp.newFolder("Download", "celeste")
        File(folder, "slot0.dat").writeText("from folder")
        val result = SaveImport.import(folder, save, backups, work, time = 5_000) as SaveImport.Result.Added
        assertEquals("from folder", File(result.backup, "save/slot0.dat").readText())
        assertEquals("from folder", File(folder, "slot0.dat").readText())
    }

    @Test
    fun `a save file takes one file of the same type under the live name`() {
        val save = fileSave()
        val archive = zip("nds.zip", "My Game.sav" to "imported")
        val result = SaveImport.import(archive, save, backups, work, time = 5_000, freeSpace = plenty) as SaveImport.Result.Added
        assertEquals("imported", File(result.backup, "save/Game (Europe).sav").readText())
        // And the normal restore finds it.
        val backup = backups.backupIndex().getValue(SaveBackups.indexKey("test.import.emulator", "Game (Europe)")).single()
        backups.restore(save.copy(backups = listOf(backup)), backup, time = 6_000)
        assertEquals("imported", save.path.readText())
    }

    @Test
    fun `a loose file of the same type is taken as it is and stays`() {
        val save = fileSave()
        val loose = File(tmp.newFolder("Download"), "My Game.SAV").apply { writeText("loose") }
        val result = SaveImport.import(loose, save, backups, work, time = 5_000) as SaveImport.Result.Added
        assertEquals("loose", File(result.backup, "save/Game (Europe).sav").readText())
        assertEquals("loose", loose.readText())
        assertEquals("live", save.path.readText())
    }

    @Test
    fun `a loose file of another type or for a save folder is rejected`() {
        val dl = tmp.newFolder("Download")
        val other = File(dl, "card.ps2").apply { writeText("x") }
        val loose = File(dl, "slot0.dat").apply { writeText("x") }
        assertTrue(SaveImport.import(other, fileSave(), backups, work, time = 5_000) is SaveImport.Result.Rejected)
        assertTrue(SaveImport.import(loose, folderSave(), backups, work, time = 5_000) is SaveImport.Result.Rejected)
        assertTrue(backups.backupIndex().isEmpty())
    }

    @Test
    fun `wrong content is rejected and nothing is added`() {
        val save = fileSave()
        val two = zip("two.zip", "a.sav" to "1", "b.sav" to "2")
        val wrongType = zip("type.zip", "a.txt" to "1")
        val empty = tmp.newFolder("empty")
        listOf(two, wrongType, empty).forEach {
            assertTrue(it.name, SaveImport.import(it, save, backups, work, time = 5_000, freeSpace = plenty) is SaveImport.Result.Rejected)
        }
        val notArchive = File(tmp.root, "x.rar").apply { writeText("x") }
        assertTrue(SaveImport.import(notArchive, save, backups, work, time = 5_000) is SaveImport.Result.Rejected)
        assertTrue(backups.backupIndex().isEmpty())
        assertTrue(!File(tmp.root, "SaveBackups").exists() || File(tmp.root, "SaveBackups").walkTopDown().none { it.isFile })
    }
}

class SaveImportCandidatesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `candidates are archives and folders, newest first, without hidden or other files`() {
        val dl = tmp.newFolder("Download")
        val old = File(dl, "old.zip").apply { writeText("z"); setLastModified(1_000_000) }
        val folder = File(dl, "save folder").apply { mkdirs(); setLastModified(3_000_000) }
        val seven = File(dl, "new.7z").apply { writeText("z"); setLastModified(5_000_000) }
        File(dl, "notes.txt").writeText("x")
        File(dl, "game.rar").writeText("x")
        File(dl, ".hidden.zip").writeText("x")
        assertEquals(listOf(seven, folder, old), SaveImport.candidates(dl, save(folderSave = true)))
    }

    @Test
    fun `a save file also offers loose files with its extension in any case`() {
        val dl = tmp.newFolder("Download")
        val lower = File(dl, "a.sav").apply { writeText("x"); setLastModified(1_000_000) }
        val upper = File(dl, "B.SAV").apply { writeText("x"); setLastModified(3_000_000) }
        File(dl, "card.ps2").writeText("x")
        File(dl, "a.sav.txt").writeText("x")
        File(dl, "sav").writeText("x")
        File(dl, ".hidden.sav").writeText("x")
        assertEquals(listOf(upper, lower), SaveImport.candidates(dl, save(folderSave = false)))
    }

    /** A save that is a folder, or one `.sav` file, outside of Download. */
    private fun save(folderSave: Boolean): SaveEntry {
        val path = if (folderSave) tmp.newFolder("live") else tmp.newFile("Game.sav")
        val emulator = EmulatorSpec(
            "test.import.emulator", "Import emulator", "switch",
            RootRule.AppData("files"), UnitRule.FolderPerId(IdRule.SwitchTitleId), NameRule.SwitchTitleIdInRomName,
        )
        return SaveEntry("Game", "Game", emulator, path, emptyList())
    }
}

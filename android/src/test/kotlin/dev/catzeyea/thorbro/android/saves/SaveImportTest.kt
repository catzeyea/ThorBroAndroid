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
    fun `macOS and Windows leftovers don't get into a save folder backup`() {
        val save = folderSave()
        val archive = zip(
            "mac.zip",
            "0100ABCD12345000/slot0.dat" to "zipped", "0100ABCD12345000/.DS_Store" to "x",
            "__MACOSX/0100ABCD12345000/._slot0.dat" to "x", "Thumbs.db" to "x",
        )
        val folder = tmp.newFolder("Download", "mac")
        File(folder, "0100ABCD12345000").mkdirs()
        File(folder, "0100ABCD12345000/slot0.dat").writeText("copied")
        File(folder, "__MACOSX").mkdirs()
        File(folder, "__MACOSX/._slot0.dat").writeText("x")
        File(folder, "desktop.ini").writeText("x")
        listOf(archive to "zipped", folder to "copied").forEach { (source, text) ->
            val result = SaveImport.import(source, save, backups, work, time = 5_000, freeSpace = plenty) as SaveImport.Result.Added
            val saveDir = File(result.backup, "save")
            assertEquals(listOf("slot0.dat"), saveDir.walkTopDown().drop(1).map { it.name }.toList())
            assertEquals(text, File(saveDir, "slot0.dat").readText())
        }
        assertTrue(File(folder, "__MACOSX/._slot0.dat").exists())
        assertTrue(File(folder, "desktop.ini").exists())
        assertTrue(!work.exists() || work.list()!!.isEmpty())
    }

    @Test
    fun `leftovers don't count as a second save file`() {
        val save = fileSave()
        val archive = zip("mac.zip", "spiel.sav" to "imported", "._spiel.sav" to "x", "__MACOSX/._spiel.sav" to "x")
        val result = SaveImport.import(archive, save, backups, work, time = 5_000, freeSpace = plenty) as SaveImport.Result.Added
        assertEquals("imported", File(result.backup, "save/Game (Europe).sav").readText())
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
        assertEquals(listOf(seven, folder, old), SaveImport.candidates(dl))
    }
}

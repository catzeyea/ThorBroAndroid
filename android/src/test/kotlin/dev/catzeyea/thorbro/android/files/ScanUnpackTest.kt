package dev.catzeyea.thorbro.android.files

import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Scan with archives (issue #72): 7z is looked into and unpacked like zip. */
class ScanUnpackTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val later = System.currentTimeMillis() + 10 * ScanPlanner.RECENT_MILLIS

    private fun sevenZ(dir: File, name: String, entry: String): File {
        val file = File(dir, name)
        val src = File(tmp.root, "src-$entry").also { it.writeText("data") }
        SevenZOutputFile(file).use { out ->
            out.putArchiveEntry(out.createArchiveEntry(src, entry))
            out.write("data".toByteArray())
            out.closeArchiveEntry()
        }
        return file
    }

    @Test
    fun `a 7z with a Switch update inside is sorted like the update and marked for unpacking`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        sevenZ(dl, "Update.7z", "Celeste [0100ABCD12345800][v1].nsp")
        val item = ScanPlanner.plan(dl, lib, later, { _, _, _ -> false }).items.single()
        assertEquals(ScanGroup.Updates, item.group)
        assertTrue(item.extract)
        assertEquals(File(File(lib.path, "switch"), "update"), item.target)
        assertTrue(item.onByDefault)
    }

    @Test
    fun `a sub folder with an archive is listed file by file, never moved as a whole`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        val sub = File(dl, "pack").also { it.mkdirs() }
        sevenZ(sub, "A.7z", "Celeste [0100ABCD12345800][v1].nsp")
        sevenZ(sub, "B.7z", "Other [0100ABCD22345800][v1].nsp")
        val result = ScanPlanner.plan(dl, lib, later, { _, _, _ -> false })
        assertEquals(2, result.items.size)
        assertTrue(result.items.all { it.extract && it.file.parentFile == sub })
        assertFalse(result.items.any { it.file == sub })
    }
}

class ExtractUndoTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `undo of an unpacking hands the created folder to the trash callback and leaves the archive`() {
        val archive = File(tmp.root, "Game.zip").also { it.writeText("zip") }
        val created = tmp.newFolder("gba", "Game")
        File(created, "Game.gba").writeText("rom")
        val log = MoveLog(File(tmp.root, "logs/moves-test.jsonl"))
        log.begin(tmp.root, 1L)
        log.moved(MoveLog.Entry(archive, created, 3, copied = false, kind = MoveLog.Kind.Extract))
        assertTrue(log.isUndoable)

        val seen = mutableListOf<File>()
        val result = Undo.run(log, FileMover(sameStorage = { _, _ -> true }), trashExtracted = { seen += it; true })
        assertEquals(listOf(created), seen)
        assertEquals(1, result.restored)
        assertTrue(result.problems.isEmpty())
        assertTrue(archive.exists())
        assertTrue(log.isUndone)
    }

    /** Unpacks a 7z, moves it to the Trash and logs both steps, like a scan with "delete archive". */
    private fun unpackAndTrash(): Triple<MoveLog, File, File> {
        val root = tmp.newFolder("storage")
        val dl = File(root, "Download").also { it.mkdirs() }
        val archive = File(dl, "Game.7z")
        val src = tmp.newFile("Game.gba").also { it.writeText("data") }
        SevenZOutputFile(archive).use { out ->
            out.putArchiveEntry(out.createArchiveEntry(src, "Game.gba"))
            out.write("data".toByteArray())
            out.closeArchiveEntry()
        }
        val unpacked = Unpacker.extract(archive, File(root, "ROMs/gba"), cancelled = { false }) as Unpacker.Result.Done
        val log = MoveLog(File(tmp.root, "logs/moves-test.jsonl"))
        log.begin(dl, 1L)
        log.moved(MoveLog.Entry(archive, unpacked.created, unpacked.bytes, copied = false, kind = MoveLog.Kind.Extract))
        val trashed = Trash({ _, _ -> true }).moveIn(archive, listOf(root)) as Trash.Result.Trashed
        log.moved(MoveLog.Entry(archive, trashed.item.file, trashed.item.file.length(), copied = false, kind = MoveLog.Kind.TrashedArchive))
        return Triple(log, archive, trashed.item.file)
    }

    @Test
    fun `undo brings a trashed archive back to its old place`() {
        val (log, archive, inTrash) = unpackAndTrash()
        assertFalse(archive.exists())
        assertEquals(1, MoveHistory.batch(log)?.count)

        val result = Undo.run(log, FileMover(sameStorage = { _, _ -> true }), trashExtracted = { it.deleteRecursively() })
        assertTrue(archive.isFile)
        assertFalse(inTrash.exists())
        assertEquals(1, result.restored)
        assertTrue(result.problems.isEmpty())
    }

    @Test
    fun `undo reports an archive that is no longer in the trash`() {
        val (log, archive, inTrash) = unpackAndTrash()
        assertTrue(inTrash.delete())

        val result = Undo.run(log, FileMover(sameStorage = { _, _ -> true }), trashExtracted = { it.deleteRecursively() })
        assertFalse(archive.exists())
        assertEquals(1, result.problems.size)
    }

    @Test
    fun `without a trash the unpacked files are kept and reported`() {
        val created = tmp.newFolder("Game")
        val log = MoveLog(File(tmp.root, "logs/moves-test.jsonl"))
        log.begin(tmp.root, 1L)
        log.moved(MoveLog.Entry(File(tmp.root, "Game.zip"), created, 3, copied = false, kind = MoveLog.Kind.Extract))
        val result = Undo.run(log, FileMover(sameStorage = { _, _ -> true }))
        assertEquals(0, result.restored)
        assertEquals(1, result.problems.size)
        assertTrue(created.isDirectory)
    }
}

package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.files.Transfer.Mode
import dev.catzeyea.thorbro.android.files.Transfer.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files

class TransferTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val sameFs: (File, File) -> Boolean = { _, _ -> true }
    private val otherFs: (File, File) -> Boolean = { _, _ -> false }

    private fun transfer(fs: (File, File) -> Boolean, log: MoveLog? = null, cancelled: () -> Boolean = { false }) =
        Transfer(fs, cancelled, record = { log?.moved(it) })

    private fun newLog(op: String): MoveLog = MoveLog.create(File(tmp.root, "logs"), 1_700_000_000_000).also { it.begin(tmp.root, 1, op) }

    /** Relative path -> content of every file below [dir], plus empty folders. */
    private fun tree(dir: File): Map<String, String> =
        dir.walkTopDown().filter { it != dir && (it.isFile || it.list()?.isEmpty() == true) }
            .associate { it.relativeTo(dir).path to if (it.isFile) it.readText() else "<dir>" }

    private fun sampleFolder(parent: File): File {
        val dir = File(parent, "Album")
        TestFiles.file(dir, "a.png", "A".toByteArray())
        TestFiles.file(dir, ".nomedia", "".toByteArray())
        TestFiles.file(File(dir, "sub"), "b.txt", "B".toByteArray())
        File(dir, "empty").mkdirs()
        return dir
    }

    @Test
    fun `keep both names count up and keep the extension`() {
        val taken = mutableSetOf("a.txt")
        assertEquals("b.txt", FileNames.keepBoth("b.txt", false) { it in taken })
        assertEquals("a (2).txt", FileNames.keepBoth("a.txt", false) { it in taken })
        taken += "a (2).txt"
        assertEquals("a (3).txt", FileNames.keepBoth("a.txt", false) { it in taken })
        assertEquals("a (3).txt", FileNames.keepBoth("a (2).txt", false) { it in taken })
        assertEquals("notes (2)", FileNames.keepBoth("notes", false) { it == "notes" })
        assertEquals(".nomedia (2)", FileNames.keepBoth(".nomedia", false) { it == ".nomedia" })
        assertEquals("archive.tar (2).gz", FileNames.keepBoth("archive.tar.gz", false) { it == "archive.tar.gz" })
        assertEquals("v1.2 (2)", FileNames.keepBoth("v1.2", true) { it == "v1.2" })
    }

    @Test
    fun `copy keeps the source, never overwrites and adds a counter`() {
        val src = TestFiles.file(tmp.newFolder("dl"), "a.txt", "NEW".toByteArray())
        val target = tmp.newFolder("target")
        TestFiles.file(target, "a.txt", "OLD".toByteArray())
        for (fs in listOf(sameFs, otherFs)) {
            val result = transfer(fs).run(src, target, Mode.Copy) as Result.Done
            assertEquals("NEW", result.to.readText())
            assertEquals("NEW", src.readText())
        }
        assertEquals("OLD", File(target, "a.txt").readText())
        assertEquals(setOf("a.txt", "a (2).txt", "a (3).txt"), target.list()!!.toSet())
        assertEquals(src.lastModified(), File(target, "a (2).txt").lastModified())
    }

    @Test
    fun `copy into the same folder makes a second file`() {
        val dir = tmp.newFolder("dl")
        val src = TestFiles.file(dir, "a.txt", "A".toByteArray())
        assertEquals("a (2).txt", (transfer(sameFs).run(src, dir, Mode.Copy) as Result.Done).to.name)
        assertEquals("A", src.readText())
    }

    @Test
    fun `cut never overwrites on either file system`() {
        for ((i, fs) in listOf(sameFs, otherFs).withIndex()) {
            val src = TestFiles.file(tmp.newFolder("dl$i"), "a.txt", "NEW".toByteArray())
            val target = tmp.newFolder("t$i")
            TestFiles.file(target, "a.txt", "OLD".toByteArray())
            val result = transfer(fs).run(src, target, Mode.Cut) as Result.Done
            assertEquals("a (2).txt", result.to.name)
            assertEquals("OLD", File(target, "a.txt").readText())
            assertEquals("NEW", result.to.readText())
            assertFalse(src.exists())
            assertEquals(setOf("a.txt", "a (2).txt"), target.list()!!.toSet()) // no .thorbro-copy left
        }
    }

    @Test
    fun `a folder is copied with hidden files and empty folders, the source stays`() {
        val src = sampleFolder(tmp.newFolder("internal"))
        val before = tree(src)
        val target = tmp.newFolder("sd")
        val log = newLog("copy")
        val result = transfer(otherFs, log).run(src, target, Mode.Copy) as Result.Done
        assertEquals(before, tree(result.to))
        assertEquals(before, tree(src))
        assertFalse(log.isUndoable) // undoing a copy would be a delete: not before Stage 4
        assertTrue(log.entries().none { it.kind == MoveLog.Kind.Move })
    }

    @Test
    fun `a folder is not copied into itself, a cut into its own folder does nothing`() {
        val src = sampleFolder(tmp.newFolder("internal"))
        assertEquals("Can't put a folder into itself", (transfer(sameFs).run(src, src, Mode.Copy) as Result.Skipped).reason)
        assertEquals("Can't put a folder into itself", (transfer(sameFs).run(src, File(src, "sub"), Mode.Cut) as Result.Skipped).reason)
        assertEquals("Already in this folder", (transfer(sameFs).run(src, src.parentFile!!, Mode.Cut) as Result.Skipped).reason)
        assertTrue(File(src, "sub/b.txt").exists())
    }

    @Test
    fun `cut of a folder on the same file system is one rename, undo puts it back`() {
        val src = sampleFolder(tmp.newFolder("internal"))
        val before = tree(src)
        val log = newLog("move")
        val result = transfer(sameFs, log).run(src, tmp.newFolder("target"), Mode.Cut) as Result.Done
        assertFalse(src.exists())
        assertEquals(before, tree(result.to))
        assertEquals(1, log.entries().size)
        val undo = Undo.run(log, FileMover(sameStorage = sameFs))
        assertTrue(undo.problems.isEmpty())
        assertEquals(before, tree(src))
        assertFalse(result.to.exists())
    }

    @Test
    fun `cut of a folder to another file system moves file by file, undo restores the tree`() {
        val src = sampleFolder(tmp.newFolder("internal"))
        val before = tree(src)
        val target = tmp.newFolder("sd")
        TestFiles.file(target, "keep.txt", "K".toByteArray())
        val log = newLog("move")
        val result = transfer(otherFs, log).run(src, target, Mode.Cut) as Result.Done
        assertFalse(src.exists())
        assertEquals(before, tree(result.to))
        assertTrue(log.isUndoable)

        val undo = Undo.run(log, FileMover(sameStorage = otherFs))
        assertEquals(listOf<String>(), undo.problems)
        assertEquals(before, tree(src))
        assertEquals(listOf("keep.txt"), target.list()!!.toList())
    }

    @Test
    fun `cancel during a copy rolls the file back and keeps the source`() {
        val bytes = ByteArray(5_000_000) { (it % 251).toByte() }
        val src = TestFiles.file(tmp.newFolder("dl"), "big.bin", bytes)
        val target = tmp.newFolder("sd")
        val log = newLog("move")
        var checks = 0
        val result = transfer(otherFs, log) { ++checks > 2 }.run(src, target, Mode.Cut)
        assertEquals(Result.Cancelled(src), result)
        assertTrue(src.readBytes().contentEquals(bytes))
        assertEquals(0, target.list()!!.size) // no partial copy, no .thorbro-copy
        assertTrue(log.entries().isEmpty())
    }

    @Test
    fun `cancel between files of a folder stops there`() {
        val src = sampleFolder(tmp.newFolder("internal"))
        var checks = 0
        val result = transfer(otherFs) { ++checks > 1 }.run(src, tmp.newFolder("sd"), Mode.Copy)
        assertTrue(result is Result.Cancelled)
        assertEquals("A", File(src, "a.png").readText())
    }

    @Test
    fun `a full card stops the batch, removes the partial copy, keeps the source`() {
        val bytes = ByteArray(3_000_000) { 7 }
        val dir = File(tmp.newFolder("internal"), "Big")
        val first = TestFiles.file(dir, "1.bin", bytes)
        val second = TestFiles.file(dir, "2.bin", bytes)
        val target = tmp.newFolder("sd")
        var checks = 0
        // The cancel check runs inside the copy loop: an exception there acts like a failed write.
        val full = { if (++checks == 3) throw IOException("write failed: ENOSPC (No space left on device)") else false }
        val result = transfer(otherFs, cancelled = full).run(dir, target, Mode.Cut)
        assertEquals("No space left on the target", (result as Result.Failed).reason)
        assertTrue(first.readBytes().contentEquals(bytes))
        assertTrue(second.readBytes().contentEquals(bytes))
        assertEquals(listOf<String>(), File(target, "Big").list()!!.toList())
    }

    @Test
    fun `a file that grows while it is copied fails and leaves nothing behind`() {
        val dl = tmp.newFolder("dl")
        val src = TestFiles.file(dl, "growing.bin", ByteArray(3_000_000) { 1 })
        val target = tmp.newFolder("sd")
        var appended = false
        val mover = FileMover(sameStorage = otherFs)
        val outcome = mover.moveTo(src, File(target, "growing.bin")) {
            if (!appended) {
                appended = true
                src.appendBytes(ByteArray(10))
            }
        }
        assertEquals("Changed while copying", (outcome as MoveOutcome.Failed).reason)
        assertEquals(3_000_010L, src.length())
        assertEquals(0, target.list()!!.size)
    }

    @Test
    fun `a cut whose original can't be removed keeps both and stops`() {
        val dl = tmp.newFolder("dl")
        val src = TestFiles.file(dl, "a.txt", "A".toByteArray())
        dl.setWritable(false)
        try {
            val log = newLog("move")
            val result = transfer(otherFs, log).run(src, tmp.newFolder("sd"), Mode.Cut)
            assertEquals("Copied, but the original could not be removed", (result as Result.Failed).reason)
            assertEquals("A", src.readText())
            assertEquals(MoveLog.Kind.Copy, log.entries().single().kind)
        } finally {
            dl.setWritable(true)
        }
    }

    @Test
    fun `links inside a folder are not followed`() {
        val src = sampleFolder(tmp.newFolder("internal"))
        val outside = TestFiles.file(tmp.newFolder("secret"), "s.txt", "S".toByteArray())
        Files.createSymbolicLink(File(src, "link").toPath(), outside.toPath())
        val t = transfer(otherFs)
        val result = t.run(src, tmp.newFolder("sd"), Mode.Copy) as Result.Done
        assertFalse(File(result.to, "link").exists())
        assertEquals(listOf("link: link, not copied"), t.problems)
    }

    @Test
    fun `bytes to write, free space and FAT32`() {
        val src = TestFiles.file(tmp.newFolder("dl"), "a.bin", ByteArray(1000))
        val folder = sampleFolder(tmp.newFolder("p"))
        val target = tmp.newFolder("t")
        assertEquals(0L, Transfer.bytesToWrite(listOf(src), target, Mode.Cut, sameFs))
        assertEquals(1000L, Transfer.bytesToWrite(listOf(src), target, Mode.Cut, otherFs))
        assertEquals(1002L, Transfer.bytesToWrite(listOf(src, folder), target, Mode.Copy, sameFs))
        assertEquals(Transfer.Totals(2, 3, 2), Transfer.sizeOf(folder))
        assertEquals(1000L, Transfer.largestFile(listOf(src, folder)))

        assertNull(Transfer.preflight(1_000_000, 100_000_000, 10, fat32 = false))
        assertNotNull(Transfer.preflight(50_000_000, 100_000_000, 10, fat32 = false)) // the reserve does not fit
        // Nothing to write (cut on the same storage): a full card is no reason to refuse.
        assertNull(Transfer.preflight(0, Transfer.RESERVE - 1, 10, fat32 = false))
        assertNull(Transfer.preflight(0, 0, 10, fat32 = false))
        assertNotNull(Transfer.preflight(1, Transfer.RESERVE - 1, 1, fat32 = false))
        assertNotNull(Transfer.preflight(0, 0, 5_000_000_000, fat32 = true)) // FAT32 is still checked
        val fat = Transfer.preflight(5_000_000_000, 100_000_000_000, 5_000_000_000, fat32 = true)
        assertEquals("A file is larger than 4 GB, which this card (FAT32) can't hold", fat)
        assertNull(Transfer.preflight(5_000_000_000, 100_000_000_000, 5_000_000_000, fat32 = false))
    }

    @Test
    fun `old logs without op still read and undo`() {
        val dl = tmp.newFolder("dl")
        val moved = TestFiles.file(tmp.newFolder("lib"), "a.nsp", "A".toByteArray())
        val logDir = File(tmp.root, "logs2").apply { mkdirs() }
        val file = File(logDir, "moves-2026-11-01_10-00-00.jsonl")
        file.writeText(
            """{"type":"batch","time":1,"folder":"${dl.path}"}""" + "\n" +
                """{"type":"move","from":"${File(dl, "a.nsp").path}","to":"${moved.path}","size":1,"copied":false}""" + "\n",
        )
        val log = MoveLog.lastUndoable(logDir)!!
        assertEquals(1, Undo.run(log, FileMover(sameStorage = sameFs)).restored)
        assertEquals("A", File(dl, "a.nsp").readText())
    }
}

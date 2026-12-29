package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MoveHistoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val logs get() = File(tmp.root, "logs")

    private fun log(time: Long, op: String, folder: String, target: String?, files: Int, kind: MoveLog.Kind = MoveLog.Kind.Move): MoveLog {
        val log = MoveLog.create(logs, time)
        log.begin(File(folder), time, op, target?.let(::File))
        repeat(files) { i -> log.moved(MoveLog.Entry(File("$folder/f$i"), File("${target ?: "/ROMs/x"}/f$i"), 10, copied = false, kind = kind)) }
        return log
    }

    @Test
    fun `kinds, counts and titles are read from the log`() {
        log(1_700_000_000_000, "move", "/sdcard/Download", null, 3)
        log(1_700_000_100_000, "move", "/sdcard/Download", "/sdcard/ROMs/switch", 1)
        log(1_700_000_200_000, "copy", "/sdcard/Pictures", "/sdcard/Backup", 2, MoveLog.Kind.Copy)

        val batches = MoveHistory.recent(logs)

        assertEquals(listOf(MoveHistory.Kind.Copy, MoveHistory.Kind.Cut, MoveHistory.Kind.Scan), batches.map { it.kind })
        assertEquals(listOf("Copy to Backup: 2 files", "Move to switch: 1 file", "Scan of Download: 3 files"), batches.map(MoveHistory::title))
        assertEquals(1_700_000_000_000, batches.last().time)
        assertEquals(30L, batches.last().bytes)
    }

    @Test
    fun `empty batches are left out and the list is limited`() {
        log(1_700_000_000_000, "move", "/a", null, 0)
        (1..6).forEach { log(1_700_000_000_000 + it * 1000L, "move", "/a", null, 1) }

        val batches = MoveHistory.recent(logs)

        assertEquals(MoveHistory.SHOWN, batches.size)
        assertTrue(batches.all { it.count == 1 })
    }

    @Test
    fun `undo goes to the newest batch that is not undone, never to a copy`() {
        log(1_700_000_000_000, "move", "/a", null, 1)
        val newest = log(1_700_000_100_000, "move", "/b", null, 1)
        assertEquals(newest.file, MoveHistory.undoTarget(MoveHistory.recent(logs))?.log?.file)

        newest.undone(1_700_000_200_000)
        val after = MoveHistory.recent(logs)
        assertTrue(after.first().undone)
        assertFalse(after.first().undoable)
        assertEquals("/a", MoveHistory.undoTarget(after)?.folder)

        log(1_700_000_300_000, "copy", "/c", "/d", 1, MoveLog.Kind.Copy)
        assertNull(MoveHistory.undoTarget(MoveHistory.recent(logs)))
    }

    @Test
    fun `paths under storage need their storage, others don't`() {
        val internal = File("/storage/emulated/0")
        val card = File("/storage/ABCD-1234")
        fun entry(from: String, to: String) = MoveLog.Entry(File(from), File(to), 1, copied = false)
        val toCard = listOf(entry("/storage/emulated/0/Download/a", "/storage/ABCD-1234/ROMs/a"))
        val fromCard = listOf(entry("/storage/ABCD-1234/a", "/storage/emulated/0/a"))

        assertTrue(MoveLog.storagesPresent(toCard, listOf(internal, card)))
        assertFalse(MoveLog.storagesPresent(toCard, listOf(internal)))
        assertFalse(MoveLog.storagesPresent(fromCard, listOf(internal)))
        assertTrue(MoveLog.storagesPresent(listOf(entry("/tmp/a", "/tmp/b")), emptyList()))
    }

    @Test
    fun `undo without the SD card does nothing and stays possible`() {
        val log = log(1_700_000_000_000, "move", "/storage/emulated/0/Download", "/storage/ABCD-1234/ROMs", 2)
        val before = log.file.readText()

        val result = Undo.run(log, FileMover(sameStorage = { _, _ -> true }), roots = listOf(File("/storage/emulated/0")))

        assertTrue(result.storageMissing)
        assertEquals(0, result.restored)
        assertEquals(before, log.file.readText())
        assertTrue(log.isUndoable)
    }

    @Test
    fun `no log folder means no history`() {
        assertTrue(MoveHistory.recent(File(tmp.root, "missing")).isEmpty())
    }
}

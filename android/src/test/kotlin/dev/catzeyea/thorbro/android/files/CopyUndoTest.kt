package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CopyUndoTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val sameFs: (File, File) -> Boolean = { _, _ -> true }

    /** Copies [sources] into [target] like Paste does, with a "copy" batch log. */
    private fun copy(sources: List<File>, target: File): MoveLog {
        val log = MoveLog.create(File(tmp.root, "logs"), 1_700_000_000_000)
        log.begin(sources.first().parentFile!!, 1, "copy", target)
        val transfer = Transfer(sameFs, record = { log.moved(it) })
        sources.forEach { transfer.run(it, target, Transfer.Mode.Copy) }
        return log
    }

    @Test
    fun `the created paths are the top-level copies, a copied folder goes as a whole`() {
        val src = tmp.newFolder("src")
        val folder = File(src, "Album").apply { TestFiles.file(File(this, "sub"), "b.txt") }
        val file = TestFiles.file(src, "a.txt")
        val target = tmp.newFolder("dst")
        TestFiles.file(target, "a.txt") // the copy becomes "a (2).txt"
        val log = copy(listOf(folder, file), target)

        assertTrue(log.isCopyUndoable)
        assertFalse(log.isUndoable)
        assertEquals(listOf(File(target, "Album"), File(target, "a (2).txt")), CopyUndo.created(log))
    }

    @Test
    fun `undo of a copy into ROMs trashes exactly the created paths, never what was there`() {
        val root = tmp.newFolder("emulated", "0")
        val roms = File(root, "ROMs")
        val snes = File(roms, "snes").apply { TestFiles.file(this, "game.sfc") }
        val systems = TestFiles.file(roms, "systems.txt")
        val src = File(root, "Download").apply { mkdirs() }
        val copiedFolder = File(src, "snes").apply { TestFiles.file(this, "other.sfc") }
        val copiedFile = TestFiles.file(src, "systems.txt")
        val log = copy(listOf(copiedFolder, copiedFile), roms)
        val created = CopyUndo.created(log)
        assertEquals(listOf(File(roms, "snes (2)"), File(roms, "systems (2).txt")), created)

        val trash = Trash(sameFs)
        val results = created.map { trash.moveIn(it, listOf(root), createdByBatch = true) }

        assertTrue(results.all { it is Trash.Result.Trashed })
        assertTrue(File(snes, "game.sfc").exists())
        assertTrue(systems.exists())
        assertFalse(File(roms, "snes (2)").exists())
        assertEquals(setOf("snes (2)", "systems (2).txt"), File(root, "ThorBro/trash/files").list()!!.toSet())
        // Without the log's proof the same places stay protected.
        assertTrue(trash.moveIn(snes, listOf(root)) is Trash.Result.Refused)
        assertTrue(trash.moveIn(systems, listOf(root)) is Trash.Result.Refused)
    }

    @Test
    fun `an undone copy batch can't be undone again`() {
        val src = tmp.newFolder("src")
        val log = copy(listOf(TestFiles.file(src, "a.txt")), tmp.newFolder("dst"))
        log.undone(2)
        assertFalse(log.isCopyUndoable)
    }
}

package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MarksTest {

    private val dir = File("/storage/emulated/0/Download/ThorBro-test")
    private fun f(name: String, size: Long = 0) = FileEntry(File(dir, name), isDir = false, size = size, modified = 0)
    private fun d(name: String) = FileEntry(File(dir, name), isDir = true, size = 0, modified = 0)

    private val a = f("a.png", 1_200_000)
    private val b = f("b.png", 1_400_000)
    private val c = f("c.png", 1_100_000)
    private val folder = d("Switch")
    private val entries = listOf(folder, a, b, c)

    @Test
    fun `X toggles one mark`() {
        val one = Marks.toggle(emptySet(), a.file)
        assertEquals(setOf(a.file), one)
        assertEquals(emptySet<File>(), Marks.toggle(one, a.file))
    }

    @Test
    fun `mark all adds what is shown, mark all is done when everything is marked`() {
        val marked = Marks.all(setOf(a.file), listOf(b, c))
        assertEquals(setOf(a.file, b.file, c.file), marked)
        assertTrue(Marks.allMarked(marked, listOf(a, b, c)))
        assertFalse(Marks.allMarked(marked, entries))
        assertFalse(Marks.allMarked(emptySet(), emptyList()))
    }

    @Test
    fun `marks of entries that are gone are dropped after a refresh`() {
        assertEquals(setOf(b.file), Marks.prune(setOf(a.file, b.file), listOf(folder, b, c)))
    }

    @Test
    fun `the selection bar text`() {
        assertEquals("3 selected · 3.7 MB", Marks.summary(setOf(a.file, b.file, c.file), entries, entries))
        assertEquals("2 selected · 1.2 MB + 1 folder", Marks.summary(setOf(a.file, folder.file), entries, entries))
        assertEquals("1 selected · 1 folder", Marks.summary(setOf(folder.file), entries, entries))
        // A filter hides one marked file: it still counts, and the bar says so.
        assertEquals("2 selected · 2.6 MB · 1 not shown", Marks.summary(setOf(a.file, b.file), entries, listOf(a)))
    }
}

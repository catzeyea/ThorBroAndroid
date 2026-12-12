package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.files.FileEntry
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class PictureStripTest {
    private fun entry(name: String, dir: Boolean = false) = FileEntry(File("/x/$name"), dir, 10, 0)

    @Test
    fun `only pictures are listed, in order`() {
        val list = listOf(entry("a", dir = true), entry("b.png"), entry("c.txt"), entry("d.JPG"), entry("e.nsp"))
        assertEquals(listOf("b.png", "d.JPG"), PictureStrip.pictures(list).map { it.name })
    }

    @Test
    fun `stepping stops at the ends`() {
        assertEquals(0, PictureStrip.step(3, 0, -1))
        assertEquals(1, PictureStrip.step(3, 0, 1))
        assertEquals(2, PictureStrip.step(3, 2, 1))
        assertEquals(0, PictureStrip.step(0, 0, 1))
    }

    @Test
    fun `start index and size text`() {
        val pics = listOf(File("/x/a.png"), File("/x/b.png"))
        assertEquals(1, PictureStrip.startIndex(pics, "/x/b.png"))
        assertEquals(0, PictureStrip.startIndex(pics, "/x/none.png"))
        assertEquals("12 B", PictureStrip.sizeText(12))
        assertEquals("2 KB", PictureStrip.sizeText(2048))
        assertEquals("1.5 MB", PictureStrip.sizeText(1572864))
    }
}

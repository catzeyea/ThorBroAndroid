package dev.catzeyea.thorbro.android.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbsTest {

    @Test
    fun `a 1080p screenshot becomes a 256x144 thumbnail of 147 KB`() {
        assertEquals(256 to 144, Thumbs.targetSize(1920, 1080))
        assertEquals(147_456, Thumbs.bytes(256, 144))
        // Portrait and small images: long side 256, never upscaled.
        assertEquals(144 to 256, Thumbs.targetSize(1080, 1920))
        assertEquals(100 to 80, Thumbs.targetSize(100, 80))
    }

    @Test
    fun `the memory cache holds about 160 such thumbnails`() {
        val perThumb = Thumbs.bytes(256, 144)
        assertEquals(170, Thumbs.MEMORY_BYTES / perThumb)
    }

    @Test
    fun `a changed file gets a new key`() {
        val a = Thumbs.key("/sdcard/x.png", 1000, 10)
        assertNotEquals(a, Thumbs.key("/sdcard/x.png", 2000, 10))
        assertNotEquals(a, Thumbs.key("/sdcard/x.png", 1000, 11))
        assertEquals(a, Thumbs.key("/sdcard/x.png", 1000, 10))
    }

    @Test
    fun `only measured image types get thumbnails`() {
        assertTrue(Thumbs.canThumb("Screenshot.PNG"))
        assertTrue(Thumbs.canThumb("photo.jpg"))
        assertTrue(Thumbs.canThumb("photo.JPEG"))
        assertTrue(Thumbs.canThumb("pic.webp"))
        assertFalse(Thumbs.canThumb("photo.heic"))
        assertFalse(Thumbs.canThumb("clip.mp4"))
        assertFalse(Thumbs.canThumb("game.nsp"))
        assertFalse(Thumbs.canThumb("README"))
    }

    @Test
    fun `disk trimming deletes the least recently used until it fits`() {
        val files = listOf(
            Thumbs.DiskFile("new", 10, lastUsed = 300),
            Thumbs.DiskFile("old", 10, lastUsed = 100),
            Thumbs.DiskFile("mid", 10, lastUsed = 200),
        )
        assertEquals(emptyList<String>(), Thumbs.toTrim(files, limit = 30))
        assertEquals(listOf("old"), Thumbs.toTrim(files, limit = 20))
        assertEquals(listOf("old", "mid"), Thumbs.toTrim(files, limit = 15))
    }
}

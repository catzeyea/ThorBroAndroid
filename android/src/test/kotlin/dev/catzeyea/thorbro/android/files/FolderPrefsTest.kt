package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FolderPrefsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val download = "/storage/emulated/0/Download"
    private val base = FolderPrefs(
        pins = listOf(download, "/x/Games", "/x/Games/snes", "/x/GamesOld", "/y/Other"),
        defaultScan = "/x/Games/snes",
    )

    @Test
    fun `a renamed folder keeps its pin, pins below it follow`() {
        val next = base.moved("/x/Games", "/x/Spiele")
        assertEquals(listOf(download, "/x/Spiele", "/x/Spiele/snes", "/x/GamesOld", "/y/Other"), next.pins)
        assertEquals("/x/Spiele/snes", next.defaultScan)
    }

    @Test
    fun `a folder whose name only starts the same is not touched`() {
        val next = base.moved("/x/Games", "/x/Spiele")
        assertTrue(next.isPinned("/x/GamesOld"))
        assertFalse(FolderPrefs.isAtOrBelow("/x/GamesOld", "/x/Games"))
    }

    @Test
    fun `a case-only rename updates the pin, matched ignoring case`() {
        val next = base.moved("/x/games", "/x/GAMES")
        assertEquals(listOf(download, "/x/GAMES", "/x/GAMES/snes", "/x/GamesOld", "/y/Other"), next.pins)
    }

    @Test
    fun `a move to a path that is already pinned keeps one pin`() {
        val prefs = FolderPrefs(listOf("/x/a", "/y/a"), "/x/a")
        val next = prefs.moved("/x/a", "/y/a")
        assertEquals(listOf("/y/a"), next.pins)
        assertEquals("/y/a", next.defaultScan)
    }

    @Test
    fun `moving something unpinned changes nothing`() {
        assertEquals(base, base.moved("/z/file.zip", "/x/file.zip"))
        assertSame(base, base.moved("/x/Games", "/x/Games"))
    }

    @Test
    fun `a cut into another folder moves the pins below it too`() {
        val next = base.moved("/x/Games", "/y/Other/Games")
        assertEquals(listOf(download, "/y/Other/Games", "/y/Other/Games/snes", "/x/GamesOld", "/y/Other"), next.pins)
    }

    @Test
    fun `the Trash removes the pin and the pins below it, the scan folder goes back to Download`() {
        val next = base.removedUnder("/x/Games", download)
        assertEquals(listOf(download, "/x/GamesOld", "/y/Other"), next.pins)
        assertEquals(download, next.defaultScan)
    }

    @Test
    fun `the Trash pins Download again if the scan folder is reset and Download was unpinned`() {
        val prefs = FolderPrefs(listOf("/x/Games"), "/x/Games")
        val next = prefs.removedUnder("/x/Games", download)
        assertEquals(listOf(download), next.pins)
        assertEquals(download, next.defaultScan)
    }

    @Test
    fun `the Trash keeps the scan folder if it was elsewhere`() {
        val next = base.removedUnder("/y/Other", download)
        assertEquals("/x/Games/snes", next.defaultScan)
        assertFalse(next.isPinned("/y/Other"))
    }

    @Test
    fun `trashing an unpinned file changes nothing`() {
        assertEquals(base, base.removedUnder("/x/GamesOld/a.zip", download))
    }

    @Test
    fun `the updated prefs survive a save and load`() {
        val file = File(tmp.root, "folders.json")
        val store = FolderPrefsStore(file, File(download))
        val next = base.moved("/x/Games", "/x/Spiele").removedUnder("/y/Other", download)
        store.save(next)
        assertEquals(next, store.load())
    }

    @Test
    fun `relocate leaves paths outside the folder alone`() {
        assertEquals("/a/b", FolderPrefs.relocate("/a/b", "/c", "/d"))
        assertEquals("/d/b", FolderPrefs.relocate("/c/b", "/c/", "/d"))
    }
}

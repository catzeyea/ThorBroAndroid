package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The light check of the "new downloads" notification (issue #53). */
class DownloadWatchTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val now = 10_000_000L

    private fun file(dir: File, name: String, modified: Long) = TestFiles.file(dir, name).also { it.setLastModified(modified) }

    @Test
    fun `only finished game files and archives that arrived since the last check count`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        val old = file(dl, "old.nsp", 1_000)
        val game = file(dl, "Celeste [0100ABCD12345000].nsp", 5_000_000)
        val pack = file(dl, "pack.zip", 5_000_000)
        file(dl, "Still.nsp", now - 1_000) // changed a second ago: still growing
        file(dl, "Half.nsp.crdownload", 5_000_000)
        file(dl, "photo.png", 5_000_000)
        file(dl, "notes.txt", 5_000_000)
        file(dl, ".hidden.nsp", 5_000_000)
        File(dl, "folder.nsp").mkdirs()
        val found = DownloadWatch.newGames(dl, lib, since = 2_000_000, now = now)
        assertEquals(listOf(game, pack), found)
        assertEquals(true, old !in found)
    }

    @Test
    fun `without a library nothing is announced, and the text is singular or plural`() {
        val dl = tmp.newFolder("Download")
        file(dl, "a.nsp", 5_000_000)
        assertEquals(emptyList<File>(), DownloadWatch.newGames(dl, null, 0, now))
        assertEquals("1 new game in Download. Sort it now?", DownloadWatch.message(1, "Download"))
        assertEquals("3 new games in Download. Sort them now?", DownloadWatch.message(3, "Download"))
    }
}

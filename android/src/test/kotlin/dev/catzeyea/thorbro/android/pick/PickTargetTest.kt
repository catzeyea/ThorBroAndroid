package dev.catzeyea.thorbro.android.pick

import dev.catzeyea.thorbro.android.files.StorageRoot
import dev.catzeyea.thorbro.android.files.TestFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Where the file picker starts, its places page, going up, and the MIME filter. */
class PickTargetTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun storage(root: File) = StorageRoot("Internal storage", root, removable = false)

    @Test
    fun `known emulators map to their system, other apps to nothing`() {
        assertEquals("switch", PickTarget.systemFor("dev.eden.eden_emulator"))
        assertEquals("n3ds", PickTarget.systemFor("org.azahar_emu.azahar"))
        assertEquals("nds", PickTarget.systemFor("me.magnum.melonds"))
        assertNull(PickTarget.systemFor("com.example.notes"))
        assertNull(PickTarget.systemFor(null))
        assertNull(PickTarget.systemFor(""))
    }

    @Test
    fun `a known system starts in its library folder`() {
        val library = TestFiles.library(tmp.root)
        val start = PickTarget.start(remembered = null, system = "switch", libraries = listOf(library), download = null)
        assertEquals(PickTarget.Reason.Library, start.reason)
        assertEquals(File(library.path, "switch"), start.folder)
    }

    @Test
    fun `the last pick wins when it lies inside the system's library folder`() {
        val library = TestFiles.library(tmp.root)
        val updates = File(library.path, "switch/Updates").apply { mkdirs() }
        val start = PickTarget.start(updates, "switch", listOf(library), download = null)
        assertEquals(PickTarget.Reason.LastPick, start.reason)
        assertEquals(updates, start.folder)
    }

    @Test
    fun `a last pick outside the library does not beat the library folder`() {
        val library = TestFiles.library(tmp.root)
        val elsewhere = File(tmp.root, "Download").apply { mkdirs() }
        val start = PickTarget.start(elsewhere, "switch", listOf(library), download = elsewhere)
        assertEquals(PickTarget.Reason.Library, start.reason)
    }

    @Test
    fun `unknown system uses the last pick, then Download, then the places page`() {
        val library = TestFiles.library(tmp.root)
        val download = File(tmp.root, "Download").apply { mkdirs() }
        val last = File(tmp.root, "Somewhere").apply { mkdirs() }

        assertEquals(PickTarget.Start(last, PickTarget.Reason.LastPickUnknownSystem), PickTarget.start(last, null, listOf(library), download))
        assertEquals(PickTarget.Start(download, PickTarget.Reason.Download), PickTarget.start(File(tmp.root, "gone"), null, listOf(library), download))
        assertEquals(PickTarget.Start(null, PickTarget.Reason.Places), PickTarget.start(null, null, emptyList(), File(tmp.root, "missing")))
    }

    @Test
    fun `a known system without a library folder falls back like an unknown one`() {
        val library = TestFiles.library(tmp.root)
        val download = File(tmp.root, "Download").apply { mkdirs() }
        assertEquals(PickTarget.Reason.Download, PickTarget.start(null, "psvita", listOf(library), download).reason)
    }

    @Test
    fun `places list the system folder first, then library, Download and storages, each once`() {
        val library = TestFiles.library(tmp.root)
        val download = File(tmp.root, "Download").apply { mkdirs() }
        val places = PickTarget.places("switch", listOf(library), download, listOf(storage(tmp.root)))

        assertEquals(
            listOf(File(library.path, "switch"), library.path, download, tmp.root),
            places.map { it.folder },
        )
        assertEquals("Nintendo Switch", places.first().label)
        // Without a system, the library comes first.
        assertEquals(library.path, PickTarget.places(null, listOf(library), download, listOf(storage(tmp.root))).first().folder)
    }

    @Test
    fun `going up stops at the storage root`() {
        val storages = listOf(storage(tmp.root))
        val deep = File(tmp.root, "ROMs/switch").apply { mkdirs() }
        assertEquals(File(tmp.root, "ROMs"), PickTarget.parentOf(deep, storages))
        assertNull(PickTarget.parentOf(tmp.root, storages))
        assertNull(PickTarget.parentOf(File("/somewhere/else"), storages))
    }

    @Test
    fun `games pass every application and wildcard request, concrete types filter`() {
        val mime = mapOf("png" to "image/png", "txt" to "text/plain")
        val of: (String) -> String? = { mime[it] }

        assertTrue(MimeFilter.accepts("Game.nsp", emptyList(), of))
        assertTrue(MimeFilter.accepts("Game.nsp", listOf("*/*"), of))
        assertTrue(MimeFilter.accepts("Game.nsp", listOf("application/octet-stream"), of))
        assertTrue(MimeFilter.accepts("Shot.png", listOf("image/*"), of))
        assertFalse(MimeFilter.accepts("Game.nsp", listOf("image/*"), of))
        assertTrue(MimeFilter.accepts("notes.txt", listOf("image/*", "text/plain"), of))
        assertFalse(MimeFilter.accepts("README", listOf("text/plain"), of))
    }
}

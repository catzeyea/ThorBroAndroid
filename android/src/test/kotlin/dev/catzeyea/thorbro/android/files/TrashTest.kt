package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

class TrashTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var internal: File
    private lateinit var sd: File
    private lateinit var roots: List<File>
    private val logged = mutableListOf<String>()

    /** Internal storage and the SD card are two file systems. */
    private val sameFs: (File, File) -> Boolean = { a, b -> FileNames.isInside(sd, a) == FileNames.isInside(sd, b) }

    private fun trash(move: (File, File) -> Unit = { a, b -> Files.move(a.toPath(), b.toPath()) }, fs: (File, File) -> Boolean = sameFs) =
        Trash(fs, log = { _, m -> synchronized(logged) { logged += m } }, clock = { 1000L }, move = move)

    @Before
    fun setUp() {
        internal = tmp.newFolder("emulated", "0")
        sd = tmp.newFolder("EEFF-BF6C")
        roots = listOf(internal, sd)
    }

    private fun filesDir(root: File) = File(root, "ThorBro/trash/files")
    private fun infoDir(root: File) = File(root, "ThorBro/trash/info")

    private fun trashed(result: Trash.Result): TrashItem = (result as Trash.Result.Trashed).item

    // --- Move to Trash -----------------------------------------------------------------------------

    @Test
    fun `a file goes to files, its json to info, no tmp is left`() {
        val a = TestFiles.file(File(internal, "Download"), "a.txt")
        val item = trashed(trash().moveIn(a, roots))
        assertFalse(a.exists())
        assertEquals(File(filesDir(internal), "a.txt"), item.file)
        assertTrue(item.file.isFile)
        val info = trash().decode(File(infoDir(internal), "a.txt.json").readText())!!
        assertEquals("a.txt", info.name)
        assertEquals(a.absoluteFile.normalize().path, info.origin)
        assertEquals(16L, info.size)
        assertEquals(listOf("a.txt.json"), infoDir(internal).list()!!.toList())
        assertTrue(File(internal, "ThorBro/trash/.nomedia").exists())
    }

    @Test
    fun `a folder goes to the Trash as a whole, on the SD card into the card's Trash`() {
        val dir = File(sd, "Games/pack")
        TestFiles.file(dir, "x.bin")
        TestFiles.file(File(dir, "sub"), "y.bin")
        val item = trashed(trash().moveIn(dir, roots))
        assertEquals(File(filesDir(sd), "pack"), item.file)
        assertTrue(File(item.file, "sub/y.bin").isFile)
        assertTrue(item.info!!.isDir)
        assertEquals(32L, item.info!!.size)
        assertFalse(File(internal, "ThorBro").exists())
    }

    @Test
    fun `name clash in the Trash gets a counter, json names follow`() {
        val a1 = TestFiles.file(File(internal, "A"), "a.txt")
        val a2 = TestFiles.file(File(internal, "B"), "a.txt")
        val folder = File(internal, "C/a.txt").apply { mkdirs() }
        trash().moveIn(a1, roots)
        val second = trashed(trash().moveIn(a2, roots))
        val third = trashed(trash().moveIn(folder, roots))
        assertEquals("a (2).txt", second.file.name)
        assertEquals("a.txt (2)", third.file.name)
        assertEquals(setOf("a.txt.json", "a (2).txt.json", "a.txt (2).json"), infoDir(internal).list()!!.toSet())
        assertEquals(File(internal, "B/a.txt").path, trash().decode(File(infoDir(internal), "a (2).txt.json").readText())!!.origin)
    }

    @Test
    fun `another file system is refused, nothing is moved and no json is written`() {
        val a = TestFiles.file(File(internal, "Download"), "a.txt")
        val result = trash(fs = { _, _ -> false }).moveIn(a, roots)
        assertTrue(result is Trash.Result.Refused)
        assertTrue(a.exists())
        assertTrue(infoDir(internal).list()!!.isEmpty())
    }

    @Test
    fun `protected places are refused before anything is touched`() {
        val roms = File(internal, "ROMs").apply { mkdirs() }
        val snes = File(roms, "snes").apply { mkdirs() }
        val systems = TestFiles.file(roms, "systems.txt")
        for (f in listOf(internal, roms, snes, systems, File(internal, "Android").apply { mkdirs() }, File(internal, "ThorBro").apply { mkdirs() })) {
            assertTrue(f.path, trash().moveIn(f, roots) is Trash.Result.Refused)
            assertTrue(f.exists())
        }
        assertFalse(filesDir(internal).exists())
    }

    @Test
    fun `a failed item move removes the json again, the item stays`() {
        val a = TestFiles.file(File(internal, "Download"), "a.txt")
        val result = trash(move = { from, to -> if (from == a) throw IOException("EIO") else Files.move(from.toPath(), to.toPath()) }).moveIn(a, roots)
        assertTrue(result is Trash.Result.Failed)
        assertTrue(a.exists())
        assertTrue(infoDir(internal).list()!!.isEmpty())
        assertTrue(filesDir(internal).list()!!.isEmpty())
    }

    @Test
    fun `two trash operations at the same time get distinct names and keep every json`() {
        val start = CountDownLatch(1)
        val workers = (0 until 2).map { t ->
            val files = (0 until 20).map { TestFiles.file(File(internal, "T$t/$it"), "same.txt") }
            thread {
                start.await()
                files.forEach { trash().moveIn(it, roots) }
            }
        }
        start.countDown()
        workers.forEach { it.join() }
        assertEquals(40, filesDir(internal).list()!!.size)
        assertEquals(40, infoDir(internal).list()!!.count { it.endsWith(".json") })
        assertEquals(40, trash().list(roots).count { it.info != null })
    }

    // --- Crash states and cleanup ------------------------------------------------------------------

    @Test
    fun `crash states - leftover tmp and json without item are removed, item without json stays`() {
        val t = trash()
        trashed(t.moveIn(TestFiles.file(File(internal, "D"), "keep.txt"), roots))
        // Crash after the tmp was written, and after the json was renamed but before the item moved.
        File(infoDir(internal), "half.bin.json.tmp").writeText("{")
        File(infoDir(internal), "gone.bin.json").writeText(t.encode(TrashInfo("gone.bin", "/x/gone.bin", 1, 1, false)))
        // An item that lost its json (or was put there by hand).
        TestFiles.file(filesDir(internal), "orphan.bin")

        val items = t.list(roots)

        assertEquals(setOf("keep.txt", "orphan.bin"), items.map { it.file.name }.toSet())
        assertNull(items.first { it.file.name == "orphan.bin" }.info)
        assertNotNull(items.first { it.file.name == "keep.txt" }.info)
        assertEquals(setOf("keep.txt.json"), infoDir(internal).list()!!.toSet())
        assertTrue(File(filesDir(internal), "orphan.bin").exists())
        assertTrue(logged.any { "gone.bin.json" in it && "gone" in it })
        assertTrue(logged.any { "half.bin.json.tmp" in it })
        assertTrue(logged.none { "orphan.bin" in it })
    }

    @Test
    fun `a Trash that can't be listed (card pulled) is left alone`() {
        val t = trash()
        t.moveIn(TestFiles.file(File(sd, "D"), "a.txt"), roots)
        val files = filesDir(sd)
        files.setReadable(false)
        try {
            assertTrue(t.list(roots).isEmpty())
            assertTrue(File(infoDir(sd), "a.txt.json").exists())
        } finally {
            files.setReadable(true)
        }
        // A storage that is not mounted is not listed at all.
        assertTrue(t.list(listOf(internal)).isEmpty())
        assertTrue(File(infoDir(sd), "a.txt.json").exists())
    }

    @Test
    fun `the Trash view lists every mounted storage, newest first`() {
        var now = 1L
        val t = Trash(sameFs, clock = { now++ })
        t.moveIn(TestFiles.file(File(internal, "D"), "old.txt"), roots)
        t.moveIn(TestFiles.file(File(sd, "D"), "new.txt"), roots)
        assertEquals(listOf("new.txt", "old.txt"), t.list(roots).map { it.file.name })
    }

    // --- Restore -----------------------------------------------------------------------------------

    @Test
    fun `restore puts the item back and only then deletes the json`() {
        val a = TestFiles.file(File(internal, "Download"), "a.txt")
        val item = trashed(trash().moveIn(a, roots))
        val result = trash().restore(item, roots)
        assertEquals(Trash.Result.Restored(a), result)
        assertTrue(a.isFile)
        assertTrue(infoDir(internal).list()!!.isEmpty())
        assertTrue(filesDir(internal).list()!!.isEmpty())
    }

    @Test
    fun `a failed restore keeps the item and its json`() {
        val a = TestFiles.file(File(internal, "Download"), "a.txt")
        val item = trashed(trash().moveIn(a, roots))
        val result = trash(move = { _, _ -> throw IOException("EIO") }).restore(item, roots)
        assertTrue(result is Trash.Result.Failed)
        assertTrue(item.file.exists())
        assertTrue(item.infoFile!!.exists())
    }

    @Test
    fun `restore into a taken name gets a counter`() {
        val a = TestFiles.file(File(internal, "Download"), "a.txt")
        val item = trashed(trash().moveIn(a, roots))
        TestFiles.file(File(internal, "Download"), "a.txt")
        val result = trash().restore(item, roots) as Trash.Result.Restored
        assertEquals("a (2).txt", result.to.name)
    }

    @Test
    fun `a missing original folder is created again`() {
        val a = TestFiles.file(File(internal, "Games/old/deep"), "a.txt")
        val item = trashed(trash().moveIn(a, roots))
        File(internal, "Games").deleteRecursively()
        assertEquals(Trash.Result.Restored(a), trash().restore(item, roots))
        assertTrue(a.isFile)
    }

    @Test
    fun `a file where the original folder was asks for a location`() {
        val a = TestFiles.file(File(internal, "Games/old"), "a.txt")
        val item = trashed(trash().moveIn(a, roots))
        File(internal, "Games").deleteRecursively()
        TestFiles.file(internal, "Games")
        val result = trash().restore(item, roots)
        assertTrue(result is Trash.Result.NeedsLocation)
        assertTrue(item.file.exists())
        assertTrue(item.infoFile!!.exists())
    }

    @Test
    fun `an unsafe origin in the json asks for a location`() {
        val t = trash()
        infoDir(internal).mkdirs()
        for (origin in listOf(
            "${internal.path}/Download/../Android/a.txt",
            "${internal.path}/./a.txt",
            "Download/a.txt",
            "${internal.path}/Android/data/a.txt",
            "${internal.path}/ThorBro/a.txt",
            "${internal.path}/thorbro/trash/files/a.txt",
            "${sd.path}/a.txt",
            "/etc/a.txt",
            internal.path,
        )) {
            val file = TestFiles.file(filesDir(internal), "a.txt")
            val json = File(infoDir(internal), "a.txt.json").apply { writeText(t.encode(TrashInfo("a.txt", origin, 1, 16, false))) }
            val item = t.list(roots).single()
            val result = t.restore(item, roots)
            assertTrue("$origin -> $result", result is Trash.Result.NeedsLocation)
            assertTrue(file.exists())
            assertTrue(json.exists())
            file.delete()
            json.delete()
        }
    }

    @Test
    fun `unknown origin asks for a location, restoreTo uses the chosen folder on the same storage`() {
        TestFiles.file(File(internal, "ThorBro/trash/files"), "lost.bin")
        File(internal, "ThorBro/trash/info").mkdirs()
        val item = trash().list(roots).single()
        assertTrue(trash().restore(item, roots) is Trash.Result.NeedsLocation)
        val here = File(internal, "Download").apply { mkdirs() }
        assertTrue(trash().restoreTo(item, File(internal, "Android").apply { mkdirs() }, roots) is Trash.Result.Refused)
        assertTrue(trash().restoreTo(item, File(sd, "x").apply { mkdirs() }, roots) is Trash.Result.Refused)
        assertEquals(Trash.Result.Restored(File(here, "lost.bin")), trash().restoreTo(item, here, roots))
    }

    @Test
    fun `restore with its storage not inserted is refused, the item stays`() {
        val item = trashed(trash().moveIn(TestFiles.file(File(sd, "D"), "a.txt"), roots))
        assertTrue(trash().restore(item, listOf(internal)) is Trash.Result.Refused)
        assertTrue(item.file.exists())
    }

    // --- Empty -------------------------------------------------------------------------------------

    @Test
    fun `empty deletes exactly the listed items and their json, unknown origin included`() {
        val t = trash()
        t.moveIn(TestFiles.file(File(internal, "D"), "a.txt"), roots)
        val dir = File(sd, "pack").apply { TestFiles.file(File(this, "sub"), "x.bin") }
        t.moveIn(dir, roots)
        TestFiles.file(filesDir(internal), "orphan.bin")
        val outside = TestFiles.file(File(internal, "D"), "neighbour.txt")
        val snapshot = t.list(roots)
        // Trashed after the confirmation was shown: stays.
        t.moveIn(TestFiles.file(File(internal, "D"), "late.txt"), roots)

        val result = t.empty(snapshot, roots)

        assertEquals(3, result.deleted)
        assertTrue(result.problems.isEmpty())
        assertEquals(listOf("late.txt"), filesDir(internal).list()!!.toList())
        assertEquals(listOf("late.txt.json"), infoDir(internal).list()!!.toList())
        assertTrue(filesDir(sd).list()!!.isEmpty())
        assertTrue(outside.exists())
        assertTrue(File(internal, "ThorBro/trash/.nomedia").exists())
    }

    @Test
    fun `empty removes a link inside a trashed folder, never its target`() {
        val victim = TestFiles.file(File(internal, "Important"), "keep.bin")
        val dir = File(internal, "pack").apply { mkdirs() }
        Files.createSymbolicLink(File(dir, "link").toPath(), victim.parentFile.toPath())
        Files.createSymbolicLink(File(dir, "filelink").toPath(), victim.toPath())
        val t = trash()
        t.moveIn(dir, roots)
        val linkItem = File(internal, "toplink")
        Files.createSymbolicLink(linkItem.toPath(), victim.parentFile.toPath())
        t.moveIn(linkItem, roots)

        val result = t.empty(t.list(roots), roots)

        assertEquals(2, result.deleted)
        assertTrue(victim.isFile)
        assertTrue(filesDir(internal).list()!!.isEmpty())
    }

    @Test
    fun `if ThorBro trash itself is a link, empty deletes nothing`() {
        val t = trash()
        t.moveIn(TestFiles.file(File(internal, "D"), "a.txt"), roots)
        val snapshot = t.list(roots)
        // Replace the Trash with a link to a look-alike folder holding other data.
        val elsewhere = File(internal, "Elsewhere").apply { mkdirs() }
        TestFiles.file(File(elsewhere, "files"), "a.txt")
        TestFiles.file(File(elsewhere, "info"), "a.txt.json")
        val trashDir = File(internal, "ThorBro/trash")
        trashDir.renameTo(File(internal, "ThorBro/real-trash"))
        Files.createSymbolicLink(trashDir.toPath(), elsewhere.toPath())

        val result = t.empty(snapshot, roots)

        assertEquals(0, result.deleted)
        assertEquals(1, result.problems.size)
        assertTrue(File(elsewhere, "files/a.txt").exists())
        assertTrue(File(elsewhere, "info/a.txt.json").exists())
        assertTrue(t.list(roots).isEmpty())
        // Move to Trash refuses too.
        val b = TestFiles.file(File(internal, "D"), "b.txt")
        assertTrue(t.moveIn(b, roots) is Trash.Result.Failed)
        assertTrue(b.exists())
    }

    @Test
    fun `empty skips an item that is not directly in files`() {
        val t = trash()
        val outside = TestFiles.file(File(internal, "D"), "a.txt")
        File(internal, "ThorBro/trash/files").mkdirs()
        File(internal, "ThorBro/trash/info").mkdirs()
        val fake = TrashItem(internal, outside, null, null)
        val result = t.empty(listOf(fake), roots)
        assertEquals(0, result.deleted)
        assertTrue(outside.exists())
    }

    @Test
    fun `empty with the card pulled keeps that card's items`() {
        val t = trash()
        t.moveIn(TestFiles.file(File(sd, "D"), "a.txt"), roots)
        val snapshot = t.list(roots)
        val result = t.empty(snapshot, listOf(internal))
        assertEquals(0, result.deleted)
        assertTrue(File(filesDir(sd), "a.txt").exists())
    }
}

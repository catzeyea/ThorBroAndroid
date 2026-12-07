package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Azahar's user folder in the library: [Protection] and the scan, on real folders. */
class AzaharProtectionTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val root: File by lazy { tmp.newFolder("storage") }
    private val roots: List<File> by lazy { listOf(root) }

    private val locked = listOf("config", "nand", "sdmc", "sysdata", "shaders", "log", "gpu_drivers", "dump", "states")
    private val open = listOf("load", "cheats")

    private val cutText = "This is Azahar's data (nand, sdmc, config …). Changing it can lose game saves or break the emulator."
    private val pasteText = cutText

    private fun dir(path: String) = File(root, path).apply { mkdirs() }

    private fun file(path: String) = File(root, path).apply {
        parentFile!!.mkdirs()
        writeBytes(ByteArray(16))
        // Old enough for the scan: no second sample is taken.
        setLastModified(1_600_000_000_000)
    }

    /** All of Azahar's folders in [base], each with a file in a sub folder. */
    private fun userFolder(base: String) {
        dir("$base/nand/data")
        dir("$base/sdmc/Nintendo 3DS")
        for (name in locked + open) file("$base/$name/sub/data.bin")
    }

    private fun cut(path: String) = Protection.cutWarning(File(root, path), roots)
    private fun rename(path: String) = Protection.cutWarning(File(root, path), roots)
    private fun trash(path: String) = Protection.cutWarning(File(root, path), roots)
    private fun paste(path: String) = Protection.pasteWarning(File(root, path), roots)
    private fun scan(path: String) = Protection.scanRefusal(File(root, path), roots)

    private fun assertCantTakeAway(path: String) {
        assertEquals("cut $path", cutText, cut(path))
        assertEquals("rename $path", cutText, rename(path))
        assertEquals("trash $path", cutText, trash(path))
    }

    private fun assertCanTakeAway(path: String) {
        assertNull("cut $path", cut(path))
        assertNull("rename $path", rename(path))
        assertNull("trash $path", trash(path))
    }

    /** Nothing can be done to [path] except looking and copying. */
    private fun assertLocked(path: String) {
        assertCantTakeAway(path)
        assertEquals("paste $path", pasteText, paste(path))
    }

    private fun assertFree(path: String) {
        assertCanTakeAway(path)
        assertNull("paste $path", paste(path))
        assertNull("scan $path", scan(path))
    }

    // --- n3ds is the user folder (like on the Thor) ----------------------------------------------

    @Test
    fun `Azahar's folders in n3ds and everything in them are locked`() {
        userFolder("ROMs/n3ds")
        for (name in locked) {
            assertLocked("ROMs/n3ds/$name")
            assertLocked("ROMs/n3ds/$name/sub")
            assertLocked("ROMs/n3ds/$name/sub/data.bin")
        }
    }

    @Test
    fun `a folder that is not there yet is protected by its name`() {
        dir("ROMs/n3ds/nand")
        dir("ROMs/n3ds/sdmc")
        assertLocked("ROMs/n3ds/states")
        assertCantTakeAway("ROMs/n3ds/load")
    }

    @Test
    fun `load and cheats can't be taken away but can be filled`() {
        userFolder("ROMs/n3ds")
        for (name in open) {
            assertCantTakeAway("ROMs/n3ds/$name")
            assertNull(name, paste("ROMs/n3ds/$name"))
        }
    }

    @Test
    fun `everything inside load and cheats is free to change`() {
        userFolder("ROMs/n3ds")
        for (name in open) {
            assertCanTakeAway("ROMs/n3ds/$name/sub")
            assertCanTakeAway("ROMs/n3ds/$name/sub/data.bin")
            assertNull(name, paste("ROMs/n3ds/$name/sub"))
        }
    }

    @Test
    fun `game folders and ROM files next to the user folder stay free`() {
        userFolder("ROMs/n3ds")
        file("ROMs/n3ds/Pokemon X.3ds")
        file("ROMs/n3ds/Smash/Smash.3ds")
        file("ROMs/n3ds/Smash/sdmc/save.bin")
        dir("ROMs/n3ds/logs")
        assertCanTakeAway("ROMs/n3ds/Pokemon X.3ds")
        assertFree("ROMs/n3ds/Smash")
        assertFree("ROMs/n3ds/Smash/Smash.3ds")
        // The names only count directly in the user folder.
        assertFree("ROMs/n3ds/Smash/sdmc")
        assertFree("ROMs/n3ds/logs")
        assertNull(paste("ROMs/n3ds"))
        assertNull(scan("ROMs/n3ds"))
        assertNotNull(cut("ROMs/n3ds"))
    }

    @Test
    fun `steps with dots don't get around the protection`() {
        userFolder("ROMs/n3ds")
        dir("ROMs/n3ds/Smash")
        assertLocked("ROMs/n3ds/Smash/../sdmc")
        assertCantTakeAway("ROMs/n3ds/load/sub/..")
    }

    // --- The user folder is its own sub folder ---------------------------------------------------

    @Test
    fun `a sub folder that is the user folder is locked as a whole`() {
        userFolder("ROMs/n3ds/azahar")
        file("ROMs/n3ds/azahar/notes.txt")
        file("ROMs/n3ds/azahar/other/x.bin")
        file("ROMs/n3ds/Pokemon X.3ds")
        dir("ROMs/n3ds/Smash")
        assertLocked("ROMs/n3ds/azahar")
        for (name in locked) {
            assertLocked("ROMs/n3ds/azahar/$name")
            assertLocked("ROMs/n3ds/azahar/$name/sub/data.bin")
        }
        assertLocked("ROMs/n3ds/azahar/notes.txt")
        assertLocked("ROMs/n3ds/azahar/other/x.bin")
        assertCanTakeAway("ROMs/n3ds/Pokemon X.3ds")
        assertFree("ROMs/n3ds/Smash")
        // Only that folder: n3ds itself is not a user folder here.
        assertFree("ROMs/n3ds/Smash/sdmc")
        assertNull(paste("ROMs/n3ds"))
    }

    @Test
    fun `load and cheats of a user sub folder are open inside too`() {
        userFolder("ROMs/n3ds/azahar")
        for (name in open) {
            assertCantTakeAway("ROMs/n3ds/azahar/$name")
            assertNull(name, paste("ROMs/n3ds/azahar/$name"))
            assertCanTakeAway("ROMs/n3ds/azahar/$name/sub/data.bin")
            assertNull(name, paste("ROMs/n3ds/azahar/$name/sub"))
        }
    }

    // --- Detection -------------------------------------------------------------------------------

    @Test
    fun `without nand or without sdmc nothing extra is protected`() {
        for (present in listOf("nand", "sdmc")) {
            for (base in listOf("ROMs/n3ds", "ROMs/n3ds/azahar")) {
                root.deleteRecursively()
                dir("$base/$present")
                file("$base/sysdata/mac.txt")
                assertFree("$base/$present")
                assertFree("$base/sysdata")
                assertFree("$base/sysdata/mac.txt")
            }
        }
    }

    @Test
    fun `a file called nand or sdmc does not make a user folder`() {
        file("ROMs/n3ds/nand")
        dir("ROMs/n3ds/sdmc")
        assertFree("ROMs/n3ds/sdmc")
    }

    @Test
    fun `upper and lower case don't matter`() {
        dir("rOmS/N3DS/NAND")
        dir("rOmS/N3DS/Sdmc")
        file("rOmS/N3DS/ShaDers/x.bin")
        file("rOmS/N3DS/LOAD/mods/x.ips")
        assertLocked("rOmS/N3DS/NAND")
        assertLocked("rOmS/N3DS/Sdmc")
        assertLocked("rOmS/N3DS/ShaDers/x.bin")
        assertCantTakeAway("rOmS/N3DS/LOAD")
        assertCanTakeAway("rOmS/N3DS/LOAD/mods/x.ips")
        assertNull(paste("rOmS/N3DS/LOAD/mods"))
    }

    @Test
    fun `all names of the 3DS folder count, other systems don't`() {
        for (system in listOf("n3ds", "3ds", "Nintendo 3DS")) {
            userFolder("ROMs/$system")
            assertLocked("ROMs/$system/sdmc")
        }
        userFolder("ROMs/switch")
        assertFree("ROMs/switch/sdmc")
        assertFree("ROMs/switch/nand/sub/data.bin")
    }

    @Test
    fun `only below ROMs and at most one folder below the 3DS folder`() {
        userFolder("Azahar")
        userFolder("Download/n3ds")
        userFolder("ROMs/n3ds/a/b")
        assertFree("Azahar")
        assertFree("Azahar/sdmc")
        assertFree("Download/n3ds/sdmc")
        assertFree("ROMs/n3ds/a/b/sdmc")
    }

    @Test
    fun `every storage is checked`() {
        val card = tmp.newFolder("card")
        File(card, "ROMs/n3ds/nand").mkdirs()
        File(card, "ROMs/n3ds/sdmc").mkdirs()
        assertEquals(cutText, Protection.cutWarning(File(card, "ROMs/n3ds/sdmc"), listOf(root, card)))
    }

    // --- Warnings instead of blocks --------------------------------------------------------------

    @Test
    fun `a cut source in Azahar's data is a warning, not a refusal`() {
        val save = file("ROMs/n3ds/sdmc/save.bin")
        val game = file("ROMs/n3ds/Pokemon X.3ds")
        val items = listOf(game, save)
        // No user folder yet: nothing to warn about.
        assertEquals(emptyList<String>(), Protection.warnings(items, File(root, "Download"), roots))
        dir("ROMs/n3ds/nand")
        assertEquals(listOf(cutText), Protection.warnings(items, File(root, "Download"), roots))
        assertNull(Protection.cutRefusal(save, roots))
    }

    @Test
    fun `putting into Azahar's data warns, load and games do not`() {
        userFolder("ROMs/n3ds")
        assertEquals(listOf(pasteText), Protection.warnings(emptyList(), File(root, "ROMs/n3ds/sdmc"), roots))
        assertNull(Protection.pasteRefusal(File(root, "ROMs/n3ds/sdmc"), roots))
        val free = listOf(file("ROMs/n3ds/Pokemon X.3ds"), File(root, "ROMs/n3ds/load/sub/data.bin"))
        assertEquals(emptyList<String>(), Protection.warnings(free, File(root, "Download"), roots))
    }

    @Test
    fun `Android, ThorBro and the library warn, only a storage root is refused`() {
        val log = file("ThorBro/logs/x.log")
        assertEquals(1, Protection.warnings(listOf(log), File(root, "Download"), roots).size)
        assertEquals(1, Protection.warnings(emptyList(), File(root, "Android/data"), roots).size)
        assertEquals(1, Protection.warnings(listOf(file("ROMs/loose.txt")), null, roots).size)
        assertEquals(1, Protection.warnings(listOf(dir("ROMs/snes")), null, roots).size)
        assertNull(Protection.cutRefusal(log, roots))
        assertNotNull(Protection.cutRefusal(root, roots))
        assertEquals(emptyList<String>(), Protection.warnings(listOf(root), null, roots))
    }

    // --- Trash -----------------------------------------------------------------------------------

    private val sameFs: (File, File) -> Boolean = { _, _ -> true }

    @Test
    fun `the Trash takes Azahar's data after the warning, and puts it back`() {
        userFolder("ROMs/n3ds")
        val trash = Trash(sameFs)
        val save = File(root, "ROMs/n3ds/sdmc/sub/data.bin")
        val result = trash.moveIn(save, roots)
        assertTrue(result is Trash.Result.Trashed)
        assertTrue(trash.restore((result as Trash.Result.Trashed).item, roots) is Trash.Result.Restored)
        assertTrue(save.exists())
    }

    @Test
    fun `the Trash is not put into itself`() {
        val trash = Trash(sameFs)
        val item = (trash.moveIn(file("Download/a.bin"), roots) as Trash.Result.Trashed).item
        assertTrue(trash.moveIn(item.file, roots) is Trash.Result.Refused)
        assertTrue(trash.moveIn(File(root, "ThorBro/trash"), roots) is Trash.Result.Refused)
    }

    @Test
    fun `items can be restored into Azahar's data, but not onto a storage root`() {
        userFolder("ROMs/n3ds")
        val trash = Trash(sameFs)
        val item = (trash.moveIn(file("Download/a.bin"), roots) as Trash.Result.Trashed).item
        assertTrue(trash.restoreTo(item, File(root, "ROMs/n3ds/sdmc"), roots) is Trash.Result.Restored)
        assertNull(Protection.restoreRefusal(File(root, "ROMs/n3ds/sdmc/a.bin").path, root, roots))
        assertNotNull(Protection.restoreRefusal(root.path, root, roots))
    }

    @Test
    fun `undo of a copy can take back what the paste created`() {
        dir("ROMs/n3ds/nand")
        dir("ROMs/n3ds/sdmc")
        val dump = File(dir("Download"), "dump").apply { mkdirs() }
        userFolder("Download/backup")
        val log = MoveLog.create(File(tmp.root, "logs"), 1_700_000_000_000)
        val target = File(root, "ROMs/n3ds")
        log.begin(dump.parentFile!!, 1, "copy", target)
        val transfer = Transfer(sameFs, record = { log.moved(it) })
        transfer.run(dump, target, Transfer.Mode.Copy)
        transfer.run(File(root, "Download/backup"), target, Transfer.Mode.Copy)
        val created = CopyUndo.created(log)
        assertEquals(listOf(File(target, "dump"), File(target, "backup")), created)
        val trashBin = Trash(sameFs)
        assertTrue(created.all { trashBin.moveIn(it, roots, createdByBatch = true) is Trash.Result.Trashed })
        assertTrue(File(root, "ROMs/n3ds/sdmc").exists())
    }

    // --- Scan ------------------------------------------------------------------------------------

    private fun library(): GameLibrary = Libraries.read(File(root, "ROMs"), "Internal storage")!!

    @Test
    fun `scanning is refused in all of Azahar's folders, load and cheats too`() {
        userFolder("ROMs/n3ds")
        userFolder("ROMs/n3ds/azahar")
        for (base in listOf("ROMs/n3ds", "ROMs/n3ds/azahar")) {
            for (name in locked + open) {
                assertEquals("$base/$name", "Azahar data is not sorted", scan("$base/$name"))
                assertEquals("$base/$name/sub", "Azahar data is not sorted", scan("$base/$name/sub"))
            }
        }
        assertEquals("Azahar data is not sorted", scan("ROMs/n3ds/azahar"))
    }

    @Test
    fun `a scan in Azahar's folders offers nothing to move`() {
        userFolder("ROMs/n3ds")
        for (path in listOf("ROMs/n3ds/sysdata", "ROMs/n3ds/shaders/sub", "ROMs/n3ds/sdmc", "ROMs/n3ds/load/sub", "ROMs/n3ds/cheats")) {
            // A file the scan would otherwise move to ROMs/n3ds.
            file("$path/Game.3ds")
            val result = ScanPlanner.plan(File(root, path), library(), roots)
            assertTrue(path, result.items.isNotEmpty())
            assertEquals(path, emptyList<ScanItem>(), result.toMove)
            for (item in result.items) {
                assertEquals(path, ScanGroup.Review, item.group)
                assertEquals(path, "Azahar data is not sorted", item.reason)
            }
        }
    }

    @Test
    fun `a scan elsewhere works as before`() {
        userFolder("ROMs/n3ds")
        file("ROMs/n3ds/Smash/Smash.3ds")
        file("Download/Game.3ds")
        for (path in listOf("ROMs/n3ds/Smash", "Download")) {
            val result = ScanPlanner.plan(File(root, path), library(), roots)
            assertEquals(path, listOf(File(root, "ROMs/n3ds")), result.toMove.map { it.target })
        }
    }
}

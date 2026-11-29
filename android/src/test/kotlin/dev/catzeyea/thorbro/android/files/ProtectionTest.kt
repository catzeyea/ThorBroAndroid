package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ProtectionTest {

    private val internal = File("/storage/emulated/0")
    private val sd = File("/storage/EEFF-BF6C")
    private val roots = listOf(internal, sd)

    private fun cut(path: String) = Protection.cutRefusal(File(path), roots)
    private fun paste(path: String) = Protection.pasteRefusal(File(path), roots)

    @Test
    fun `storage roots, Android, ThorBro and the top of ROMs can't be cut`() {
        for (path in listOf(
            "/storage/emulated/0",
            "/storage/EEFF-BF6C",
            "/storage/emulated/0/Android",
            "/storage/emulated/0/Android/data/com.x/files/a.sav",
            "/storage/emulated/0/android/media",
            "/storage/emulated/0/ThorBro",
            "/storage/emulated/0/ThorBro/SaveBackups/x.zip",
            "/storage/EEFF-BF6C/ROMs",
            "/storage/EEFF-BF6C/roms",
            "/storage/EEFF-BF6C/ROMs/switch",
            "/storage/EEFF-BF6C/ROMs/loose.txt",
            "/storage/emulated/0/ROMs/gba",
            "/somewhere/else/a.txt",
        )) {
            assertNotNull(path, cut(path))
        }
    }

    @Test
    fun `games inside a system folder and normal folders can be cut`() {
        for (path in listOf(
            "/storage/EEFF-BF6C/ROMs/switch/Game [0100].nsp",
            "/storage/EEFF-BF6C/ROMs/switch/updates",
            "/storage/emulated/0/Download/ThorBro-test/a.txt",
            "/storage/emulated/0/Download",
            "/storage/EEFF-BF6C/ThorBro-test",
            "/storage/emulated/0/Pictures/ROMs",
        )) {
            assertNull(path, cut(path))
        }
    }

    @Test
    fun `paste is refused into Android and ThorBro only`() {
        assertEquals("Nothing can be put into Android/", paste("/storage/emulated/0/Android/data"))
        assertEquals("Nothing can be put into ThorBro/", paste("/storage/emulated/0/ThorBro"))
        assertNotNull(paste("/storage/emulated/0/thorbro/logs"))
        assertNull(paste("/storage/emulated/0"))
        assertNull(paste("/storage/emulated/0/Download/ThorBro-test"))
        assertNull(paste("/storage/EEFF-BF6C/ROMs/switch"))
        assertNotNull(paste("/data/local/tmp"))
    }

    private fun trash(path: String, batch: Boolean = false) = Protection.trashRefusal(File(path), roots, batch)

    @Test
    fun `Trash and Rename use the Cut list - ROMs, its sub folders and loose files are protected`() {
        for (path in listOf(
            "/storage/emulated/0",
            "/storage/EEFF-BF6C",
            "/storage/emulated/0/Android",
            "/storage/emulated/0/ThorBro",
            "/storage/emulated/0/ThorBro/trash/files/a.txt",
            "/storage/EEFF-BF6C/ROMs",
            "/storage/EEFF-BF6C/rOMs",
            "/storage/EEFF-BF6C/ROMs/snes",
            "/storage/EEFF-BF6C/ROMs/systems.txt",
            "/storage/EEFF-BF6C/ROMs/.nomedia",
            "/storage/EEFF-BF6C/ROMs/snes/..",
            "/storage/EEFF-BF6C/ROMs/snes/game/../../gba",
        )) {
            assertNotNull(path, trash(path))
            assertNotNull(path, Protection.renameRefusal(File(path), roots))
        }
        for (path in listOf(
            "/storage/EEFF-BF6C/ROMs/snes/game.sfc",
            "/storage/EEFF-BF6C/ROMs/snes/sub",
            "/storage/emulated/0/Download/ThorBro-test/a.txt",
        )) {
            assertNull(path, trash(path))
            assertNull(path, Protection.renameRefusal(File(path), roots))
        }
    }

    @Test
    fun `undo of a copy may trash what the batch created directly in ROMs, nothing above`() {
        assertNull(trash("/storage/EEFF-BF6C/ROMs/snes (2)", batch = true))
        assertNull(trash("/storage/EEFF-BF6C/ROMs/systems (2).txt", batch = true))
        assertNotNull(trash("/storage/EEFF-BF6C/ROMs", batch = true))
        assertNotNull(trash("/storage/EEFF-BF6C", batch = true))
        assertNotNull(trash("/storage/emulated/0/Android/x", batch = true))
        assertNotNull(trash("/storage/emulated/0/ThorBro/x", batch = true))
    }
}

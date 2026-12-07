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

    private fun refusal(path: String) = Protection.cutRefusal(File(path), roots)
    private fun warn(path: String) = Protection.cutWarning(File(path), roots)
    private fun pasteWarn(path: String) = Protection.pasteWarning(File(path), roots)

    @Test
    fun `only a storage root or an unknown path is refused`() {
        for (path in listOf("/storage/emulated/0", "/storage/EEFF-BF6C", "/somewhere/else/a.txt")) assertNotNull(path, refusal(path))
        for (path in listOf(
            "/storage/emulated/0/Android",
            "/storage/emulated/0/Android/data/com.x/files/a.sav",
            "/storage/emulated/0/ThorBro/SaveBackups/x.zip",
            "/storage/EEFF-BF6C/ROMs",
            "/storage/EEFF-BF6C/ROMs/switch",
            "/storage/EEFF-BF6C/ROMs/loose.txt",
            "/storage/EEFF-BF6C/ROMs/switch/Game.nsp",
            "/storage/emulated/0/Download",
        )) assertNull(path, refusal(path))
    }

    @Test
    fun `Android, ThorBro and the top of ROMs warn when taken away`() {
        for (path in listOf(
            "/storage/emulated/0/Android",
            "/storage/emulated/0/android/media",
            "/storage/emulated/0/Android/data/com.x/files/a.sav",
            "/storage/emulated/0/ThorBro",
            "/storage/emulated/0/ThorBro/SaveBackups/x.zip",
            "/storage/EEFF-BF6C/ROMs",
            "/storage/EEFF-BF6C/roms",
            "/storage/EEFF-BF6C/ROMs/switch",
            "/storage/EEFF-BF6C/ROMs/loose.txt",
        )) assertNotNull(path, warn(path))
        for (path in listOf(
            "/storage/EEFF-BF6C/ROMs/switch/Game [0100].nsp",
            "/storage/EEFF-BF6C/ROMs/switch/updates",
            "/storage/emulated/0/Download/ThorBro-test/a.txt",
            "/storage/emulated/0/Download",
            "/storage/EEFF-BF6C/ThorBro-test",
            "/storage/emulated/0/Pictures/ROMs",
            "/storage/emulated/0",
        )) assertNull(path, warn(path))
    }

    @Test
    fun `paste warns for Android and ThorBro only`() {
        assertNotNull(pasteWarn("/storage/emulated/0/Android/data"))
        assertNotNull(pasteWarn("/storage/emulated/0/thorbro/logs"))
        assertNull(pasteWarn("/storage/emulated/0"))
        assertNull(pasteWarn("/storage/emulated/0/Download/ThorBro-test"))
        assertNull(pasteWarn("/storage/EEFF-BF6C/ROMs/switch"))
        assertNull(Protection.pasteRefusal(File("/storage/emulated/0/Android/data"), roots))
        assertNotNull(Protection.pasteRefusal(File("/data/local/tmp"), roots))
    }

    @Test
    fun `warnings name each kind of place once`() {
        val items = listOf(File("/storage/emulated/0/Android/a"), File("/storage/emulated/0/Android/b"), File("/storage/EEFF-BF6C/ROMs/loose"))
        assertEquals(2, Protection.warnings(items, File("/storage/emulated/0/Android/data"), roots).size)
        assertEquals(emptyList<String>(), Protection.warnings(listOf(File("/storage/emulated/0/Download/x")), File("/storage/emulated/0/Pictures"), roots))
    }

    @Test
    fun `Trash and Rename refuse the same as Cut, so a ROMs folder can be trashed after the warning`() {
        assertNull(Protection.trashRefusal(File("/storage/EEFF-BF6C/ROMs/snes"), roots))
        assertNull(Protection.renameRefusal(File("/storage/emulated/0/Android"), roots))
        assertNotNull(Protection.trashRefusal(File("/storage/emulated/0"), roots))
        assertNotNull(Protection.renameRefusal(File("/storage/EEFF-BF6C"), roots))
    }
}

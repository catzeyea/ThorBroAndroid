package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.receive.BackupSync
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** `.nomedia` in ThorBro/SaveBackups keeps backup images out of the gallery (issue #122). */
class BackupNoMediaTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val root get() = File(tmp.root, "ThorBro/SaveBackups")

    @Test
    fun `ensureNoMedia creates the file once and also in an existing folder`() {
        root.mkdirs()
        assertTrue(SaveBackups.ensureNoMedia(root))
        assertTrue(File(root, ".nomedia").isFile)
        assertFalse(SaveBackups.ensureNoMedia(root)) // already there
    }

    @Test
    fun `ensureNoMedia does not throw when the folder can't be made`() {
        val blocker = tmp.newFile("blocker")
        assertFalse(SaveBackups.ensureNoMedia(File(blocker, "SaveBackups")))
    }

    @Test
    fun `a backup from the PC leaves a nomedia in the root`() {
        val zip = tmp.newFile("b.zip")
        ZipOutputStream(zip.outputStream()).use { z ->
            z.putNextEntry(ZipEntry("backup.json")); z.write("""{"time":"1"}""".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("save/a.png")); z.write(byteArrayOf(1)); z.closeEntry()
        }
        BackupSync.import(root, "Game/2026-01-01_00-00-00", zip)
        assertTrue(File(root, ".nomedia").isFile)
    }
}

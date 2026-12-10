package dev.catzeyea.thorbro.android.files

import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Scan with archives (issue #72): 7z is looked into and unpacked like zip. */
class ScanUnpackTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val later = System.currentTimeMillis() + 10 * ScanPlanner.RECENT_MILLIS

    private fun sevenZ(dir: File, name: String, entry: String): File {
        val file = File(dir, name)
        val src = File(tmp.root, "src-$entry").also { it.writeText("data") }
        SevenZOutputFile(file).use { out ->
            out.putArchiveEntry(out.createArchiveEntry(src, entry))
            out.write("data".toByteArray())
            out.closeArchiveEntry()
        }
        return file
    }

    @Test
    fun `a 7z with a Switch update inside is sorted like the update and marked for unpacking`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        sevenZ(dl, "Update.7z", "Celeste [0100ABCD12345800][v1].nsp")
        val item = ScanPlanner.plan(dl, lib, later, { _, _, _ -> false }).items.single()
        assertEquals(ScanGroup.Updates, item.group)
        assertTrue(item.extract)
        assertEquals(File(File(lib.path, "switch"), "update"), item.target)
        assertTrue(item.onByDefault)
    }

    @Test
    fun `a sub folder with an archive is listed file by file, never moved as a whole`() {
        val lib = TestFiles.library(tmp.newFolder("sd"))
        val dl = tmp.newFolder("Download")
        val sub = File(dl, "pack").also { it.mkdirs() }
        sevenZ(sub, "A.7z", "Celeste [0100ABCD12345800][v1].nsp")
        sevenZ(sub, "B.7z", "Other [0100ABCD22345800][v1].nsp")
        val result = ScanPlanner.plan(dl, lib, later, { _, _, _ -> false })
        assertEquals(2, result.items.size)
        assertTrue(result.items.all { it.extract && it.file.parentFile == sub })
        assertFalse(result.items.any { it.file == sub })
    }
}

package dev.catzeyea.thorbro.android.device

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileSystemsTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** The Thor's st_dev values (Stage 0): internal 92, Android/data 65038, SD card 173. */
    private fun thor(root: File): (File) -> Long? = { f ->
        val p = f.path
        when {
            p.startsWith(File(root, "emulated/0/Android/data").path) || p.startsWith(File(root, "emulated/0/Android/obb").path) -> 65038L
            p.startsWith(File(root, "emulated/0").path) -> 92L
            p.startsWith(File(root, "EEFF-BF6C").path) -> 173L
            else -> null
        }
    }

    @Test
    fun `same file system by st_dev, Android data counts as its own`() {
        val root = tmp.root
        val download = File(root, "emulated/0/Download").apply { mkdirs() }
        val pictures = File(root, "emulated/0/Pictures").apply { mkdirs() }
        val data = File(root, "emulated/0/Android/data/x").apply { mkdirs() }
        val obb = File(root, "emulated/0/Android/obb").apply { mkdirs() }
        val sd = File(root, "EEFF-BF6C/Games").apply { mkdirs() }
        val dev = thor(root)
        assertTrue(FileSystems.same(download, pictures, dev))
        assertFalse(FileSystems.same(download, data, dev))
        assertFalse(FileSystems.same(download, obb, dev))
        assertTrue(FileSystems.same(data, obb, dev))
        assertFalse(FileSystems.same(download, sd, dev))
    }

    @Test
    fun `a target that does not exist yet counts with its nearest existing parent`() {
        val download = File(tmp.root, "emulated/0/Download").apply { mkdirs() }
        assertTrue(FileSystems.same(download, File(tmp.root, "emulated/0/New/Deeper"), thor(tmp.root)))
    }

    @Test
    fun `an unknown device means not the same (copy, the safe way)`() {
        val a = tmp.newFolder("a")
        assertFalse(FileSystems.same(a, a) { null })
    }

    @Test
    fun `FAT32 is read from the raw media_rw mount, not the fuse view`() {
        val thorMounts = """
            /dev/fuse /storage/emulated fuse rw,lazytime 0 0
            /dev/block/dm-14 /storage/emulated/0/Android/data f2fs rw 0 0
            /dev/block/vold/public:179,1 /mnt/media_rw/EEFF-BF6C exfat rw,dirsync 0 0
            /dev/fuse /storage/EEFF-BF6C fuse rw,lazytime 0 0
        """.trimIndent()
        assertFalse(FileSystems.isFat32(File("/storage/EEFF-BF6C/ThorBro-test"), thorMounts))
        val fat = thorMounts.replace(" exfat ", " vfat ")
        assertTrue(FileSystems.isFat32(File("/storage/EEFF-BF6C/ThorBro-test"), fat))
        assertFalse(FileSystems.isFat32(File("/storage/emulated/0/Download"), fat))
        assertFalse(FileSystems.isFat32(File("/storage/EEFF-BF6C"), ""))
    }
}

package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import org.apache.commons.compress.archivers.sevenz.SevenZOutputFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class UnpackerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val plenty: (File) -> Long = { Long.MAX_VALUE / 2 }

    private fun zip(name: String, vararg entries: Pair<String, String>): File {
        val file = File(tmp.root, name)
        ZipOutputStream(file.outputStream()).use { out ->
            entries.forEach { (path, text) ->
                out.putNextEntry(ZipEntry(path))
                out.write(text.toByteArray())
                out.closeEntry()
            }
        }
        return file
    }

    private fun sevenZ(name: String, vararg entries: Pair<String, String>): File {
        val file = File(tmp.root, name)
        SevenZOutputFile(file).use { out ->
            entries.forEach { (path, text) ->
                val entry = out.createArchiveEntry(File(tmp.root, "src-$path").also { it.parentFile.mkdirs(); it.writeText(text) }, path)
                out.putArchiveEntry(entry)
                out.write(text.toByteArray())
                out.closeArchiveEntry()
            }
        }
        return file
    }

    @Test
    fun `a single file goes straight into the target folder`() {
        val archive = zip("Game.zip", "Game (USA).gba" to "ROM")
        val target = tmp.newFolder("gba")
        val result = Unpacker.extract(archive, target, freeSpace = plenty) as Unpacker.Result.Done
        assertEquals(File(target, "Game (USA).gba"), result.created)
        assertEquals("ROM", File(target, "Game (USA).gba").readText())
        assertEquals(1, result.files)
        assertTrue(archive.exists())
    }

    @Test
    fun `several files go into a folder named like the archive`() {
        val archive = zip("Disc Game.zip", "Disc Game.cue" to "cue", "sub/Disc Game.bin" to "binary")
        val target = tmp.newFolder("psx")
        val result = Unpacker.extract(archive, target, freeSpace = plenty) as Unpacker.Result.Done
        assertEquals(File(target, "Disc Game"), result.created)
        assertEquals("cue", File(target, "Disc Game/Disc Game.cue").readText())
        assertEquals("binary", File(target, "Disc Game/sub/Disc Game.bin").readText())
        assertEquals(2, result.files)
    }

    @Test
    fun `7z archives are unpacked too and can be listed`() {
        val archive = sevenZ("pack.7z", "a/one.nes" to "11111", "two.txt" to "2")
        assertEquals("a/one.nes", Unpacker.largestEntry(archive))
        val target = tmp.newFolder("out")
        val result = Unpacker.extract(archive, target, freeSpace = plenty) as Unpacker.Result.Done
        assertEquals("11111", File(target, "pack/a/one.nes").readText())
        assertEquals(2, result.files)
    }

    @Test
    fun `names are made safe for the SD card and path tricks are skipped`() {
        val archive = zip("x.zip", "a:b.txt" to "1", "../evil.txt" to "2", "/abs.txt" to "3", "ok/c?.txt" to "4")
        val target = tmp.newFolder("t")
        val result = Unpacker.extract(archive, target, freeSpace = plenty) as Unpacker.Result.Done
        assertEquals(2, result.files)
        assertTrue(File(target, "x/a -b.txt").isFile)
        assertTrue(File(target, "x/ok/c_.txt").isFile)
        assertFalse(File(tmp.root, "evil.txt").exists())
        assertFalse(File(target, "abs.txt").exists())
        assertNull(Unpacker.safeParts("a/../b"))
    }

    @Test
    fun `nothing is overwritten, a taken name gets a counter`() {
        val archive = zip("Game.zip", "Game.gba" to "new")
        val target = tmp.newFolder("gba")
        File(target, "Game.gba").writeText("old")
        val result = Unpacker.extract(archive, target, freeSpace = plenty) as Unpacker.Result.Done
        assertEquals("old", File(target, "Game.gba").readText())
        assertEquals("new", File(target, "Game (2).gba").readText())
        assertEquals(File(target, "Game (2).gba"), result.created)
    }

    @Test
    fun `not enough space stops before anything is written`() {
        val archive = zip("Game.zip", "Game.gba" to "ROM")
        val target = tmp.newFolder("gba")
        val result = Unpacker.extract(archive, target, freeSpace = { 1000L })
        assertTrue(result is Unpacker.Result.NoSpace)
        assertEquals(0, target.list()!!.size)
    }

    @Test
    fun `a file too big for FAT32 stops before anything is written`() {
        val archive = File(tmp.root, "Big.zip")
        ZipOutputStream(archive.outputStream()).use { out ->
            val entry = ZipEntry("Big.iso")
            out.putNextEntry(entry)
            out.write(1)
            out.closeEntry()
            // Only the size in the central directory (written on close) is faked, no 4 GB needed.
            entry.size = Transfer.FAT32_LIMIT + 1
        }
        assertEquals(Transfer.FAT32_LIMIT + 1, Unpacker.list(archive)!!.single().size)

        val target = tmp.newFolder("ps2")
        val result = Unpacker.extract(archive, target, freeSpace = plenty, fat32 = { true })
        assertEquals(Unpacker.Result.Failed(L10n.s(R.string.tr_fat32)), result)
        assertEquals(0, target.list()!!.size)
    }

    @Test
    fun `stopping rolls back what was written, the archive stays`() {
        val archive = zip("Disc.zip", "a.bin" to "x".repeat(1000), "b.bin" to "y")
        val target = tmp.newFolder("psx")
        var calls = 0
        val result = Unpacker.extract(archive, target, cancelled = { ++calls > 2 }, freeSpace = plenty)
        assertEquals(Unpacker.Result.Cancelled, result)
        assertEquals(0, target.list()!!.size)
        assertTrue(archive.exists())
    }

    @Test
    fun `a RuntimeException while unpacking fails and is rolled back`() {
        val archive = zip("Disc.zip", "a.bin" to "x", "sub/b.bin" to "y")
        val target = tmp.newFolder("psx")
        var calls = 0
        // Throws on the second file, so a finished file and a half one have to go.
        val result = Unpacker.extract(archive, target, freeSpace = plenty, progress = { if (++calls == 2) throw IllegalStateException("broken") })
        assertEquals(Unpacker.Result.Failed("broken"), result)
        assertEquals(0, target.list()!!.size)
        assertTrue(archive.exists())
    }

    @Test
    fun `a zip entry with a wrong checksum fails and is rolled back`() {
        // Stored (uncompressed), so changing a byte breaks only the checksum, not the zip structure.
        val archive = File(tmp.root, "Disc.zip")
        ZipOutputStream(archive.outputStream()).use { out ->
            listOf("a.cue" to "cue", "b.bin" to "GAMEDATA").forEach { (path, text) ->
                val data = text.toByteArray()
                val entry = ZipEntry(path).apply {
                    method = ZipEntry.STORED
                    size = data.size.toLong()
                    crc = CRC32().apply { update(data) }.value
                }
                out.putNextEntry(entry)
                out.write(data)
                out.closeEntry()
            }
        }
        val bytes = archive.readBytes()
        val at = String(bytes, Charsets.ISO_8859_1).indexOf("GAMEDATA")
        bytes[at] = 'X'.code.toByte()
        archive.writeBytes(bytes)

        val target = tmp.newFolder("psx")
        val result = Unpacker.extract(archive, target, freeSpace = plenty)
        assertTrue(result is Unpacker.Result.Failed)
        assertEquals(0, target.list()!!.size)
        assertTrue(archive.exists())
    }

    @Test
    fun `a damaged archive fails cleanly`() {
        val bad = File(tmp.root, "bad.zip").also { it.writeText("not a zip") }
        val result = Unpacker.extract(bad, tmp.newFolder("t"), freeSpace = plenty)
        assertTrue(result is Unpacker.Result.Failed)
        assertNull(Unpacker.list(bad))
    }
}

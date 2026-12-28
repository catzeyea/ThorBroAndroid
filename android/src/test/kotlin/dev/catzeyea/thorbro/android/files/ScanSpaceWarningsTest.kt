package dev.catzeyea.thorbro.android.files

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Warnings of the scan preview: not enough room or FAT32 on the target storage (issue #159). */
class ScanSpaceWarningsTest {

    private val internal = File("/storage/emulated/0")
    private val card = File("/storage/ABCD-1234")
    private val gb = 1_000_000_000L
    private val fat32Text = "A file is larger than 4 GB, which this card (FAT32) can't hold"

    private fun item(name: String, size: Long, storage: File = card, extract: Boolean = false) = ScanItem(
        File(internal, "Download/$name"), size, 0L, ScanGroup.Games, File(storage, "ROMs/switch"), "", extract = extract,
    )

    private fun warnings(
        items: List<ScanItem>,
        free: Map<File, Long> = mapOf(card to 10 * gb, internal to 10 * gb),
        fat32: Boolean = false,
        otherStorage: Set<File> = items.map { it.file }.toSet(),
    ) = scanSpaceWarnings(
        items,
        otherStorage,
        storageOf = { if (FileNames.isInside(card, it)) card else internal },
        freeSpace = { free.getValue(it) },
        isFat32 = { fat32 && it == card },
    )

    @Test
    fun `enough room gives no warning`() {
        assertEquals(emptyList<ScanWarning>(), warnings(listOf(item("a.nsp", gb))))
    }

    @Test
    fun `files for one storage are added up`() {
        val result = warnings(listOf(item("a.nsp", 6 * gb), item("b.nsp", 6 * gb)))
        val expected = Transfer.preflight(12 * gb, 10 * gb, 6 * gb, fat32 = false)!!
        assertEquals(listOf(ScanWarning(card, expected)), result)
    }

    @Test
    fun `each target storage is checked on its own`() {
        val items = listOf(item("a.nsp", 6 * gb), item("b.nsp", 6 * gb, storage = internal))
        assertEquals(emptyList<ScanWarning>(), warnings(items))
        val result = warnings(items, free = mapOf(card to 10 * gb, internal to gb))
        assertEquals(listOf(internal), result.map { it.storage })
    }

    @Test
    fun `a file over 4 GB warns on FAT32`() {
        val result = warnings(listOf(item("a.nsp", 5 * gb)), fat32 = true)
        assertEquals(listOf(ScanWarning(card, fat32Text)), result)
    }

    @Test
    fun `on a full storage only files with content warn`() {
        val full = mapOf(card to 0L)
        assertEquals(emptyList<ScanWarning>(), warnings(listOf(item("empty.nsp", 0L)), free = full))
        assertEquals(listOf(card), warnings(listOf(item("a.nsp", 1L)), free = full).map { it.storage })
    }

    @Test
    fun `renames and archives to unpack are not checked`() {
        val renamed = item("a.nsp", 50 * gb)
        val archive = item("b.zip", 50 * gb, extract = true)
        assertEquals(emptyList<ScanWarning>(), warnings(listOf(renamed, archive), fat32 = true, otherStorage = setOf(archive.file)))
    }
}

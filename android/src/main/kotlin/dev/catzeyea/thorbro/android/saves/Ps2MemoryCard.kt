package dev.catzeyea.thorbro.android.saves

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.text.Normalizer
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Reads a PS2 memory card image (`Mcd001.ps2`, a raw 8 MB card as AetherSX2 / NetherSX2 and PCSX2
 * keep it): whether it is formatted, and the save folders on it with their titles. Read only: the
 * file is opened with mode `r`, nothing is ever written. A missing, too short, broken or foreign
 * file gives [Status.Unreadable]; nothing throws.
 *
 * Format: Ross Ridge's "PlayStation 2 Memory Card File System" (https://ps2savetools.com/ps2memcardformat.html)
 * and the icon.sys table at https://ps2savetools.com/documents/iconsys-format/, checked against a
 * NetherSX2 card from the Thor:
 * - Pages of 512 data bytes; with the ECC flag (bit 0 of `card_flags` at 0x151) each page is
 *   followed by 16 spare bytes, so a raw page is 528 bytes (8 MB card: 16384 pages, 8650752 bytes).
 * - Superblock in page 0: magic, `page_len` 0x28, `pages_per_cluster` 0x2A, `clusters_per_card` 0x30,
 *   `alloc_offset` 0x34, `rootdir_cluster` 0x3C, `ifc_list` 0x50 (32 absolute cluster numbers).
 * - Double-indirect FAT: `ifc_list` -> indirect clusters -> FAT clusters -> one 32 bit entry per
 *   allocatable cluster. Bit 31 set: allocated; low 31 bits: next cluster; 0xFFFFFFFF: last one.
 *   FAT indexes and directory clusters are relative to `alloc_offset`.
 * - Directory entries of 512 bytes: mode 0x00 (0x8000 exists, 0x0020 directory, 0x0010 file),
 *   length 0x04 (entries of a directory, bytes of a file), cluster 0x10, modified 0x18, name 0x40.
 *   The root's first entry holds the number of entries in the root.
 * - Times: second, minute, hour, day, month at bytes 1-5, the year as 16 bit LE at 6, in Japan time
 *   (UTC+9) "regardless of the timezone the PS2 console was configured to use".
 * - icon.sys: magic `PS2D`, at 6 the byte offset of the title's second line, the title at 192
 *   (68 bytes, Shift-JIS, NUL-terminated). Games write it in full-width characters; NFKC turns
 *   them into plain ones. The two lines are joined with a space.
 */
object Ps2MemoryCard {

    enum class Status {
        /** A PS2 file system was found; [Card.saves] lists its save folders (maybe none). */
        Formatted,

        /** Erased flash only (every byte of the first page is 0xFF), the size of a card: never formatted. */
        Unformatted,

        /** Missing, too short, broken, or not a PS2 card. */
        Unreadable,
    }

    /**
     * One save folder in the card's root. [title]: from its icon.sys, null when that is missing or
     * can't be read. [serial]: from the folder name ([serial]). [modified]: the folder's change time
     * in milliseconds since 1970, null when it is not a valid date.
     */
    data class CardSave(val folder: String, val title: String?, val serial: String?, val modified: Long?)

    /** The card's state and its save folders, in the order of the card's root directory. */
    data class Card(val status: Status, val saves: List<CardSave> = emptyList())

    private val UNREADABLE = Card(Status.Unreadable)

    private const val MAGIC = "Sony PS2 Memory Card Format "
    private const val PAGE_LEN = 512
    private const val SPARE_LEN = 16
    private const val FLAGS_AT = 0x151
    private const val FLAG_ECC = 0x01
    private const val IFC_SLOTS = 32
    private const val MAX_PAGES_PER_CLUSTER = 16
    private const val ENTRY_LEN = 512
    private const val DF_EXISTS = 0x8000
    private const val DF_FILE = 0x0010
    private const val DF_DIRECTORY = 0x0020
    private const val ALLOCATED = 0x80000000L
    private const val LAST = 0xFFFFFFFFL
    private const val NEXT_MASK = 0x7FFFFFFFL

    /**
     * An unformatted card is only recognised at the size of the smallest PS2 card (8 MB without
     * spare bytes); a shorter file of 0xFF bytes is no card.
     */
    private const val MIN_CARD_SIZE = 8L * 1024 * 1024

    private const val ICON_SYS = "icon.sys"
    private const val ICON_MAGIC = "PS2D"
    private const val LINE_BREAK_AT = 6
    private const val TITLE_AT = 192
    private const val TITLE_LEN = 68
    private const val MAX_ICON_SYS = 64 * 1024

    private val JAPAN = ZoneOffset.ofHours(9)
    private val SJIS: Charset = Charset.forName("Shift_JIS")

    /**
     * PS2 save folders start with `B`, a region letter and the game's product code, then a name the
     * game chooses (`BESLES-54186DMC3SE`, as found on the Thor's card; the scheme is observed, not
     * from a specification).
     */
    private val SAVE_FOLDER = Regex("^B[A-Z]([A-Z]{4})-([0-9]{5})")

    /** The product code in a save folder's name (`BESLES-54186DMC3SE` -> `SLES-54186`), or null. */
    fun serial(folder: String): String? = SAVE_FOLDER.find(folder)?.let { "${it.groupValues[1]}-${it.groupValues[2]}" }

    /** Reads [file]; never writes, never throws. */
    fun read(file: File): Card {
        if (!file.isFile) return UNREADABLE
        return runCatching { RandomAccessFile(file, "r").use(::readCard) }.getOrElse { UNREADABLE }
    }

    private fun readCard(raf: RandomAccessFile): Card {
        val head = raf.bytesAt(0, PAGE_LEN) ?: return UNREADABLE
        if (head.all { it == 0xFF.toByte() }) {
            return if (raf.length() >= MIN_CARD_SIZE) Card(Status.Unformatted) else UNREADABLE
        }
        if (String(head, 0, MAGIC.length, Charsets.ISO_8859_1) != MAGIC) return UNREADABLE
        val pageLen = head.le16(0x28)
        val pagesPerCluster = head.le16(0x2A)
        val clusters = head.le32(0x30)
        val allocOffset = head.le32(0x34)
        val rootCluster = head.le32(0x3C)
        val ifc = LongArray(IFC_SLOTS) { head.le32(0x50 + 4 * it) }
        // Ridge documents the 16 spare bytes for 512 byte pages only, so other page sizes are not read.
        if (pageLen != PAGE_LEN || pagesPerCluster !in 1..MAX_PAGES_PER_CLUSTER) return UNREADABLE
        if (clusters == 0L || allocOffset >= clusters || rootCluster >= clusters - allocOffset) return UNREADABLE
        if (ifc[0] == 0L || ifc[0] >= clusters) return UNREADABLE
        val rawPage = PAGE_LEN + if (head[FLAGS_AT].toInt() and FLAG_ECC != 0) SPARE_LEN else 0
        if (raf.length() < clusters * pagesPerCluster * rawPage) return UNREADABLE

        val image = Image(raf, pagesPerCluster, rawPage, clusters, allocOffset, ifc)
        val first = image.chain(rootCluster, ENTRY_LEN.toLong()) ?: return UNREADABLE
        val count = first.le32(4)
        if (count < 2 || count > image.maxEntries) return UNREADABLE
        val root = image.chain(rootCluster, count * ENTRY_LEN) ?: return UNREADABLE
        val saves = entries(root, count.toInt())
            .filter { it.isDirectory && it.name != "." && it.name != ".." }
            .map { CardSave(it.name, runCatching { title(image, it) }.getOrNull(), serial(it.name), it.modified) }
        return Card(Status.Formatted, saves)
    }

    private class Entry(val mode: Int, val length: Long, val cluster: Long, val name: String, val modified: Long?) {
        val exists: Boolean get() = mode and DF_EXISTS != 0
        val isDirectory: Boolean get() = exists && mode and DF_DIRECTORY != 0
        val isFile: Boolean get() = exists && mode and DF_FILE != 0
    }

    private fun entries(dir: ByteArray, count: Int): List<Entry> = (0 until count).map { i ->
        val at = i * ENTRY_LEN
        val name = dir.copyOfRange(at + 0x40, at + 0x60).takeWhile { it != 0.toByte() }.toByteArray().toString(Charsets.ISO_8859_1)
        Entry(dir.le16(at), dir.le32(at + 4), dir.le32(at + 0x10), name, time(dir, at + 0x18))
    }

    /** The 8 byte card time at [at] in milliseconds since 1970, or null if it is no valid date. */
    private fun time(bytes: ByteArray, at: Int): Long? = runCatching {
        LocalDateTime.of(
            bytes.le16(at + 6),
            bytes[at + 5].toInt() and 0xFF,
            bytes[at + 4].toInt() and 0xFF,
            bytes[at + 3].toInt() and 0xFF,
            bytes[at + 2].toInt() and 0xFF,
            bytes[at + 1].toInt() and 0xFF,
        ).toInstant(JAPAN).toEpochMilli()
    }.getOrNull()

    /** The title in [save]'s icon.sys, or null. */
    private fun title(image: Image, save: Entry): String? {
        if (save.length < 2 || save.length > image.maxEntries) return null
        val dir = image.chain(save.cluster, save.length * ENTRY_LEN) ?: return null
        val icon = entries(dir, save.length.toInt()).firstOrNull { it.isFile && it.name == ICON_SYS } ?: return null
        if (icon.length < TITLE_AT + TITLE_LEN || icon.length > MAX_ICON_SYS) return null
        val data = image.chain(icon.cluster, icon.length) ?: return null
        if (String(data, 0, ICON_MAGIC.length, Charsets.ISO_8859_1) != ICON_MAGIC) return null
        val raw = data.copyOfRange(TITLE_AT, TITLE_AT + TITLE_LEN).takeWhile { it != 0.toByte() }.toByteArray()
        val lineBreak = data.le16(LINE_BREAK_AT)
        val lines = if (lineBreak in 1 until raw.size) listOf(raw.copyOfRange(0, lineBreak), raw.copyOfRange(lineBreak, raw.size)) else listOf(raw)
        return lines
            .map { Normalizer.normalize(it.toString(SJIS), Normalizer.Form.NFKC).trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .ifEmpty { null }
    }

    /** Cluster and FAT access on the open card. Clusters here are relative to `alloc_offset` unless named absolute. */
    private class Image(
        private val raf: RandomAccessFile,
        private val pagesPerCluster: Int,
        private val rawPage: Int,
        private val clusters: Long,
        private val allocOffset: Long,
        private val ifc: LongArray,
    ) {
        private val clusterLen = PAGE_LEN * pagesPerCluster
        private val perCluster = clusterLen / 4
        private val allocatable = clusters - allocOffset
        private val tables = HashMap<Long, ByteArray>()

        /** More entries than the allocatable clusters can hold means a broken length. */
        val maxEntries: Long = allocatable * clusterLen / ENTRY_LEN

        /** The data bytes of absolute cluster [abs] (spare bytes left out), or null. */
        private fun cluster(abs: Long): ByteArray? {
            if (abs !in 0 until clusters) return null
            val out = ByteArray(clusterLen)
            for (page in 0 until pagesPerCluster) {
                val bytes = raf.bytesAt((abs * pagesPerCluster + page) * rawPage, PAGE_LEN) ?: return null
                bytes.copyInto(out, page * PAGE_LEN)
            }
            return out
        }

        /** A FAT or indirect table cluster, read once. */
        private fun table(abs: Long): ByteArray? = tables[abs] ?: cluster(abs)?.also { tables[abs] = it }

        /** The FAT entry of relative cluster [rel], or null if the FAT can't be reached. */
        private fun fat(rel: Long): Long? {
            val tableIndex = rel / perCluster
            val slot = tableIndex / perCluster
            if (slot >= IFC_SLOTS) return null
            val indirect = table(ifc[slot.toInt()]) ?: return null
            val fatCluster = indirect.le32(((tableIndex % perCluster) * 4).toInt())
            val fat = table(fatCluster) ?: return null
            return fat.le32(((rel % perCluster) * 4).toInt())
        }

        /**
         * The first [length] bytes of the chain that starts at relative cluster [first], or null when
         * the chain is shorter, leaves the card, runs through a free cluster or comes back to itself.
         */
        fun chain(first: Long, length: Long): ByteArray? {
            if (length < 0 || length > allocatable * clusterLen) return null
            val out = ByteArray(length.toInt())
            val seen = HashSet<Long>()
            var rel = first
            var done = 0
            while (done < out.size) {
                if (rel !in 0 until allocatable || !seen.add(rel)) return null
                val entry = fat(rel) ?: return null
                if (entry and ALLOCATED == 0L) return null
                val data = cluster(allocOffset + rel) ?: return null
                val n = minOf(clusterLen, out.size - done)
                data.copyInto(out, done, 0, n)
                done += n
                if (done < out.size) {
                    if (entry == LAST) return null
                    rel = entry and NEXT_MASK
                }
            }
            return out
        }
    }

    // --- Reading -----------------------------------------------------------------------------------

    /** [size] bytes at [offset], or null if the file doesn't hold all of them. */
    private fun RandomAccessFile.bytesAt(offset: Long, size: Int): ByteArray? {
        if (offset < 0 || offset > length() - size) return null
        seek(offset)
        return ByteArray(size).also { readFully(it) }
    }

    private fun ByteArray.le16(offset: Int): Int = ByteBuffer.wrap(this, offset, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF

    private fun ByteArray.le32(offset: Int): Long = ByteBuffer.wrap(this, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
}

package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.CardSave
import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard.Status
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant

/**
 * The PS2 memory card reader on cards built byte by byte here (no real card in the repo). Layout as
 * in Ross Ridge's description and as found on a NetherSX2 card from the Thor: 528 byte pages (512
 * data + 16 spare) when the ECC flag is set, 2 pages per cluster, a double-indirect FAT, the root
 * directory at the first allocatable cluster.
 */
class Ps2MemoryCardTest {

    @get:Rule
    val tmp = TemporaryFolder()

    // --- Card builder ------------------------------------------------------------------------------

    /** A PS2 card time (second, minute, hour, day, month, year), as the card keeps it: Japan time. */
    private data class Time(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val second: Int)

    /** One file in a save folder. */
    private class FileSpec(val name: String, val data: ByteArray, val clusters: List<Int>? = null)

    /**
     * A card with [clusters] clusters of 1024 bytes. Cluster 0 holds the superblock, cluster 8 the
     * indirect FAT table, clusters 9.. the FAT; allocatable clusters start at [ALLOC_OFFSET].
     * FAT indexes and directory clusters are relative to it, as on a real card.
     */
    private class CardBuilder(val clusters: Int = 512, val ecc: Boolean = true) {
        val rawPage = if (ecc) 528 else 512
        val bytes = ByteArray(clusters * 2 * rawPage) { 0xFF.toByte() }
        private val fat = IntArray(clusters - ALLOC_OFFSET) { FREE }
        private var next = 0

        init {
            // The spare areas hold ECC on a real card: fill them with something that is no card data.
            if (ecc) for (page in 0 until clusters * 2) bytes.fill(0x5A, page * rawPage + 512, page * rawPage + 528)
        }

        /** [count] free clusters, from the next free one on. */
        fun take(count: Int): List<Int> = (0 until count).map { _ ->
            while (fat[next] != FREE) next++
            next.also { fat[it] = RESERVED }
        }

        fun clustersFor(size: Int) = maxOf(1, (size + 1023) / 1024)

        /** Writes [data] into [chain] (relative clusters) and links them in the FAT. */
        fun write(data: ByteArray, chain: List<Int>) {
            chain.forEachIndexed { i, rel ->
                fat[rel] = if (i == chain.lastIndex) END else (ALLOCATED or chain[i + 1])
                val chunk = data.copyOfRange(minOf(i * 1024, data.size), minOf((i + 1) * 1024, data.size))
                val padded = chunk.copyOf(1024)
                val abs = ALLOC_OFFSET + rel
                for (p in 0 until 2) padded.copyInto(bytes, (abs * 2 + p) * rawPage, p * 512, p * 512 + 512)
            }
        }

        /** Writes [data] to new clusters (or to [at]) and returns the first one. */
        fun writeNew(data: ByteArray, at: List<Int>? = null): Int {
            val chain = at?.onEach { fat[it] = RESERVED } ?: take(clustersFor(data.size))
            write(data, chain)
            return chain.first()
        }

        /** Superblock and FAT; [magic] and [pageLen] can be broken on purpose. */
        fun finish(magic: String = MAGIC, pageLen: Int = 512, ifc0: Int = IFC_CLUSTER): ByteArray {
            val sb = ByteArray(512) { 0xFF.toByte() }
            sb.putText(0, magic)
            sb.putText(0x1C, "1.2.0.0\u0000\u0000\u0000\u0000\u0000")
            sb.putLe16(0x28, pageLen)
            sb.putLe16(0x2A, 2)
            sb.putLe16(0x2C, 16)
            sb.putLe16(0x2E, 0xFF00)
            sb.putLe32(0x30, clusters)
            sb.putLe32(0x34, ALLOC_OFFSET)
            sb.putLe32(0x38, clusters - ALLOC_OFFSET - 16)
            sb.putLe32(0x3C, 0)
            sb.putLe32(0x40, clusters / 8 - 1)
            sb.putLe32(0x44, clusters / 8 - 2)
            for (i in 0 until 32) sb.putLe32(0x50 + 4 * i, if (i == 0) ifc0 else 0)
            for (i in 0 until 32) sb.putLe32(0xD0 + 4 * i, -1)
            sb[0x150] = 2
            sb[0x151] = if (ecc) 0x2B else 0x2A // the Thor's card has 0x2B; bit 0 is the ECC flag
            sb.copyInto(bytes, 0)
            // Indirect table: one entry per FAT cluster; each FAT cluster holds 256 entries.
            val fatClusters = (fat.size + 255) / 256
            val indirect = ByteArray(1024)
            for (i in 0 until fatClusters) indirect.putLe32(4 * i, IFC_CLUSTER + 1 + i)
            putCluster(IFC_CLUSTER, indirect)
            for (f in 0 until fatClusters) {
                val table = ByteArray(1024) { 0xFF.toByte() }
                for (e in 0 until 256) {
                    val n = f * 256 + e
                    if (n < fat.size) table.putLe32(4 * e, if (fat[n] == RESERVED) END else fat[n])
                }
                putCluster(IFC_CLUSTER + 1 + f, table)
            }
            return bytes
        }

        private fun putCluster(abs: Int, data: ByteArray) {
            for (p in 0 until 2) data.copyInto(bytes, (abs * 2 + p) * rawPage, p * 512, p * 512 + 512)
        }

        /** Sets FAT entry [rel] by hand (to build broken chains). */
        fun link(rel: Int, value: Int) {
            fat[rel] = value
        }

        companion object {
            const val ALLOC_OFFSET = 16
            const val IFC_CLUSTER = 8
            const val FREE = 0x7FFFFFFF
            const val RESERVED = -2
            const val END = -1 // 0xFFFFFFFF
            const val ALLOCATED = Int.MIN_VALUE // 0x80000000
        }
    }

    private class Entry(val mode: Int, val length: Int, val cluster: Int, val name: String, val modified: Time? = null)

    private fun entries(list: List<Entry>): ByteArray {
        val out = ByteArray(list.size * 512)
        list.forEachIndexed { i, e ->
            val at = i * 512
            out.putLe16(at, e.mode)
            out.putLe32(at + 4, e.length)
            out.putLe32(at + 0x10, e.cluster)
            e.modified?.let { t ->
                out[at + 0x19] = t.second.toByte()
                out[at + 0x1A] = t.minute.toByte()
                out[at + 0x1B] = t.hour.toByte()
                out[at + 0x1C] = t.day.toByte()
                out[at + 0x1D] = t.month.toByte()
                out.putLe16(at + 0x1E, t.year)
            }
            out.putText(at + 0x40, e.name)
        }
        return out
    }

    /** A save folder to put on a card. [iconSys]: null leaves icon.sys out. */
    private data class SaveSpec(
        val folder: String,
        val iconSys: ByteArray?,
        val modified: Time = Time(2026, 11, 8, 0, 37, 14),
        val dirClusters: List<Int>? = null,
        val iconClusters: List<Int>? = null,
        val extra: List<FileSpec> = listOf(FileSpec("SAVEDATA", ByteArray(3000) { it.toByte() })),
        val mode: Int = DIR,
    )

    /** Writes the saves and the root directory (always at relative cluster 0) to [card]. */
    private fun build(card: CardBuilder, saves: List<SaveSpec>, rootExtra: List<Entry> = emptyList(), rootClusters: List<Int>? = null): CardBuilder {
        // Clusters given by hand are reserved first, so no other chain takes them.
        rootClusters?.forEach { card.link(it, CardBuilder.RESERVED) }
        saves.forEach { save -> save.dirClusters?.forEach { card.link(it, CardBuilder.RESERVED) } }
        val rootCount = 2 + saves.size + rootExtra.size
        val rootChain = rootClusters ?: card.take(card.clustersFor(rootCount * 512))
        val rootEntries = mutableListOf(
            Entry(DIR, rootCount, 0, "."),
            Entry(DIR or 0x2000, 0, 0, ".."),
        )
        for (save in saves) {
            val files = mutableListOf<Pair<FileSpec, Int>>()
            val all = listOfNotNull(save.iconSys?.let { FileSpec("icon.sys", it, save.iconClusters) }) + save.extra
            val dirCount = 2 + all.size
            val dirChain = save.dirClusters ?: card.take(card.clustersFor(dirCount * 512))
            for (f in all) files += f to card.writeNew(f.data, f.clusters)
            val dir = entries(
                listOf(Entry(DIR, 0, 0, "."), Entry(DIR, 0, 0, "..")) +
                    files.map { (f, c) -> Entry(FILE, f.data.size, c, f.name, save.modified) },
            )
            card.write(dir, dirChain)
            rootEntries += Entry(save.mode, dirCount, dirChain.first(), save.folder, save.modified)
        }
        rootEntries += rootExtra
        card.write(entries(rootEntries), rootChain)
        return card
    }

    /** An icon.sys (964 bytes) with [lines] as title, each line in full-width Shift-JIS, as games write it. */
    private fun iconSys(vararg lines: String, magic: String = "PS2D"): ByteArray {
        val out = ByteArray(964)
        out.putText(0, magic)
        val encoded = lines.map { fullWidth(it).toByteArray(SJIS) }
        if (encoded.size > 1) out.putLe16(6, encoded[0].size)
        encoded.fold(192) { at, b -> b.copyInto(out, at); at + b.size }
        return out
    }

    private fun fullWidth(text: String) = text.map { c ->
        when (c) {
            ' ' -> '　'
            in '!'..'~' -> c + 0xFEE0
            else -> c
        }
    }.joinToString("")

    private fun file(bytes: ByteArray, name: String = "Mcd001.ps2") = tmp.newFile(name).apply { writeBytes(bytes) }

    private fun read(card: CardBuilder) = Ps2MemoryCard.read(file(card.finish()))

    private fun jst(iso: String) = Instant.parse(iso).toEpochMilli()

    private val dmc3 = SaveSpec("BESLES-54186DMC3SE", iconSys("Devil May Cry 3", "Special Edition"))

    // --- Formatted cards ---------------------------------------------------------------------------

    @Test
    fun `a card with one game lists its folder, title, serial and time`() {
        val card = read(build(CardBuilder(), listOf(dmc3)))
        assertEquals(Status.Formatted, card.status)
        // Card times are Japan time: 2026-11-08 00:37:14 JST is 15:37:14 UTC the day before.
        assertEquals(
            listOf(CardSave("BESLES-54186DMC3SE", "Devil May Cry 3 Special Edition", "SLES-54186", jst("2026-11-07T15:37:14Z"))),
            card.saves,
        )
    }

    @Test
    fun `a card with two games lists both, also across FAT clusters and split chains`() {
        val builder = CardBuilder(clusters = 1024)
        val second = SaveSpec(
            "BASLUS-21050GAME01",
            iconSys("Second Game"),
            modified = Time(2025, 1, 2, 3, 4, 5),
            // Folder and icon.sys behind the first FAT cluster (relative index 256 and up), not in a row.
            dirClusters = listOf(300, 410),
            iconClusters = listOf(520),
        )
        val card = read(build(builder, listOf(dmc3, second), rootClusters = listOf(0, 700)))
        assertEquals(Status.Formatted, card.status)
        assertEquals(listOf("BESLES-54186DMC3SE", "BASLUS-21050GAME01"), card.saves.map { it.folder })
        assertEquals(listOf("Devil May Cry 3 Special Edition", "Second Game"), card.saves.map { it.title })
        assertEquals(listOf("SLES-54186", "SLUS-21050"), card.saves.map { it.serial })
        assertEquals(jst("2025-01-01T18:04:05Z"), card.saves[1].modified)
    }

    @Test
    fun `a formatted card without saves is formatted and empty`() {
        val card = read(build(CardBuilder(), emptyList()))
        assertEquals(Status.Formatted, card.status)
        assertEquals(emptyList<CardSave>(), card.saves)
    }

    @Test
    fun `a card without ECC (512 byte pages) is read too`() {
        val card = read(build(CardBuilder(ecc = false), listOf(dmc3)))
        assertEquals(Status.Formatted, card.status)
        assertEquals("Devil May Cry 3 Special Edition", card.saves.single().title)
    }

    @Test
    fun `deleted entries and plain files in the root are skipped`() {
        val deleted = SaveSpec("BESLES-11111GONE", iconSys("Gone"), mode = DIR and 0x8000.inv())
        val card = read(build(CardBuilder(), listOf(deleted, dmc3), rootExtra = listOf(Entry(FILE, 10, 0, "loose.bin"))))
        assertEquals(listOf("BESLES-54186DMC3SE"), card.saves.map { it.folder })
    }

    @Test
    fun `a save without icon sys, or with a broken one, has no title`() {
        val noIcon = SaveSpec("BESLES-22222NOICON", iconSys = null)
        val badIcon = SaveSpec("BESLES-33333BADICON", iconSys("Bad", magic = "XXXX"))
        val card = read(build(CardBuilder(), listOf(noIcon, badIcon)))
        assertEquals(Status.Formatted, card.status)
        assertEquals(listOf<String?>(null, null), card.saves.map { it.title })
        assertEquals(listOf("SLES-22222", "SLES-33333"), card.saves.map { it.serial })
    }

    @Test
    fun `a one line title is kept as it is, full-width characters become normal ones`() {
        val card = read(build(CardBuilder(), listOf(SaveSpec("BISLPM-65000ABC", iconSys("Game 2: Ｘ")))))
        assertEquals("Game 2: X", card.saves.single().title)
    }

    @Test
    fun `an impossible time gives no time`() {
        val card = read(build(CardBuilder(), listOf(SaveSpec("BESLES-54186DMC3SE", iconSys("X"), modified = Time(2026, 13, 40, 25, 0, 0)))))
        assertNull(card.saves.single().modified)
    }

    // --- Not formatted, unreadable -----------------------------------------------------------------

    @Test
    fun `a card of only 0xFF bytes is not formatted`() {
        val card = Ps2MemoryCard.read(file(ByteArray(8_650_752) { 0xFF.toByte() }))
        assertEquals(Status.Unformatted, card.status)
        assertEquals(emptyList<CardSave>(), card.saves)
    }

    @Test
    fun `too short files are unreadable, also when they are all 0xFF`() {
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(ByteArray(0), "empty.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(ByteArray(100) { 0xFF.toByte() }, "short.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(ByteArray(4096) { 0xFF.toByte() }, "small.ps2")).status)
        // A good superblock, but the file ends before the card does.
        val whole = build(CardBuilder(), listOf(dmc3)).finish()
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(whole.copyOf(whole.size / 2), "cut.ps2")).status)
    }

    @Test
    fun `a broken superblock is unreadable`() {
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(build(CardBuilder(), listOf(dmc3)).finish(magic = "Sony PS1 Memory Card Format "), "a.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(build(CardBuilder(), listOf(dmc3)).finish(pageLen = 0), "b.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(build(CardBuilder(), listOf(dmc3)).finish(ifc0 = 999_999), "c.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(ByteArray(8_650_752) { (it * 7).toByte() }, "d.ps2")).status)
    }

    @Test
    fun `a FAT loop in the root directory is unreadable and does not hang`() {
        // Seven root entries need four clusters; the chain goes 0 -> 1 -> 0 -> 1 -> ... instead.
        val looped = build(CardBuilder(), List(5) { SaveSpec("BESLES-5555${it}X", iconSys("L$it")) }, rootClusters = listOf(0, 1, 2, 3))
        looped.link(1, CardBuilder.ALLOCATED or 0)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(looped.finish())).status)
    }

    @Test
    fun `a root chain that ends too early is unreadable`() {
        val cut = build(CardBuilder(), List(5) { SaveSpec("BESLES-6666${it}X", iconSys("C$it")) }, rootClusters = listOf(0, 1, 2, 3))
        cut.link(1, CardBuilder.END)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(file(cut.finish())).status)
    }

    @Test
    fun `a save folder with a broken chain is listed without a title`() {
        val builder = build(CardBuilder(), listOf(dmc3.copy(iconClusters = listOf(200))))
        builder.link(200, CardBuilder.FREE) // icon.sys points into a free cluster
        val card = Ps2MemoryCard.read(file(builder.finish()))
        assertEquals(Status.Formatted, card.status)
        assertEquals("BESLES-54186DMC3SE", card.saves.single().folder)
        assertNull(card.saves.single().title)
    }

    @Test
    fun `a missing file or a folder is unreadable`() {
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(File(tmp.root, "nope.ps2")).status)
        assertEquals(Status.Unreadable, Ps2MemoryCard.read(tmp.newFolder("Folder.ps2")).status)
    }

    @Test
    fun `reading never changes the card`() {
        val bytes = build(CardBuilder(), listOf(dmc3)).finish()
        val card = file(bytes)
        card.setLastModified(1_700_000_000_000)
        Ps2MemoryCard.read(card)
        assertArrayEquals(bytes, card.readBytes())
        assertEquals(1_700_000_000_000, card.lastModified())
    }

    // --- Serial -------------------------------------------------------------------------------------

    @Test
    fun `the serial comes from the folder name`() {
        assertEquals("SLES-54186", Ps2MemoryCard.serial("BESLES-54186DMC3SE"))
        assertEquals("SLUS-21050", Ps2MemoryCard.serial("BASLUS-21050GAME"))
        assertEquals("SLPM-65000", Ps2MemoryCard.serial("BISLPM-65000"))
        assertEquals("SCES-50000", Ps2MemoryCard.serial("BESCES-50000ABC"))
        assertNull(Ps2MemoryCard.serial("ICONS"))
        assertNull(Ps2MemoryCard.serial("BESLES54186"))
        assertNull(Ps2MemoryCard.serial("XESLES-54186"))
    }

    private companion object {
        const val MAGIC = "Sony PS2 Memory Card Format "
        const val DIR = 0x8427 // exists, directory, readable, writable, executable (as on the Thor's card)
        const val FILE = 0x8497 // exists, file, readable, writable, executable
        val SJIS = charset("Shift_JIS")

        fun ByteArray.put(offset: Int, value: ByteArray) = value.copyInto(this, offset)
        fun ByteArray.putText(offset: Int, text: String) = put(offset, text.toByteArray(Charsets.ISO_8859_1))
        fun ByteArray.putLe16(offset: Int, value: Int) = put(offset, ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array())
        fun ByteArray.putLe32(offset: Int, value: Int) = put(offset, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())
    }
}

package dev.catzeyea.thorbro.android.saves

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * PS2 memory cards built byte by byte for tests (no real card in the repo). Layout as in Ross Ridge's
 * description and as found on a NetherSX2 card from the Thor: 528 byte pages (512 data + 16 spare)
 * when the ECC flag is set, 2 pages per cluster, a double-indirect FAT, the root directory at the
 * first allocatable cluster. Used by [Ps2MemoryCardTest] and the engine tests.
 */
object Ps2TestCards {
    const val MAGIC = "Sony PS2 Memory Card Format "
    const val DIR = 0x8427 // exists, directory, readable, writable, executable (as on the Thor's card)
    const val FILE = 0x8497 // exists, file, readable, writable, executable
    val SJIS = charset("Shift_JIS")

    fun ByteArray.put(offset: Int, value: ByteArray) = value.copyInto(this, offset)
    fun ByteArray.putText(offset: Int, text: String) = put(offset, text.toByteArray(Charsets.ISO_8859_1))
    fun ByteArray.putLe16(offset: Int, value: Int) = put(offset, ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(value.toShort()).array())
    fun ByteArray.putLe32(offset: Int, value: Int) = put(offset, ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array())

    /** A PS2 card time (second, minute, hour, day, month, year), as the card keeps it: Japan time. */
    data class Time(val year: Int, val month: Int, val day: Int, val hour: Int, val minute: Int, val second: Int)

    /** One file in a save folder. */
    class FileSpec(val name: String, val data: ByteArray, val clusters: List<Int>? = null)

    /**
     * A card with [clusters] clusters of 1024 bytes. Cluster 0 holds the superblock, cluster 8 the
     * indirect FAT table, clusters 9.. the FAT; allocatable clusters start at [ALLOC_OFFSET].
     * FAT indexes and directory clusters are relative to it, as on a real card.
     */
    class CardBuilder(val clusters: Int = 512, val ecc: Boolean = true) {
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

    class Entry(val mode: Int, val length: Int, val cluster: Int, val name: String, val modified: Time? = null)

    fun entries(list: List<Entry>): ByteArray {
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
    data class CardSaveSpec(
        val folder: String,
        val iconSys: ByteArray?,
        val modified: Time = Time(2026, 11, 8, 0, 37, 14),
        val dirClusters: List<Int>? = null,
        val iconClusters: List<Int>? = null,
        val extra: List<FileSpec> = listOf(FileSpec("SAVEDATA", ByteArray(3000) { it.toByte() })),
        val mode: Int = DIR,
    )

    /** Writes the saves and the root directory (always at relative cluster 0) to [card]. */
    fun build(card: CardBuilder, saves: List<CardSaveSpec>, rootExtra: List<Entry> = emptyList(), rootClusters: List<Int>? = null): CardBuilder {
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
    fun iconSys(vararg lines: String, magic: String = "PS2D"): ByteArray {
        val out = ByteArray(964)
        out.putText(0, magic)
        val encoded = lines.map { fullWidth(it).toByteArray(SJIS) }
        if (encoded.size > 1) out.putLe16(6, encoded[0].size)
        encoded.fold(192) { at, b -> b.copyInto(out, at); at + b.size }
        return out
    }

    fun fullWidth(text: String) = text.map { c ->
        when (c) {
            ' ' -> '　'
            in '!'..'~' -> c + 0xFEE0
            else -> c
        }
    }.joinToString("")

    /** The save found on the Thor's card: Devil May Cry 3 Special Edition. */
    val DMC3 = CardSaveSpec("BESLES-54186DMC3SE", iconSys("Devil May Cry 3", "Special Edition"))

    /** A formatted 512 cluster card with [saves] on it, as raw bytes. */
    fun card(vararg saves: CardSaveSpec): ByteArray = build(CardBuilder(), saves.toList()).finish()

    /** An unformatted card: 8 MB of erased flash, as NetherSX2 creates Mcd002.ps2. */
    fun unformattedCard(): ByteArray = ByteArray(8_650_752) { 0xFF.toByte() }
}

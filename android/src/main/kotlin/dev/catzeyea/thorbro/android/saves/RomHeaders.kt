package dev.catzeyea.thorbro.android.saves

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.util.Locale

/**
 * Game IDs and names from ROM headers and Wii save banners, to match saves to games. Each reader
 * reads a few small blocks with [RandomAccessFile], never the whole image. A file that is missing,
 * too short, broken or of another kind gives null; nothing throws.
 *
 * Formats (checked against the ROMs and saves on a real Thor):
 * - 3DS `.3ds` / `.cci`: Azahar's `NCSD_Header`, `NCCH_Header`, `ExeFs_Header` (`src/core/file_sys/ncch_container.h`)
 *   and `SMDH` (`src/core/loader/smdh.h`).
 * - Wii / GameCube ISO, WBFS, WIA and RVZ: Dolphin's `docs/WiaAndRvz.md` and `Source/Core/DiscIO/WbfsBlob.cpp`.
 * - Wii save banner: Dolphin's `Source/Core/DiscIO/WiiSaveBanner.h`.
 *
 * Not read (yet): .cia, .zcci / .zcxi, GCZ.
 */
object RomHeaders {

    /** A 3DS image: [titleId] as 16 hex digits in upper case; [name] is empty when it can't be read. */
    data class N3dsHeader(val titleId: String, val name: String)

    enum class Platform { Wii, GameCube }

    /** A Wii or GameCube disc: [gameId] is 6 capital letters or digits (`RK5P01`), [title] the internal title. */
    data class DiscHeader(val gameId: String, val title: String, val platform: Platform)

    // --- 3DS ------------------------------------------------------------------------------------

    private const val MEDIA_UNIT = 0x200L
    private const val HEADER_SIZE = 0x200
    private const val EXEFS_HEADER_SIZE = 0x200
    private const val EXEFS_ENTRIES = 10
    private const val NO_CRYPTO = 0x04
    private const val SMDH_TITLE_SIZE = 0x200
    private const val ENGLISH = 1

    /**
     * The title ID of a `.3ds` / `.cci` image (NCSD magic at 0x100, title ID as u64 LE at 0x108), and
     * the English title from the icon (SMDH) in the ExeFS of partition 0. The name is only read from
     * an NCCH marked `no_crypto` (Azahar doesn't run encrypted ones anyway); otherwise it is empty.
     */
    fun n3ds(file: File): N3dsHeader? = read(file) { raf ->
        val ncsd = raf.bytesAt(0, HEADER_SIZE) ?: return@read null
        if (ncsd.text(0x100, 4) != "NCSD") return@read null
        val titleId = ncsd.le64(0x108)
        if (titleId == 0L) return@read null
        N3dsHeader(String.format(Locale.ROOT, "%016X", titleId), n3dsName(raf, ncsd).orEmpty())
    }

    /** The English title of partition 0, or null. The long title (lines joined by a space), else the short one. */
    private fun n3dsName(raf: RandomAccessFile, ncsd: ByteArray): String? {
        val ncchAt = ncsd.le32(0x120) * MEDIA_UNIT
        val ncch = raf.bytesAt(ncchAt, HEADER_SIZE) ?: return null
        if (ncch.text(0x100, 4) != "NCCH") return null
        if (ncch[0x18F].toInt() and NO_CRYPTO == 0) return null
        // Azahar counts ExeFS offsets in blocks of 0x200 from the start of the NCCH.
        val exefsAt = ncchAt + ncch.le32(0x1A0) * MEDIA_UNIT
        val exefs = raf.bytesAt(exefsAt, EXEFS_HEADER_SIZE) ?: return null
        val icon = (0 until EXEFS_ENTRIES).map { it * 16 }.firstOrNull { exefs.text(it, 8).trimEnd('\u0000') == "icon" } ?: return null
        val smdhAt = exefsAt + EXEFS_HEADER_SIZE + exefs.le32(icon + 8)
        val smdh = raf.bytesAt(smdhAt, 8 + (ENGLISH + 1) * SMDH_TITLE_SIZE) ?: return null
        if (smdh.text(0, 4) != "SMDH") return null
        val entry = 8 + ENGLISH * SMDH_TITLE_SIZE
        val long = smdh.utf16(entry + 0x80, 0x100, Charsets.UTF_16LE).lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        return long.ifEmpty { smdh.utf16(entry, 0x80, Charsets.UTF_16LE).trim() }.ifEmpty { null }
    }

    // --- Wii and GameCube discs ------------------------------------------------------------------

    private const val DISC_HEADER_SIZE = 0x80
    private const val WII_MAGIC = 0x5D1C9EA3L
    private const val GAMECUBE_MAGIC = 0xC2339F3DL
    private const val WIA_DISC_HEADER = 0x58
    private val GAME_ID = Regex("[A-Z0-9]{6}")

    /** hd_sector_shift values a real WBFS can have (512 bytes up to 64 KiB sectors). */
    private val WBFS_SHIFTS = 9..16

    /**
     * Game ID, title and platform of a Wii or GameCube disc image: plain ISO (disc header at 0), WBFS
     * (disc header at `1 << hd_sector_shift`, the shift at 0x08) or WIA / RVZ (the disc header's first
     * 0x80 bytes, stored uncompressed at 0x58). The disc header must carry the Wii or GameCube magic.
     */
    fun disc(file: File): DiscHeader? = read(file) { raf ->
        val start = raf.bytesAt(0, 0x10) ?: return@read null
        val headerAt = when {
            start.text(0, 4) == "WIA\u0001" || start.text(0, 4) == "RVZ\u0001" -> WIA_DISC_HEADER.toLong()
            start.text(0, 4) == "WBFS" -> {
                val shift = start[8].toInt() and 0xFF
                if (shift !in WBFS_SHIFTS) return@read null
                1L shl shift
            }
            else -> 0L
        }
        discHeader(raf.bytesAt(headerAt, DISC_HEADER_SIZE) ?: return@read null)
    }

    private fun discHeader(header: ByteArray): DiscHeader? {
        val gameId = header.text(0, 6)
        if (!GAME_ID.matches(gameId)) return null
        val platform = when {
            header.be32(0x18) == WII_MAGIC -> Platform.Wii
            header.be32(0x1C) == GAMECUBE_MAGIC -> Platform.GameCube
            else -> return null
        }
        // Japanese discs (region letter J) keep their title in Shift-JIS, the others in Windows-1252.
        val charset = if (gameId[3] == 'J') Charset.forName("Shift_JIS") else Charset.forName("windows-1252")
        val title = header.copyOfRange(0x20, DISC_HEADER_SIZE).takeWhile { it != 0.toByte() }.toByteArray().toString(charset).trim()
        return DiscHeader(gameId, title, platform)
    }

    // --- Wii save banner ---------------------------------------------------------------------------

    private const val BANNER_NAME_AT = 0x20
    private const val BANNER_NAME_SIZE = 0x40

    /** The game's name from a Wii save's `data/banner.bin` (magic `WIBN`, name at 0x20 as 32 UTF-16BE characters), or null. */
    fun wiiBannerName(file: File): String? = read(file) { raf ->
        val banner = raf.bytesAt(0, BANNER_NAME_AT + BANNER_NAME_SIZE) ?: return@read null
        if (banner.text(0, 4) != "WIBN") return@read null
        banner.utf16(BANNER_NAME_AT, BANNER_NAME_SIZE, Charsets.UTF_16BE).trim().ifEmpty { null }
    }

    // --- Reading -----------------------------------------------------------------------------------

    /** Opens [file] for reading and runs [block]; null if the file can't be read or anything fails. */
    private fun <T> read(file: File, block: (RandomAccessFile) -> T?): T? =
        if (!file.isFile) null else runCatching { RandomAccessFile(file, "r").use(block) }.getOrNull()

    /** [size] bytes at [offset], or null if the file doesn't hold all of them. */
    private fun RandomAccessFile.bytesAt(offset: Long, size: Int): ByteArray? {
        if (offset < 0 || offset > length() - size) return null
        seek(offset)
        return ByteArray(size).also { readFully(it) }
    }

    private fun ByteArray.text(offset: Int, size: Int) = String(this, offset, size, Charsets.ISO_8859_1)

    private fun ByteArray.le32(offset: Int): Long = ByteBuffer.wrap(this, offset, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL

    private fun ByteArray.le64(offset: Int): Long = ByteBuffer.wrap(this, offset, 8).order(ByteOrder.LITTLE_ENDIAN).long

    private fun ByteArray.be32(offset: Int): Long = ByteBuffer.wrap(this, offset, 4).int.toLong() and 0xFFFFFFFFL

    /** UTF-16 text of at most [size] bytes at [offset], up to the first NUL character. */
    private fun ByteArray.utf16(offset: Int, size: Int, charset: Charset): String =
        String(this, offset, size, charset).substringBefore('\u0000')
}

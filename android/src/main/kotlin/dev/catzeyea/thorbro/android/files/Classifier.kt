package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.zip.ZipFile

/** What a Switch title ID says about a file. */
enum class SwitchKind { Game, Update, Dlc }

/** The result of guessing where a file belongs (port of the PC app's `library::Guess`). */
data class Guess(
    /** Best system folder, or null if we can't tell. */
    val system: String? = null,
    /** "update" for Switch updates/DLC, else empty. */
    val sub: String = "",
    val reason: String = "",
    /** All systems that could fit, best first. */
    val candidates: List<String> = emptyList(),
    /** true = confident guess, false = unsure. */
    val sure: Boolean = false,
    /** Set when the Switch title ID decided. */
    val switchKind: SwitchKind? = null,
    /** The target system reads the archive packed (e.g. arcade .zip). Only meaningful for archives. */
    val packedOk: Boolean = true,
    /** Extension of the archive we looked into, else empty. */
    val archiveExt: String = "",
    /** A Switch file without title ID: game, update or DLC can't be told, the user is asked. */
    val askSwitch: Boolean = false,
)

/**
 * Guesses the target system of a file. Same order and rules as the PC app (`library.rs`):
 * 1. Switch title ID in the name, 2. file header (magic bytes), 3. file extension.
 *
 * Differences on the Thor (decisions for the Android app):
 * - Title IDs are also accepted between underscores (`_01007EF00011E800_`).
 * - `.zip` and `.7z` archives are looked into ([Unpacker]); `.rar` is not classified here, the scan
 *   sends it to Review.
 * - A 3DS `.cia` (also inside a .zip) never gets a system: it is installed in the emulator, not
 *   loaded from the ROMs folder, and updates and DLC are .cia files too (EmuDeck Azahar guide).
 * - A `CISO` header does not decide the system: PS2 and PSP both use .cso, so the extension does.
 * - A Switch file (.nsp .xci .nsz .xcz, or a Switch header) without a title ID in its name is not
 *   taken for a game: game, update or DLC can't be told from it, so the scan asks ([Guess.askSwitch]).
 */
object Classifier {

    /** For ambiguous extensions, systems that already contain games win, then this order. */
    private val PREFERRED = listOf(
        "switch", "n3ds", "nds", "ps2", "psp", "psx", "gc", "wii", "wiiu", "gba", "gbc", "gb", "n64",
        "snes", "nes", "megadrive", "genesis", "dreamcast", "saturn", "ps3", "psvita",
    )
    private const val NOT_PREFERRED = 999

    val ARCHIVES = setOf(".zip", ".7z", ".rar")

    /**
     * Pictures, music, video and documents are never sorted by their extension alone (ES-DE's
     * pico8 lists .png, so every screenshot would be offered as a PICO-8 game; several tape
     * systems list .wav). A Switch title ID or a file header still decides first.
     */
    val MEDIA_EXTS = setOf(
        ".png", ".jpg", ".jpeg", ".gif", ".bmp", ".webp", ".heic",
        ".mp3", ".ogg", ".flac", ".m4a", ".opus", ".wav",
        ".mp4", ".mkv", ".webm", ".avi", ".mov",
        ".pdf", ".html", ".htm", ".doc", ".docx",
    )

    /** PICO-8 carts are PNG files named `<game>.p8.png`: those are still sorted by extension. */
    const val PICO8_CART = ".p8.png"

    /** Program files can be offered (DOS, PC ports) but always start switched off, even if one system fits. */
    val PROGRAM_EXTS = setOf(".exe", ".bat", ".com", ".sh", ".desktop", ".lnk")
    private val SWITCH_EXTS = setOf(".nsp", ".xci", ".nsz", ".xcz")
    private const val HEADER_SIZE = 0x200
    private const val ISO_PVD_OFFSET = 0x8000L
    private const val ISO_PVD_SIZE = 0x40
    private const val PS2_MIN_ISO_SIZE = 800L * 1024 * 1024
    private const val MAX_UNSURE_CANDIDATES = 5
    private const val CIA = ".cia"

    /**
     * 16 hex digits starting with `01` in `[...]`, `(...)` or `_..._`; see [APPLICATION_ID_START].
     * The PC app only accepts brackets and `0100`.
     */
    private val TITLE_ID = Regex("""[\[(_](01[0-9A-Fa-f]{14})[\])_]""")

    /**
     * Application title IDs run from 0x0100000000010000 to 0x01FFFFFFFFFFFFFF (Atmosphère,
     * ncm_content_meta_id.hpp, ApplicationId::Start / End). Updates and DLC of an application lie in
     * that range too; lower IDs are system titles.
     */
    private const val APPLICATION_ID_START = 0x0100000000010000L

    /** Reason of a Switch file without title ID (the scan asks game, update or DLC). */
    val ASK_REASON: String get() = L10n.s(R.string.cls_ask_reason)

    /** A bare title ID (a save folder name): 16 hex digits starting with `01`. */
    private val BARE_TITLE_ID = Regex("^01[0-9A-Fa-f]{14}$")

    /** True if [id] is a title ID in the application range (games, their updates and DLC); see [APPLICATION_ID_START]. */
    fun isApplicationId(id: String): Boolean = BARE_TITLE_ID.matches(id) && id.toLong(16) >= APPLICATION_ID_START

    /** A title ID found in a file name: the ID (uppercase) and where its bracket starts in the name. */
    data class TitleIdMatch(val id: String, val start: Int)

    /** The first application title ID in [name] (in `[...]`, `(...)` or `_..._`), or null. */
    fun titleIdIn(name: String): TitleIdMatch? = TITLE_ID.findAll(name)
        .map { TitleIdMatch(it.groupValues[1].uppercase(), it.range.first) }
        .firstOrNull { isApplicationId(it.id) }

    /** Switch title ID from a file name, uppercase; only IDs in the application range count. */
    fun switchId(name: String): String? = titleIdIn(name)?.id

    /**
     * The base game's title ID for [id] and what [id] is (0 = game, 1 = update, 2 = DLC), by
     * [switchKind]: an update is the game ID with `800` instead of `000`; a DLC's base is the DLC ID
     * without its low 12 bits, minus 0x1000; a `[BASE]`-tagged file is a game whose ID loses its low
     * 12 bits. Null if [id] is not an application title ID.
     */
    fun baseTitleId(id: String, name: String = ""): Pair<String, Int>? {
        if (!isApplicationId(id)) return null
        val value = id.toLong(16)
        return when (switchKind(id, name)) {
            SwitchKind.Game -> (if (id.endsWith("000")) id else String.format(Locale.ROOT, "%016X", value and 0xFFFL.inv())) to 0
            SwitchKind.Update -> id.dropLast(3) + "000" to 1
            SwitchKind.Dlc -> String.format(Locale.ROOT, "%016X", (value and 0xFFFL.inv()) - 0x1000L) to 2
        }
    }

    /**
     * Game, update or DLC by the title ID. A file tagged `[BASE]` in [name] is a base game even
     * with another ID (as in the PC app's ids.rs): on the Thor,
     * `The Legend of Zelda Breath of the Wild [01007EF00011E800][BASE][v1.5.0].xci` is the base game.
     */
    fun switchKind(titleId: String, name: String = ""): SwitchKind = when {
        titleId.endsWith("000") -> SwitchKind.Game
        isTaggedBase(name) -> SwitchKind.Game
        titleId.endsWith("800") -> SwitchKind.Update
        else -> SwitchKind.Dlc
    }

    fun isTaggedBase(name: String): Boolean = name.contains("[BASE]", ignoreCase = true)

    /** The file that is examined: the file itself, or for a .zip / .7z the largest file inside (by name only). */
    private data class Probe(val file: File, val name: String, val ext: String, val archiveExt: String, val via: String)

    fun classify(file: File, lib: GameLibrary): Guess {
        val probe = probeFor(file)
        if (probe.ext == CIA) return Guess(reason = L10n.s(R.string.cls_cia, probe.via))
        val candidates = lib.systems.filter { probe.ext.isNotEmpty() && probe.ext in it.value.exts }.keys.toList()
        val noTitleId = switchId(file.name) == null && switchId(probe.name) == null
        val guess = guessSwitch(lib, file.name, probe, candidates)
            ?: (if (noTitleId && probe.ext in SWITCH_EXTS) askSwitch(lib, probe) else null)
            ?: guessByHeader(lib, probe, candidates, noTitleId)
            ?: guessByExtension(lib, probe, candidates)
        // An archive may stay packed if the chosen system lists the archive extension itself and it
        // isn't a Switch update (PC rule). Otherwise it would have to be extracted first.
        if (guess.system != null && probe.archiveExt.isNotEmpty()) {
            val readsArchive = lib.systems[guess.system]?.exts?.contains(probe.archiveExt) == true
            return guess.copy(packedOk = readsArchive && guess.sub.isEmpty(), archiveExt = probe.archiveExt)
        }
        return guess
    }

    private fun probeFor(file: File): Probe {
        val ext = FileNames.extOf(file.name)
        if (Unpacker.supports(ext)) {
            val inner = Unpacker.largestEntry(file)
            if (inner != null) {
                val innerExt = FileNames.extOf(inner)
                // An archive inside an archive tells us nothing, keep looking at the outer one.
                if (innerExt !in ARCHIVES) {
                    val innerBase = inner.substringAfterLast('/')
                    return Probe(file, innerBase, innerExt, ext, L10n.s(R.string.cls_in_archive, innerBase))
                }
            }
        }
        return Probe(file, file.name, ext, "", "")
    }

    /** Name of the largest file inside a zip, or null if it can't be read. */
    fun zipLargestEntry(file: File): String? = runCatching {
        ZipFile(file).use { zip ->
            zip.entries().asSequence().filter { !it.isDirectory }.maxByOrNull { it.size }?.name
        }
    }.getOrNull()

    private fun guessSwitch(lib: GameLibrary, name: String, probe: Probe, candidates: List<String>): Guess? {
        val titleId = switchId(name) ?: switchId(probe.name) ?: return null
        val isSwitchExt = probe.ext in SWITCH_EXTS
        val switch = lib.folderFor("switch") ?: return null
        if (!(isSwitchExt || candidates.isEmpty())) return null
        val tail = titleId.takeLast(4)
        val tagged = if (switchId(name) != null) name else probe.name
        return when (val kind = switchKind(titleId, tagged)) {
            SwitchKind.Game -> Guess(switch, "", L10n.s(R.string.cls_switch_game, tail), listOf(switch), true, kind)
            else -> {
                                Guess(switch, "update", L10n.s(if (kind == SwitchKind.Update) R.string.cls_switch_update else R.string.cls_switch_dlc, tail), listOf(switch), true, kind)
            }
        }
    }

    /** A Switch file without title ID: target system switch, but the scan asks what it is. Null without a switch folder. */
    private fun askSwitch(lib: GameLibrary, probe: Probe): Guess? {
        val switch = lib.folderFor("switch") ?: return null
        return Guess(switch, "", ASK_REASON + probe.via, listOf(switch), sure = false, askSwitch = true)
    }

    private fun guessByHeader(lib: GameLibrary, probe: Probe, candidates: List<String>, noTitleId: Boolean): Guess? {
        if (probe.archiveExt.isNotEmpty() || !probe.file.isFile) return null
        val (systemId, why) = sniff(probe.file) ?: return null
        if (systemId == "switch" && noTitleId) askSwitch(lib, probe)?.let { return it }
        val system = lib.folderFor(systemId) ?: return null
        return Guess(system, "", why + probe.via, rank(lib, candidates + system), true)
    }

    private fun guessByExtension(lib: GameLibrary, probe: Probe, candidates: List<String>): Guess {
        val ext = probe.ext
        if (ext in MEDIA_EXTS && !probe.name.lowercase().endsWith(PICO8_CART)) {
            return Guess(reason = L10n.s(R.string.cls_media, probe.via))
        }
        if (candidates.isEmpty()) {
            return Guess(reason = (if (ext.isEmpty()) L10n.s(R.string.cls_no_system_file) else L10n.s(R.string.cls_no_system_ext, ext)) + probe.via)
        }
        val ranked = rank(lib, candidates)
        val top = ranked[0]
        if (ranked.size == 1) {
            if (ext in PROGRAM_EXTS) return Guess(top, "", L10n.s(R.string.cls_program, ext, probe.via), ranked, false)
            return Guess(top, "", L10n.s(R.string.cls_extension, ext, probe.via), ranked, true)
        }
        if (ranked.size <= MAX_UNSURE_CANDIDATES || (lib.systems[top]?.count ?: 0) > 0) {
            val ellipsis = if (ranked.size > 4) " …" else ""
            val others = ranked.subList(1, minOf(4, ranked.size)).joinToString(", ") + ellipsis
            return Guess(top, "", L10n.s(R.string.cls_also_fits, ext, others, probe.via), ranked, false)
        }
        return Guess(reason = L10n.s(R.string.cls_fits_n, ext, ranked.size, probe.via), candidates = ranked)
    }

    /** Systems with games first, then [PREFERRED], then alphabetically. Duplicates removed. */
    fun rank(lib: GameLibrary, names: List<String>): List<String> =
        names.distinct().sortedWith(
            compareBy<String>(
                { (lib.systems[it]?.count ?: 0) == 0 },
                {
                    val id = lib.systems[it]?.id?.takeIf { id -> id.isNotEmpty() } ?: it
                    PREFERRED.indexOf(id).takeIf { index -> index >= 0 } ?: NOT_PREFERRED
                },
                { it },
            ),
        )

    // --- Header detection ------------------------------------------------------------------------

    /** Recognizes the system from the file header. Returns (canonical system id, reason) or null. */
    fun sniff(file: File): Pair<String, String>? = runCatching {
        RandomAccessFile(file, "r").use { raf ->
            val size = raf.length()
            val header = ByteArray(HEADER_SIZE)
            val headerLen = raf.read(header).coerceAtLeast(0)
            sniffConsoleHeader(header.copyOf(headerLen)) ?: run {
                if (size <= ISO_PVD_OFFSET + ISO_PVD_SIZE) return@run null
                raf.seek(ISO_PVD_OFFSET)
                val pvd = ByteArray(ISO_PVD_SIZE)
                val pvdLen = raf.read(pvd).coerceAtLeast(0)
                sniffIso(pvd.copyOf(pvdLen), size)
            }
        }
    }.getOrNull()

    private fun ByteArray.at(offset: Int, len: Int): ByteArray? =
        if (offset + len <= size) copyOfRange(offset, offset + len) else null

    private fun ByteArray?.isBytes(vararg expected: Int): Boolean =
        this != null && size == expected.size && indices.all { (this[it].toInt() and 0xFF) == expected[it] }

    private fun ByteArray?.isText(text: String): Boolean = this != null && String(this, Charsets.ISO_8859_1) == text

    fun sniffConsoleHeader(h: ByteArray): Pair<String, String>? {
        if (h.at(0, 4).isText("PFS0") || h.at(0x100, 4).isText("HEAD")) return "switch" to L10n.s(R.string.cls_h_switch)
        if (h.at(0x100, 4).isText("NCSD")) return "n3ds" to L10n.s(R.string.cls_h_3ds)
        // WIA / RVZ (Dolphin's compressed formats) store the disc type at offset 0x48.
        if (h.at(0, 4).isBytes('W'.code, 'I'.code, 'A'.code, 1) || h.at(0, 4).isBytes('R'.code, 'V'.code, 'Z'.code, 1)) {
            val type = h.at(0x48, 4)
            if (type != null) {
                val value = type.fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFF) }
                if (value == 1L) return "gc" to L10n.s(R.string.cls_h_gc)
                if (value == 2L) return "wii" to L10n.s(R.string.cls_h_wii)
            }
        }
        if (h.at(0x1C, 4).isBytes(0xC2, 0x33, 0x9F, 0x3D)) return "gc" to L10n.s(R.string.cls_h_gc)
        if (h.at(0x18, 4).isBytes(0x5D, 0x1C, 0x9E, 0xA3) || h.at(0, 4).isText("WBFS")) return "wii" to L10n.s(R.string.cls_h_wii)
        return null
    }

    fun sniffIso(pvd: ByteArray, size: Long): Pair<String, String>? {
        if (!pvd.at(1, 5).isText("CD001")) return null
        val systemId = String(pvd.at(8, 32) ?: return null, Charsets.ISO_8859_1).trim()
        if (systemId.startsWith("PSP GAME")) return "psp" to "PSP-ISO"
        if (systemId.startsWith("PLAYSTATION")) return if (size > PS2_MIN_ISO_SIZE) "ps2" to "PS2-ISO" else "psx" to L10n.s(R.string.cls_h_ps1)
        return null
    }
}

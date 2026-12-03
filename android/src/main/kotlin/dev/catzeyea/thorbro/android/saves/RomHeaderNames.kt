package dev.catzeyea.thorbro.android.saves

import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * One ROM a save is matched to: [rom] is its path inside the system folder (`Game.3ds`, or
 * `Folder/Game.3ds` one folder deep), as the cover lookup takes it; [name] the game's name.
 */
data class RomMatch(val rom: String, val name: String)

/**
 * Names and ROMs for saves from ROM headers ([NameRule.N3dsRomHeader], [NameRule.DiscRomHeader]),
 * so no ROM format has to be kept by hand.
 *
 * Only the system's ROM folders are looked at: their files, and the files one folder deep (ES-DE
 * game folders), nothing deeper. Only files with the rule's extensions are read. Each file's header
 * is read once while it keeps its path, size and time; keep one instance per app start. A file whose
 * header can't be read is left out (its save shows no name); nothing throws. Call it off the main
 * thread: the first look at a folder reads a few KB per ROM.
 */
class RomHeaderNames(
    private val readN3ds: (File) -> RomHeaders.N3dsHeader? = RomHeaders::n3ds,
    private val readDisc: (File) -> RomHeaders.DiscHeader? = RomHeaders::disc,
) {

    /** What identifies a file's content for the cache. */
    private data class Key(val path: String, val size: Long, val modified: Long)

    /** A cached read; [match] is null when the file gave no header. */
    private class Cached(val match: Pair<String, String>?)

    private val n3dsCache = ConcurrentHashMap<Key, Cached>()
    private val discCache = ConcurrentHashMap<Key, Cached>()

    /**
     * The ROMs of [rule] in [folders] by save ID, the first one wins (folders in the given order,
     * in each the files before the sub folders, by name). Empty for rules that don't read headers.
     */
    fun index(rule: NameRule, folders: List<File>): Map<String, RomMatch> {
        val extensions = EXTENSIONS[rule] ?: return emptyMap()
        val result = LinkedHashMap<String, RomMatch>()
        for (folder in folders) {
            for ((file, rel) in romFiles(folder, extensions)) {
                val (id, name) = header(rule, file) ?: continue
                result.putIfAbsent(id, RomMatch(rel, name.ifEmpty { GameNames.romTitle(file.name) }.ifEmpty { file.nameWithoutExtension }))
            }
        }
        return result
    }

    /** (save ID, name from the header) of [file], cached; null if it has no readable header. */
    private fun header(rule: NameRule, file: File): Pair<String, String>? {
        val key = Key(file.path, file.length(), file.lastModified())
        val cache = if (rule == NameRule.N3dsRomHeader) n3dsCache else discCache
        return cache.getOrPut(key) { Cached(runCatching { read(rule, file) }.getOrNull()) }.match
    }

    private fun read(rule: NameRule, file: File): Pair<String, String>? = when (rule) {
        NameRule.N3dsRomHeader -> readN3ds(file)?.let { it.titleId to it.name }
        NameRule.DiscRomHeader -> readDisc(file)?.let { discSaveId(it) to it.title }
        else -> null
    }

    companion object {
        private val EXTENSIONS = mapOf(
            NameRule.N3dsRomHeader to setOf("3ds", "cci"),
            NameRule.DiscRomHeader to setOf("iso", "wbfs", "rvz", "wia"),
        )

        /**
         * The save ID a disc belongs to: its game ID's first 4 characters as ASCII hex (`RK5P` ->
         * `524B3550`). A Wii disc's save is the title `00010000` + that ([IdRule.WiiTitleId]); a
         * GameCube disc keeps the 8 digits (for its memory card saves, a later step).
         */
        fun discSaveId(header: RomHeaders.DiscHeader): String {
            val hex = header.gameId.take(4).map { String.format(Locale.ROOT, "%02X", it.code) }.joinToString("")
            return if (header.platform == RomHeaders.Platform.Wii) IdRule.WiiTitleId.DISC + hex else hex
        }

        /** The ROM files with [extensions] in [folder] and one folder deep, with their path inside [folder]. */
        private fun romFiles(folder: File, extensions: Set<String>): List<Pair<File, String>> {
            val entries = folder.listFiles().orEmpty().sortedBy { it.name }
            fun isRom(file: File) = file.extension.lowercase() in extensions && file.isFile
            val top = entries.filter(::isRom).map { it to it.name }
            val nested = entries.filter { it.isDirectory }.flatMap { sub ->
                sub.listFiles().orEmpty().sortedBy { it.name }.filter(::isRom).map { it to "${sub.name}/${it.name}" }
            }
            return top + nested
        }
    }
}

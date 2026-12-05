package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.files.Classifier
import java.io.File

/** Game names for saves, from ROM file names. */
object GameNames {

    private val BRACKETED_VITA_ID = Regex("""\[(${IdRule.VitaTitleId.PATTERN})]""")

    /**
     * Game names by base title ID, from file names like `Dead Cells [0100646009FBE000][v0].xci`
     * (the text before the first bracket). A base game file wins; without one, the name of an
     * update (…800 → …000) or a DLC (base = DLC ID without the low 12 bits, minus 0x1000) is used.
     */
    fun namesFromFileNames(names: List<String>): Map<String, String> {
        val best = mutableMapOf<String, Pair<Int, String>>()
        for (name in names) {
            val match = Classifier.titleIdIn(name) ?: continue
            val (base, rank) = Classifier.baseTitleId(match.id, name) ?: continue
            val title = titleBefore(name, match.start)
            if (title.isEmpty()) continue
            val current = best[base]
            if (current == null || rank < current.first) best[base] = rank to title
        }
        return best.mapValues { it.value.second }
    }

    /** The game title in a ROM file name: the text before the first bracket, at most up to [end]. */
    private fun titleBefore(name: String, end: Int): String =
        name.substring(0, end).substringBefore('[').substringBefore('(').trim()

    /** The game title in a ROM file name without bracketed parts: `Game (Europe).zip` -> `Game`. */
    fun romTitle(fileName: String): String {
        val stem = fileName.substringBeforeLast('.')
        return titleBefore(stem, stem.length)
    }

    /**
     * The ROM next to a save ([NameRule.RomNextToSave]): among [files] (the save's folder), a file
     * whose name without its extension is [stem] and that is not a save ([saveExtension]). The first
     * by name if there are several. Null if there is none.
     */
    fun romNextToSave(stem: String, saveExtension: String, files: List<File>): String? = files
        .filter { '.' in it.name && it.name.substringBeforeLast('.') == stem && !it.name.endsWith(saveExtension, ignoreCase = true) && it.isFile }
        .minByOrNull { it.name }?.name

    /**
     * ROM file names in a system folder by the save ID they belong to, the first one wins. Switch:
     * base game files only (an update or DLC never gives a save its ROM). Vita: the ID in square
     * brackets.
     */
    fun romsById(rule: NameRule, fileNames: List<String>): Map<String, String> = when (rule) {
        NameRule.SwitchTitleIdInRomName -> buildMap {
            for (name in fileNames) {
                val id = Classifier.switchId(name) ?: continue
                val (base, rank) = Classifier.baseTitleId(id, name) ?: continue
                if (rank == 0) putIfAbsent(base, name)
            }
        }
        NameRule.VitaTitleIdInRomName -> buildMap {
            for (name in fileNames) {
                val id = BRACKETED_VITA_ID.find(name)?.groupValues?.get(1) ?: continue
                putIfAbsent(id, name)
            }
        }
        // Found per save by the finder, in the save's own folder.
        NameRule.RomNextToSave -> emptyMap()
        // Read from the ROM headers ([RomHeaderNames]), not from file names.
        NameRule.N3dsRomHeader, NameRule.DiscRomHeader -> emptyMap()
        // A memory card holds many games: it is named after its slot, not after a ROM.
        is NameRule.MemoryCardSlot -> emptyMap()
        // Read by the finder from the emulator's own game list.
        is NameRule.CemuTitleList -> emptyMap()
    }

    /** Game names by save ID from [romsById]'s files. */
    fun namesFromRoms(rule: NameRule, roms: Map<String, String>): Map<String, String> = when (rule) {
        NameRule.SwitchTitleIdInRomName -> namesFromFileNames(roms.values.toList())
        NameRule.VitaTitleIdInRomName ->
            roms.mapValues { titleBefore(it.value, it.value.length) }.filterValues { it.isNotEmpty() }
        NameRule.RomNextToSave -> emptyMap()
        NameRule.N3dsRomHeader, NameRule.DiscRomHeader -> emptyMap()
        is NameRule.MemoryCardSlot -> emptyMap()
        is NameRule.CemuTitleList -> emptyMap()
    }
}

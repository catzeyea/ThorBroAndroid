package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.files.Classifier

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
    }

    /** Game names by save ID from [romsById]'s files. */
    fun namesFromRoms(rule: NameRule, roms: Map<String, String>): Map<String, String> = when (rule) {
        NameRule.SwitchTitleIdInRomName -> namesFromFileNames(roms.values.toList())
        NameRule.VitaTitleIdInRomName ->
            roms.mapValues { titleBefore(it.value, it.value.length) }.filterValues { it.isNotEmpty() }
    }
}

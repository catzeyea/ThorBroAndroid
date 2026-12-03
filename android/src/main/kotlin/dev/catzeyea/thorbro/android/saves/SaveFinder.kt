package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.files.Classifier
import dev.catzeyea.thorbro.android.files.FileNames
import java.io.File

/**
 * Finds the saves of the installed emulators by their [EmulatorSpec]s.
 *
 * Most saves live in other apps' private folders (`Android/data/<emulator>`). This works on the Thor
 * firmware because every app may read and write there; on stock Android it would not. An emulator
 * counts as installed when its `Android/data/<package>` folder exists, or, with
 * [EmulatorSpec.askPackageManager], when Android says it is installed ([SavePlaces.installed]).
 */
class SaveFinder(private val backups: SaveBackups, private val emulators: List<EmulatorSpec> = Emulators.ALL) {

    /** All saves of the installed emulators. [names]: save ID -> game name. */
    fun find(androidData: File, names: Map<String, String>, places: SavePlaces = SavePlaces()): SavesScan {
        val index = backups.backupIndex()
        val notes = mutableListOf<String>()
        val missing = mutableListOf<EmulatorSpec>()
        val folderChoice = mutableListOf<EmulatorSpec>()
        val installedEmulators = mutableListOf<EmulatorSpec>()
        val saves = mutableListOf<SaveEntry>()
        for (emulator in emulators) {
            val appData = File(androidData, emulator.packageName)
            val installed = appData.isDirectory || (emulator.askPackageManager && emulator.packageName in places.installed)
            if (!installed) continue
            installedEmulators += emulator
            val roots = roots(emulator, androidData, places, notes)
            if (emulator.root is RootRule.NextToRoms) {
                folderChoice += emulator
                if (roots.isEmpty()) missing += emulator
            }
            // Saves next to ROMs can be in several folders: the first one with a name wins.
            val first = mutableMapOf<String, File>()
            for (root in roots) {
                val listing = root.listFiles().orEmpty().toList()
                for (path in units(listing, emulator.unit)) {
                    val raw = when (val unit = emulator.unit) {
                        is UnitRule.FolderPerId -> path.name
                        is UnitRule.FilePerSave -> path.name.removeSuffix(unit.extension)
                    }
                    val id = if (idRule(emulator.unit).upperCase) raw.uppercase() else raw
                    val key = SaveBackups.indexKey(emulator.packageName, id)
                    if (emulator.root is RootRule.NextToRoms) {
                        val earlier = first.putIfAbsent(key, path)
                        if (earlier != null) {
                            notes += "${emulator.label}: ${path.name} is in ${earlier.parent} and in ${path.parent}; only the first one is shown."
                            continue
                        }
                    }
                    val rom = (emulator.unit as? UnitRule.FilePerSave)
                        ?.takeIf { emulator.names == NameRule.RomNextToSave }
                        ?.let { GameNames.romNextToSave(raw, it.extension, listing) }
                    val name = when (emulator.names) {
                        NameRule.RomNextToSave -> rom?.let(GameNames::romTitle)?.takeIf { it.isNotEmpty() } ?: raw
                        else -> names[id] ?: id
                    }
                    saves += SaveEntry(id, name, emulator, path, index[key].orEmpty(), rom)
                }
            }
        }
        return SavesScan(saves.sortedWith(compareBy({ emulators.indexOf(it.emulator) }, { it.name.lowercase() })), notes, missing, folderChoice, installedEmulators)
    }

    /**
     * The folders that hold [emulator]'s saves. For [RootRule.NextToRoms] only the ones that exist,
     * in the rule's order, each once.
     */
    fun roots(emulator: EmulatorSpec, androidData: File, places: SavePlaces, notes: MutableList<String> = mutableListOf()): List<File> {
        val appData = File(androidData, emulator.packageName)
        return when (val root = emulator.root) {
            is RootRule.AppData -> listOf(File(appData, root.path))
            RootRule.YuzuNand -> YuzuNand.userFolders(appData, emulator.label, notes)
            is RootRule.NextToRoms -> {
                // Libraries on SD cards first; among them (and among the internal ones) the order of places.libraries.
                val libraries = places.libraries.sortedBy { library ->
                    val storage = places.storages.filter { FileNames.isInside(it.root, library.path) }.maxByOrNull { it.root.path.length }
                    storage?.removable != true
                }
                val candidates = libraries.mapNotNull { library -> library.folderFor(emulator.system)?.let { File(library.path, it) } } +
                    root.appData.map { File(appData, it) } +
                    listOfNotNull(places.chosen[emulator.packageName])
                candidates.filter { it.isDirectory }.distinctBy { runCatching { it.canonicalPath }.getOrElse { _ -> it.absolutePath } }
            }
        }
    }

    /** The saves among the entries of one root folder. */
    private fun units(listing: List<File>, unit: UnitRule): List<File> = when (unit) {
        is UnitRule.FolderPerId -> listing.filter { it.isDirectory && matches(unit.id, it.name) }
        is UnitRule.FilePerSave -> listing.filter { it.name.length > unit.extension.length && it.name.endsWith(unit.extension) && it.isFile }
    }

    private fun idRule(unit: UnitRule): IdRule = when (unit) {
        is UnitRule.FolderPerId -> unit.id
        is UnitRule.FilePerSave -> unit.id
    }

    private fun matches(rule: IdRule, name: String): Boolean = when (rule) {
        IdRule.SwitchTitleId -> Classifier.isApplicationId(name)
        IdRule.VitaTitleId -> VITA_ID.matches(name)
        IdRule.FileName -> true
    }

    private companion object {
        val VITA_ID = Regex(IdRule.VitaTitleId.PATTERN)
    }
}

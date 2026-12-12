package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.AzaharData
import dev.catzeyea.thorbro.android.files.Classifier
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.GameLibrary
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
            val titles = (emulator.names as? NameRule.CemuTitleList)?.let { CemuTitles.read(File(appData, it.path)) }.orEmpty()
            val roots = roots(emulator, androidData, places, notes)
            if (emulator.root.canChooseFolder) {
                folderChoice += emulator
                // Azahar: found when a user folder is, even before it holds any saves.
                val found = if (emulator.root == RootRule.AzaharUser) azaharSdmcs(emulator, places).isNotEmpty() else roots.isNotEmpty()
                if (!found) missing += emulator
            }
            // Saves next to ROMs (or in several Azahar folders) can be in several folders: the first one wins.
            val first = mutableMapOf<String, File>()
            for (root in roots) {
                val listing = root.listFiles().orEmpty().toList()
                for ((path, raw) in units(root, listing, emulator.unit)) {
                    val id = if (emulator.unit.id.upperCase) raw.uppercase() else raw
                    val key = SaveBackups.indexKey(emulator.packageName, id)
                    if (emulator.root.canChooseFolder) {
                        val earlier = first.putIfAbsent(key, path)
                        if (earlier != null) {
                            val what = if (path.isFile) path.name else raw
                            notes += L10n.s(R.string.finder_twice, emulator.label, what, earlier.parent, path.parent)
                            continue
                        }
                    }
                    val rom = (emulator.unit as? UnitRule.FilePerSave)
                        ?.takeIf { emulator.names == NameRule.RomNextToSave }
                        ?.let { GameNames.romNextToSave(raw, it.extension, listing) }
                    val name = when (val rule = emulator.names) {
                        NameRule.RomNextToSave -> rom?.let(GameNames::romTitle)?.takeIf { it.isNotEmpty() } ?: raw
                        NameRule.DiscRomHeader -> names[id] ?: bannerName(path) ?: emulator.unit.id.displayId(id)
                        is NameRule.MemoryCardSlot -> rule.name(id)
                        is NameRule.CemuTitleList -> titles[id] ?: emulator.unit.id.displayId(id)
                        else -> names[id] ?: emulator.unit.id.displayId(id)
                    }
                    // A memory card is read (never written) for its state and the games on it.
                    val card = if (emulator.unit is UnitRule.MemoryCard) Ps2MemoryCard.read(path) else null
                    val extdata = if (emulator.unit.id == IdRule.N3dsTitleId) IdRule.N3dsTitleId.extdataFolder(path) else null
                    saves += SaveEntry(id, name, emulator, path, index[key].orEmpty(), rom, card?.status, card?.saves.orEmpty(), extdata)
                }
            }
        }
        val order = compareBy<SaveEntry>({ emulators.indexOf(it.emulator) }, { slot(it) == null }, { slot(it) ?: 0 }, { it.name.lowercase() })
        return SavesScan(saves.sortedWith(order), notes, missing, folderChoice, installedEmulators)
    }

    /** Memory cards in their slots (`Mcd001`, `Mcd002`, … `Mcd010`) come first, by number; null for every other save. */
    private fun slot(save: SaveEntry): Int? = (save.emulator.names as? NameRule.MemoryCardSlot)?.slot(save.titleId)

    /**
     * The folders that hold [emulator]'s saves. For [RootRule.NextToRoms] and [RootRule.AzaharUser]
     * only the ones that exist, in the rule's order, each once.
     */
    fun roots(emulator: EmulatorSpec, androidData: File, places: SavePlaces, notes: MutableList<String> = mutableListOf()): List<File> {
        val appData = File(androidData, emulator.packageName)
        return when (val root = emulator.root) {
            is RootRule.AppData -> listOf(File(appData, root.path))
            RootRule.YuzuNand -> YuzuNand.userFolders(appData, emulator.label, notes)
            is RootRule.NextToRoms -> {
                val candidates = sdCardsFirst(places).mapNotNull { library -> library.folderFor(emulator.system)?.let { File(library.path, it) } } +
                    root.appData.map { File(appData, it) } +
                    listOfNotNull(places.chosen[emulator.packageName])
                candidates.filter { it.isDirectory }.distinctBy(::canonical)
            }
            RootRule.AzaharUser -> azaharSdmcs(emulator, places).flatMap(::azaharTitleFolders)
        }
    }

    /** The libraries on SD cards first; among them (and among the internal ones) the order of places.libraries. */
    private fun sdCardsFirst(places: SavePlaces): List<GameLibrary> = places.libraries.sortedBy { library ->
        val storage = places.storages.filter { FileNames.isInside(it.root, library.path) }.maxByOrNull { it.root.path.length }
        storage?.removable != true
    }

    private fun canonical(file: File): String = runCatching { file.canonicalPath }.getOrElse { _ -> file.absolutePath }

    /**
     * The `sdmc` folders of Azahar's user folders ([RootRule.AzaharUser]): those in the libraries'
     * system folders, then the chosen folder's (the user folder, or its sdmc itself). Each once.
     */
    private fun azaharSdmcs(emulator: EmulatorSpec, places: SavePlaces): List<File> {
        val known = sdCardsFirst(places).flatMap { library ->
            library.foldersFor(emulator.system).flatMap { AzaharData.userFolders(File(library.path, it)) }
        }.map { File(it, AZAHAR_SDMC) }
        val chosen = places.chosen[emulator.packageName]?.let { folder ->
            listOf(File(folder, AZAHAR_SDMC), folder).firstOrNull { File(it, AZAHAR_3DS).isDirectory }
        }
        return (known + listOfNotNull(chosen)).filter { it.isDirectory }.distinctBy(::canonical)
    }

    /** `Nintendo 3DS/<id0>/<id1>/title` in [sdmc], for every pair of 32 digit hex folders. */
    private fun azaharTitleFolders(sdmc: File): List<File> =
        File(sdmc, AZAHAR_3DS).hexFolders().flatMap { id0 -> id0.hexFolders() }.map { File(it, "title") }.filter { it.isDirectory }

    private fun File.hexFolders(): List<File> = listFiles().orEmpty().filter { it.isDirectory && HEX32.matches(it.name) }.sortedBy { it.name }

    /**
     * The saves in one root folder ([listing]: its entries), each with its raw ID (the folder or file
     * name, or for a [IdRule.SplitTitleId] the 16 digit title ID).
     */
    private fun units(root: File, listing: List<File>, unit: UnitRule): List<Pair<File, String>> = when (unit) {
        is UnitRule.FolderPerId -> gameFolders(root, listing, unit.id).mapNotNull { (folder, raw) ->
            val save = unit.inner?.let { File(folder, it) } ?: folder
            if (save.isDirectory) save to raw else null
        }
        is UnitRule.FilePerSave -> listing
            .filter { it.name.length > unit.extension.length && it.name.endsWith(unit.extension) && it.isFile }
            .map { it to it.name.removeSuffix(unit.extension) }
        is UnitRule.MemoryCard -> listing
            .filter { it.name.length > unit.extension.length && it.name.endsWith(unit.extension, ignoreCase = true) && it.isFile }
            .sortedBy { it.name.lowercase() }
            .map { it to it.name.dropLast(unit.extension.length) }
    }

    /** The game folders of [FolderPerId][UnitRule.FolderPerId]: directly in the root, or `<high>/<low>` for split title IDs. */
    private fun gameFolders(root: File, listing: List<File>, rule: IdRule): List<Pair<File, String>> = when (rule) {
        is IdRule.SplitTitleId -> rule.highs.flatMap { high ->
            File(root, high).listFiles().orEmpty().filter { it.isDirectory }.mapNotNull { low ->
                rule.titleId(high, low.name)?.let { low to it }
            }
        }
        else -> listing.filter { it.isDirectory && matches(rule, it.name) }.map { it to it.name }
    }

    /** The name in a Wii save's `banner.bin` ([save] is its `data` folder), or null. */
    private fun bannerName(save: File): String? = RomHeaders.wiiBannerName(File(save, WII_BANNER))

    private fun matches(rule: IdRule, name: String): Boolean = when (rule) {
        IdRule.SwitchTitleId -> Classifier.isApplicationId(name)
        IdRule.VitaTitleId -> VITA_ID.matches(name)
        IdRule.FileName -> true
        // Matched per half in gameFolders.
        is IdRule.SplitTitleId -> false
    }

    private companion object {
        const val WII_BANNER = "banner.bin"
        const val AZAHAR_SDMC = "sdmc"
        const val AZAHAR_3DS = "Nintendo 3DS"
        val HEX32 = Regex("[0-9A-Fa-f]{32}")
        val VITA_ID = Regex(IdRule.VitaTitleId.PATTERN)
    }
}

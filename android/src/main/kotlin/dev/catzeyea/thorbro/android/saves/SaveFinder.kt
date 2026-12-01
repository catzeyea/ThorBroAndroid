package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.files.Classifier
import java.io.File

/**
 * Finds the saves of the installed emulators by their [EmulatorSpec]s.
 *
 * The saves live in other apps' private folders (`Android/data/<emulator>`). This works on the Thor
 * firmware because every app may read and write there; on stock Android it would not. An emulator
 * counts as installed when its `Android/data/<package>` folder exists.
 */
class SaveFinder(private val backups: SaveBackups, private val emulators: List<EmulatorSpec> = Emulators.ALL) {

    /** All saves of the installed emulators. [names]: save ID -> game name. */
    fun find(androidData: File, names: Map<String, String>): SavesScan {
        val index = backups.backupIndex()
        val notes = mutableListOf<String>()
        val saves = mutableListOf<SaveEntry>()
        for (emulator in emulators) {
            val appData = File(androidData, emulator.packageName)
            if (!appData.isDirectory) continue
            val roots = when (val root = emulator.root) {
                is RootRule.AppData -> listOf(File(appData, root.path))
                RootRule.YuzuNand -> YuzuNand.userFolders(appData, emulator.label, notes)
            }
            for (path in roots.flatMap { units(it, emulator.unit) }) {
                val id = path.name.uppercase()
                saves += SaveEntry(id, names[id] ?: id, emulator, path, index[SaveBackups.indexKey(emulator.packageName, id)].orEmpty())
            }
        }
        return SavesScan(saves.sortedWith(compareBy({ emulators.indexOf(it.emulator) }, { it.name.lowercase() })), notes)
    }

    /** The saves in one root folder. */
    private fun units(root: File, unit: UnitRule): List<File> = when (unit) {
        is UnitRule.FolderPerId -> root.listFiles().orEmpty().filter { it.isDirectory && matches(unit.id, it.name) }
    }

    private fun matches(rule: IdRule, name: String): Boolean = when (rule) {
        IdRule.SwitchTitleId -> Classifier.isApplicationId(name)
        IdRule.VitaTitleId -> VITA_ID.matches(name)
    }

    private companion object {
        val VITA_ID = Regex(IdRule.VitaTitleId.PATTERN)
    }
}

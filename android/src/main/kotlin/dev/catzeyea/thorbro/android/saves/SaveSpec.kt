package dev.catzeyea.thorbro.android.saves

import java.io.File

/**
 * How one emulator keeps its saves: data only. The engine ([SaveFinder], [SaveBackups]) reads it;
 * a new emulator with a known layout is one more entry in [Emulators.ALL], no new code.
 *
 * [system] is the ES-DE system name ("switch"): it says which ROM folder gives the game names and
 * covers. [restoreNote] is set when ThorBro can back up the saves but must not write them back
 * (shown in the UI instead of the Restore button).
 */
data class EmulatorSpec(
    val packageName: String,
    val label: String,
    val system: String,
    val root: RootRule,
    val unit: UnitRule,
    val names: NameRule,
    val restoreNote: String? = null,
) {
    val canRestore: Boolean get() = restoreNote == null
}

/** Where an emulator's saves live. */
sealed interface RootRule {
    /** A fixed folder below the emulator's `Android/data/<package>/`, e.g. `files/saves`. */
    data class AppData(val path: String) : RootRule

    /**
     * yuzu forks: `<nand>/user/save/0000000000000000/<user>/`. The NAND folder comes from
     * `files/config/config.ini` (`[Data%20Storage] nand_directory`, else `files/nand`), the user
     * folder from `profiles.dat` ([YuzuNand]).
     */
    data object YuzuNand : RootRule
}

/** What one save is, inside the root. */
sealed interface UnitRule {
    /** One folder per game, named by its ID. Other entries next to them (files, other names) are ignored. */
    data class FolderPerId(val id: IdRule) : UnitRule
}

/** What a save's ID looks like. */
sealed interface IdRule {
    /** A Switch title ID in the application range ([dev.catzeyea.thorbro.android.files.Classifier.isApplicationId]). */
    data object SwitchTitleId : IdRule

    /** A PS Vita title ID: four capital letters and five digits, e.g. `PCSE01505`. */
    data object VitaTitleId : IdRule {
        const val PATTERN = "[A-Z]{4}[0-9]{5}"
    }
}

/** How a save is matched to a game name (and cover). */
sealed interface NameRule {
    /** The title ID in the ROM file names of the switch folder ([GameNames.namesFromFileNames]). */
    data object SwitchTitleIdInRomName : NameRule

    /** The title ID in square brackets in the ROM file names of the psvita folder ([GameNames.romsById]). */
    data object VitaTitleIdInRomName : NameRule
}

/** One backup of a save. The save itself is in [saveDir]: the save folder's content, or the save file. */
data class Backup(val dir: File, val time: Long, val note: String) {
    val saveDir: File get() = File(dir, SaveBackups.SAVE_DIR)
}

/**
 * One game's save in one emulator, with its backups (newest first). [path] is the save folder, or
 * the save file for emulators that keep one file per game. [titleId] is the save's ID (a Switch
 * title ID for Switch emulators, a Vita title ID for Vita3K); the name is kept for backup.json.
 */
data class SaveEntry(
    val titleId: String,
    val name: String,
    val emulator: EmulatorSpec,
    val path: File,
    val backups: List<Backup>,
) {
    val lastBackup: Long? get() = backups.firstOrNull()?.time
    val key: String get() = "${emulator.packageName}/$titleId"
}

/** Result of looking for saves: the saves, plus notes about fallbacks (shown to the user / in the report). */
data class SavesScan(val saves: List<SaveEntry>, val notes: List<String>)

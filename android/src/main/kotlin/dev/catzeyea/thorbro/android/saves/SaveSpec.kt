package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.GameLibrary
import dev.catzeyea.thorbro.android.files.StorageRoot
import java.io.File

/**
 * How one emulator keeps its saves: data only. The engine ([SaveFinder], [SaveBackups]) reads it;
 * a new emulator with a known layout is one more entry in [Emulators.ALL], no new code.
 *
 * [system] is the ES-DE system name ("switch"): it says which ROM folder gives the game names and
 * covers. [restoreNote] is set when ThorBro can back up the saves but must not write them back
 * (shown in the UI instead of the Restore button). [restoreWarning] is shown next to the Restore
 * button and in the restore dialog, but doesn't stop a restore (PS2: a card holds every game's save).
 * [chooseFolderHint]: what "Choose folder" asks the user to open (for a [RootRule] whose
 * [RootRule.canChooseFolder] is true); null: the folder with the save files. [closeNote]: what the
 * restore dialog says about closing the emulator; null: the general "Close <emulator>" hint.
 * [mirrorSuffix]: the emulator keeps a second copy of each save folder next to it, named like the
 * save plus this suffix (Peanuts: `.work`); a restore writes the same content into that copy too, if it exists.
 *
 * An emulator counts as installed when its `Android/data/<package>` folder exists. With
 * [askPackageManager], it also counts when Android says the package is installed (for emulators
 * whose saves are not in Android/data, so the folder may be missing). Such a package must be listed
 * under `<queries>` in AndroidManifest.xml, or Android always says "not installed".
 */
data class EmulatorSpec(
    val packageName: String,
    val label: String,
    val system: String,
    val root: RootRule,
    val unit: UnitRule,
    val names: NameRule,
    val restoreNote: String? = null,
    val askPackageManager: Boolean = false,
    val restoreWarning: String? = null,
    val chooseFolderHint: String? = null,
    val closeNote: String? = null,
    val mirrorSuffix: String? = null,
) {
    val canRestore: Boolean get() = restoreNote == null
}

/** Where an emulator's saves live. [canChooseFolder]: the user can add a folder ("Choose folder"). */
sealed interface RootRule {
    val canChooseFolder: Boolean get() = false

    /** A fixed folder below the emulator's `Android/data/<package>/`, e.g. `files/saves`. */
    data class AppData(val path: String) : RootRule

    /**
     * yuzu forks: `<nand>/user/save/0000000000000000/<user>/`. The NAND folder comes from
     * `files/config/config.ini` (`[Data%20Storage] nand_directory`, else `files/nand`), the user
     * folder from `profiles.dat` ([YuzuNand]).
     */
    data object YuzuNand : RootRule

    /**
     * Saves next to the ROMs, in this order: the [EmulatorSpec.system] folder of every library (on
     * SD cards first, then internal storage), the fixed [appData] folders below
     * `Android/data/<package>/`, and the folder the user chose. A folder found twice counts once.
     * If none of them exists, the save location counts as not found ([SavesScan.missing]).
     */
    data class NextToRoms(val appData: List<String>) : RootRule {
        override val canChooseFolder: Boolean get() = true
    }

    /**
     * Azahar: the `title` folders below its user folder's `sdmc/Nintendo 3DS/<id0>/<id1>/`, for every
     * pair of 32 digit hex folders found there (all zeros on the Thor). User folders, in this order:
     * those of every library's [EmulatorSpec.system] folders (all spellings, SD cards first): the
     * system folder itself or a folder directly in it, when it holds `nand` and `sdmc`
     * ([dev.catzeyea.thorbro.android.files.AzaharData]); then the folder the user chose (the user
     * folder, or its `sdmc`). A folder found twice counts once. If none is found, the save location
     * counts as not found ([SavesScan.missing]).
     */
    data object AzaharUser : RootRule {
        override val canChooseFolder: Boolean get() = true
    }
}

/** What one save is, inside the root. [id]: what the save's ID looks like. */
sealed interface UnitRule {
    val id: IdRule

    /**
     * One folder per game, named by its ID. Other entries next to them (files, other names) are ignored.
     *
     * [inner]: the save is this folder inside the game's folder (`data` for Azahar and Dolphin, whose
     * game folders also hold installed content). A game folder without it has no save and is skipped.
     * Null: the game's folder itself is the save.
     *
     * With a [IdRule.SplitTitleId], the game folders sit one level deeper, in the rule's
     * [IdRule.SplitTitleId.highs] folders below the root (`<root>/<high>/<low>/<inner>`).
     */
    data class FolderPerId(override val id: IdRule, val inner: String? = null) : UnitRule

    /**
     * One file per game, ending in [extension] (e.g. `Game (Europe).sav`); the ID is the file name
     * without it. Folders and other files next to them are ignored.
     */
    data class FilePerSave(val extension: String, override val id: IdRule) : UnitRule

    /**
     * One file per memory card, ending in [extension] (any case): `Mcd001.ps2`. A card holds the saves
     * of many games and is backed up and restored as a whole. Its ID is the file name without the
     * extension, as written ([IdRule.FileName]). Folders (PCSX2's folder cards) and other files are
     * ignored. The finder reads each card ([Ps2MemoryCard]) for [SaveEntry.cardStatus] and
     * [SaveEntry.contents].
     */
    data class MemoryCard(val extension: String, override val id: IdRule = IdRule.FileName) : UnitRule
}

/** What a save's ID looks like. [upperCase]: the ID is stored in upper case (title IDs), else as written. */
sealed interface IdRule {
    val upperCase: Boolean get() = true

    /** How the UI shows a save's ID [id] (as its name, when there is no name): as it is, apart from [WiiTitleId]. */
    fun displayId(id: String): String = id

    /** A Switch title ID in the application range ([dev.catzeyea.thorbro.android.files.Classifier.isApplicationId]). */
    data object SwitchTitleId : IdRule

    /** A PS Vita title ID: four capital letters and five digits, e.g. `PCSE01505`. */
    data object VitaTitleId : IdRule {
        const val PATTERN = "[A-Z]{4}[0-9]{5}"
    }

    /** Any file name (melonDS: the ROM's name). Kept as written, also in backup.json. */
    data object FileName : IdRule {
        override val upperCase: Boolean get() = false
    }

    /**
     * A 16 digit title ID that is kept as two folders, `<high>/<low>`, 8 hex digits each, in lower
     * case on disk (Azahar: `title/00040000/00055d00`, Dolphin: `title/00010000/524b3550`). The root
     * is the `title` folder; only the [highs] folders in it are read. The save's ID is high + low in
     * upper case ([titleId]), also in backup.json.
     */
    sealed interface SplitTitleId : IdRule {
        val highs: List<String>

        /** The 16 digit title ID of the folders [high] and [low], or null if they are not two 8 digit hex names. */
        fun titleId(high: String, low: String): String? =
            if (HEX8.matches(high) && HEX8.matches(low)) (high + low).uppercase() else null

        private companion object {
            val HEX8 = Regex("[0-9A-Fa-f]{8}")
        }
    }

    /** A 3DS application (`00040000`): Azahar's `sdmc/Nintendo 3DS/<id0>/<id1>/title`. */
    data object N3dsTitleId : SplitTitleId {
        const val APPLICATIONS = "00040000"
        override val highs: List<String> = listOf(APPLICATIONS)

        /**
         * The game's extdata folder (extra data next to the save, e.g. photos or downloaded content)
         * for the save folder [data] (`<id1>/title/00040000/<low>/data`): `<id1>/extdata/00000000/<id>`.
         * The ID is the game's unique ID, the middle 5 digits of the low half (`00055d00` -> `0000055d`),
         * which most games use. Games with another extdata ID (some share one) don't get theirs.
         * Null when [data] is not in that layout. The folder may not exist.
         */
        fun extdataFolder(data: File): File? {
            val low = data.parentFile ?: return null
            val id1 = low.parentFile?.parentFile?.parentFile ?: return null
            if (!HEX8_LOW.matches(low.name)) return null
            return File(id1, "extdata/00000000/000${low.name.substring(1, 6).lowercase()}")
        }

        private val HEX8_LOW = Regex("[0-9A-Fa-f]{8}")
    }

    /** A Wii U game (`00050000`): Cemu's `mlc01/usr/save`. */
    data object WiiUTitleId : SplitTitleId {
        override val highs: List<String> = listOf("00050000")
    }

    /** A Wii disc game (`00010000`) or WiiWare / Virtual Console title (`00010001`): Dolphin's `Wii/title`. */
    data object WiiTitleId : SplitTitleId {
        const val DISC = "00010000"
        const val DOWNLOADED = "00010001"
        override val highs: List<String> = listOf(DISC, DOWNLOADED)

        /**
         * The 4 character game ID in the low half (`00010000524B3550` -> `RK5P`), or null if the
         * low half is not 4 capital letters or digits.
         */
        fun gameId(titleId: String): String? {
            if (titleId.length != 16) return null
            val text = titleId.substring(8).chunked(2).map { it.toIntOrNull(16)?.toChar() ?: return null }.joinToString("")
            return text.takeIf { GAME_ID.matches(it) }
        }

        private val GAME_ID = Regex("[A-Z0-9]{4}")

        override fun displayId(id: String): String = gameId(id) ?: id
    }
}

/** How a save is matched to a game name (and cover). */
sealed interface NameRule {
    /** The title ID in the ROM file names of the switch folder ([GameNames.namesFromFileNames]). */
    data object SwitchTitleIdInRomName : NameRule

    /** The title ID in square brackets in the ROM file names of the psvita folder ([GameNames.romsById]). */
    data object VitaTitleIdInRomName : NameRule

    /**
     * The ROM next to the save: a file in the same folder with the save's name and another extension
     * (`Game (Europe).zip` for `Game (Europe).sav`). The name is the text before the first bracket.
     * Without a ROM, the save shows its file name without the extension (its ID, as in backup.json).
     */
    data object RomNextToSave : NameRule

    /**
     * 3DS: the title ID in the NCSD header of the `.3ds` / `.cci` files in the system's ROM folders
     * ([RomHeaderNames]). Name: the English title from the ROM's SMDH, else the ROM file name's title,
     * else the save's ID.
     */
    data object N3dsRomHeader : NameRule

    /**
     * Wii and GameCube: the game ID in the disc header of the `.iso` / `.wbfs` / `.rvz` / `.wia` files
     * in the system's ROM folders ([RomHeaderNames]); its first 4 characters as ASCII hex give the
     * save's ID. Name: the title in the disc header. Without a ROM: the name in a Wii save's
     * `banner.bin`, else the game ID ([IdRule.displayId]).
     */
    data object DiscRomHeader : NameRule

    /**
     * Cemu: the game names in its game list cache, [path] below the emulator's `Android/data/<package>/`
     * ([CemuTitles]). Without an entry, the save shows its title ID.
     */
    data class CemuTitleList(val path: String) : NameRule

    /**
     * A memory card, named after its slot: `Mcd001` -> "[label] 1", `Mcd002` -> "[label] 2" (the
     * emulator's default file names, any case). Any other card keeps its file name without extension.
     */
    data class MemoryCardSlot(val label: String) : NameRule {
        fun name(id: String): String = SLOT.matchEntire(id)?.let { "$label ${it.groupValues[1]}" } ?: id

        /** The slot number of a default card name (`Mcd010` -> 10), or null for any other card. */
        fun slot(id: String): Int? = SLOT.matchEntire(id)?.groupValues?.get(1)?.toIntOrNull()

        private companion object {
            val SLOT = Regex("(?i)mcd0*([1-9][0-9]*)")
        }
    }
}

/**
 * One backup of a save. The save itself is in [saveDir]: the save folder's content, or the save file.
 * A 3DS backup can also hold the game's extdata ([extdataDir], only when it existed at backup time).
 */
data class Backup(val dir: File, val time: Long, val note: String) {
    val saveDir: File get() = File(dir, SaveBackups.SAVE_DIR)
    val extdataDir: File get() = File(dir, SaveBackups.EXTDATA_DIR)
}

/**
 * One game's save in one emulator, with its backups (newest first). [path] is the save folder, or
 * the save file for emulators that keep one file per game. [titleId] is the save's ID (a Switch
 * title ID for Switch emulators, a Vita title ID for Vita3K, the file name without `.sav` for
 * melonDS, the 16 digit title ID for 3DS and Wii); the name is kept for backup.json. For a
 * [UnitRule.FolderPerId] with an `inner` folder, [path] is that folder (`…/<low>/data`). [rom]: the ROM file name next to the save, if the
 * finder found it there ([NameRule.RomNextToSave]); used for the cover. For a [UnitRule.MemoryCard],
 * [path] is the card file, [cardStatus] whether it is formatted and [contents] the games on it (in the
 * card's order); for all other saves [cardStatus] is null and [contents] empty. [extdata]: for 3DS
 * saves, where the game's extdata folder is or would be ([IdRule.N3dsTitleId.extdataFolder]); it is
 * backed up and restored with the save. Null for all other saves. [changed]: there are backups, but
 * none has the current content ([SaveBackups.isChanged]).
 */
data class SaveEntry(
    val titleId: String,
    val name: String,
    val emulator: EmulatorSpec,
    val path: File,
    val backups: List<Backup>,
    val rom: String? = null,
    val cardStatus: Ps2MemoryCard.Status? = null,
    val contents: List<Ps2MemoryCard.CardSave> = emptyList(),
    val extdata: File? = null,
    val changed: Boolean = false,
) {
    val lastBackup: Long? get() = backups.firstOrNull()?.time

    /**
     * Why "Back up" is not offered, or null when it is: a memory card that was never formatted
     * ("empty") or can't be read. Restoring a backup onto such a card stays possible.
     */
    val backUpNote: String?
        get() = when (cardStatus) {
            Ps2MemoryCard.Status.Unformatted -> L10n.s(R.string.spec_card_empty)
            Ps2MemoryCard.Status.Unreadable -> L10n.s(R.string.spec_card_unreadable)
            Ps2MemoryCard.Status.Formatted, null -> null
        }

    val canBackUp: Boolean get() = backUpNote == null

    /** How the UI shows the ID: for Wii saves the game ID (`RK5P`), else [titleId] ([IdRule.displayId]). */
    val displayId: String get() = emulator.unit.id.displayId(titleId)

    val key: String get() = "${emulator.packageName}/$titleId"
}

/**
 * Result of looking for saves: the saves, plus notes about fallbacks (shown to the user / in the
 * report). [folderChoice]: installed emulators the user can add a save folder for ([RootRule.NextToRoms]),
 * whether their saves were found or not. [missing]: those of them whose save location was not found.
 * [installed]: every emulator that counts as installed, with or without saves, in [Emulators.ALL] order.
 */
data class SavesScan(
    val saves: List<SaveEntry>,
    val notes: List<String>,
    val missing: List<EmulatorSpec> = emptyList(),
    val folderChoice: List<EmulatorSpec> = emptyList(),
    val installed: List<EmulatorSpec> = emptyList(),
)

/**
 * What the finder needs besides Android/data, for [RootRule.NextToRoms]: the storages and game
 * libraries, the folder the user chose per emulator package, and the packages Android says are
 * installed (only asked for emulators with [EmulatorSpec.askPackageManager]).
 */
data class SavePlaces(
    val storages: List<StorageRoot> = emptyList(),
    val libraries: List<GameLibrary> = emptyList(),
    val chosen: Map<String, File> = emptyMap(),
    val installed: Set<String> = emptySet(),
)

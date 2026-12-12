package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File

/** Where a scanned file ends up in the preview. */
enum class ScanGroup(private val titleId: Int) {
    /** Switch files without a title ID: the user answers game, update or DLC (one question per game). */
    Ask(R.string.scan_group_ask),
    Games(R.string.scan_group_games),
    Updates(R.string.scan_group_updates),
    Dlc(R.string.scan_group_dlc),

    /** Recognized, and already in the folder it belongs in: nothing to do. */
    InPlace(R.string.scan_group_in_place),

    /** Mods and patches (ROM patches, Switch exefs patches): nothing moves, except a `.pchtxt` into the Mods folder set in Settings. */
    Mods(R.string.scan_group_mods),

    /** Unclear: stays where it is, nothing is moved. */
    Review(R.string.scan_group_review),

    /** Not finished downloading (or still growing): ignored this time. */
    Skipped(R.string.scan_group_skipped),
    ;

    val title: String get() = L10n.s(titleId)
}

data class ScanItem(
    val file: File,
    val size: Long,
    /** Last modified time when scanned; the move is skipped if the file changed since. */
    val modified: Long,
    val group: ScanGroup,
    /** Target folder for moved groups, null for Review / Skipped / InPlace. */
    val target: File?,
    /** Short explanation shown in the preview. */
    val reason: String,
    /**
     * Switched on in the preview at first. Sure guesses start on; an unsure guess (several systems
     * would fit) can be moved too, but starts off.
     */
    val onByDefault: Boolean = target != null,
    /** Question group (lowercase name part) of a Switch file without title ID, else null. */
    val askGroup: String? = null,
    /** An archive that is unpacked into [target] ([Unpacker]) instead of moved. */
    val extract: Boolean = false,
)

data class ScanResult(
    val folder: File,
    val library: GameLibrary?,
    val items: List<ScanItem>,
    /** The Settings folders used for this scan, also for the answers to Switch questions. */
    val targets: ScanTargets = ScanTargets.NONE,
) {
    /** Files that can be moved (each one can be switched on or off in the preview). */
    val toMove: List<ScanItem> get() = items.filter { it.target != null }

    /** The files switched on at first. */
    val defaultSelection: Set<File> get() = toMove.filter { it.onByDefault }.map { it.file }.toSet()
    fun group(group: ScanGroup): List<ScanItem> = items.filter { it.group == group }

    /** The preview shows how Eden finds updates and DLC (they go to switch/update). */
    val showsEdenHint: Boolean get() = items.any { it.group == ScanGroup.Updates || it.group == ScanGroup.Dlc }
}

/**
 * Builds the scan preview for one folder. Reads files, never changes anything.
 *
 * - Files directly in the folder, and one level of sub folders (issue #33; hidden files and folders
 *   are skipped). A sub folder whose 2 or more files all go to the same place with a sure guess
 *   moves as a whole (its name stays, e.g. a multi-disc game); otherwise its files are listed one by
 *   one, with the folder named in the reason. Folders inside sub folders, `Android`, `ThorBro`, the
 *   library itself and very full folders are not entered (Review). A whole folder only moves within
 *   one file system (a rename); else its files are listed one by one.
 * - Unfinished downloads (by name, or a size/time change while scanning) are skipped.
 * - Switch updates and DLC go to the Update / DLC folder set in the Settings tab ([ScanTargets]), a
 *   `.pchtxt` patch to the Mods folder (starts switched off); without those settings the old rules
 *   apply (`switch/update`, mods stay).
 * - Saves, cheats, APKs and firmware are not guessed: they go to Review. Mods and patches are not
 *   guessed either: they get their own group, but nothing in it moves (target folders are not
 *   known yet).
 * - Files that only work with other files next to them stay in Review: PS1 LibCrypt data (.sbi),
 *   Wii U eShop Wii images (.nfs, several parts plus a key), PCSX2 cheat / patch files (.pnach).
 * - Java apps (.jar, .jad) are not guessed either (ES-DE's j2me takes .jar, but most are tools).
 * - Data and text files (.json, .xml, .txt, .cfg, .ini) are "Not a game file".
 * - Games, updates and DLC use [Classifier] (the PC rules). Sure guesses start switched on in the
 *   preview; an unsure guess (several systems fit) gets its best target but starts switched off.
 * - Files that are already in the folder they belong in are listed as "Already in place".
 * - In Azahar's data ([Protection.scanRefusal]) everything is listed in Review, nothing moves.
 * - .rar goes to Review. A .zip or .7z moves only if the target system reads it packed; otherwise it
 *   is unpacked into the target ([ScanItem.extract], [Unpacker]) and the archive stays.
 * - Switch files without a title ID are asked: game, update or DLC ([ScanGroup.Ask]). Files whose
 *   name part before the first `[` or `(` is the same (ignoring case) share one question ([answer]).
 */
object ScanPlanner {

    /** Files changed less than this long ago are sampled twice to see whether they still grow. */
    const val RECENT_MILLIS = 60_000L

    private val APK_EXTS = setOf(".apk", ".apks", ".xapk", ".apkm")
    private val SAVE_EXTS = setOf(".sav", ".srm", ".dsv", ".sv", ".sa1", ".mcr", ".mcd", ".ps2", ".gci", ".sgm", ".state")
    private val CHEAT_EXTS = setOf(".cht", ".chtx")
    /**
     * Mods and patches. `.pchtxt`: IPSwitch exefs patch (yuzu game modding guide). `.ips .bps .ups`:
     * ROM patches (libretro softpatching; yuzu also uses `.ips` for exefs mods). `.ppf`: PS1 patch
     * (DuckStation applies them).
     */
    private val MOD_EXTS = setOf(".pchtxt", ".ips", ".bps", ".ups", ".ppf")
    private val JAVA_EXTS = setOf(".jar", ".jad")
    /**
     * Data and text files are never games, not even unsure ones (ES-DE's gc/wii folders list .json,
     * so a config file would otherwise be offered as a Wii game).
     */
    private val DATA_EXTS = setOf(".json", ".xml", ".txt", ".cfg", ".ini")

    /** A sub folder with more entries than this is not looked into (a backup or a whole collection, not a download). */
    const val MAX_FOLDER_ENTRIES = 100

    /** Folder names that are never entered, wherever they are (lowercase). */
    private val NEVER_ENTERED = setOf("android", "thorbro")

    /**
     * [library]: the main library (null = none found). [stillGrowing] is asked for recently changed
     * files; it should look at the file again a moment later (injectable for tests). [sameStorage]
     * says whether a folder can be renamed into its target (else it is not moved as a whole).
     */
    fun plan(
        folder: File,
        library: GameLibrary?,
        now: Long = System.currentTimeMillis(),
        stillGrowing: (File, Long, Long) -> Boolean = ::sampleAgain,
        targets: ScanTargets = ScanTargets.NONE,
        sameStorage: (File, File) -> Boolean = { _, _ -> true },
    ): ScanResult {
        val items = entriesOf(folder).flatMap { entry ->
            if (entry.isDirectory) planFolder(entry, library, now, stillGrowing, sameStorage, targets) else listOf(planOne(entry, library, now, stillGrowing, targets))
        }
        return ScanResult(folder, library, items, targets)
    }

    /**
     * The scan of the app: like the other [plan], but in a protected folder of the storages [roots]
     * ([Protection.scanRefusal]) the files are only listed, never read or offered to be moved.
     */
    fun plan(
        folder: File,
        library: GameLibrary?,
        roots: List<File>,
        targets: ScanTargets = ScanTargets.NONE,
        sameStorage: (File, File) -> Boolean = { _, _ -> true },
    ): ScanResult {
        val refusal = Protection.scanRefusal(folder, roots) ?: return plan(folder, library, sameStorage = sameStorage, targets = targets)
        val items = entriesOf(folder).map { file ->
            ScanItem(file, if (file.isFile) file.length() else 0L, file.lastModified(), ScanGroup.Review, null, refusal)
        }
        return ScanResult(folder, library, items, targets)
    }

    private fun entriesOf(folder: File): List<File> =
        folder.listFiles()?.filter { !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() } ?: emptyList()

    /** One sub folder of the scanned folder: one item for the whole folder, or one per entry (see the class doc). */
    private fun planFolder(
        dir: File,
        library: GameLibrary?,
        now: Long,
        stillGrowing: (File, Long, Long) -> Boolean,
        sameStorage: (File, File) -> Boolean,
        targets: ScanTargets,
    ): List<ScanItem> {
        fun review(reason: String) = listOf(ScanItem(dir, 0L, dir.lastModified(), ScanGroup.Review, null, reason))
        if (dir.name.lowercase() in NEVER_ENTERED) return review(L10n.s(R.string.scan_r_folder_not_looked))
        if (library != null && (FileNames.isInside(dir, library.path) || FileNames.isInside(library.path, dir))) {
            return review(L10n.s(R.string.scan_r_library_folder))
        }
        val children = entriesOf(dir)
        if (children.isEmpty()) return review(L10n.s(R.string.scan_r_folder_empty))
        if (children.size > MAX_FOLDER_ENTRIES) return review(L10n.s(R.string.scan_r_folder_too_big, MAX_FOLDER_ENTRIES))

        val files = children.filter { !it.isDirectory }.map { planOne(it, library, now, stillGrowing, targets) }
        val folders = children.filter { it.isDirectory }
        val first = files.firstOrNull()
        val target = first?.target
        if (first != null && target != null && folders.isEmpty() && files.size >= 2 &&
            first.group in setOf(ScanGroup.Games, ScanGroup.Updates, ScanGroup.Dlc) &&
            files.all { it.target == target && it.group == first.group && it.onByDefault && !it.extract } &&
            sameStorage(dir, target)
        ) {
            val reason = L10n.s(R.string.scan_r_folder_with, files.size, first.reason)
            return listOf(ScanItem(dir, files.sumOf { it.size }, dir.lastModified(), first.group, target, reason, onByDefault = true))
        }
        val inside = L10n.s(R.string.scan_r_in_dir, dir.name)
        return files.map { it.copy(reason = "${it.reason} ($inside)") } +
            folders.map { ScanItem(it, 0L, it.lastModified(), ScanGroup.Review, null, L10n.s(R.string.scan_r_nested, inside)) }
    }

    private fun planOne(file: File, library: GameLibrary?, now: Long, stillGrowing: (File, Long, Long) -> Boolean, targets: ScanTargets): ScanItem {
        val size = if (file.isFile) file.length() else 0L
        val modified = file.lastModified()
        fun item(group: ScanGroup, reason: String, target: File? = null) = ScanItem(file, size, modified, group, target, reason)

        if (file.isDirectory) return item(ScanGroup.Review, L10n.s(R.string.scan_r_folder_not_sorted))
        if (FileNames.isUnfinishedName(file.name)) return item(ScanGroup.Skipped, L10n.s(R.string.scan_r_download_unfinished))
        if (now - modified in 0 until RECENT_MILLIS && stillGrowing(file, size, modified)) {
            return item(ScanGroup.Skipped, L10n.s(R.string.scan_r_being_written))
        }
        notGuessed(file.name)?.let { skipped ->
            modsTarget(file, skipped, targets)?.let { return it }
            return item(skipped.group, skipped.reason)
        }

        val ext = FileNames.extOf(file.name)
        if (ext == ".rar") return item(ScanGroup.Review, L10n.s(R.string.scan_r_rar, ext))
        if (library == null) return item(ScanGroup.Review, L10n.s(R.string.scan_r_no_library))

        val guess = Classifier.classify(file, library)
        val system = guess.system ?: return item(ScanGroup.Review, guess.reason)
        val unpack = !guess.packedOk && Unpacker.supports(ext)
        if (unpack && Unpacker.list(file) == null) {
            return item(ScanGroup.Review, L10n.s(R.string.scan_r_archive_unreadable, ext))
        }
        if (!guess.packedOk && !unpack) {
            return item(ScanGroup.Review, L10n.s(R.string.scan_r_extract_first, guess.reason))
        }
        if (guess.askSwitch) {
            return ScanItem(file, size, modified, ScanGroup.Ask, null, guess.reason, onByDefault = false, askGroup = askKey(file.name))
        }
        // A Switch update or DLC goes to the folder set in the Settings tab, if there is one.
        val settingsTarget = when (guess.switchKind) {
            SwitchKind.Update -> targets.update
            SwitchKind.Dlc -> targets.dlc
            else -> null
        }
        val target = settingsTarget
            ?: if (guess.sub.isEmpty()) File(library.path, system) else File(File(library.path, system), guess.sub)
        if (!unpack && sameFolder(file.parentFile, target)) {
            val where = if (settingsTarget != null) L10n.s(R.string.scan_your_kind_folder, guess.switchKind?.let(::kindLabel)) else library.full(system)
            return item(ScanGroup.InPlace, L10n.s(R.string.scan_already_in, where))
        }
        val group = when (guess.switchKind) {
            SwitchKind.Update -> ScanGroup.Updates
            SwitchKind.Dlc -> ScanGroup.Dlc
            else -> ScanGroup.Games
        }
        val where = if (settingsTarget != null) L10n.s(R.string.scan_reason_to_kind_folder, guess.reason, guess.switchKind?.let(::kindLabel)) else guess.reason
        val reason = if (unpack) L10n.s(R.string.scan_will_unpack, where) else where
        return ScanItem(file, size, modified, group, target, reason, onByDefault = guess.sure, extract = unpack)
    }

    private fun kindLabel(kind: SwitchKind) = when (kind) {
        SwitchKind.Update -> L10n.s(R.string.scan_kind_update)
        SwitchKind.Dlc -> L10n.s(R.string.scan_kind_dlc)
        SwitchKind.Game -> L10n.s(R.string.scan_kind_game)
    }

    private fun sameFolder(a: File?, b: File): Boolean = a?.absoluteFile?.normalize() == b.absoluteFile.normalize()

    /**
     * A Switch exefs patch (`.pchtxt`) goes to the Mods folder from the Settings tab, if one is set.
     * It starts switched off: Eden expects `<mods>/<game>/exefs/`, so the user decides in the preview
     * (other patch types, e.g. ROM patches `.ips`, fit other systems and stay put).
     */
    private fun modsTarget(file: File, skipped: NotGuessed, targets: ScanTargets): ScanItem? {
        val mods = targets.mods ?: return null
        if (skipped.group != ScanGroup.Mods || FileNames.extOf(file.name) != ".pchtxt") return null
        val size = file.length()
        val modified = file.lastModified()
        if (sameFolder(file.parentFile, mods)) return ScanItem(file, size, modified, ScanGroup.InPlace, null, L10n.s(R.string.scan_r_in_mods))
        return ScanItem(file, size, modified, ScanGroup.Mods, mods, L10n.s(R.string.scan_r_pchtxt), onByDefault = false)
    }

    /**
     * The game a question is about: the part of [name] before the first `[` or `(`, trimmed. A name
     * without brackets loses its extension (`Mario Odyssey.nsp` -> `Mario Odyssey`). If that leaves
     * nothing, the name without extension.
     */
    fun askName(name: String): String {
        val base = name.dropLast(FileNames.extOf(name).length)
        val cut = listOf(name.indexOf('['), name.indexOf('(')).filter { it >= 0 }.minOrNull()
        val part = (if (cut == null) base else name.substring(0, cut)).trim()
        return part.ifEmpty { base.trim() }
    }

    /**
     * The game name shown above a question, from the file [names] of its group: the spelling of the
     * first file whose game name has capital letters (`mario odyssey.nsp`, `Mario Odyssey.nsp` ->
     * `Mario Odyssey`), else the first file's.
     */
    fun askTitle(names: List<String>): String {
        val all = names.map { askName(it) }
        return all.firstOrNull { name -> name.any { it.isUpperCase() } } ?: all.first()
    }

    /** Question group of a Switch file without title ID: [askName], ignoring case. */
    fun askKey(name: String): String = askName(name).lowercase()

    /**
     * Gives every file of question group [key] the answer [kind]: a game goes to the switch folder,
     * an update or DLC to switch/update; both are switched on. null ("Don't know") puts them back:
     * no target, nothing moves. A file that already is in its target folder is "Already in place".
     */
    fun answer(result: ScanResult, key: String, kind: SwitchKind?): ScanResult {
        val library = result.library ?: return result
        val switch = library.folderFor("switch") ?: return result
        val items = result.items.map { item ->
            if (item.askGroup != key) return@map item
            if (kind == null) {
                return@map item.copy(group = ScanGroup.Ask, target = null, reason = Classifier.ASK_REASON, onByDefault = false)
            }
            val switchDir = File(library.path, switch)
            val target = when (kind) {
                SwitchKind.Game -> switchDir
                SwitchKind.Update -> result.targets.update ?: File(switchDir, "update")
                SwitchKind.Dlc -> result.targets.dlc ?: File(switchDir, "update")
            }
            if (item.file.parentFile?.absoluteFile?.normalize() == target.absoluteFile.normalize()) {
                return@map item.copy(group = ScanGroup.InPlace, target = null, reason = L10n.s(R.string.scan_r_already_in_lib, library.full(switch)), onByDefault = false)
            }
            val (group, what) = when (kind) {
                SwitchKind.Game -> ScanGroup.Games to L10n.s(R.string.scan_your_answer_game)
                SwitchKind.Update -> ScanGroup.Updates to L10n.s(R.string.scan_your_answer_update)
                SwitchKind.Dlc -> ScanGroup.Dlc to L10n.s(R.string.scan_kind_dlc)
            }
            item.copy(group = group, target = target, reason = L10n.s(R.string.scan_r_your_answer, what), onByDefault = true)
        }
        return result.copy(items = items)
    }

    /** A file that is not guessed: the preview group it is listed in, and why. */
    data class NotGuessed(val group: ScanGroup, val reason: String)

    /**
     * Saves, cheats, mods, APKs, firmware and files that need others next to them: recognized only
     * to keep them out of the library. Mods and patches are listed in [ScanGroup.Mods], everything
     * else in [ScanGroup.Review]. The extension decides before words in the name.
     */
    fun notGuessed(name: String): NotGuessed? {
        val lower = name.lowercase()
        val ext = FileNames.extOf(name)
        val reason = when {
            ext in APK_EXTS -> L10n.s(R.string.scan_r_apk)
            ext in JAVA_EXTS -> L10n.s(R.string.scan_r_java)
            ext in DATA_EXTS -> L10n.s(R.string.scan_r_not_game)
            ext in MOD_EXTS -> return NotGuessed(ScanGroup.Mods, L10n.s(R.string.scan_r_mod, ext))
            ext == ".pnach" -> L10n.s(R.string.scan_r_pnach)
            ext == ".sbi" -> L10n.s(R.string.scan_r_sbi)
            ext == ".nfs" -> L10n.s(R.string.scan_r_nfs)
            "firmware" in lower -> L10n.s(R.string.scan_r_firmware)
            ext in CHEAT_EXTS || "cheat" in lower -> L10n.s(R.string.scan_r_cheats)
            ext in SAVE_EXTS || Regex("""(^|[^a-z])saves?([^a-z]|$)""").containsMatchIn(lower) -> L10n.s(R.string.scan_r_save)
            else -> return null
        }
        return NotGuessed(ScanGroup.Review, reason)
    }

    /** Looks at a file again after a short pause: true if size or time changed (still downloading). */
    fun sampleAgain(file: File, size: Long, modified: Long): Boolean {
        Thread.sleep(1_500)
        return file.length() != size || file.lastModified() != modified
    }
}

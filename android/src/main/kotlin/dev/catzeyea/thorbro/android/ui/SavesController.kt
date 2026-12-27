package dev.catzeyea.thorbro.android.ui

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.apps.checkInstalled
import dev.catzeyea.thorbro.android.art.ArtIndex
import dev.catzeyea.thorbro.android.art.CoverLoader
import dev.catzeyea.thorbro.android.device.FileSystems
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.GameLibrary
import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.files.Trash
import dev.catzeyea.thorbro.android.saves.Backup
import dev.catzeyea.thorbro.android.saves.EmulatorSpec
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.saves.GameNames
import dev.catzeyea.thorbro.android.saves.Requirements
import dev.catzeyea.thorbro.android.saves.RomHeaderNames
import dev.catzeyea.thorbro.android.saves.SaveBackups
import dev.catzeyea.thorbro.android.saves.SaveEntry
import dev.catzeyea.thorbro.android.saves.SaveFinder
import dev.catzeyea.thorbro.android.saves.SaveImport
import dev.catzeyea.thorbro.android.saves.SavePlaces
import dev.catzeyea.thorbro.android.saves.SavesScan
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A cover file and its cache key (worked out off the main thread: the key reads file times). */
data class CoverRef(val file: File, val key: String)

/**
 * The saves of one emulator, for one section of the Saves tab. [canChooseFolder]: the section has a
 * "Choose folder" button. [missing]: its save location was not found.
 */
data class EmulatorSaves(
    val emulator: EmulatorSpec,
    val saves: List<SaveEntry>,
    val canChooseFolder: Boolean = false,
    val missing: Boolean = false,
) {
    /**
     * The saves "x of y backed up" counts: all but those that can't be backed up and have no backup
     * yet (an empty memory card), which could never count as backed up.
     */
    val counted: List<SaveEntry> get() = saves.filter { it.canBackUp || it.backups.isNotEmpty() }

    /** "x of y backed up": counted saves with at least one backup. */
    val backedUp: Int get() = counted.count { it.backups.isNotEmpty() }
}

/**
 * The sections of the Saves tab in [Emulators.ALL] order: one per emulator with saves, plus one for
 * every emulator the user can add a save folder for ([SavesScan.folderChoice]), even without saves,
 * so its "Choose folder" button is always there.
 */
fun groupSaves(scan: SavesScan): List<EmulatorSaves> {
    val byEmulator = scan.saves.groupBy { it.emulator }
    return (byEmulator.keys + scan.folderChoice).distinct()
        .sortedBy { Emulators.ALL.indexOf(it) }
        .map { emulator ->
            EmulatorSaves(emulator, byEmulator[emulator].orEmpty(), emulator in scan.folderChoice, emulator in scan.missing)
        }
}

/**
 * State of the Saves tab: saves grouped by emulator and by console, where the user is in the tab
 * ([browse]), covers, Back up and Restore, chosen save folders.
 */
class SavesController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: AppSettings,
    private val notify: (String, Boolean) -> Unit,
) {

    private val internal: File = Environment.getExternalStorageDirectory()
    private val androidData = File(internal, "Android/data")
    val backupRoot = File(internal, "ThorBro/SaveBackups")
    private val backups = SaveBackups(backupRoot)
    private val finder = SaveFinder(backups)
    val covers = CoverLoader(context.cacheDir)

    var groups by mutableStateOf<List<EmulatorSaves>>(emptyList())
        private set
    /** The console cards of level 1 ([groupByConsole]). */
    var consoles by mutableStateOf<List<ConsoleSaves>>(emptyList())
        private set
    /** Level, focus, marks and emulator choice of the tab. Kept here, so it survives the game detail and tab switches. */
    var browse by mutableStateOf(SavesBrowse())
    /** Focus is in the options bar of level 2 (for the hint bar). */
    var optionsFocused by mutableStateOf(false)
    var loading by mutableStateOf(false)
        private set
    /** Message when nothing can be listed (e.g. Android/data not readable). */
    var problem by mutableStateOf<String?>(null)
        private set
    /** Missing BIOS, firmware and keys of the installed emulators ([Requirements], issue #51). */
    var missingFiles by mutableStateOf<List<Requirements.Missing>>(emptyList())
        private set
    /** Fallbacks used while looking for saves (e.g. profiles.dat not readable). */
    var notes by mutableStateOf<List<String>>(emptyList())
        private set
    /** Cover per save key (missing = no art: initials). */
    var coverFiles by mutableStateOf<Map<String, CoverRef>>(emptyMap())
        private set
    /** The folder open in "Choose folder" (null = the list of storages). */
    var chooserDir by mutableStateOf<File?>(null)
    /** A backup or restore is running. */
    var busy by mutableStateOf(false)
        private set

    private var art: ArtIndex? = null

    val all: List<SaveEntry> get() = groups.flatMap { it.saves }

    fun byKey(key: String) = all.firstOrNull { it.key == key }

    /** A load is running. Tab switches must not start a second one next to it (issue #100). */
    private var loadRunning = false
    /** Someone asked for a refresh while a load was running: one more load follows it. */
    private var loadAgain = false
    private var lastLoadedAt = 0L

    /**
     * Called when the tab is shown. Quickly switching tabs used to start one full load (walks of the
     * ROM and art folders) per switch, all on top of each other, which made the UI lag on the Thor.
     * A load that just finished, or is still running, is good enough.
     */
    fun refreshIfStale() {
        val fresh = SystemClock.elapsedRealtime() - lastLoadedAt < FRESH_MILLIS
        if (loadRunning || (fresh && lastLoadedAt != 0L)) return
        refresh()
    }

    /** Loads again (after a backup, restore or import). Never runs two loads at once. */
    fun refresh() {
        if (loadRunning) {
            loadAgain = true
            return
        }
        loadRunning = true
        loading = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { load() }
                groups = result.groups
                consoles = groupByConsole(result.groups, result.installed)
                browse = browse.prune(consoles)
                problem = result.problem
                notes = result.notes
                missingFiles = result.missing
                coverFiles = result.covers
            } finally {
                loading = false
                loadRunning = false
                lastLoadedAt = SystemClock.elapsedRealtime()
                if (loadAgain) {
                    loadAgain = false
                    refresh()
                }
            }
        }
    }

    private data class Loaded(
        val groups: List<EmulatorSaves>,
        val problem: String?,
        val notes: List<String>,
        val covers: Map<String, CoverRef>,
        val installed: List<EmulatorSpec> = emptyList(),
        val missing: List<Requirements.Missing> = emptyList(),
    )

    private fun load(): Loaded {
        // First, so a save that an interrupted restore left as `.thorbro-old` is found again (issue #137).
        backups.recover()
        // Existing installs: hide old backup images from the gallery too, and have the folder scanned once.
        if (SaveBackups.ensureNoMedia(backupRoot)) {
            runCatching { MediaScannerConnection.scanFile(context, arrayOf(File(backupRoot, SaveBackups.NOMEDIA).path), null, null) }
        }
        if (androidData.list() == null) return Loaded(emptyList(), L10n.s(R.string.saves_cant_read_data), emptyList(), emptyMap())
        val storages = Storages.list(context)
        // iiSU's art: walked once per app start (about 0.5 s on the Thor), then kept.
        val index = art ?: ArtIndex.build(storages.map { it.root }).also { art = it }
        // ROM files per (system, name rule) of the known emulators, by save ID: give names and covers.
        // From file names, or (3DS, Wii, GameCube) from ROM headers, each read once per file and app start.
        val libraries = Libraries.find(storages)
        val keys = Emulators.ALL.map { it.system to it.names }.distinct()
        val headers = keys.associateWith { (system, rule) -> romHeaders.index(rule, systemFolders(libraries, system)) }
        val roms = keys.associateWith { (system, rule) ->
            GameNames.romsById(rule, romFileNames(libraries, system)) + headers.getValue(system to rule).mapValues { it.value.rom }
        }
        val names = index.namesByTitleId +
            roms.flatMap { (key, byId) -> GameNames.namesFromRoms(key.second, byId).entries }.associate { it.toPair() } +
            headers.values.flatMap { it.entries }.associate { it.key to it.value.name }
        // Emulators whose Android/data folder may be missing (melonDS): ask Android (package in <queries>).
        val installed = Emulators.ALL.filter { it.askPackageManager && context.packageManager.checkInstalled(it.packageName).installed }
            .map { it.packageName }.toSet()
        val chosen = Emulators.ALL.mapNotNull { emulator -> settings.saveFolder(emulator.packageName)?.let { emulator.packageName to File(it) } }.toMap()
        val scan = finder.find(androidData, names, SavePlaces(storages, libraries, chosen, installed))
        // Reads the saves and their backups, so it happens here, off the main thread (issue #141).
        val groups = groupSaves(scan.copy(saves = scan.saves.map { it.copy(changed = backups.isChanged(it)) }))
        val covers = scan.saves.mapNotNull { save ->
            val rom = save.rom ?: roms[save.emulator.system to save.emulator.names]?.get(save.titleId)
            index.find(listOf(save.emulator.system), rom, save.titleId)?.let { save.key to CoverRef(it, this.covers.key(it)) }
        }.toMap()
        val missing = groups.flatMap { Requirements.check(it.emulator, androidData) }
        return Loaded(groups, null, scan.notes, covers, scan.installed, missing)
    }

    /** File names in the [system] folders of all [libraries], in library order. */
    private fun romFileNames(libraries: List<GameLibrary>, system: String): List<String> = libraries.flatMap { library ->
        val folder = library.folderFor(system) ?: return@flatMap emptyList()
        File(library.path, folder).list().orEmpty().toList()
    }

    /** All folders of [system] in all [libraries] (every spelling, [GameLibrary.foldersFor]), in library order. */
    private fun systemFolders(libraries: List<GameLibrary>, system: String): List<File> = libraries.flatMap { library ->
        library.foldersFor(system).map { File(library.path, it) }
    }

    /** Saves [folder] as [emulator]'s save folder ("Choose folder"); it is checked from now on. Nothing is written into it. */
    fun chooseFolder(emulator: EmulatorSpec, folder: File) {
        settings.updateSaveFolder(emulator.packageName, folder.path)
        notify(L10n.s(R.string.saves_also_looks_in, emulator.label, folder.path), false)
        refresh()
    }

    fun backUp(entry: SaveEntry) {
        entry.backUpNote?.let { note ->
            notify(L10n.s(R.string.saves_cant_back_up, entry.name, note), true)
            return
        }
        runBusy(L10n.s(R.string.saves_backed_up_entry, entry.name)) { backups.backUp(entry) }
    }

    /**
     * "Back up (n)": backs up [entries] one after the other, each as [backUp] does. One message at the
     * end; a failed save does not stop the others. When all worked, the marks are cleared.
     */
    fun backUpMany(entries: List<SaveEntry>) {
        if (busy || entries.isEmpty()) return
        busy = true
        scope.launch {
            val failed = withContext(Dispatchers.IO) {
                entries.mapNotNull { entry -> runCatching { backups.backUp(entry) }.exceptionOrNull()?.let { entry to it } }
            }
            busy = false
            val done = entries.size - failed.size
            if (failed.isEmpty()) {
                browse = browse.clearMarks()
                val cards = entries.all { it.emulator.noun == SaveNoun.Card }
                notify(if (done == 1) L10n.s(R.string.saves_backed_up_one, entries.single().name) else L10n.p(if (cards) R.plurals.saves_backed_up_cards else R.plurals.saves_backed_up_saves, done, done), false)
            } else {
                val (entry, error) = failed.first()
                notify(L10n.s(R.string.saves_partly_failed, done, failed.size, entry.name, error.message ?: L10n.s(R.string.saves_failed_word)), true)
            }
            refresh()
        }
    }

    /**
     * X on the console cards (issue #50): backs up every save of every detected emulator in one run,
     * with one summary at the end ([backUpMany]). Saves that can't be backed up (an empty or unreadable
     * memory card) are left out; the message says how many.
     */
    fun backUpAll() {
        if (busy) return
        val (usable, skipped) = all.partition { it.backUpNote == null }
        if (usable.isEmpty()) {
            notify(if (skipped.isEmpty()) L10n.s(R.string.saves_none_to_back_up) else L10n.s(R.string.saves_nothing_now, skipped.size), skipped.isNotEmpty())
            return
        }
        notify(L10n.p(R.plurals.saves_backing_up, usable.size, usable.size), false)
        backUpMany(usable)
    }

    /** X on [entry]: marks or unmarks it. A card that can't be backed up isn't marked; a short message says why. */
    fun toggleMark(entry: SaveEntry) {
        val refusal = markRefusal(entry)
        if (refusal != null && entry.key !in browse.marked) {
            notify(refusal, false)
            return
        }
        browse = browse.toggleMark(entry)
    }

    /** B on the tab: clears the marks or goes back to level 1. False if there was nothing to do. */
    fun back(): Boolean {
        if (!browse.canGoBack) return false
        browse = browse.back()
        return true
    }

    /**
     * Adds a save from [source] (a .zip / .7z or a folder) as a new backup of [entry] ([SaveImport]).
     * The live save is not touched; restore the new backup to use it.
     */
    fun importSave(entry: SaveEntry, source: File) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { SaveImport.import(source, entry, backups, File(internal, "ThorBro/import-tmp")) }
            }
            busy = false
            when (val r = result.getOrNull()) {
                is SaveImport.Result.Added -> notify(L10n.s(R.string.saves_import_added, source.name, entry.name), false)
                is SaveImport.Result.Rejected -> notify(r.why, true)
                null -> notify(result.exceptionOrNull()?.message ?: L10n.s(R.string.saves_import_failed), true)
            }
            refresh()
        }
    }

    fun restore(entry: SaveEntry, backup: Backup) {
        runBusy(L10n.s(if (entry.emulator.noun == SaveNoun.Card) R.string.saves_restored_card else R.string.saves_restored_save, entry.name)) { backups.restore(entry, backup) }
    }

    /** Moves the folder of [backup] into the Trash of its storage; it can be restored from there. */
    fun trashBackup(backup: Backup) {
        runBusy(L10n.s(R.string.saves_backup_trashed)) {
            val result = Trash(FileSystems::same).moveIn(backup.dir, Storages.list(context).map { it.root })
            when (result) {
                is Trash.Result.Refused -> throw IOException(result.reason)
                is Trash.Result.Failed -> throw IOException(result.reason)
                else -> Unit
            }
        }
    }

    private fun runBusy(success: String, work: () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            val error = withContext(Dispatchers.IO) { runCatching(work).exceptionOrNull() }
            busy = false
            if (error == null) notify(success, false) else notify(error.message ?: L10n.s(R.string.saves_failed), true)
            refresh()
        }
    }

    private companion object {
        /** ROM header names, kept for the whole process: each ROM's header is read once per app start. */
        val romHeaders = RomHeaderNames()
        /** A load newer than this is not repeated when the tab is shown again. */
        const val FRESH_MILLIS = 3_000L
    }
}

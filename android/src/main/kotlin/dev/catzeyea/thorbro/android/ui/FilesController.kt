package dev.catzeyea.thorbro.android.ui

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.util.Log
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.art.ThumbnailLoader
import dev.catzeyea.thorbro.android.device.FileSystems
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.CopyUndo
import dev.catzeyea.thorbro.android.files.FileEntry
import dev.catzeyea.thorbro.android.files.FileMover
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.FolderListing
import dev.catzeyea.thorbro.android.files.FolderPrefs
import dev.catzeyea.thorbro.android.files.FolderPrefsStore
import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.files.Marks
import dev.catzeyea.thorbro.android.files.MoveLog
import dev.catzeyea.thorbro.android.files.MoveOutcome
import dev.catzeyea.thorbro.android.files.Protection
import dev.catzeyea.thorbro.android.files.Renames
import dev.catzeyea.thorbro.android.files.ScanPlanner
import dev.catzeyea.thorbro.android.files.ScanResult
import dev.catzeyea.thorbro.android.files.ScanTargets
import dev.catzeyea.thorbro.android.files.ScanWarning
import dev.catzeyea.thorbro.android.files.scanSpaceWarnings
import dev.catzeyea.thorbro.android.files.SortKey
import dev.catzeyea.thorbro.android.files.SortOrder
import dev.catzeyea.thorbro.android.files.StorageRoot
import dev.catzeyea.thorbro.android.files.SwitchKind
import dev.catzeyea.thorbro.android.files.Transfer
import dev.catzeyea.thorbro.android.files.Trash
import dev.catzeyea.thorbro.android.files.TrashItem
import dev.catzeyea.thorbro.android.files.Undo
import dev.catzeyea.thorbro.android.files.Unpacker
import dev.catzeyea.thorbro.android.ui.navigation.FocusHold
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A storage or pinned folder in the left column of Files. */
data class Place(val label: String, val path: File, val detail: String, val isStorage: Boolean)

/** The actions menu (Select): [target] is the folder it works on, [fromPlace] = opened on the left bar. */
/**
 * The actions menu (Select). [target]: the folder for Scan / Pin (the focused or single marked
 * folder, else the open folder). [selection]: what Copy, Cut and Properties act on: the marked
 * entries, else the focused entry; empty from the left bar.
 */
data class ActionsMenu(val target: File, val fromPlace: Boolean, val selection: List<File> = emptyList())

/** Copy or Cut put these paths here; Paste uses them. Lives only while the app runs. */
data class Clipboard(val items: List<File>, val mode: Transfer.Mode)

/** Paste: checking, running, done, undo. */
sealed interface PasteState {
    data object Idle : PasteState
    data class Working(val mode: Transfer.Mode, val done: Int, val total: Int, val current: String, val bytes: Long, val bytesTotal: Long, val stopping: Boolean) : PasteState
    /** [moved]: top-level items a cut moved as a whole (old to new path), so Undo can move their pins back. */
    data class Done(
        val mode: Transfer.Mode,
        val ok: Int,
        val total: Int,
        val problems: List<String>,
        val stopped: Boolean,
        val log: MoveLog?,
        val moved: List<Pair<File, File>> = emptyList(),
    ) : PasteState
    data object Undoing : PasteState
    /** [toTrash]: an undone copy (the copies went to the Trash). */
    data class Undone(val restored: Int, val problems: List<String>, val toTrash: Boolean = false) : PasteState
}

/** Unpacking an archive from the actions menu (issue #110): running with progress, then the result. */
sealed interface ExtractState {
    data object Idle : ExtractState
    data class Working(val name: String, val bytes: Long, val bytesTotal: Long, val stopping: Boolean) : ExtractState
    data class Done(val title: String, val lines: List<String>) : ExtractState
}

/** Where focus is in the scan preview (for the hint bar). */
enum class PreviewFocus { Button, Row, Question }

/** Properties of the selection: [totals] is null while the folder sizes are still counted. */
data class Properties(val title: String, val location: String, val items: List<File>, val modified: Long?, val totals: Transfer.Totals?)

sealed interface ScanState {
    data object Idle : ScanState
    data class Scanning(val folder: File) : ScanState
    /**
     * [selected]: the files switched on (only these move). [otherStorage]: files whose target is on
     * another storage (they are copied, checked and then deleted).
     */
    data class Preview(
        val result: ScanResult,
        val selected: Set<File>,
        val otherStorage: Set<File>,
        /** "Delete archive after extract" ticked: an archive that was unpacked goes to the Trash (off at first). */
        val deleteArchives: Boolean = false,
        /** Target storages without enough room, or FAT32 with a file that is too big. Does not block. */
        val warnings: List<ScanWarning> = emptyList(),
    ) : ScanState {
        val selectedItems get() = result.toMove.filter { it.file in selected }
        val copies get() = selected.count { it in otherStorage && result.toMove.none { item -> item.file == it && item.extract } }
        /** The preview has archives that will be unpacked (the option is only shown then). */
        val hasExtract get() = selectedItems.any { it.extract }
    }
    data class Moving(val done: Int, val total: Int, val current: String, val copying: Boolean, val bytes: Long, val bytesTotal: Long, val stopping: Boolean) : ScanState
    data class Done(val moved: Int, val total: Int, val problems: List<String>, val stopped: Boolean, val log: MoveLog?) : ScanState
    data object Undoing : ScanState
    data class Undone(val restored: Int, val problems: List<String>) : ScanState
}

/**
 * A new scan may replace [state] (issue #175). Not while files are being moved or put back: that run
 * would go on unseen, write its progress over the new preview and allow a second run next to it.
 */
internal fun mayStartScan(state: ScanState): Boolean = state !is ScanState.Moving && state != ScanState.Undoing

/**
 * State of the Files tab: places, the open folder, pins and "Scan this folder" (preview, move,
 * undo). All file system work runs on Dispatchers.IO.
 */
class FilesController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val notify: (String, Boolean) -> Unit,
    /** The Update / DLC / Mods folders set in the Settings tab, read at the start of each scan. */
    private val scanTargets: () -> ScanTargets = { ScanTargets.NONE },
) {

    private val internal: File = Environment.getExternalStorageDirectory()
    private val download = File(internal, Environment.DIRECTORY_DOWNLOADS)
    private val prefsStore = FolderPrefsStore(File(context.filesDir, "folders.json"), download)
    val logDir = File(internal, "ThorBro/logs")

    var storages by mutableStateOf<List<StorageRoot>>(emptyList())
        private set
    var places by mutableStateOf<List<Place>>(emptyList())
        private set
    var prefs by mutableStateOf(FolderPrefs.defaults(download))
        private set
    var dir by mutableStateOf<File?>(null)
        private set
    /** The open folder as listed (unsorted, unfiltered). */
    var entries by mutableStateOf<List<FileEntry>>(emptyList())
        private set
    var sortOrder by mutableStateOf(SortOrder())
        private set
    /** Name filter of the open folder ("" = off). Cleared when another folder is opened. */
    var query by mutableStateOf("")
        private set
    /** The search field is shown. */
    var searchOpen by mutableStateOf(false)
        private set
    /** What the list shows: [entries] filtered by [query] and sorted. */
    val shown: List<FileEntry> by derivedStateOf { FolderListing.sort(FolderListing.filter(entries, query), sortOrder) }
    /** Bumped when a folder was opened and listed (not when counts arrive), so the list takes focus once. */
    var listToken by mutableIntStateOf(0)
        private set
    /** Items in the Trash on all storages. */
    var trashCount by mutableIntStateOf(0)
        private set
    /** The actions menu (Select), or null. */
    var actions by mutableStateOf<ActionsMenu?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var listError by mutableStateOf<String?>(null)
        private set
    /** Index of the row that gets focus when the list is shown (restored when going back up). */
    var focusIndex by mutableStateOf(0)
    /** Folder under the focus (a folder row or a place), for Select. Null = the open folder. */
    var focusedFolder: File? = null
    /** Marked entries of the open folder (X), by path. Cleared when another folder is opened. */
    var marked by mutableStateOf<Set<File>>(emptySet())
        private set
    /** The Properties panel, or null. */
    var properties by mutableStateOf<Properties?>(null)
        private set
    private var propertiesJob: Job? = null
    var scan by mutableStateOf<ScanState>(ScanState.Idle)
        private set

    private companion object {
        const val PROGRESS_STEP = 8L shl 20
        const val KEY_SCAN_INFO_HIDDEN = "scan_info_hidden"
        const val KEY_SORT_KEY = "sort_key"
        const val KEY_SORT_DESCENDING = "sort_descending"
        const val KEY_GRID = "view_grid"
        const val KEY_TILE_SIZE = "tile_size"
        const val KEY_TITLE_MODE = "grid_titles"
        const val TAG = "ThorBroFiles"
    }

    private val settings = context.getSharedPreferences("files", Context.MODE_PRIVATE)

    /** Grid instead of list (Start, or the List / Grid buttons). Remembered. */
    var grid by mutableStateOf(false)
        private set

    /** Thumbnails of image files (list and grid). */
    val thumbnails = ThumbnailLoader(context.cacheDir)

    init {
        val savedKey = settings.getString(KEY_SORT_KEY, null)
        sortOrder = SortOrder(
            key = SortKey.entries.firstOrNull { it.name == savedKey } ?: SortKey.Name,
            descending = settings.getBoolean(KEY_SORT_DESCENDING, false),
        )
        grid = settings.getBoolean(KEY_GRID, false)
    }

    /** Size of the grid tiles (Settings tab, Appearance). Remembered. */
    var tileSize by mutableStateOf(TileSize.byName(settings.getString(KEY_TILE_SIZE, null)))
        private set

    fun updateTileSize(value: TileSize) {
        tileSize = value
        settings.edit().putString(KEY_TILE_SIZE, value.name).apply()
    }

    /** When the grid tiles show their names (Settings tab). Remembered. Default: always, as before. */
    var gridTitles by mutableStateOf(GridTitles.byName(settings.getString(KEY_TITLE_MODE, null)))
        private set

    fun updateGridTitles(value: GridTitles) {
        gridTitles = value
        settings.edit().putString(KEY_TITLE_MODE, value.name).apply()
    }

    fun showGrid(on: Boolean) {
        if (grid == on) return
        grid = on
        settings.edit().putBoolean(KEY_GRID, on).apply()
    }

    /** "Don't show this again" on the Scan info card (remembered). */
    var scanInfoHidden by mutableStateOf(settings.getBoolean(KEY_SCAN_INFO_HIDDEN, false))
        private set

    fun rememberScanInfoHidden(hidden: Boolean) {
        scanInfoHidden = hidden
        settings.edit().putBoolean(KEY_SCAN_INFO_HIDDEN, hidden).apply()
    }

    private val focusMemory = mutableMapOf<String, Int>()
    private val focusHold = FocusHold()

    /** A row of the list or grid got focus. False if it is ignored ([FocusHold]: a new list is placing focus). */
    fun entryFocused(index: Int): Boolean {
        if (!focusHold.accept(index)) return false
        focusIndex = index
        return true
    }

    /** The list or grid has placed focus after a new listing, or the user moved it: focus events count again. */
    fun focusPlaced() = focusHold.release()
    private val stop = AtomicBoolean(false)
    private var started = false
    private var countJob: Job? = null

    fun start() {
        if (started) return
        started = true
        scope.launch(Dispatchers.IO) { thumbnails.trimDisk() }
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { prefsStore.load() }
            prefs = loaded
            refreshPlaces()
            // Not if a folder was asked for meanwhile ([openForCleanUp]).
            if (dir == null) open(File(loaded.defaultScan).takeIf { it.isDirectory } ?: download)
        }
    }

    /**
     * "Clean up" on the Start tab: the top of the full storage ([sdCard]: the first SD card, as the
     * Start gauge reads it, else internal storage), largest files first. The sort order is not
     * saved: after a restart the user's own one is back.
     */
    fun openForCleanUp(sdCard: Boolean) {
        val found = Storages.list(context)
        val root = found.firstOrNull { it.removable == sdCard }?.root ?: return
        // The Files tab may not have been opened yet: the storages are needed for the path and B.
        storages = found
        sortOrder = SortOrder(SortKey.Size, descending = true)
        clearSearch()
        // From the top, not the row that had focus here last time.
        focusMemory.remove(root.path)
        if (dir == root) focusIndex = 0
        open(root)
        // After open(): [start] then keeps this folder.
        start()
    }

    fun refreshPlaces() {
        scope.launch {
            val found = withContext(Dispatchers.IO) { Storages.list(context) }
            storages = found
            places = withContext(Dispatchers.IO) { buildPlaces(found, prefs) }
            refreshTrashCount()
        }
    }

    private fun buildPlaces(found: List<StorageRoot>, prefs: FolderPrefs): List<Place> {
        val storagePlaces = found.map { root ->
            val free = runCatching { StatFs(root.root.path).availableBytes }.getOrNull()
            Place(root.label, root.root, free?.let { L10n.s(R.string.files_gb_free, FileNames.human(it)) } ?: "", isStorage = true)
        }
        val pins = prefs.pins.map(::File).map { path ->
            Place(pinLabel(path, found), path, if (path.path == prefs.defaultScan) L10n.s(R.string.files_default_scan_short) else "", isStorage = false)
        }
        return storagePlaces + pins
    }

    /** "Download", "ROMs / switch": the path below its storage, at most the last two parts. */
    fun pinLabel(path: File, found: List<StorageRoot> = storages): String {
        val root = Storages.rootOf(path, found)?.root ?: return path.name
        val parts = path.relativeTo(root).path.split('/').filter { it.isNotEmpty() }
        return if (parts.isEmpty()) path.name else parts.takeLast(2).joinToString(" / ")
    }

    /** "Internal storage / Download". */
    fun breadcrumb(path: File): String {
        val root = Storages.rootOf(path, storages) ?: return path.path
        val parts = path.relativeTo(root.root).path.split('/').filter { it.isNotEmpty() }
        return (listOf(root.label) + parts).joinToString(" / ")
    }

    /** Opens [folder]. [focusName]: the entry that gets focus (the folder we came from). */
    fun open(folder: File, focusName: String? = null) {
        if (trashOpen) closeTrash()
        dir?.let { focusMemory[it.path] = focusIndex }
        val sameFolder = dir == folder
        dir = folder
        loading = true
        if (!sameFolder) {
            query = ""
            searchOpen = false
            marked = emptySet()
        }
        countJob?.cancel()
        scope.launch {
            val listed = withContext(Dispatchers.IO) { FolderListing.read(folder) }
            if (dir != folder) return@launch
            loading = false
            if (listed == null) {
                entries = emptyList()
                listError = L10n.s(R.string.files_cant_open)
            } else {
                entries = listed
                listError = null
            }
            marked = Marks.prune(marked, entries)
            val list = shown
            val byName = focusName?.let { name -> list.indexOfFirst { it.name == name } }?.takeIf { it >= 0 }
            focusIndex = (byName ?: focusMemory[folder.path] ?: 0).coerceIn(0, (list.size - 1).coerceAtLeast(0))
            focusHold.hold(focusIndex)
            listToken++
            if (listed != null && listed.any { it.isDir }) countChildren(folder, listed)
        }
    }

    /** Second pass: item counts of the sub folders, applied in one update (one recomposition). */
    private fun countChildren(folder: File, listed: List<FileEntry>) {
        countJob = scope.launch {
            val counted = withContext(Dispatchers.IO) {
                listed.map { e ->
                    ensureActive()
                    if (e.isDir) e.copy(childCount = FolderListing.countChildren(e.file)) else e
                }
            }
            if (dir == folder && entries === listed) entries = counted
        }
    }

    /** The next sort order: by name, date or size (folders stay first). Remembered. */
    fun cycleSort() {
        sortOrder = sortOrder.next()
        settings.edit()
            .putString(KEY_SORT_KEY, sortOrder.key.name)
            .putBoolean(KEY_SORT_DESCENDING, sortOrder.descending)
            .apply()
        focusIndex = 0
    }

    fun openSearch() {
        searchOpen = true
    }

    /** Hides the search field; the filter stays until [clearSearch] or another folder. */
    fun closeSearch() {
        searchOpen = false
    }

    fun updateQuery(text: String) {
        query = text
        focusIndex = 0
    }

    fun clearSearch() {
        query = ""
        searchOpen = false
        focusIndex = 0
    }

    // --- Actions menu (Select) ---------------------------------------------------------------------

    /**
     * Opens the actions menu. [focused]: the entry under the focus in the list or grid (null on the
     * toolbar). From the left bar it is for the focused place only.
     */
    fun openActions(fromPlace: Boolean, focused: File? = null) {
        val open = dir
        if (fromPlace) {
            actions = ActionsMenu(focusedFolder ?: open ?: return, fromPlace = true)
            return
        }
        open ?: return
        val selection = if (marked.isNotEmpty()) entries.filter { it.file in marked }.map { it.file } else listOfNotNull(focused)
        val single = entries.singleOrNull { it.file in marked }
        val target = if (marked.isNotEmpty()) single?.takeIf { it.isDir }?.file ?: open else focusedFolder ?: open
        actions = ActionsMenu(target, fromPlace = false, selection = selection)
    }

    // --- Clipboard, Paste, New folder ----------------------------------------------------------------

    var clipboard by mutableStateOf<Clipboard?>(null)
        private set
    var paste by mutableStateOf<PasteState>(PasteState.Idle)
        private set
    private val pasteStop = AtomicBoolean(false)
    /** Unpack panel: progress while [Unpacker] runs, then the result. */
    var extract by mutableStateOf<ExtractState>(ExtractState.Idle)
        private set
    /** "Extract to …" was chosen: the archive waits until the user opens the target folder and picks "Extract here". */
    var extractSource by mutableStateOf<File?>(null)
        private set
    private val extractStop = AtomicBoolean(false)

    /** A paste runs (from the room check on), so a second one can't start. */
    private var pasting = false
    /** The New folder panel is open. */
    var newFolderOpen by mutableStateOf(false)
        private set

    val roots: List<File> get() = storages.map { it.root }

    /** A menu or panel is over the list: it keeps the focus (a re-read list must not take it). */
    val overlayOpen: Boolean get() = actions != null || properties != null || paste != PasteState.Idle || extract != ExtractState.Idle || newFolderOpen || renaming != null ||
        trashMenu != null || emptyConfirm != null || trashConfirm != null || protectionAsk != null

    /** A touch tap on an entry: while something is marked it marks or unmarks, else it opens ([open]). */
    fun tapEntry(e: FileEntry, open: () -> Unit) {
        if (marked.isNotEmpty()) toggleMark(e.file) else open()
    }

    /** Copy: [items] go to the clipboard; the marks are cleared. */
    fun copy(items: List<File>) {
        if (items.isEmpty()) return
        clipboard = Clipboard(items, Transfer.Mode.Copy)
        marked = emptySet()
        notify(clipboardNotice(L10n.s(R.string.clip_copied), items), false)
    }

    /** A warning about a special place (see [Protection.warnings]) waiting for the user's yes: [go] runs on it. */
    class ProtectionAsk(val title: String, val lines: List<String>, val goLabel: String, val go: () -> Unit)

    var protectionAsk by mutableStateOf<ProtectionAsk?>(null)
        private set

    fun cancelProtectionAsk() {
        protectionAsk = null
    }

    /** The user confirmed the warning. */
    fun confirmProtectionAsk() {
        val ask = protectionAsk ?: return
        protectionAsk = null
        ask.go()
    }

    /** Cut: like Copy, but Paste moves. Refused as a whole if one item is protected. */
    fun cut(items: List<File>) {
        if (items.isEmpty()) return
        items.firstNotNullOfOrNull { item -> Protection.cutRefusal(item, roots)?.let { "${item.name}: $it" } }?.let {
            notify(L10n.s(R.string.files_cant_cut, it), true)
            return
        }
        clipboard = Clipboard(items, Transfer.Mode.Cut)
        marked = emptySet()
        notify(clipboardNotice(L10n.s(R.string.clip_cut), items), false)
    }

    private fun clipboardNotice(verb: String, items: List<File>): String {
        val what = items.singleOrNull()?.name ?: L10n.p(R.plurals.items_count, items.size, items.size)
        return L10n.s(R.string.clip_notice, verb, what)
    }

    /** Pastes the clipboard into [targetDir]: checks room first, never overwrites, logs every step. */
    fun pasteInto(targetDir: File, confirmed: Boolean = false) {
        val clip = clipboard ?: return
        if (pasting || paste is PasteState.Undoing) return
        Protection.pasteRefusal(targetDir, roots)?.let {
            notify("$it.", true)
            return
        }
        Protection.pasteSourcesRefusal(clip.items, clip.mode, roots)?.let {
            notify(L10n.s(R.string.files_cant_paste, it), true)
            return
        }
        if (!confirmed) {
            val warnings = Protection.warnings(if (clip.mode == Transfer.Mode.Cut) clip.items else emptyList(), targetDir, roots)
            if (warnings.isNotEmpty()) {
                protectionAsk = ProtectionAsk(L10n.s(R.string.files_paste_into_q, targetDir.name), warnings, L10n.s(R.string.files_paste_anyway)) { pasteInto(targetDir, confirmed = true) }
                return
            }
        }
        pasting = true
        pasteStop.set(false)
        val mode = clip.mode
        scope.launch {
            val sources = clip.items
            val (refusal, bytes) = withContext(Dispatchers.IO) {
                val present = sources.filter { it.exists() }
                val bytes = Transfer.bytesToWrite(present, targetDir, mode, FileSystems::same)
                val free = runCatching { StatFs(existingParent(targetDir).path).availableBytes }.getOrDefault(0L)
                val fat32 = FileSystems.isFat32(targetDir, FileSystems.readMounts())
                Transfer.preflight(bytes, free, Transfer.largestFile(present), fat32) to bytes
            }
            if (refusal != null) {
                pasting = false
                paste = PasteState.Idle
                notify(L10n.s(R.string.files_cant_paste_refusal, refusal), true)
                return@launch
            }
            paste = PasteState.Working(mode, 0, sources.size, "", 0, bytes, false)
            val now = System.currentTimeMillis()
            val log = MoveLog.create(logDir, now)
            var logStarted = false
            var ok = 0
            var stopped = false
            val problems = mutableListOf<String>()
            val left = mutableListOf<File>()
            val moved = mutableListOf<Pair<File, File>>()
            var lastShown = 0L
            val transfer = Transfer(
                sameFs = FileSystems::same,
                cancelled = pasteStop::get,
                record = { entry ->
                    if (!logStarted) {
                        log.begin(sources.first().parentFile ?: targetDir, now, if (mode == Transfer.Mode.Copy) "copy" else "move", targetDir)
                        logStarted = true
                    }
                    log.moved(entry)
                },
                progress = { bytes ->
                    if (bytes - lastShown >= PROGRESS_STEP) {
                        lastShown = bytes
                        scope.launch { (paste as? PasteState.Working)?.let { paste = it.copy(bytes = bytes, stopping = pasteStop.get()) } }
                    }
                },
                current = { file -> scope.launch { (paste as? PasteState.Working)?.let { paste = it.copy(current = file.name) } } },
            )
            for ((index, source) in sources.withIndex()) {
                if (pasteStop.get()) {
                    stopped = true
                    left += sources.drop(index)
                    break
                }
                (paste as? PasteState.Working)?.let { paste = it.copy(done = index, current = source.name, stopping = pasteStop.get()) }
                val result = withContext(Dispatchers.IO) {
                    // Anything unexpected (e.g. a SecurityException) stops the batch like a failure.
                    runCatching { transfer.run(source, targetDir, mode) }.getOrElse { Transfer.Result.Failed(source, it.message ?: it.javaClass.simpleName) }
                }
                when (result) {
                    is Transfer.Result.Done -> {
                        ok++
                        if (mode == Transfer.Mode.Cut) moved += result.from to result.to
                    }
                    is Transfer.Result.Skipped -> {
                        problems += "${source.name}: ${result.reason}"
                        left += source
                    }
                    is Transfer.Result.Failed -> {
                        problems += "${result.file.name}: ${result.reason}"
                        left += sources.drop(index)
                        break
                    }
                    is Transfer.Result.Cancelled -> {
                        stopped = true
                        left += sources.drop(index)
                        break
                    }
                }
            }
            problems += transfer.problems
            // A cut clipboard keeps only what is still at its old place; a copy clipboard stays.
            if (mode == Transfer.Mode.Cut) clipboard = left.filter { it.exists() }.takeIf { it.isNotEmpty() }?.let { Clipboard(it, mode) }
            paste = PasteState.Done(mode, ok, sources.size, problems, stopped, log.takeIf { logStarted }, moved)
            movePins(moved)
            pasting = false
            refresh()
            refreshPlaces()
        }
    }

    private fun existingParent(file: File): File {
        var f: File? = file
        while (f != null && !f.exists()) f = f.parentFile
        return f ?: file
    }

    /** B while pasting: stops now; a file being copied is rolled back. */
    fun stopPaste() {
        pasteStop.set(true)
        (paste as? PasteState.Working)?.let { paste = it.copy(stopping = true) }
    }

    /**
     * Undo of a finished paste. A cut: everything goes back, nothing is overwritten. A copy: the
     * copies the log proves this batch created go to the Trash (nothing is deleted).
     */
    fun undoPaste() {
        val done = paste as? PasteState.Done ?: return
        if (done.mode == Transfer.Mode.Copy) return undoCopy(done)
        val log = done.log?.takeIf { it.isUndoable } ?: return
        paste = PasteState.Undoing
        pasteStop.set(false)
        scope.launch {
            val (result, back) = withContext(Dispatchers.IO) {
                // Listed now: the card may have been taken out or put back since the last listing.
                val roots = Storages.list(context).map { it.root }
                val result = Undo.run(log, FileMover(cancelled = pasteStop::get, sameStorage = FileSystems::same), roots = roots)
                // Pins go back only for items that really are at their old place again.
                result to done.moved.filter { (from, to) -> from.exists() && !to.exists() }.map { (from, to) -> to to from }
            }
            if (result.storageMissing) {
                paste = done
                notify(L10n.s(R.string.undo_insert_sd), true)
                return@launch
            }
            movePins(back)
            paste = PasteState.Undone(result.restored, result.problems)
            refresh()
            refreshPlaces()
        }
    }

    private fun undoCopy(done: PasteState.Done) {
        val log = done.log?.takeIf { it.isCopyUndoable } ?: return
        paste = PasteState.Undoing
        scope.launch {
            val results = withContext(Dispatchers.IO) {
                val roots = Storages.list(context).map { it.root }
                CopyUndo.run(log, roots) { trash.moveIn(it, roots, createdByBatch = true) }
            }
            if (results == null) {
                paste = done
                notify(L10n.s(R.string.undo_insert_sd), true)
                return@launch
            }
            paste = PasteState.Undone(results.count { it is Trash.Result.Trashed }, results.mapNotNull { trashProblem(it) }, toTrash = true)
            refresh()
            refreshPlaces()
        }
    }

    /** Archives the actions menu can unpack (zip and 7z, see [Unpacker]). */
    fun isArchive(file: File): Boolean = file.isFile && Unpacker.supports(FileNames.extOf(file.name))

    /** "Extract to …": remembers [archive]; the target is the folder the user opens next. */
    fun pickExtractSource(archive: File) {
        extractSource = archive
        notify(L10n.s(R.string.extract_pick_target, archive.name), false)
    }

    fun cancelExtractSource() {
        extractSource = null
    }

    /**
     * Unpacks [archive] into [targetDir] ([Unpacker]: nothing is overwritten, free space is checked
     * first, a stopped or failed run removes what it wrote). Progress and the result show in a panel.
     */
    fun extractInto(archive: File, targetDir: File) {
        if (extract is ExtractState.Working || pasting || paste is PasteState.Undoing) return
        Protection.pasteRefusal(targetDir, roots)?.let {
            notify("$it.", true)
            return
        }
        extractSource = null
        extractStop.set(false)
        extract = ExtractState.Working(archive.name, 0, 0, false)
        scope.launch {
            val total = withContext(Dispatchers.IO) { Unpacker.list(archive)?.filter { !it.isDir }?.sumOf { it.size } ?: 0L }
            (extract as? ExtractState.Working)?.let { extract = it.copy(bytesTotal = total) }
            var lastShown = 0L
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    Unpacker.extract(archive, targetDir, cancelled = extractStop::get, progress = { bytes ->
                        if (bytes - lastShown >= PROGRESS_STEP) {
                            lastShown = bytes
                            scope.launch { (extract as? ExtractState.Working)?.let { extract = it.copy(bytes = bytes, stopping = extractStop.get()) } }
                        }
                    })
                }.getOrElse { Unpacker.Result.Failed(it.message ?: it.javaClass.simpleName) }
            }
            extract = when (result) {
                is Unpacker.Result.Done -> ExtractState.Done(
                    L10n.s(R.string.extract_done, result.files, FileNames.human(result.bytes)),
                    listOf(L10n.s(R.string.extract_into, result.created.name)),
                )
                is Unpacker.Result.NoSpace -> ExtractState.Done(
                    L10n.s(R.string.extract_failed, archive.name),
                    listOf(L10n.s(R.string.scan_no_space, archive.name, FileNames.human(result.needed), FileNames.human(result.free)), L10n.s(R.string.extract_nothing_left)),
                )
                is Unpacker.Result.Failed -> ExtractState.Done(L10n.s(R.string.extract_failed, archive.name), listOf(result.reason, L10n.s(R.string.extract_nothing_left)))
                Unpacker.Result.Cancelled -> ExtractState.Done(L10n.s(R.string.extract_stopped), listOf(L10n.s(R.string.extract_nothing_left)))
            }
            refresh()
            refreshPlaces()
        }
    }

    /** B while unpacking: stops; what was written is removed. */
    fun stopExtract() {
        extractStop.set(true)
        (extract as? ExtractState.Working)?.let { extract = it.copy(stopping = true) }
    }

    fun closeExtract() {
        if (extract is ExtractState.Working) return
        extract = ExtractState.Idle
    }

    fun closePaste() {
        if (paste is PasteState.Working || paste is PasteState.Undoing) return
        paste = PasteState.Idle
    }

    fun openNewFolder() {
        val open = dir ?: return
        Protection.pasteRefusal(open, roots)?.let {
            notify("$it.", true)
            return
        }
        newFolderOpen = true
    }

    fun closeNewFolder() {
        newFolderOpen = false
    }

    /** Creates folder [name] in the open folder (FAT-safe name, a counter if taken) and focuses it. */
    fun createFolder(name: String) {
        val open = dir ?: return
        newFolderOpen = false
        val wanted = FileNames.safeName(name.trim().ifEmpty { L10n.s(R.string.files_new_folder) })
        scope.launch {
            val created = withContext(Dispatchers.IO) {
                runCatching {
                    val folder = File(open, FileNames.keepBoth(wanted, isDir = true) { File(open, it).exists() })
                    java.nio.file.Files.createDirectory(folder.toPath())
                    folder
                }
            }
            created.onSuccess { open(open, focusName = it.name) }
                .onFailure { notify(L10n.s(R.string.files_cant_create, it.message), true) }
        }
    }

    // --- Rename, Move to Trash ----------------------------------------------------------------------

    private val trash = Trash(FileSystems::same, log = { _, message -> trashLog(message) })

    /** The entry the Rename panel is open for, or null. */
    var renaming by mutableStateOf<File?>(null)
        private set

    /** Trash cleanups (a json without its item, leftover tmp files) go to logcat and `ThorBro/logs/trash.log`. */
    private fun trashLog(message: String) {
        Log.i(TAG, message)
        runCatching {
            logDir.mkdirs()
            File(logDir, "trash.log").appendText("${java.time.Instant.now()} $message\n")
        }
    }

    /** Recounts the Trash of every mounted storage (cleans up on the way, see [Trash.list]). */
    private suspend fun refreshTrashCount() {
        val roots = storages.map { it.root }
        trashCount = withContext(Dispatchers.IO) { trash.list(roots).size }
    }

    fun openRename(file: File) {
        Protection.renameRefusal(file, roots)?.let {
            notify(L10n.s(R.string.files_cant_rename_dot, file.name, it), true)
            return
        }
        val warnings = Protection.warnings(listOf(file), null, roots)
        if (warnings.isEmpty()) {
            renaming = file
        } else {
            protectionAsk = ProtectionAsk(L10n.s(R.string.files_rename_q, file.name), warnings, L10n.s(R.string.files_rename_anyway)) { renaming = file }
        }
    }

    fun closeRename() {
        renaming = null
    }

    /** Renames [file] to the FAT-safe form of [typed]. Refused if the name is taken; never overwrites. */
    fun rename(file: File, typed: String) {
        val check = Renames.check(typed)
        if (check is Renames.Check.Invalid) {
            notify("${check.reason}.", true)
            return
        }
        val name = (check as Renames.Check.Ok).name
        renaming = null
        if (name == file.name) return
        val parent = file.parentFile ?: return
        val roots = roots
        scope.launch {
            val result: Result<File> = withContext(Dispatchers.IO) {
                val refusal = Protection.renameRefusal(file, roots)
                when {
                    refusal != null -> Result.failure(IOException(refusal))
                    !file.exists() -> Result.failure(IOException(L10n.s(R.string.files_no_longer_there, file.name)))
                    Renames.clashes(file.name, name) { File(parent, it).exists() } -> Result.failure(IOException(L10n.s(R.string.files_name_exists, name)))
                    else -> try {
                        Result.success(FileMover(sameStorage = { _, _ -> true }).rename(file, name))
                    } catch (e: java.nio.file.FileAlreadyExistsException) {
                        Result.failure(IOException(L10n.s(R.string.files_name_exists, name)))
                    } catch (e: IOException) {
                        Result.failure(e)
                    }
                }
            }
            result.onSuccess { renamed ->
                movePins(listOf(file to renamed))
                if (dir == parent) open(parent, focusName = renamed.name)
                notify(L10n.s(R.string.files_renamed_to, renamed.name), false)
            }.onFailure { notify(L10n.s(R.string.files_cant_rename_msg, it.message), true) }
        }
    }

    /** Move to Trash, step 1: the confirm panel (Cancel has the focus), or null. */
    var trashConfirm by mutableStateOf<List<File>?>(null)
        private set

    /** Asks before [items] go to the Trash. Refused at once (no panel) if one item is protected. */
    fun askTrash(items: List<File>) {
        if (items.isEmpty()) return
        items.firstNotNullOfOrNull { item -> Protection.trashRefusal(item, roots)?.let { "${item.name}: $it" } }?.let {
            notify(L10n.s(R.string.files_cant_trash_dot, it), true)
            return
        }
        trashConfirm = items
    }

    fun cancelTrash() {
        trashConfirm = null
    }

    /** Move to Trash, step 2: exactly the items the panel showed. */
    fun confirmTrash() {
        val items = trashConfirm ?: return
        trashConfirm = null
        moveToTrash(items)
    }

    /** Moves [items] to the Trash of their storage. Refused as a whole if one item is protected. */
    fun moveToTrash(items: List<File>) {
        if (items.isEmpty()) return
        items.firstNotNullOfOrNull { item -> Protection.trashRefusal(item, roots)?.let { "${item.name}: $it" } }?.let {
            notify(L10n.s(R.string.files_cant_trash_dot, it), true)
            return
        }
        val roots = roots
        scope.launch {
            val results = withContext(Dispatchers.IO) { items.map { trash.moveIn(it, roots) } }
            val ok = results.count { it is Trash.Result.Trashed }
            val problems = results.mapNotNull { trashProblem(it) }
            marked = emptySet()
            val what = if (items.size == 1) items.single().name else L10n.s(R.string.files_ok_of_n_items, ok, items.size)
            val pinNote = unpinTrashed(items.zip(results).filter { it.second is Trash.Result.Trashed }.map { it.first })
            if (problems.isEmpty()) notify(L10n.s(R.string.files_moved_to_trash, what) + pinNote, false)
            else notify(L10n.s(R.string.files_moved_to_trash, what) + pinNote + " " + problems.first() + (if (problems.size > 1) L10n.s(R.string.plus_n_more, problems.size - 1) else "") + ".", true)
            refresh()
            refreshTrashCount()
        }
    }

    // --- Trash view, Restore, Empty -----------------------------------------------------------------

    /** The Trash view is shown in place of the open folder. */
    var trashOpen by mutableStateOf(false)
        private set
    /** Items of every mounted storage (null while loading). */
    var trashItems by mutableStateOf<List<TrashItem>?>(null)
        private set
    /** Row of the Trash view that gets focus. */
    var trashFocus by mutableStateOf(0)
    /** The menu (A or Select) of one Trash item. */
    var trashMenu by mutableStateOf<TrashItem?>(null)
        private set
    /** Empty trash asks first: exactly these items get deleted. */
    var emptyConfirm by mutableStateOf<List<TrashItem>?>(null)
        private set
    /** Restore could not use the saved place: the item waits for "Restore here" in a folder. */
    var restoreWaiting by mutableStateOf<TrashItem?>(null)
        private set
    private var trashBusy = false

    fun openTrash() {
        trashOpen = true
        trashFocus = 0
        reloadTrash()
    }

    fun closeTrash() {
        trashOpen = false
        trashMenu = null
        emptyConfirm = null
        trashItems = null
    }

    private fun reloadTrash() {
        val roots = roots
        scope.launch {
            val items = withContext(Dispatchers.IO) { trash.list(roots) }
            trashCount = items.size
            if (!trashOpen) return@launch
            trashItems = items
            trashFocus = trashFocus.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        }
    }

    fun openTrashMenu(item: TrashItem) {
        trashMenu = item
    }

    fun closeTrashMenu() {
        trashMenu = null
    }

    /** Puts [item] back where it came from; if that place can't be used, the item waits for a folder. */
    fun restore(item: TrashItem) {
        trashMenu = null
        if (trashBusy) return
        trashBusy = true
        val roots = roots
        scope.launch {
            val result = withContext(Dispatchers.IO) { trash.restore(item, roots) }
            trashBusy = false
            val name = item.info?.name ?: item.file.name
            when (result) {
                is Trash.Result.Restored -> notify(L10n.s(R.string.trash_restored_to, result.to.name, result.to.parentFile?.let(::breadcrumb) ?: ""), false)
                is Trash.Result.NeedsLocation -> {
                    restoreWaiting = item
                    closeTrash()
                    notify(L10n.s(R.string.trash_cant_put_back, name, result.reason), true)
                }
                else -> notify(trashProblem(result) ?: L10n.s(R.string.trash_cant_restore_name, name), true)
            }
            reloadTrash()
            if (!trashOpen) refresh()
        }
    }

    /** "Restore here": the waiting item goes into [folder] (same storage only). */
    fun restoreInto(folder: File) {
        val item = restoreWaiting ?: return
        if (trashBusy) return
        trashBusy = true
        val roots = roots
        scope.launch {
            val result = withContext(Dispatchers.IO) { trash.restoreTo(item, folder, roots) }
            trashBusy = false
            when (result) {
                is Trash.Result.Restored -> {
                    restoreWaiting = null
                    open(folder, focusName = result.to.name)
                    notify(L10n.s(R.string.trash_restored, result.to.name), false)
                }
                else -> notify(trashProblem(result) ?: L10n.s(R.string.trash_cant_restore_here), true)
            }
            refreshTrashCount()
        }
    }

    fun cancelRestore() {
        restoreWaiting = null
    }

    /** Empty trash, step 1: lists again and asks; only the listed items will be deleted. */
    fun askEmpty() {
        trashMenu = null
        val roots = roots
        scope.launch {
            val items = withContext(Dispatchers.IO) { trash.list(roots) }
            trashItems = items.takeIf { trashOpen } ?: trashItems
            trashCount = items.size
            if (items.isEmpty()) notify(L10n.s(R.string.trash_is_empty), false) else emptyConfirm = items
        }
    }

    fun cancelEmpty() {
        emptyConfirm = null
    }

    /** Empty trash, step 2: deletes exactly the confirmed items (see [Trash.empty]). */
    fun confirmEmpty() {
        val items = emptyConfirm ?: return
        emptyConfirm = null
        if (trashBusy) return
        trashBusy = true
        val roots = roots
        scope.launch {
            val result = withContext(Dispatchers.IO) { trash.empty(items, roots) }
            trashBusy = false
            if (result.problems.isEmpty()) notify(L10n.p(R.plurals.trash_deleted_for_good, result.deleted, result.deleted), false)
            else notify(L10n.s(R.string.trash_deleted_of, result.deleted, items.size) + " " + result.problems.first() + (if (result.problems.size > 1) L10n.s(R.string.plus_n_more, result.problems.size - 1) else "") + ".", true)
            reloadTrash()
            refreshPlaces()
        }
    }

    /** Storage label of a Trash item ("Internal storage", "SD card"). */
    fun storageLabel(item: TrashItem): String = storages.firstOrNull { it.root == item.storageRoot }?.label ?: item.storageRoot.path

    /** "Internal storage / Download" for the folder an item came from, or null if unknown. */
    fun originText(item: TrashItem): String? = item.info?.origin?.let { File(it).parentFile }?.let(::breadcrumb)

    private fun trashProblem(result: Trash.Result): String? = when (result) {
        is Trash.Result.Refused -> "${result.file.name}: ${result.reason}"
        is Trash.Result.Failed -> "${result.file.name}: ${result.reason}"
        is Trash.Result.NeedsLocation -> "${result.item.file.name}: ${result.reason}"
        else -> null
    }

    // --- Marks (X) ----------------------------------------------------------------------------------

    /** X: marks or unmarks [file] (an entry of the open folder). */
    fun toggleMark(file: File) {
        if (entries.any { it.file == file }) marked = Marks.toggle(marked, file)
    }

    fun markAll() {
        marked = Marks.all(marked, shown)
    }

    fun markNone() {
        marked = emptySet()
    }

    // --- Properties ---------------------------------------------------------------------------------

    /** Shows the Properties of [items]; folder sizes are counted in the background. */
    fun showProperties(items: List<File>) {
        if (items.isEmpty()) return
        propertiesJob?.cancel()
        val single = items.singleOrNull()
        val title = single?.name ?: L10n.p(R.plurals.items_count, items.size, items.size)
        val location = items.first().parentFile?.let(::breadcrumb) ?: ""
        val modified = single?.lastModified()
        properties = Properties(title, location, items, modified, totals = null)
        propertiesJob = scope.launch {
            val totals = withContext(Dispatchers.IO) {
                var bytes = 0L
                var files = 0
                var folders = 0
                for (item in items) {
                    val t = Transfer.sizeOf(item) { !isActive }
                    bytes += t.bytes
                    files += t.files
                    // What is inside: a marked folder itself is not counted.
                    folders += t.folders
                }
                Transfer.Totals(bytes, files, folders)
            }
            if (properties?.items == items) properties = properties?.copy(totals = totals)
        }
    }

    fun closeProperties() {
        propertiesJob?.cancel()
        properties = null
    }

    fun closeActions() {
        actions = null
    }

    fun refresh() = dir?.let { open(it, shown.getOrNull(focusIndex)?.name) }

    /**
     * Re-reads the open folder when the user comes back to the Files tab or to the app (issue #106):
     * a finished download or a copy via adb shows up without leaving the folder. Quiet: no loading
     * state, and the list is only replaced when names, sizes or dates actually differ, so focus,
     * marks and scroll position stay put. A folder that is gone is left ([leaveIfGone]).
     */
    fun refreshIfChanged() {
        val folder = dir ?: return
        if (trashOpen || loading) return
        scope.launch {
            val listed = withContext(Dispatchers.IO) { FolderListing.read(folder) }
            if (listed == null) {
                leaveIfGone(folder)
                return@launch
            }
            if (dir != folder || trashOpen) return@launch
            val same = listed.size == entries.size && listed.zip(entries).all { (a, b) ->
                a.file == b.file && a.isDir == b.isDir && a.size == b.size && a.modified == b.modified
            }
            if (same) return@launch
            val focusName = shown.getOrNull(focusIndex)?.name
            entries = listed
            listError = null
            marked = Marks.prune(marked, entries)
            val list = shown
            val byName = focusName?.let { name -> list.indexOfFirst { it.name == name } }?.takeIf { it >= 0 }
            focusIndex = (byName ?: focusIndex).coerceIn(0, (list.size - 1).coerceAtLeast(0))
            focusHold.hold(focusIndex)
            listToken++
            if (listed.any { it.isDir }) countChildren(folder, listed)
        }
    }

    /**
     * [folder] can't be read. If it no longer exists (SD card taken out, deleted elsewhere, issue
     * #217), opens what is left of its path and says so. A folder that is still there stays open.
     */
    private suspend fun leaveIfGone(folder: File) {
        val (found, target) = withContext(Dispatchers.IO) {
            if (folder.isDirectory) return@withContext null
            val found = Storages.list(context)
            found to FolderListing.fallbackFolder(folder, found.map { it.root }, internal)
        } ?: return
        if (dir != folder || trashOpen) return
        // Before the storages are replaced: the name still says "SD card / …".
        val gone = breadcrumb(folder)
        storages = found
        marked = emptySet()
        focusedFolder = null
        open(target)
        refreshPlaces()
        notify(L10n.s(R.string.files_folder_gone, gone), true)
    }

    /** B: one folder up. False at a storage root (nothing above it here). */
    fun up(): Boolean {
        val current = dir ?: return false
        if (!canGoUp) return false
        open(current.parentFile ?: return false, focusName = current.name)
        return true
    }

    /** The open folder has a parent on its storage (false at a storage root). */
    val canGoUp: Boolean
        get() {
            val current = dir ?: return false
            if (storages.any { it.root == current }) return false
            val parent = current.parentFile ?: return false
            return Storages.rootOf(parent, storages) != null
        }

    fun togglePin(path: File) = updatePrefs(prefs.togglePin(path.path))

    fun setDefaultScan(path: File) = updatePrefs(prefs.withDefaultScan(path.path))

    /** Pins (and the default scan folder) follow renamed or moved items: old path to new path. */
    private fun movePins(moves: List<Pair<File, File>>) {
        val next = moves.fold(prefs) { p, (from, to) -> p.moved(from.path, to.path) }
        if (next != prefs) updatePrefs(next)
    }

    /**
     * Pins at or below [trashed] items are removed (Restore does not pin them again). Returns a
     * sentence for the notice ("" if nothing changed), e.g. that the default scan folder is Download again.
     */
    private fun unpinTrashed(trashed: List<File>): String {
        val before = prefs
        val next = trashed.fold(before) { p, item -> p.removedUnder(item.path, download.path) }
        if (next == before) return ""
        updatePrefs(next)
        val unpinned = before.pins.count { old -> next.pins.none { it.equals(old, ignoreCase = true) } }
        val parts = buildList {
            if (unpinned > 0) add(L10n.p(R.plurals.files_unpinned_folders, unpinned, unpinned))
            if (next.defaultScan != before.defaultScan) add(L10n.s(R.string.files_default_scan_reset))
        }
        return " " + parts.joinToString(", ").replaceFirstChar { it.uppercase() } + "."
    }

    private fun updatePrefs(next: FolderPrefs) {
        prefs = next
        scope.launch {
            withContext(Dispatchers.IO) { prefsStore.save(next) }
            places = withContext(Dispatchers.IO) { buildPlaces(storages, next) }
        }
    }

    // --- Scan ----------------------------------------------------------------------------------------

    /**
     * Scans [folder] (the folder the actions menu was opened for, or the one of the "new downloads"
     * notification). Does nothing while a move or undo runs, so the scan screen keeps showing it.
     */
    fun startScan(folder: File) {
        if (!mayStartScan(scan)) return
        scan = ScanState.Scanning(folder)
        // A new preview starts on its first button; the hint bar must not keep the last scan's focus.
        previewFocus = PreviewFocus.Button
        scope.launch {
            val preview = withContext(Dispatchers.IO) {
                val found = Storages.list(context)
                val library = Libraries.find(found).firstOrNull()
                val result = ScanPlanner.plan(folder, library, found.map { it.root }, scanTargets(), FileSystems::same)
                val otherStorage = result.toMove.filter { !it.extract && !FileSystems.same(it.file, it.target!!) }.map { it.file }.toSet()
                val preview = ScanState.Preview(result, result.defaultSelection, otherStorage)
                preview.copy(warnings = spaceWarnings(preview, found.map { it.root }))
            }
            if (scan is ScanState.Scanning) scan = preview
        }
    }

    fun confirmMove() {
        val preview = scan as? ScanState.Preview ?: return
        val items = preview.selectedItems
        if (items.isEmpty()) return
        stop.set(false)
        scope.launch {
            val mover = FileMover(cancelled = stop::get, sameStorage = FileSystems::same)
            val now = System.currentTimeMillis()
            val log = MoveLog.create(logDir, now)
            val problems = mutableListOf<String>()
            var moved = 0
            // Steps that are in the log: only those can be undone.
            var recorded = 0
            var logStarted = false
            var stopped = false
            // A step threw (e.g. internal storage full, so the log can't be written): the batch ends.
            var broken = false
            fun reason(error: Throwable) = error.message ?: error.javaClass.simpleName
            for ((index, item) in items.withIndex()) {
                if (broken) break
                if (stop.get()) {
                    stopped = true
                    break
                }
                val target = item.target ?: continue
                if (!logStarted) {
                    // Without a log there is no undo, so nothing is moved.
                    val begun = withContext(Dispatchers.IO) { runCatching { log.begin(preview.result.folder, now) } }
                    val error = begun.exceptionOrNull()
                    if (error != null) {
                        problems += L10n.s(R.string.scan_log_not_started, reason(error))
                        break
                    }
                    logStarted = true
                }
                if (item.extract) {
                    // An archive is unpacked into the target; the archive stays unless "delete archive" is ticked.
                    scan = ScanState.Moving(index, items.size, L10n.s(R.string.scan_unpacking, item.file.name), false, 0, item.size, stop.get())
                    val result = withContext(Dispatchers.IO) {
                        runCatching { Unpacker.extract(item.file, target, cancelled = stop::get) }
                    }.getOrElse {
                        problems += L10n.s(R.string.scan_step_failed, item.file.name, reason(it))
                        broken = true
                        null
                    } ?: continue
                    when (result) {
                        is Unpacker.Result.Done -> {
                            moved++
                            val logged = withContext(Dispatchers.IO) {
                                runCatching { log.moved(MoveLog.Entry(item.file, result.created, result.bytes, copied = false, kind = MoveLog.Kind.Extract)) }
                            }
                            val error = logged.exceptionOrNull()
                            if (error != null) {
                                problems += L10n.s(R.string.scan_unpacked_not_logged, item.file.name, reason(error))
                                broken = true
                                continue
                            }
                            recorded++
                            if (preview.deleteArchives) {
                                val trashed = withContext(Dispatchers.IO) { runCatching { trash.moveIn(item.file, roots) } }
                                val gone = trashed.getOrElse {
                                    problems += L10n.s(R.string.scan_unpacked_archive_stuck, item.file.name, reason(it))
                                    broken = true
                                    null
                                } ?: continue
                                if (gone is Trash.Result.Trashed) {
                                    withContext(Dispatchers.IO) {
                                        runCatching { log.moved(MoveLog.Entry(item.file, gone.item.file, gone.item.file.length(), copied = false, kind = MoveLog.Kind.TrashedArchive)) }
                                    }.onFailure {
                                        problems += L10n.s(R.string.scan_archive_not_logged, item.file.name, reason(it))
                                        broken = true
                                    }
                                }
                                trashProblem(gone)?.let { problems += L10n.s(R.string.scan_unpacked_archive_stuck, item.file.name, it) }
                            }
                        }
                        is Unpacker.Result.NoSpace -> problems += L10n.s(R.string.scan_no_space, item.file.name, FileNames.human(result.needed), FileNames.human(result.free))
                        is Unpacker.Result.Failed -> problems += "${item.file.name}: ${result.reason}"
                        Unpacker.Result.Cancelled -> stopped = true
                    }
                    continue
                }
                val copying = withContext(Dispatchers.IO) { !FileSystems.same(item.file, target) }
                scan = ScanState.Moving(index, items.size, item.file.name, copying, 0, item.size, stop.get())
                var reported = 0L
                val outcome = withContext(Dispatchers.IO) {
                    runCatching {
                        // A whole sub folder (issue #33): its size is the sum of its files, so only its time is checked.
                        val expectedSize = item.size.takeIf { !item.file.isDirectory }
                        mover.move(item.file, target, expectedSize, item.modified) { bytes ->
                            // Progress for copies, at most every PROGRESS_STEP bytes.
                            if (copying && bytes - reported >= PROGRESS_STEP) {
                                reported = bytes
                                scope.launch { (scan as? ScanState.Moving)?.let { scan = it.copy(bytes = bytes, stopping = stop.get()) } }
                            }
                        }
                    }
                }.getOrElse {
                    problems += L10n.s(R.string.scan_step_failed, item.file.name, reason(it))
                    broken = true
                    null
                } ?: continue
                when (outcome) {
                    is MoveOutcome.Moved -> {
                        moved++
                        withContext(Dispatchers.IO) {
                            runCatching { log.moved(MoveLog.Entry(outcome.from, outcome.to, item.size, outcome.copied)) }
                        }.onSuccess { recorded++ }.onFailure {
                            problems += L10n.s(R.string.scan_moved_not_logged, item.file.name, reason(it))
                            broken = true
                        }
                    }
                    is MoveOutcome.Skipped -> problems += "${item.file.name}: ${outcome.reason}"
                    is MoveOutcome.Failed -> problems += "${item.file.name}: ${outcome.reason}"
                    is MoveOutcome.Copied -> problems += L10n.s(R.string.scan_copied_not_removed, item.file.name)
                    is MoveOutcome.Cancelled -> stopped = true
                }
            }
            scan = ScanState.Done(moved, items.size, problems, stopped, log.takeIf { recorded > 0 })
            refresh()
            refreshPlaces()
        }
    }

    /** Switches "Delete archive after extract" on or off (the archives go to the Trash, never straight to nothing). */
    fun toggleDeleteArchives() {
        val preview = scan as? ScanState.Preview ?: return
        scan = preview.copy(deleteArchives = !preview.deleteArchives)
    }

    /** Switches one file of the preview on or off. */
    fun toggle(file: File) {
        val preview = scan as? ScanState.Preview ?: return
        if (preview.result.toMove.none { it.file == file }) return
        scan = preview.copy(selected = if (file in preview.selected) preview.selected - file else preview.selected + file)
        refreshWarnings()
    }

    /** Reads the file system: call on Dispatchers.IO. */
    private fun spaceWarnings(preview: ScanState.Preview, roots: List<File>): List<ScanWarning> {
        val mounts = FileSystems.readMounts()
        return scanSpaceWarnings(
            preview.selectedItems,
            preview.otherStorage,
            storageOf = { target -> roots.firstOrNull { FileNames.isInside(it, target) } ?: target },
            freeSpace = { runCatching { StatFs(existingParent(it).path).availableBytes }.getOrDefault(0L) },
            isFat32 = { FileSystems.isFat32(it, mounts) },
        )
    }

    /** Checks the room on the target storages again after the selection or the targets changed. */
    private fun refreshWarnings() {
        val preview = scan as? ScanState.Preview ?: return
        val roots = roots
        scope.launch {
            val warnings = withContext(Dispatchers.IO) { spaceWarnings(preview, roots) }
            val current = scan as? ScanState.Preview ?: return@launch
            // A later change runs its own check; an older result must not replace it.
            if (current.result === preview.result && current.selected == preview.selected && current.otherStorage == preview.otherStorage) {
                scan = current.copy(warnings = warnings)
            }
        }
    }

    /** Where focus is in the scan preview: a button, a file row (A switches it) or a question. For the hint bar. */
    var previewFocus by mutableStateOf(PreviewFocus.Button)

    /**
     * Answers the question [key] of the preview (a Switch game without title ID): game, update or
     * DLC, or null for "Don't know". Answered files are switched on, "Don't know" switches them off.
     * Nothing moves before Move is confirmed.
     */
    fun answer(key: String, kind: SwitchKind?) {
        val preview = scan as? ScanState.Preview ?: return
        val result = ScanPlanner.answer(preview.result, key, kind)
        val group = result.items.filter { it.askGroup == key }
        val switchedOn = group.filter { it.target != null }.map { it.file }.toSet()
        scan = preview.copy(result = result, selected = preview.selected - group.map { it.file }.toSet() + switchedOn)
        // Which targets are on another storage (shown in the Move panel); the check reads the file system.
        scope.launch {
            val otherStorage = withContext(Dispatchers.IO) {
                result.toMove.filter { !it.extract && !FileSystems.same(it.file, it.target!!) }.map { it.file }.toSet()
            }
            val current = scan as? ScanState.Preview ?: return@launch
            if (current.result === result) {
                scan = current.copy(otherStorage = otherStorage)
                refreshWarnings()
            }
        }
    }

    /** Focus is in the options bar of the Files tab (B goes back to the list). For the hint bar. */
    var optionsFocused by mutableStateOf(false)

    /** B while moving: stops now; a file being copied is rolled back (its source stays). */
    fun stopMove() {
        stop.set(true)
        (scan as? ScanState.Moving)?.let { scan = it.copy(stopping = true) }
    }

    fun undo() {
        val done = scan as? ScanState.Done ?: return
        val log = done.log ?: return
        scan = ScanState.Undoing
        scope.launch {
            val attempt = withContext(Dispatchers.IO) {
                runCatching {
                    val roots = Storages.list(context).map { it.root }
                    Undo.run(log, FileMover(sameStorage = FileSystems::same), roots = roots, trashExtracted = { trash.moveIn(it, roots, createdByBatch = true) is Trash.Result.Trashed })
                }
            }
            val result = attempt.getOrElse {
                // Back to the result with Undo still there, so it can be tried again.
                scan = done.copy(problems = done.problems + L10n.s(R.string.scan_undo_incomplete, it.message ?: it.javaClass.simpleName))
                refresh()
                refreshPlaces()
                return@launch
            }
            if (result.storageMissing) {
                scan = done
                notify(L10n.s(R.string.undo_insert_sd), true)
                return@launch
            }
            scan = ScanState.Undone(result.restored, result.problems)
            refresh()
            refreshPlaces()
        }
    }

    fun closeScan() {
        scan = ScanState.Idle
    }

}

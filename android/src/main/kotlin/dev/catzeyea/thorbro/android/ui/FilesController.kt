package dev.catzeyea.thorbro.android.ui

import android.content.Context
import android.os.Environment
import android.os.StatFs
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.art.ThumbnailLoader
import dev.catzeyea.thorbro.android.device.FileSystems
import dev.catzeyea.thorbro.android.device.Storages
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
import dev.catzeyea.thorbro.android.files.ScanPlanner
import dev.catzeyea.thorbro.android.files.ScanResult
import dev.catzeyea.thorbro.android.files.SortOrder
import dev.catzeyea.thorbro.android.files.StorageRoot
import dev.catzeyea.thorbro.android.files.Transfer
import dev.catzeyea.thorbro.android.files.Undo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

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
    data class Done(val mode: Transfer.Mode, val ok: Int, val total: Int, val problems: List<String>, val stopped: Boolean, val log: MoveLog?) : PasteState
    data object Undoing : PasteState
    data class Undone(val restored: Int, val problems: List<String>) : PasteState
}

/** Properties of the selection: [totals] is null while the folder sizes are still counted. */
data class Properties(val title: String, val location: String, val items: List<File>, val modified: Long?, val totals: Transfer.Totals?)

sealed interface ScanState {
    data object Idle : ScanState
    data class Scanning(val folder: File) : ScanState
    /**
     * [selected]: the files switched on (only these move). [otherStorage]: files whose target is on
     * another storage (they are copied, checked and then deleted).
     */
    data class Preview(val result: ScanResult, val selected: Set<File>, val otherStorage: Set<File>) : ScanState {
        val selectedItems get() = result.toMove.filter { it.file in selected }
        val copies get() = selected.count { it in otherStorage }
    }
    data class Moving(val done: Int, val total: Int, val current: String, val copying: Boolean, val bytes: Long, val bytesTotal: Long, val stopping: Boolean) : ScanState
    data class Done(val moved: Int, val total: Int, val problems: List<String>, val stopped: Boolean, val log: MoveLog?) : ScanState
    data object Undoing : ScanState
    data class Undone(val restored: Int, val problems: List<String>) : ScanState
}

/**
 * State of the Files tab: places, the open folder, pins and "Scan this folder" (preview, move,
 * undo). All file system work runs on Dispatchers.IO.
 */
class FilesController(private val context: Context, private val scope: CoroutineScope, private val notify: (String, Boolean) -> Unit) {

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
        const val KEY_SORT_DESCENDING = "sort_descending"
        const val KEY_GRID = "view_grid"
        /** Per-storage Trash folder (filled from a later step on; only counted here). */
        const val TRASH_FILES = "ThorBro/trash/files"
    }

    private val settings = context.getSharedPreferences("files", Context.MODE_PRIVATE)

    /** Grid instead of list (Start, or the List / Grid buttons). Remembered. */
    var grid by mutableStateOf(false)
        private set

    /** Thumbnails of image files (list and grid). */
    val thumbnails = ThumbnailLoader(context.cacheDir)

    init {
        sortOrder = SortOrder(descending = settings.getBoolean(KEY_SORT_DESCENDING, false))
        grid = settings.getBoolean(KEY_GRID, false)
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
            open(File(loaded.defaultScan).takeIf { it.isDirectory } ?: download)
        }
    }

    fun refreshPlaces() {
        scope.launch {
            val found = withContext(Dispatchers.IO) { Storages.list(context) }
            storages = found
            places = withContext(Dispatchers.IO) { buildPlaces(found, prefs) }
            trashCount = withContext(Dispatchers.IO) { found.sumOf { File(it.root, TRASH_FILES).list()?.size ?: 0 } }
        }
    }

    private fun buildPlaces(found: List<StorageRoot>, prefs: FolderPrefs): List<Place> {
        val storagePlaces = found.map { root ->
            val free = runCatching { StatFs(root.root.path).availableBytes }.getOrNull()
            Place(root.label, root.root, free?.let { "${FileNames.human(it)} free" } ?: "", isStorage = true)
        }
        val pins = prefs.pins.map(::File).map { path ->
            Place(pinLabel(path, found), path, if (path.path == prefs.defaultScan) "default scan" else "", isStorage = false)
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
                listError = "This folder can't be opened."
            } else {
                entries = listed
                listError = null
            }
            marked = Marks.prune(marked, entries)
            val list = shown
            val byName = focusName?.let { name -> list.indexOfFirst { it.name == name } }?.takeIf { it >= 0 }
            focusIndex = (byName ?: focusMemory[folder.path] ?: 0).coerceIn(0, (list.size - 1).coerceAtLeast(0))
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

    /** Name order, A to Z or Z to A (folders stay first). Remembered. */
    fun toggleSortDirection() {
        sortOrder = sortOrder.copy(descending = !sortOrder.descending)
        settings.edit().putBoolean(KEY_SORT_DESCENDING, sortOrder.descending).apply()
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
    /** A paste runs (from the room check on), so a second one can't start. */
    private var pasting = false
    /** The New folder panel is open. */
    var newFolderOpen by mutableStateOf(false)
        private set

    private val roots: List<File> get() = storages.map { it.root }

    /** A menu or panel is over the list: it keeps the focus (a re-read list must not take it). */
    val overlayOpen: Boolean get() = actions != null || properties != null || paste != PasteState.Idle || newFolderOpen

    /** Copy: [items] go to the clipboard; the marks are cleared. */
    fun copy(items: List<File>) {
        if (items.isEmpty()) return
        clipboard = Clipboard(items, Transfer.Mode.Copy)
        marked = emptySet()
        notify(clipboardNotice("Copy", items), false)
    }

    /** Cut: like Copy, but Paste moves. Refused as a whole if one item is protected. */
    fun cut(items: List<File>) {
        if (items.isEmpty()) return
        items.firstNotNullOfOrNull { item -> Protection.cutRefusal(item, roots)?.let { "${item.name}: $it" } }?.let {
            notify("Can't cut. $it.", true)
            return
        }
        clipboard = Clipboard(items, Transfer.Mode.Cut)
        marked = emptySet()
        notify(clipboardNotice("Cut", items), false)
    }

    private fun clipboardNotice(verb: String, items: List<File>): String {
        val what = items.singleOrNull()?.name ?: "${items.size} items"
        return "$verb: $what. Open the target folder, then Select › Paste."
    }

    /** Pastes the clipboard into [targetDir]: checks room first, never overwrites, logs every step. */
    fun pasteInto(targetDir: File) {
        val clip = clipboard ?: return
        if (pasting || paste is PasteState.Undoing) return
        Protection.pasteRefusal(targetDir, roots)?.let {
            notify("$it.", true)
            return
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
                notify("Can't paste. $refusal.", true)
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
                    is Transfer.Result.Done -> ok++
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
            paste = PasteState.Done(mode, ok, sources.size, problems, stopped, log.takeIf { logStarted })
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

    /** Undo of a finished cut-paste: everything goes back, nothing is overwritten. Copies are not undone. */
    fun undoPaste() {
        val done = paste as? PasteState.Done ?: return
        val log = done.log?.takeIf { it.isUndoable } ?: return
        paste = PasteState.Undoing
        pasteStop.set(false)
        scope.launch {
            val result = withContext(Dispatchers.IO) { Undo.run(log, FileMover(cancelled = pasteStop::get, sameStorage = FileSystems::same)) }
            paste = PasteState.Undone(result.restored, result.problems)
            refresh()
            refreshPlaces()
        }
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
        val wanted = FileNames.safeName(name.trim().ifEmpty { "New folder" })
        scope.launch {
            val created = withContext(Dispatchers.IO) {
                runCatching {
                    val folder = File(open, FileNames.keepBoth(wanted, isDir = true) { File(open, it).exists() })
                    java.nio.file.Files.createDirectory(folder.toPath())
                    folder
                }
            }
            created.onSuccess { open(open, focusName = it.name) }
                .onFailure { notify("Could not create the folder: ${it.message}", true) }
        }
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
        val title = single?.name ?: "${items.size} items"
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

    /** B: one folder up. False at a storage root (nothing above it here). */
    fun up(): Boolean {
        val current = dir ?: return false
        if (storages.any { it.root == current }) return false
        val parent = current.parentFile ?: return false
        if (Storages.rootOf(parent, storages) == null) return false
        open(parent, focusName = current.name)
        return true
    }

    fun togglePin(path: File) = updatePrefs(prefs.togglePin(path.path))

    fun setDefaultScan(path: File) = updatePrefs(prefs.withDefaultScan(path.path))

    private fun updatePrefs(next: FolderPrefs) {
        prefs = next
        scope.launch {
            withContext(Dispatchers.IO) { prefsStore.save(next) }
            places = withContext(Dispatchers.IO) { buildPlaces(storages, next) }
        }
    }

    // --- Scan ----------------------------------------------------------------------------------------

    /** Scans [folder] (the folder the actions menu was opened for). */
    fun startScan(folder: File) {
        scan = ScanState.Scanning(folder)
        scope.launch {
            val preview = withContext(Dispatchers.IO) {
                val found = Storages.list(context)
                val library = Libraries.find(found).firstOrNull()
                val result = ScanPlanner.plan(folder, library)
                val otherStorage = result.toMove.filter { !FileSystems.same(it.file, it.target!!) }.map { it.file }.toSet()
                ScanState.Preview(result, result.defaultSelection, otherStorage)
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
            var logStarted = false
            var stopped = false
            for ((index, item) in items.withIndex()) {
                if (stop.get()) {
                    stopped = true
                    break
                }
                val target = item.target ?: continue
                val copying = withContext(Dispatchers.IO) { !FileSystems.same(item.file, target) }
                scan = ScanState.Moving(index, items.size, item.file.name, copying, 0, item.size, stop.get())
                var reported = 0L
                val outcome = withContext(Dispatchers.IO) {
                    if (!logStarted) {
                        log.begin(preview.result.folder, now)
                        logStarted = true
                    }
                    mover.move(item.file, target, item.size, item.modified) { bytes ->
                        // Progress for copies, at most every PROGRESS_STEP bytes.
                        if (copying && bytes - reported >= PROGRESS_STEP) {
                            reported = bytes
                            scope.launch { (scan as? ScanState.Moving)?.let { scan = it.copy(bytes = bytes, stopping = stop.get()) } }
                        }
                    }.also { result ->
                        if (result is MoveOutcome.Moved) log.moved(MoveLog.Entry(result.from, result.to, item.size, result.copied))
                    }
                }
                when (outcome) {
                    is MoveOutcome.Moved -> moved++
                    is MoveOutcome.Skipped -> problems += "${item.file.name}: ${outcome.reason}"
                    is MoveOutcome.Failed -> problems += "${item.file.name}: ${outcome.reason}"
                    is MoveOutcome.Copied -> problems += "${item.file.name}: copied, but the original could not be removed"
                    is MoveOutcome.Cancelled -> stopped = true
                }
            }
            scan = ScanState.Done(moved, items.size, problems, stopped, log.takeIf { moved > 0 })
            refresh()
            refreshPlaces()
        }
    }

    /** Switches one file of the preview on or off. */
    fun toggle(file: File) {
        val preview = scan as? ScanState.Preview ?: return
        if (preview.result.toMove.none { it.file == file }) return
        scan = preview.copy(selected = if (file in preview.selected) preview.selected - file else preview.selected + file)
    }

    /** Focus is on a file row of the preview (A switches it), not on the Move button. For the hint bar. */
    var previewFocusOnRow by mutableStateOf(false)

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
            val result = withContext(Dispatchers.IO) {
                Undo.run(log, FileMover(sameStorage = FileSystems::same))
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

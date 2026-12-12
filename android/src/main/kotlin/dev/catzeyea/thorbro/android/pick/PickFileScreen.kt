package dev.catzeyea.thorbro.android.pick

import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.FileEntry
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.FolderListing
import dev.catzeyea.thorbro.android.files.GameLibrary
import dev.catzeyea.thorbro.android.files.KnownSystems
import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.files.SortOrder
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.Hint
import dev.catzeyea.thorbro.android.ui.components.HintBar
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.LocalPendingFocus
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.PendingFocus
import dev.catzeyea.thorbro.android.ui.navigation.focusEntry
import dev.catzeyea.thorbro.android.ui.navigation.tryFocus
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The picker's only screen. It starts in the folder [PickTarget.start] chose; A opens a folder or
 * picks a file (with several files allowed: marks it, X hands over the marked ones), B goes one
 * folder up and cancels on the places page, Select jumps to the places page. It only reads folder
 * listings: nothing is created, moved, copied or deleted.
 */
@Composable
fun PickFileScreen(
    request: PickRequest,
    remembered: File?,
    download: File,
    onPick: (List<File>) -> Unit,
    onCancel: () -> Unit,
    /** The folder chosen by the popups (Settings); null = guess as before ([PickTarget.start]). */
    startFolder: File? = null,
    /** Shown instead of the usual "why it opened here" line when [startFolder] is set. */
    startNote: String? = null,
) {
    val context = LocalContext.current
    val storages = remember { Storages.list(context) }
    val systemName = request.system?.let { KnownSystems.byId(it)?.full ?: it }

    var libraries by remember { mutableStateOf<List<GameLibrary>>(emptyList()) }
    var ready by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf(PickTarget.Reason.Places) }
    /** The open folder; null = the places page. */
    var dir by remember { mutableStateOf<File?>(null) }
    /** When going up, focus goes to the folder we came from. */
    var cameFrom by remember { mutableStateOf<File?>(null) }
    var entries by remember { mutableStateOf<List<FileEntry>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var marked by remember { mutableStateOf<Set<File>>(emptySet()) }

    val entry = remember { FocusRequester() }
    val pending = remember { PendingFocus() }

    // Libraries and the start folder: once, off the main thread (reads every ROMs folder).
    LaunchedEffect(Unit) {
        val (libs, start) = withContext(Dispatchers.IO) {
            val libs = Libraries.find(storages)
            libs to if (startFolder != null) PickTarget.Start(startFolder, PickTarget.Reason.LastPick) else PickTarget.start(remembered, request.system, libs, download)
        }
        libraries = libs
        reason = start.reason
        dir = start.folder
        ready = true
    }

    val places = remember(libraries, ready) {
        if (ready) PickTarget.places(request.system, libraries, download, storages) else emptyList()
    }

    // The open folder's entries, filtered by what the app accepts.
    LaunchedEffect(dir, ready) {
        if (!ready) return@LaunchedEffect
        val open = dir
        if (open == null) {
            entries = null
            loaded = true
            return@LaunchedEffect
        }
        loaded = false
        val mimes = MimeTypeMap.getSingleton()
        entries = withContext(Dispatchers.IO) {
            FolderListing.read(open)
                ?.filter { it.isDir || MimeFilter.accepts(it.name, request.mimeTypes) { ext -> mimes.getMimeTypeFromExtension(ext) } }
                ?.let { FolderListing.sort(it, SortOrder()) }
        }
        loaded = true
    }

    // Focus into the new listing once it is there; a row of the lazy list takes it when placed.
    LaunchedEffect(dir, loaded) {
        if (loaded) {
            withFrameNanos { }
            pending.armed = !entry.tryFocus()
        }
    }

    fun open(folder: File) {
        cameFrom = null
        dir = folder
    }

    /** One folder up; false on the places page (the caller cancels then). */
    fun up(): Boolean {
        val current = dir ?: return false
        cameFrom = current
        dir = PickTarget.parentOf(current, storages)
        return true
    }

    fun showPlaces() {
        cameFrom = dir
        dir = null
    }

    fun activate(item: FileEntry) {
        when {
            item.isDir -> open(item.file)
            request.multiple -> marked = if (item.file in marked) marked - item.file else marked + item.file
            else -> onPick(listOf(item.file))
        }
    }

    OnControllerKeys { button ->
        when (button) {
            ControllerButton.B -> up()
            ControllerButton.Select -> {
                showPlaces()
                true
            }
            ControllerButton.X -> {
                if (request.multiple && marked.isNotEmpty()) onPick(marked.toList())
                true
            }
            else -> false
        }
    }
    // The system back gesture works like B.
    BackHandler { if (!up()) onCancel() }

    val current = dir
    val list = entries.orEmpty()
    val focusIndex = if (current == null) {
        places.indexOfFirst { it.folder.absoluteFile == cameFrom?.absoluteFile }.coerceAtLeast(0)
    } else {
        list.indexOfFirst { it.file.absoluteFile == cameFrom?.absoluteFile }.coerceAtLeast(0)
    }
    val rowCount = if (current == null) places.size else list.size

    CompositionLocalProvider(LocalPendingFocus provides pending) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 28.du, vertical = 18.du),
            verticalArrangement = Arrangement.spacedBy(18.du),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
                    .padding(horizontal = 28.du, vertical = 20.du),
                verticalArrangement = Arrangement.spacedBy(10.du),
            ) {
                Text(L10n.s(R.string.pick_label), style = ThorType.label())
                Text(
                    if (request.callerLabel != null) L10n.s(R.string.pick_for, request.callerLabel) else L10n.s(R.string.pick_title),
                    style = ThorType.cardTitle(),
                )
                if (ready) {
                    Text(
                        startNote ?: PickTarget.reasonText(reason, systemName, request.callerLabel),
                        style = ThorType.style(15, color = ThorColors.Body, lineHeight = 1.45f),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.du)) {
                    Text(
                        current?.path ?: L10n.s(R.string.pick_places),
                        style = ThorType.style(15, FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (request.multiple) {
                        ThorButton(
                            if (marked.isEmpty()) L10n.s(R.string.pick_marked) else L10n.s(R.string.pick_n_marked, marked.size),
                            { if (marked.isNotEmpty()) onPick(marked.toList()) },
                            kind = ButtonKind.Small,
                            badge = "X",
                        )
                    }
                    if (current != null) {
                        ThorButton(
                            L10n.s(R.string.pick_places),
                            ::showPlaces,
                            // Nothing to focus in an empty folder: the button takes focus instead.
                            if (loaded && rowCount == 0) Modifier.focusRequester(entry) else Modifier,
                            kind = ButtonKind.Small,
                        )
                    }
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow)
                    .padding(horizontal = 18.du, vertical = 18.du),
            ) {
                when {
                    !ready || !loaded -> Text(L10n.s(R.string.sb_reading), style = ThorType.body(), modifier = Modifier.padding(10.du))
                    current != null && entries == null -> Text(L10n.s(R.string.cf_cant_read), style = ThorType.body(), modifier = Modifier.padding(10.du))
                    rowCount == 0 -> Text(
                        if (current == null) L10n.s(R.string.pick_no_places) else L10n.s(R.string.pick_nothing_here),
                        style = ThorType.body(),
                        modifier = Modifier.padding(10.du),
                    )
                }
                if (ready && loaded && rowCount > 0) {
                    // A new list state per folder, already scrolled to the row that gets focus.
                    val listState = remember(current, entries) { LazyListState(firstVisibleItemIndex = focusIndex) }
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth(),
                        state = listState,
                        contentPadding = PaddingValues(ThorDimens.ScrollBleed),
                        verticalArrangement = Arrangement.spacedBy(4.du),
                    ) {
                        if (current == null) {
                            itemsIndexed(places, key = { _, place -> place.folder.path }) { index, place ->
                                ListRow(
                                    place.label,
                                    onActivate = { open(place.folder) },
                                    subtitle = place.subtitle,
                                    titleSize = 18,
                                    modifier = if (index == focusIndex) Modifier.focusEntry(entry) else Modifier,
                                )
                            }
                        } else {
                            itemsIndexed(list, key = { _, item -> item.file.path }) { index, item ->
                                val isMarked = item.file in marked
                                ListRow(
                                    if (isMarked) "✓ ${item.name}" else item.name,
                                    onActivate = { activate(item) },
                                    trailing = trailingText(item),
                                    selected = isMarked,
                                    titleSize = 18,
                                    modifier = if (index == focusIndex) Modifier.focusEntry(entry) else Modifier,
                                )
                            }
                        }
                    }
                }
            }

            HintBar(
                buildList {
                    add(Hint(listOf("A"), if (request.multiple) L10n.s(R.string.pick_open_mark) else L10n.s(R.string.pick_open_pick)))
                    if (request.multiple) add(Hint(listOf("X"), L10n.s(R.string.pick_marked)))
                    add(Hint(listOf("B"), if (current == null) L10n.s(R.string.hint_cancel) else L10n.s(R.string.hint_up)))
                    if (current != null) add(Hint(listOf("Select"), L10n.s(R.string.pick_places)))
                },
                notice = null,
            )
        }
    }
}

/** "▸" for folders, "NSP  2.8 GB" for files. */
private fun trailingText(item: FileEntry): String =
    if (item.isDir) "▸" else "${FolderListing.typeChip(item.name).label}  ${FileNames.human(item.size)}"

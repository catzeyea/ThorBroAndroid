package dev.catzeyea.thorbro.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.art.ThumbnailLoader
import dev.catzeyea.thorbro.android.art.Thumbs
import dev.catzeyea.thorbro.android.files.FileEntry
import dev.catzeyea.thorbro.android.files.FileKind
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.FolderListing
import dev.catzeyea.thorbro.android.files.SortKey
import dev.catzeyea.thorbro.android.files.SortOrder
import dev.catzeyea.thorbro.android.files.Marks
import dev.catzeyea.thorbro.android.files.Protection
import dev.catzeyea.thorbro.android.files.Renames
import dev.catzeyea.thorbro.android.files.Transfer
import dev.catzeyea.thorbro.android.files.TrashItem
import dev.catzeyea.thorbro.android.ui.components.EnterFrom
import dev.catzeyea.thorbro.android.ui.components.LocalScreenTransition
import dev.catzeyea.thorbro.android.ui.components.OptionButton
import dev.catzeyea.thorbro.android.ui.components.OptionItem
import dev.catzeyea.thorbro.android.ui.components.controllerClickable
import dev.catzeyea.thorbro.android.ui.components.entrance
import dev.catzeyea.thorbro.android.ui.components.focusRing
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.components.rememberScreenTransition
import dev.catzeyea.thorbro.android.ui.components.screenTransition
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.GridNavigation
import dev.catzeyea.thorbro.android.ui.navigation.ListNavigation
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.navigation.focusEntry
import dev.catzeyea.thorbro.android.ui.navigation.tryFocus
import dev.catzeyea.thorbro.android.ui.theme.Corners
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

// The Files tab as a file manager (boards AndroidFM1-5): a narrow left bar (storages, pinned
// folders, Trash), the open folder as a wide list, the options bar on the right (Up, Name, List,
// Grid, Search, Actions) and the actions menu behind Select.
// Scan, pins and the default scan folder work as before; they moved into the actions menu.

/** "Scan this folder" in the actions menu: first the info card, unless it was turned off. */
fun openScan(folder: File, files: FilesController, actions: AppActions) {
    if (files.scanInfoHidden) {
        files.startScan(folder)
        actions.onOpenSubScreen(SubScreen.Scan)
    } else {
        actions.onOpenSubScreen(SubScreen.ScanInfo(folder.path))
    }
}

/**
 * How focus comes back into the list, grid or Trash list: D-pad Right from the left bar, Left or B
 * from the options bar. The view on screen sets [enter]; it focuses the remembered item if it is
 * visible, else a visible one, and returns false if there is none (empty folder).
 */
private class ListEntry {
    var enter: (() -> Boolean)? = null
}

/** How focus goes into the options bar (D-pad Right from the list or grid): the button focused there last. */
private class OptionsEntry {
    var enter: (() -> Boolean)? = null
}

/** Where focus is in the Files tab, for Select (actions of what?), B and for giving focus back. */
private enum class FocusArea { List, Places, Trash, Options }

/** Row height of the list. */
private const val ROW_HEIGHT = 42

/** Room above the first and below the last row (it used to hold the outer focus ring; kept so rows don't move). */
private val ListEdge = 8.dp

/** Width of the options bar, from the board (Files tab, options bar). Its buttons: [OptionButton]. */
private const val OPTIONS_WIDTH = 146
/**
 * Size and date are one text (fewer text layouts per row, see FolderListing.metaText). In the
 * monospace font a character is 0.6 em, so the date column is exactly [DATE_COLUMN] wide.
 */
private const val META_FONT = 14
private const val DATE_COLUMN = (FolderListing.META_GAP + FolderListing.DATE_CHARS) * 0.6f * META_FONT
private const val SIZE_COLUMN = 110f
/** Thumbnails fade in this long (only with Animations on in Setup). */
private const val FADE_MILLIS = 150

/** The actions menu pops in this long, from this far below (only with Animations on in Setup). */
private const val MENU_POP_MILLIS = 120
private const val MENU_POP_DP = 8
private val SmallShape = Corners(12, 10, 13, 11)

/** Fill of a type chip, per kind (board colours; image, video and audio are not in the boards). */
private fun chipColor(kind: FileKind): Color = when (kind) {
    FileKind.Game -> ThorColors.Sage
    FileKind.Archive -> ThorColors.Orange
    FileKind.App -> ThorColors.Danger
    FileKind.Save -> Color(0xFF8FA7A0)
    FileKind.Text -> Color(0xFFD9CFA9)
    FileKind.Image -> Color(0xFF8FA3B8)
    FileKind.Video -> Color(0xFFB3A0C4)
    FileKind.Audio -> Color(0xFFC9B07A)
    FileKind.Other -> ThorColors.Mute
}

/**
 * Files tab. A opens (a folder here, a file in another app), B goes up (at a storage root: to the
 * left bar; with a filter: clears it), Select opens the actions menu for the focused folder.
 * D-pad Right from the list (or the last grid column) goes to the options bar; Left or B there
 * goes back to the row of before.
 */
@Composable
fun FilesScreen(state: AppUiState, files: FilesController, entry: FocusRequester, actions: AppActions, animations: Boolean) {
    val placesEntry = remember { FocusRequester() }
    val placeRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val area = remember { mutableStateOf(FocusArea.List) }
    val listEntry = remember { ListEntry() }
    val optionsEntry = remember { OptionsEntry() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { files.start() }
    // For the hint bar (it is outside this screen). Read in a flow, so focus moves don't recompose the tab.
    LaunchedEffect(Unit) { snapshotFlow { area.value == FocusArea.Options }.collect { files.optionsFocused = it } }
    // The menu and the search field belong to this visit of the tab.
    DisposableEffect(Unit) {
        onDispose {
            files.closeActions()
            files.closeProperties()
            files.closeSearch()
        }
    }

    // [rowRemoved]: the action removes the left-bar row the menu came from (Unpin), so focus goes
    // to the first storage instead of a row that is about to disappear.
    val closeMenu: (rowRemoved: Boolean) -> Unit = { rowRemoved ->
        val menu = files.actions
        files.closeActions()
        val back = when {
            menu?.fromPlace != true -> entry
            rowRemoved -> placesEntry
            else -> placeRequesters[menu.target.path] ?: placesEntry
        }
        scope.launch { focusSoon(back) }
    }

    val closeProperties = {
        files.closeProperties()
        scope.launch { focusSoon(entry) }
        Unit
    }
    val closePaste = {
        files.closePaste()
        scope.launch { focusSoon(entry) }
        Unit
    }
    val closeExtract = {
        files.closeExtract()
        scope.launch { focusSoon(entry) }
        Unit
    }
    val closeNewFolder = {
        files.closeNewFolder()
        scope.launch { focusSoon(entry) }
        Unit
    }
    val closeRename = {
        files.closeRename()
        scope.launch { focusSoon(entry) }
        Unit
    }
    val closeTrashMenu = {
        files.closeTrashMenu()
        scope.launch { focusSoon(entry) }
        Unit
    }
    val closeEmpty = {
        files.cancelEmpty()
        scope.launch { focusSoon(entry) }
        Unit
    }
    val closeProtectionAsk = {
        files.cancelProtectionAsk()
        scope.launch { focusSoon(entry) }
        Unit
    }
    val closeTrashConfirm = {
        files.cancelTrash()
        scope.launch { focusSoon(entry) }
        Unit
    }

    // From the options bar back to the list, grid or Trash list, on the row of before. False if
    // focus is not in the bar or there is no row (empty folder).
    val backFromOptions: () -> Boolean = { area.value == FocusArea.Options && listEntry.enter?.invoke() == true }

    // Controller buttons. B is also System Back, Select the Actions button. In the options bar B goes
    // back to the list; the Up button there is B without that rule ([fromUpButton]), so it goes up.
    fun handleButton(button: ControllerButton, fromUpButton: Boolean): Boolean {
        if (files.protectionAsk != null) {
            if (button == ControllerButton.B) closeProtectionAsk()
            return button == ControllerButton.B
        }
        if (files.trashConfirm != null) {
            if (button == ControllerButton.B) closeTrashConfirm()
            return button == ControllerButton.B
        }
        // While pasting (or its result is shown) only B counts: stop, or close the result.
        if (files.paste != PasteState.Idle) {
            if (button == ControllerButton.B) {
                if (files.paste is PasteState.Working) files.stopPaste() else closePaste()
            }
            return button != ControllerButton.L1 && button != ControllerButton.R1
        }
        // Same for unpacking an archive.
        if (files.extract != ExtractState.Idle) {
            if (button == ControllerButton.B) {
                if (files.extract is ExtractState.Working) files.stopExtract() else closeExtract()
            }
            return button != ControllerButton.L1 && button != ControllerButton.R1
        }
        if (files.newFolderOpen) {
            if (button == ControllerButton.B) closeNewFolder()
            return button == ControllerButton.B
        }
        if (files.renaming != null) {
            if (button == ControllerButton.B) closeRename()
            return button == ControllerButton.B
        }
        if (files.emptyConfirm != null) {
            if (button == ControllerButton.B) closeEmpty()
            return button == ControllerButton.B
        }
        if (files.trashMenu != null) {
            if (button == ControllerButton.B || button == ControllerButton.Select) closeTrashMenu()
            return button == ControllerButton.B || button == ControllerButton.Select
        }
        if (files.trashOpen && area.value != FocusArea.Places && area.value != FocusArea.Trash) {
            when (button) {
                ControllerButton.Select -> files.trashItems?.getOrNull(files.trashFocus)?.let(files::openTrashMenu)
                ControllerButton.B -> if (fromUpButton || !backFromOptions()) {
                    files.closeTrash()
                    scope.launch { focusSoon(entry) }
                }
                else -> return button == ControllerButton.X || button == ControllerButton.Start
            }
            return true
        }
        return when (button) {
            // Start: List <-> Grid (focus goes to the same item in the other view).
            ControllerButton.Start -> {
                if (files.actions == null) files.showGrid(!files.grid)
                true
            }
            ControllerButton.Select -> {
                when {
                    files.properties != null -> closeProperties()
                    files.actions != null -> closeMenu(false)
                    area.value != FocusArea.Trash -> files.openActions(
                        fromPlace = area.value == FocusArea.Places,
                        focused = if (area.value == FocusArea.List) files.shown.getOrNull(files.focusIndex)?.file else null,
                    )
                }
                true
            }
            // X: mark or unmark the focused entry (only in the list or grid, not with a menu open).
            ControllerButton.X -> {
                if (files.actions == null && files.properties == null && area.value == FocusArea.List) {
                    files.shown.getOrNull(files.focusIndex)?.let { files.toggleMark(it.file) }
                }
                true
            }
            // B: close the panel or menu, else leave the options bar (not while the search field
            // has the focus), else clear the marks, else the filter, else one folder up.
            ControllerButton.B -> {
                when {
                    files.properties != null -> closeProperties()
                    files.actions != null -> closeMenu(false)
                    !fromUpButton && !files.searchOpen && backFromOptions() -> Unit
                    files.marked.isNotEmpty() -> files.markNone()
                    files.searchOpen || files.query.isNotEmpty() -> {
                        files.clearSearch()
                        scope.launch { focusSoon(entry) }
                    }
                    !files.up() -> scope.launch { focusSoon(placesEntry) }
                }
                true
            }
            else -> false
        }
    }
    val onButton: (ControllerButton) -> Boolean = { handleButton(it, fromUpButton = false) }
    OnControllerKeys(onButton)
    // System Back works like B (close, clear the marks or the filter, one folder up). At a storage
    // root with nothing to close it is left to Android as before (the app goes to the background).
    val backUsed by remember {
        derivedStateOf {
            files.overlayOpen || files.trashOpen || files.marked.isNotEmpty() || files.searchOpen || files.query.isNotEmpty() || files.canGoUp ||
                area.value == FocusArea.Options
        }
    }
    BackHandler(enabled = state.subScreen == null && backUsed) { onButton(ControllerButton.B) }
    val touch = remember { TouchButtons() }
    touch.up = { handleButton(ControllerButton.B, fromUpButton = true) }
    touch.actions = { onButton(ControllerButton.Select) }

    Box(Modifier.fillMaxSize().padding(bottom = 6.du)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(18.du)) {
            PlacesBar(files, actions, placesEntry, placeRequesters, area, listEntry, Modifier.width(200.du).fillMaxHeight())
            FolderPanel(state, files, entry, actions, area, animations, listEntry, optionsEntry, Modifier.weight(1f).fillMaxHeight())
            OptionsBar(
                files,
                entry,
                area,
                optionsEntry,
                // Left from the bar: back to the list, or to the left bar if the folder is empty.
                onLeft = { if (listEntry.enter?.invoke() != true) scope.launch { focusSoon(placesEntry) } },
                touch,
                Modifier.width(OPTIONS_WIDTH.du).fillMaxHeight(),
            )
        }
        files.actions?.let { menu ->
            ActionsMenuOverlay(menu, files, actions, animations, closeMenu, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
        files.properties?.let { props ->
            PropertiesPanel(props, closeProperties, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
        if (files.paste != PasteState.Idle) {
            PastePanel(files.paste, files, closePaste, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
        if (files.extract != ExtractState.Idle) {
            ExtractPanel(files.extract, files, closeExtract, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
        if (files.newFolderOpen) {
            NewFolderPanel(files, closeNewFolder, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
        files.renaming?.let { target ->
            RenamePanel(target, files, closeRename, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
        files.trashMenu?.let { item ->
            TrashItemPanel(item, files, closeTrashMenu, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
        files.emptyConfirm?.let { items ->
            EmptyTrashPanel(items, files, closeEmpty, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
        files.protectionAsk?.let { ask ->
            ProtectionAskPanel(ask, files, closeProtectionAsk, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
        files.trashConfirm?.let { items ->
            MoveToTrashPanel(items, files, closeTrashConfirm, Modifier.align(Alignment.TopEnd).padding(top = 60.du, end = 16.du))
        }
    }
}

/** What the toolbar's touch buttons do: Up = B, Actions = Select (set by [FilesScreen] each composition). */
private class TouchButtons {
    var up: () -> Unit = {}
    var actions: () -> Unit = {}
}

// ---------------------------------------------------------------------------------------------
// Left bar
// ---------------------------------------------------------------------------------------------

@Composable
private fun PlacesBar(
    files: FilesController,
    actions: AppActions,
    placesEntry: FocusRequester,
    requesters: MutableMap<String, FocusRequester>,
    area: MutableState<FocusArea>,
    listEntry: ListEntry,
    modifier: Modifier,
) {
    val current = files.dir
    val storages = files.places.filter { it.isStorage }
    val pins = files.places.filter { !it.isStorage }
    Column(
        modifier
            .panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow)
            // D-pad Right goes back to the list / grid: the remembered item if visible, else a visible one.
            .onPreviewKeyEvent { event ->
                event.type == KeyEventType.KeyDown && event.key == Key.DirectionRight && listEntry.enter?.invoke() == true
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.du, vertical = 14.du),
        verticalArrangement = Arrangement.spacedBy(3.du),
    ) {
        SideLabel(L10n.s(R.string.files_side_storage))
        storages.forEachIndexed { index, place ->
            val requester = requesters.getOrPut(place.path.path) { FocusRequester() }
            PlaceRow(
                shortStorageLabel(place.label),
                place.detail.ifEmpty { null },
                selected = current == place.path,
                onActivate = { files.open(place.path) },
                onFocused = {
                    files.focusedFolder = place.path
                    area.value = FocusArea.Places
                },
                modifier = Modifier.focusRequester(requester).then(if (index == 0) Modifier.focusRequester(placesEntry) else Modifier),
            )
        }
        if (pins.isNotEmpty()) {
            Spacer(Modifier.height(6.du))
            SideLabel(L10n.s(R.string.files_side_pinned))
            pins.forEach { place ->
                val requester = requesters.getOrPut(place.path.path) { FocusRequester() }
                PlaceRow(
                    place.label,
                    place.detail.ifEmpty { null },
                    selected = current == place.path,
                    onActivate = { files.open(place.path) },
                    onFocused = {
                        files.focusedFolder = place.path
                        area.value = FocusArea.Places
                    },
                    modifier = Modifier.focusRequester(requester),
                )
            }
        }
        Spacer(Modifier.height(18.du))
        val count = files.trashCount
        PlaceRow(
            L10n.s(R.string.files_trash),
            if (count == 0) L10n.s(R.string.files_trash_empty_short) else L10n.p(R.plurals.items_count, count, count),
            selected = files.trashOpen,
            onActivate = { files.openTrash() },
            onFocused = {
                files.focusedFolder = null
                area.value = FocusArea.Trash
            },
        )
    }
}

/** "Internal storage" is "Internal" in the narrow bar (as in the boards). */
private fun shortStorageLabel(label: String) = if (label == L10n.s(R.string.storage_internal)) L10n.s(R.string.storage_internal_short) else label

@Composable
private fun SideLabel(text: String) {
    BasicText(text, Modifier.padding(start = 6.du, bottom = 3.du), style = ThorType.style(13, color = ThorColors.Mute))
}

/** A place in the left bar: sage when it is the open folder; focus adds the outline and the ring. */
@Composable
private fun PlaceRow(title: String, subtitle: String?, selected: Boolean, onActivate: () -> Unit, onFocused: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = SmallShape.shape()
    Column(
        modifier
            .fillMaxWidth()
            .focusRing(shape)
            .rowBackground(shape, selected)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .controllerClickable(interaction, onActivate)
            .padding(horizontal = 12.du, vertical = 7.du),
    ) {
        BasicText(
            title,
            style = ThorType.style(15, FontWeight.SemiBold, if (selected) ThorColors.OnAccent else ThorColors.Ink),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (subtitle != null) {
            BasicText(
                subtitle,
                style = ThorType.style(11, FontWeight.Medium, if (selected) ThorColors.OnAccent else ThorColors.Mute),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Row fill: [selected] = sage (the open place), [marked] = a darker panel fill. Focus is drawn on top
 * by focusRing (outline on the edge and a light fill), decided while drawing.
 */
private fun Modifier.rowBackground(shape: Shape, selected: Boolean, marked: Boolean = false): Modifier =
    if (!selected && !marked) {
        this
    } else {
        drawBehind { drawOutline(shape.createOutline(size, layoutDirection, this), if (selected) ThorColors.Sage else ThorColors.PanelSelected) }
    }

// ---------------------------------------------------------------------------------------------
// The open folder
// ---------------------------------------------------------------------------------------------

@Composable
private fun FolderPanel(
    state: AppUiState,
    files: FilesController,
    entry: FocusRequester,
    actions: AppActions,
    area: MutableState<FocusArea>,
    animations: Boolean,
    listEntry: ListEntry,
    optionsEntry: OptionsEntry,
    modifier: Modifier,
) {
    val dir = files.dir
    Column(
        modifier
            .panel(ThorShapes.SelectedGameCard, border = ThorColors.InkLine, shadow = ThorShapes.MainCardShadow)
            .padding(horizontal = 16.du, vertical = 14.du),
        verticalArrangement = Arrangement.spacedBy(4.du),
    ) {
        FolderHeader(files, entry)
        if (!state.allFilesAccess) AccessLine(actions)
        // Into a subfolder: the list grows into place; up (B): it shrinks back into place. A jump to
        // another place (Places, a search result elsewhere) has no transition.
        val level = rememberScreenTransition(dir, animations) { old, new ->
            when {
                old == null || new == null -> null
                new.path.startsWith(old.path + File.separator) -> EnterFrom.Deeper
                old.path.startsWith(new.path + File.separator) -> EnterFrom.Back
                else -> null
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().screenTransition(level)) {
            CompositionLocalProvider(LocalScreenTransition provides level) {
                when {
                    files.trashOpen -> TrashView(files, entry, area, listEntry, optionsEntry)
                    files.loading && files.entries.isEmpty() -> Text(L10n.s(R.string.files_opening), style = ThorType.body(), modifier = Modifier.padding(4.du))
                    files.listError != null -> Text(files.listError ?: "", style = ThorType.body(), modifier = Modifier.padding(4.du))
                    files.grid -> key(dir) { EntryGrid(files, entry, actions, area, animations, listEntry, optionsEntry) }
                    else -> key(dir) { EntryList(files, entry, actions, area, animations, listEntry, optionsEntry) }
                }
            }
        }
    }
}

/**
 * The breadcrumb, or the search field while it is open. Fixed height, so opening the search field
 * does not move the list.
 */
@Composable
private fun FolderHeader(files: FilesController, entry: FocusRequester) {
    val scope = rememberCoroutineScope()
    val searchField = remember { FocusRequester() }
    Box(
        Modifier.fillMaxWidth().height(34.du).padding(start = 4.du, end = 4.du),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (files.searchOpen) {
            SearchField(files, searchField) {
                files.closeSearch()
                scope.launch { focusSoon(entry) }
            }
            LaunchedEffect(Unit) { focusSoon(searchField) }
        } else {
            Breadcrumb(if (files.trashOpen) L10n.s(R.string.files_trash_all) else files.dir?.let(files::breadcrumb) ?: "")
        }
    }
}

/** The text of the sort button: the order the list has now. */
private fun sortLabel(order: SortOrder): String = L10n.s(
    when (order.key) {
        SortKey.Name -> if (order.descending) R.string.files_sort_desc else R.string.files_sort_asc
        SortKey.Date -> if (order.descending) R.string.files_sort_newest else R.string.files_sort_oldest
        SortKey.Size -> if (order.descending) R.string.files_sort_largest else R.string.files_sort_smallest
    },
)

/**
 * The options bar on the right (board: Files tab, options bar): Up, Sort, List, Grid, Search and
 * Actions as a column; in the Trash only Empty trash. The active view (List or Grid) and an active
 * filter (Search) are orange. Up/Down move between the buttons and stop at the ends, A presses one,
 * Left goes back to the list ([onLeft]), Right stays. B is handled by [FilesScreen] (back to the list).
 * Up and Actions are what B and Select do, for touch.
 */
@Composable
private fun OptionsBar(
    files: FilesController,
    entry: FocusRequester,
    area: MutableState<FocusArea>,
    optionsEntry: OptionsEntry,
    onLeft: () -> Unit,
    touch: TouchButtons,
    modifier: Modifier,
) {
    val items = if (files.trashOpen) {
        listOf(OptionItem(L10n.s(R.string.files_empty_trash_short), active = false, onClick = files::askEmpty))
    } else {
        listOf(
            OptionItem(L10n.s(R.string.hint_up), active = false, onClick = { touch.up() }),
            OptionItem(sortLabel(files.sortOrder), active = false, onClick = files::cycleSort),
            OptionItem(L10n.s(R.string.hint_list), active = !files.grid, onClick = { files.showGrid(false) }),
            OptionItem(L10n.s(R.string.hint_grid), active = files.grid, onClick = { files.showGrid(true) }),
            OptionItem(L10n.s(R.string.files_search), active = files.query.isNotEmpty(), onClick = files::openSearch),
            OptionItem(L10n.s(R.string.hint_actions), active = false, onClick = { touch.actions() }),
        )
    }
    val requesters = remember { List(6) { FocusRequester() } }
    // The button focused last (also by touch): where D-pad Right from the list comes back to.
    val last = remember { mutableStateOf(0) }
    val count by rememberUpdatedState(items.size)
    DisposableEffect(optionsEntry) {
        val enter = { requesters[last.value.coerceIn(0, count - 1)].tryFocus() }
        optionsEntry.enter = enter
        onDispose { if (optionsEntry.enter === enter) optionsEntry.enter = null }
    }
    // In an empty folder (or Trash) the first button is the tab's first element. Not when only the
    // filter finds nothing: clearing it focuses the list, and in that moment the list is not
    // composed again yet, so focus would land here.
    val listEmpty = if (files.trashOpen) files.trashItems?.isEmpty() == true else files.entries.isEmpty()
    Column(
        modifier
            .panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val current = last.value.coerceIn(0, items.size - 1)
                when (event.key) {
                    Key.DirectionUp -> if (current > 0) requesters[current - 1].tryFocus()
                    Key.DirectionDown -> if (current < items.size - 1) requesters[current + 1].tryFocus()
                    Key.DirectionLeft -> onLeft()
                    Key.DirectionRight -> Unit
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .padding(horizontal = 14.du, vertical = 14.du),
        verticalArrangement = Arrangement.spacedBy(9.du),
    ) {
        SideLabel(L10n.s(R.string.files_side_options))
        items.forEachIndexed { index, item ->
            OptionButton(
                item,
                onFocused = {
                    last.value = index
                    files.focusedFolder = null
                    area.value = FocusArea.Options
                },
                // Full height when there is room; all shrink alike when the window gets lower (the
                // on-screen keyboard of the search field), so none is cut off.
                modifier = Modifier
                    .weight(1f, fill = false)
                    .focusRequester(requesters[index])
                    .then(if (index == 0 && listEmpty) Modifier.focusRequester(entry) else Modifier),
            )
        }
    }
}

/** The "All files access" hint in one line, so the list keeps its rows (the big banner costs two). */
@Composable
private fun AccessLine(actions: AppActions) {
    Row(
        Modifier.fillMaxWidth().border(ThorDimens.Outline, ThorColors.Orange, SmallShape.shape()).padding(start = 12.du, end = 4.du, top = 3.du, bottom = 3.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.du),
    ) {
        BasicText(
            L10n.s(R.string.files_access_off),
            Modifier.weight(1f),
            style = ThorType.style(13, color = ThorColors.Body),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        ToolButton(L10n.s(R.string.files_allow), active = false, onClick = actions.onOpenAllFilesAccess, onFocused = {})
    }
}

/** "Internal storage / Download", slashes quieter. Long paths keep the storage and the last two folders. */
@Composable
private fun Breadcrumb(path: String) {
    val parts = path.split(" / ")
    val shown = if (parts.size > 4) listOf(parts.first(), "…") + parts.takeLast(2) else parts
    val text = buildAnnotatedString {
        shown.forEachIndexed { i, part ->
            if (i > 0) withStyle(SpanStyle(color = ThorColors.Mute)) { append(" / ") }
            append(part)
        }
    }
    BasicText(text, style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun SearchField(files: FilesController, requester: FocusRequester, onDone: () -> Unit) {
    val shape = SmallShape.shape()
    BasicTextField(
        value = files.query,
        onValueChange = files::updateQuery,
        singleLine = true,
        textStyle = ThorType.style(15, FontWeight.SemiBold, ThorColors.Ink),
        cursorBrush = SolidColor(ThorColors.Orange),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxSize()
            .focusRing(shape, lift = false)
            .focusRequester(requester)
            .border(ThorDimens.Outline, ThorColors.Orange, shape)
            .padding(horizontal = 12.du),
        decorationBox = { inner ->
            Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.du)) {
                BasicText(L10n.s(R.string.files_filter), style = ThorType.style(13, color = ThorColors.Mute))
                Box(Modifier.weight(1f)) {
                    if (files.query.isEmpty()) BasicText(L10n.s(R.string.files_part_of_name), style = ThorType.style(15, color = ThorColors.Mute))
                    inner()
                }
            }
        },
    )
}

/**
 * A small inline button ("Allow" in the access line): orange when [active]. Smaller than ThorButton,
 * like the boards. Drawn small, but Compose lets its tap handler take taps in a 48 x 48 dp area
 * centred on it (the minimum touch target), as long as nothing else that takes taps lies there.
 */
@Composable
private fun ToolButton(
    text: String,
    active: Boolean,
    onClick: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = SmallShape.shape()
    Box(
        modifier
            .focusRing(shape)
            .drawBehind {
                val outline = shape.createOutline(size, layoutDirection, this)
                if (active) drawOutline(outline, ThorColors.Orange)
                drawOutline(outline, ThorColors.InkLine, style = Stroke(ThorDimens.Outline.toPx()))
            }
            .onFocusChanged { if (it.isFocused) onFocused() }
            .controllerClickable(interaction, onClick)
            .padding(horizontal = 14.du, vertical = 6.du),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = ThorType.style(14, FontWeight.SemiBold, if (active) ThorColors.OnAccent else ThorColors.Ink), maxLines = 1)
    }
}

/**
 * Focus by index inside a lazy list or grid: each composed item registers its requester; [focus]
 * focuses item `target` right away if it is fully on screen, else after scrolling it into view.
 */
private class IndexFocus(private val scope: CoroutineScope, private val files: FilesController) {
    val requesters = mutableMapOf<Int, FocusRequester>()

    fun focus(target: Int, scrollTo: Int?, scroll: suspend (Int) -> Unit) {
        files.focusPlaced()
        files.focusIndex = target
        if (scrollTo == null && requesters[target]?.tryFocus() == true) return
        scope.launch {
            if (scrollTo != null) scroll(scrollTo)
            // The item exists after the next layout; stop if another press already moved on.
            repeat(4) {
                if (files.focusIndex != target) return@launch
                if (requesters[target]?.tryFocus() == true) return@launch
                withFrameNanos { }
            }
        }
    }
}

/** The focus requester of item [index], registered in [focus] while the item is composed. */
@Composable
private fun rememberItemRequester(focus: IndexFocus, index: Int): FocusRequester {
    val requester = remember { FocusRequester() }
    DisposableEffect(index, requester) {
        focus.requesters[index] = requester
        onDispose { if (focus.requesters[index] === requester) focus.requesters.remove(index) }
    }
    return requester
}

/**
 * While the remembered item is scrolled off screen (e.g. after a touch scroll while focus was in
 * the tab bar), the screen's entry point is this 1 px stand-in: it scrolls back and focuses the
 * item, so D-pad Down from the tab bar always lands on a visible item.
 */
@Composable
private fun EntryProxy(offscreen: Boolean, entry: FocusRequester, onFocused: () -> Unit) {
    Box(
        Modifier
            .size(1.dp)
            .focusProperties { canFocus = offscreen }
            .then(if (offscreen) Modifier.focusRequester(entry) else Modifier)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .focusable(),
    )
}

@Composable
private fun EmptyFolder(query: String) {
    Column(Modifier.fillMaxSize().padding(4.du), verticalArrangement = Arrangement.spacedBy(8.du)) {
        Text(if (query.isNotEmpty()) L10n.s(R.string.files_nothing_matches, query) else L10n.s(R.string.files_folder_empty), style = ThorType.body())
    }
}

/**
 * Sizes, dates and chip labels are drawn one frame after a list or grid appears: the first frame
 * of a tab switch is already over budget, and that part of a row was measured as the costly one.
 */
@Composable
private fun rememberDetailsLater(): State<Boolean> {
    val details = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        details.value = true
    }
    return details
}

@Composable
private fun rememberRowStyles() = RowStyles(
    name = ThorType.style(16, FontWeight.SemiBold, ThorColors.Ink),
    meta = ThorType.style(META_FONT, color = ThorColors.Mute).copy(textAlign = TextAlign.End),
    chip = ThorType.style(11, FontWeight.Bold, ThorColors.OnAccent),
    chipSmall = ThorType.style(9, FontWeight.Bold, ThorColors.OnAccent),
    tileName = ThorType.style(13, FontWeight.SemiBold, ThorColors.Ink),
    tileMeta = ThorType.style(11, color = ThorColors.Mute),
    tileLabel = ThorType.style(24, FontWeight.Bold, ThorColors.OnAccent),
)

/** One step of the D-pad in a list or grid (shared key handling). */
private fun Key.direction(): GridNavigation.Direction? = when (this) {
    Key.DirectionUp -> GridNavigation.Direction.Up
    Key.DirectionDown -> GridNavigation.Direction.Down
    Key.DirectionLeft -> GridNavigation.Direction.Left
    Key.DirectionRight -> GridNavigation.Direction.Right
    else -> null
}

@Composable
private fun EntryList(
    files: FilesController,
    entry: FocusRequester,
    actions: AppActions,
    area: MutableState<FocusArea>,
    animations: Boolean,
    listEntry: ListEntry,
    optionsEntry: OptionsEntry,
) {
    val list = files.shown
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = files.focusIndex.coerceAtLeast(0))
    // After a folder was opened (or re-listed), focus goes to the remembered row. Item counts that
    // arrive later don't move focus (they don't change listToken).
    LaunchedEffect(files.listToken) {
        if (list.isNotEmpty()) listState.scrollToItem(files.focusIndex.coerceIn(0, list.size - 1))
        // A panel (e.g. the paste result) keeps the focus; closing it gives it back to the list.
        if (!files.overlayOpen) focusSoon(entry)
        files.focusPlaced()
    }
    // A new sort order or filter starts at the top (focus stays where it is, e.g. on the Sort button).
    LaunchedEffect(Unit) {
        snapshotFlow { files.sortOrder to files.query }.drop(1).collect { if (files.shown.isNotEmpty()) listState.scrollToItem(0) }
    }
    if (list.isEmpty()) return EmptyFolder(files.query)
    // Texts that repeat a lot (chip labels) are drawn with one shared, cached measurer.
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val details by rememberDetailsLater()
    val styles = rememberRowStyles()
    val scope = rememberCoroutineScope()
    val focus = remember { IndexFocus(scope, files) }
    val markMode by remember { derivedStateOf { files.marked.isNotEmpty() } }

    fun focusRow(target: Int) {
        val info = listState.layoutInfo
        val full = info.visibleItemsInfo.filter { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
        val scrollTo = ListNavigation.scrollFor(target, full.firstOrNull()?.index ?: -1, full.lastOrNull()?.index ?: -1)
        focus.focus(target, scrollTo) { listState.scrollToItem(it) }
    }

    DisposableEffect(listEntry) {
        val enter = {
            val info = listState.layoutInfo
            val full = info.visibleItemsInfo.filter { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
            val target = GridNavigation.reentry(files.focusIndex, files.shown.size, 1, full.firstOrNull()?.index ?: -1, full.lastOrNull()?.index ?: -1)
            if (target >= 0) focus.focus(target, scrollTo = null) { }
            target >= 0
        }
        listEntry.enter = enter
        onDispose { if (listEntry.enter === enter) listEntry.enter = null }
    }

    val entryOffscreen by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            info.totalItemsCount > 0 && info.visibleItemsInfo.none { it.index == files.focusIndex }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (markMode) SelectionBar(files) else ColumnHeader()
        EntryProxy(entryOffscreen, entry) { focusRow(files.focusIndex.coerceIn(0, list.size - 1)) }
        LazyColumn(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // Up/Down move by row here, so fast presses never jump out of the list. Only Up on
                // the first row leaves it (to the tab bar), Left to the left bar, Right to the
                // options bar.
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val step = when (event.key) {
                        Key.DirectionDown -> ListNavigation.step(files.focusIndex, list.size, down = true)
                        Key.DirectionUp -> ListNavigation.step(files.focusIndex, list.size, down = false)
                        Key.DirectionLeft -> ListNavigation.sideStep(right = false)
                        Key.DirectionRight -> ListNavigation.sideStep(right = true)
                        else -> return@onPreviewKeyEvent false
                    }
                    when (step) {
                        ListNavigation.Step.LeaveUp, ListNavigation.Step.LeaveLeft -> false
                        ListNavigation.Step.LeaveRight -> {
                            optionsEntry.enter?.invoke()
                            true
                        }
                        ListNavigation.Step.Stay -> true
                        is ListNavigation.Step.To -> {
                            focusRow(step.index)
                            true
                        }
                    }
                },
            state = listState,
            // Vertically only the room the focus ring needs, so more rows fit.
            contentPadding = PaddingValues(horizontal = ThorDimens.ScrollBleed, vertical = ListEdge),
            verticalArrangement = Arrangement.spacedBy(2.du),
        ) {
            itemsIndexed(list, key = { _, e -> e.file.path }) { index, e ->
                // Only the rows whose "is the entry row" value changes recompose when focus moves.
                val isEntry by remember(index) { derivedStateOf { files.focusIndex == index } }
                val requester = rememberItemRequester(focus, index)
                val marked by remember(e.file) { derivedStateOf { e.file in files.marked } }
                FileRow(
                    e,
                    marked,
                    markMode,
                    styles,
                    measurer,
                    details,
                    files.thumbnails,
                    animations,
                    onActivate = { openEntry(e, files, actions) },
                    onTap = { files.tapEntry(e) { openEntry(e, files, actions) } },
                    onLongPress = { files.toggleMark(e.file) },
                    onFocused = {
                        if (files.entryFocused(index)) {
                            files.focusedFolder = if (e.isDir) e.file else null
                            area.value = FocusArea.List
                        }
                    },
                    modifier = Modifier
                        .entrance { index - listState.firstVisibleItemIndex }
                        .focusRequester(requester)
                        .then(if (isEntry) Modifier.focusEntry(entry) else Modifier),
                )
            }
        }
        Footer(list.size, files.query) {
            val info = listState.layoutInfo
            val fully = info.visibleItemsInfo.count { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
            fully to (if (listState.canScrollForward) listState.firstVisibleItemIndex else list.size)
        }
    }
}

/** A on a row or tile: folders open, pictures open the in-app preview (issue #90), other files go to another app. */
private fun openEntry(e: FileEntry, files: FilesController, actions: AppActions) {
    when {
        e.isDir -> files.open(e.file)
        Thumbs.canThumb(e.name) -> actions.onOpenSubScreen(SubScreen.PicturePreview(e.file.path))
        else -> actions.onOpenFile(e.file)
    }
}

/** The grid of the boards (AndroidFM2): 4 to 8 columns (Settings, Appearance), folders as tiles, pictures as thumbnails. */
@Composable
private fun EntryGrid(
    files: FilesController,
    entry: FocusRequester,
    actions: AppActions,
    area: MutableState<FocusArea>,
    animations: Boolean,
    listEntry: ListEntry,
    optionsEntry: OptionsEntry,
) {
    val list = files.shown
    val gridColumns = files.tileSize.columns
    val gridState = rememberLazyGridState(initialFirstVisibleItemIndex = (files.focusIndex.coerceAtLeast(0) / gridColumns) * gridColumns)
    LaunchedEffect(files.listToken) {
        if (list.isNotEmpty()) gridState.scrollToItem((files.focusIndex.coerceIn(0, list.size - 1) / gridColumns) * gridColumns)
        if (!files.overlayOpen) focusSoon(entry)
        files.focusPlaced()
    }
    LaunchedEffect(Unit) {
        snapshotFlow { files.sortOrder to files.query }.drop(1).collect { if (files.shown.isNotEmpty()) gridState.scrollToItem(0) }
    }
    if (list.isEmpty()) return EmptyFolder(files.query)
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val details by rememberDetailsLater()
    val styles = rememberRowStyles()
    val scope = rememberCoroutineScope()
    val focus = remember { IndexFocus(scope, files) }
    val markMode by remember { derivedStateOf { files.marked.isNotEmpty() } }

    fun focusCell(target: Int) {
        val info = gridState.layoutInfo
        val full = info.visibleItemsInfo.filter { it.offset.y >= info.viewportStartOffset && it.offset.y + it.size.height <= info.viewportEndOffset }
        val scrollTo = GridNavigation.scrollFor(target, full.firstOrNull()?.index ?: -1, full.lastOrNull()?.index ?: -1, gridColumns)
        focus.focus(target, scrollTo) { gridState.scrollToItem(it) }
    }

    DisposableEffect(listEntry) {
        val enter = {
            val info = gridState.layoutInfo
            val full = info.visibleItemsInfo.filter { it.offset.y >= info.viewportStartOffset && it.offset.y + it.size.height <= info.viewportEndOffset }
            val target = GridNavigation.reentry(files.focusIndex, files.shown.size, gridColumns, full.firstOrNull()?.index ?: -1, full.lastOrNull()?.index ?: -1)
            if (target >= 0) focus.focus(target, scrollTo = null) { }
            target >= 0
        }
        listEntry.enter = enter
        onDispose { if (listEntry.enter === enter) listEntry.enter = null }
    }

    val entryOffscreen by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            info.totalItemsCount > 0 && info.visibleItemsInfo.none { it.index == files.focusIndex }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (markMode) SelectionBar(files)
        EntryProxy(entryOffscreen, entry) { focusCell(files.focusIndex.coerceIn(0, list.size - 1)) }
        LazyVerticalGrid(
            columns = GridCells.Fixed(gridColumns),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                // All four directions move by cell here; focus leaves upwards from the first row, to
                // the left bar from the first column and to the options bar from the last, like the list.
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val direction = event.key.direction() ?: return@onPreviewKeyEvent false
                    when (val step = GridNavigation.step(files.focusIndex, list.size, gridColumns, direction)) {
                        GridNavigation.Step.LeaveUp, GridNavigation.Step.LeaveLeft -> false
                        GridNavigation.Step.LeaveRight -> {
                            optionsEntry.enter?.invoke()
                            true
                        }
                        GridNavigation.Step.Stay -> true
                        is GridNavigation.Step.To -> {
                            focusCell(step.index)
                            true
                        }
                    }
                },
            state = gridState,
            contentPadding = PaddingValues(horizontal = ThorDimens.ScrollBleed, vertical = ListEdge),
            horizontalArrangement = Arrangement.spacedBy(14.du),
            verticalArrangement = Arrangement.spacedBy(14.du),
        ) {
            gridItemsIndexed(list, key = { _, e -> e.file.path }) { index, e ->
                val isEntry by remember(index) { derivedStateOf { files.focusIndex == index } }
                val requester = rememberItemRequester(focus, index)
                val marked by remember(e.file) { derivedStateOf { e.file in files.marked } }
                Box(Modifier.entrance { index - gridState.firstVisibleItemIndex }) {
                    GridTile(
                        e,
                        marked,
                        styles,
                        measurer,
                        details,
                        files.thumbnails,
                        animations,
                        onActivate = { openEntry(e, files, actions) },
                        onTap = { files.tapEntry(e) { openEntry(e, files, actions) } },
                        onLongPress = { files.toggleMark(e.file) },
                        onFocused = {
                            if (files.entryFocused(index)) {
                                files.focusedFolder = if (e.isDir) e.file else null
                                area.value = FocusArea.List
                            }
                        },
                        tileHeight = files.tileSize.tileHeight,
                        showTitle = files.gridTitles.show(isEntry),
                        focusModifier = Modifier.focusRequester(requester).then(if (isEntry) Modifier.focusEntry(entry) else Modifier),
                    )
                }
            }
        }
        Footer(list.size, files.query) {
            val info = gridState.layoutInfo
            val fully = info.visibleItemsInfo.count { it.offset.y >= info.viewportStartOffset && it.offset.y + it.size.height <= info.viewportEndOffset }
            fully to (if (gridState.canScrollForward) gridState.firstVisibleItemIndex else list.size)
        }
    }
}

/** "3 selected · 3.7 MB" in place of the column header while something is marked (board AndroidFM3). */
@Composable
private fun SelectionBar(files: FilesController) {
    val shape = SmallShape.shape()
    val text = Marks.summary(files.marked, files.entries, files.shown)
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = ThorDimens.ScrollBleed)
            .border(ThorDimens.Outline, ThorColors.Orange, shape)
            .padding(horizontal = 14.du, vertical = 5.du),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text, Modifier.weight(1f), style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicText(L10n.s(R.string.files_b_clears_selection), style = ThorType.style(13, color = ThorColors.Mute), maxLines = 1)
    }
}

@Composable
private fun ColumnHeader() {
    val style = ThorType.style(12, color = ThorColors.Mute)
    // Same right edges as the one-text size + date of the rows.
    Row(Modifier.fillMaxWidth().padding(start = ThorDimens.ScrollBleed + 14.du, end = ThorDimens.ScrollBleed + 14.du)) {
        BasicText(L10n.s(R.string.files_col_name), Modifier.weight(1f), style = style)
        BasicText(L10n.s(R.string.files_col_size), Modifier.width(SIZE_COLUMN.du), style = style.copy(textAlign = TextAlign.End))
        BasicText(L10n.s(R.string.files_col_changed), Modifier.width(DATE_COLUMN.du), style = style.copy(textAlign = TextAlign.End))
    }
}

/** Text styles of rows and tiles, made once per list (not per item). */
private data class RowStyles(
    val name: TextStyle,
    val meta: TextStyle,
    val chip: TextStyle,
    val chipSmall: TextStyle,
    val tileName: TextStyle,
    val tileMeta: TextStyle,
    val tileLabel: TextStyle,
)

/** One file or folder: icon, thumbnail or type chip, name, then size (or item count) and date as one text. */
@Composable
private fun FileRow(
    e: FileEntry,
    marked: Boolean,
    markMode: Boolean,
    styles: RowStyles,
    measurer: TextMeasurer,
    details: Boolean,
    thumbnails: ThumbnailLoader,
    animations: Boolean,
    onActivate: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.GameRow.shape()
    val meta = remember(e.size, e.childCount, e.modified) { FolderListing.metaText(e, FolderListing.formatDate(e.modified)) }
    Row(
        modifier
            .fillMaxWidth()
            .height(ROW_HEIGHT.du)
            .focusRing(shape)
            .rowBackground(shape, selected = false, marked = marked)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .controllerClickable(interaction, onActivate, onTap, onLongPress)
            .padding(horizontal = 14.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.du),
    ) {
        // While anything is marked, every row shows its checkbox (board AndroidFM3).
        if (markMode) CheckBox(marked, fill = ThorColors.Orange)
        when {
            e.isDir -> FolderIcon(30.du)
            Thumbs.canThumb(e.name) -> Thumbnail(e, thumbnails, animations, RoundedCornerShape(7.du), Modifier.size(30.du)) {
                TypeChipIcon(e.name, measurer, styles, details)
            }
            else -> TypeChipIcon(e.name, measurer, styles, details)
        }
        BasicText(e.name, Modifier.weight(1f), style = styles.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val metaWidth = Modifier.width((SIZE_COLUMN + DATE_COLUMN).du)
        if (details) BasicText(meta, metaWidth, style = styles.meta, maxLines = 1) else Spacer(metaWidth)
    }
}

/** A marked grid tile: orange outline and a check badge in the top-left corner. */
private fun DrawScope.drawMarkBadge(stroke: Float) {
    val inset = stroke * 1.5f
    drawRoundRect(ThorColors.Orange, topLeft = Offset(inset, inset), size = Size(size.width - 2 * inset, size.height - 2 * inset), cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke(stroke * 1.5f))
    val badge = 24.dp.toPx()
    val at = Offset(8.dp.toPx(), 8.dp.toPx())
    drawRoundRect(ThorColors.Orange, topLeft = at, size = Size(badge, badge), cornerRadius = CornerRadius(5.dp.toPx()))
    drawRoundRect(ThorColors.Ink, topLeft = at, size = Size(badge, badge), cornerRadius = CornerRadius(5.dp.toPx()), style = Stroke(stroke))
    val check = Path().apply {
        moveTo(at.x + badge * 0.22f, at.y + badge * 0.52f)
        lineTo(at.x + badge * 0.42f, at.y + badge * 0.72f)
        lineTo(at.x + badge * 0.78f, at.y + badge * 0.30f)
    }
    drawPath(check, ThorColors.OnAccent, style = Stroke(stroke * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * A grid tile (board AndroidFM2): a box [tileHeight] du high (folder icon, thumbnail or big type label), name and
 * size below. [focusModifier] goes on the box. Focus: light fill and the outline directly outside
 * the box (on the edge it would vanish into the cream border of file tiles).
 */
@Composable
private fun GridTile(
    e: FileEntry,
    marked: Boolean,
    styles: RowStyles,
    measurer: TextMeasurer,
    details: Boolean,
    thumbnails: ThumbnailLoader,
    animations: Boolean,
    onActivate: () -> Unit,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onFocused: () -> Unit,
    tileHeight: Int,
    showTitle: Boolean,
    focusModifier: Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val radiusDp = 13.du
    val shadowX = 3.du
    val shadowY = 4.du
    val shape = RoundedCornerShape(radiusDp)
    val chip = remember(e.name) { FolderListing.typeChip(e.name) }
    val image = !e.isDir && Thumbs.canThumb(e.name)
    val fill = when {
        e.isDir -> ThorColors.PanelSelected
        else -> chipColor(chip.kind)
    }
    val border = if (e.isDir) ThorColors.InkSoft else ThorColors.Ink
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.du)) {
        Box(
            focusModifier
                .fillMaxWidth()
                .height(tileHeight.du)
                .focusRing(shape, outside = true)
                .drawWithCache {
                    val radius = CornerRadius(radiusDp.toPx())
                    val width = ThorDimens.Outline.toPx()
                    val shadow = Offset(shadowX.toPx(), shadowY.toPx())
                    val label = if (!e.isDir && !image && details) measurer.measure(chip.label, styles.tileLabel) else null
                    onDrawWithContent {
                        // Hard shadow of the board's file tiles (3, 4 du), drawn outside the box.
                        if (!e.isDir) drawRoundRect(ThorColors.Shadow, topLeft = shadow, size = size, cornerRadius = radius)
                        drawRoundRect(fill, cornerRadius = radius)
                        drawContent()
                        if (label != null) drawText(label, topLeft = Offset((size.width - label.size.width) / 2f, (size.height - label.size.height) / 2f))
                        drawRoundRect(border, topLeft = Offset(width / 2, width / 2), size = Size(size.width - width, size.height - width), cornerRadius = radius, style = Stroke(width))
                        if (marked) drawMarkBadge(width)
                    }
                }
                .onFocusChanged { if (it.isFocused) onFocused() }
                .controllerClickable(interaction, onActivate, onTap, onLongPress),
            contentAlignment = Alignment.Center,
        ) {
            when {
                e.isDir -> FolderIcon(64.du)
                image -> Thumbnail(e, thumbnails, animations, shape, Modifier.fillMaxSize()) {
                    if (details) BasicText(chip.label, style = styles.tileLabel)
                }
            }
        }
        // An empty line keeps the tile height when the name is hidden (Settings, Pictures).
        BasicText(if (showTitle) e.name else "", style = styles.tileName, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val meta = if (details && showTitle) FolderListing.sizeText(e) else ""
        BasicText(meta, style = styles.tileMeta, maxLines = 1)
    }
}

/**
 * The thumbnail of an image file, or [placeholder] until it is decoded in the background. A
 * thumbnail that is already in memory is shown in the first frame. With [animate], a newly decoded
 * one fades in (alpha in the graphics layer only, no layout or recomposition per frame).
 */
@Composable
private fun Thumbnail(e: FileEntry, loader: ThumbnailLoader, animate: Boolean, shape: Shape, modifier: Modifier, placeholder: @Composable () -> Unit) {
    val key = remember(e.file.path, e.modified, e.size) { Thumbs.key(e.file.path, e.modified, e.size) }
    var image by remember(key) { mutableStateOf(loader.cached(key)) }
    val alpha = remember(key) { Animatable(1f) }
    // Not inside "if (image == null)": the fade-in runs after the image is set and must not be
    // cancelled by that. Cancelled when the item scrolls off (it leaves the composition).
    LaunchedEffect(key) {
        if (image != null) return@LaunchedEffect
        val loaded = loader.load(e.file, key) ?: return@LaunchedEffect
        if (animate) alpha.snapTo(0f)
        image = loaded
        if (animate) alpha.animateTo(1f, tween(FADE_MILLIS))
    }
    val bitmap = image
    if (bitmap == null) {
        placeholder()
    } else {
        Image(
            bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.graphicsLayer {
                this.alpha = alpha.value
                this.shape = shape
                clip = true
            },
        )
    }
}

/** The orange folder of the boards, as two rounded rectangles (tab and body), in a [size] box. */
@Composable
private fun FolderIcon(size: Dp) {
    Spacer(
        Modifier.size(size).drawBehind {
            val u = this.size.width / 30f
            val stroke = Stroke(2f * u)
            val radius = CornerRadius(2f * u)
            val tabTop = Offset(4f * u, 6f * u)
            val tab = Size(11f * u, 6f * u)
            val bodyTop = Offset(4f * u, 9f * u)
            val body = Size(22f * u, 15f * u)
            drawRoundRect(ThorColors.Orange, tabTop, tab, radius)
            drawRoundRect(ThorColors.OrangeShadow, tabTop, tab, radius, style = stroke)
            drawRoundRect(ThorColors.Orange, bodyTop, body, radius)
            drawRoundRect(ThorColors.OrangeShadow, bodyTop, body, radius, style = stroke)
        },
    )
}

/**
 * "XCI", "ZIP": a coloured square with the extension. The label is drawn with the list's shared
 * [measurer] (no text layout node per row; "PNG" is measured once per folder).
 */
@Composable
private fun TypeChipIcon(name: String, measurer: TextMeasurer, styles: RowStyles, withLabel: Boolean) {
    val chip = remember(name) { FolderListing.typeChip(name) }
    val fill = chipColor(chip.kind)
    val style = if (chip.label.length > 3) styles.chipSmall else styles.chip
    val corner = 7.du
    Spacer(
        Modifier.size(30.du).drawWithCache {
            val label = if (withLabel) measurer.measure(chip.label, style) else null
            val radius = CornerRadius(corner.toPx())
            val width = ThorDimens.Outline.toPx()
            onDrawBehind {
                drawRoundRect(fill, cornerRadius = radius)
                drawRoundRect(
                    ThorColors.Ink,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    cornerRadius = radius,
                    style = Stroke(width),
                )
                if (label != null) drawText(label, topLeft = Offset((size.width - label.size.width) / 2f, (size.height - label.size.height) / 2f))
            }
        },
    )
}

/**
 * "10 of 38 items" and "1 of 4 pages". [visible] returns (items fully on screen, first visible
 * index, or the list size when scrolled to the very end so the last page always shows); it is read in a derived state, so the footer only recomposes when the numbers change.
 */
@Composable
private fun Footer(total: Int, query: String, visible: () -> Pair<Int, Int>) {
    val numbers by remember(total) {
        derivedStateOf {
            val (fully, first) = visible()
            val perPage = fully.coerceAtLeast(1)
            fully.coerceAtMost(total) to FolderListing.pages(total, perPage, first)
        }
    }
    val (onScreen, pages) = numbers
    val style = ThorType.style(13, color = ThorColors.Mute)
    Row(Modifier.fillMaxWidth().padding(start = 4.du, end = 4.du, top = 6.du)) {
        BasicText(
            L10n.p(R.plurals.files_footer_items, total, onScreen, total) + if (query.isNotEmpty()) L10n.s(R.string.files_footer_matching, query) else "",
            Modifier.weight(1f),
            style = style,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(L10n.p(R.plurals.files_footer_pages, pages.second, pages.first, pages.second), style = style)
    }
}

// ---------------------------------------------------------------------------------------------
// Actions menu (Select)
// ---------------------------------------------------------------------------------------------

/**
 * The actions menu over the list (board AndroidFM3): for the marked entries, else the focused one,
 * plus the folder actions (Scan, pin, default scan folder) for [ActionsMenu.target]. D-pad up/down
 * stays inside the menu; B or Select closes it. Rename and Move to Trash are shown dimmed for protected
 * entries; activating them then only tells why.
 */
@Composable
private fun ActionsMenuOverlay(
    menu: ActionsMenu,
    files: FilesController,
    actions: AppActions,
    animations: Boolean,
    onClose: (rowRemoved: Boolean) -> Unit,
    modifier: Modifier,
) {
    val folder = menu.target
    val pinned = files.prefs.isPinned(folder.path)
    val isDefault = files.prefs.defaultScan == folder.path
    val name = files.breadcrumb(folder).substringAfterLast(" / ")
    val selection = menu.selection
    val title = when {
        selection.size > 1 -> L10n.s(R.string.files_actions_for_n, selection.size)
        selection.size == 1 -> L10n.s(R.string.files_actions_for_one, selection.single().name)
        else -> L10n.s(R.string.files_actions_for_name, name)
    }
    val clipboard = files.clipboard
    // Indexes of dimmed entries (protected: they only say why).
    val dimmed = mutableSetOf<Int>()
    val items = buildList<Pair<String, () -> Unit>> {
        fun addProtected(label: String, refusal: String?, act: () -> Unit) {
            if (refusal == null) {
                add(label to act)
            } else {
                dimmed += size
                add(label to { actions.onNotice("$refusal.", true) })
            }
        }
        if (selection.isNotEmpty() && !menu.fromPlace) {
            add(
                L10n.s(R.string.files_copy) to {
                    files.copy(selection)
                    onClose(false)
                },
            )
            add(
                L10n.s(R.string.files_cut) to {
                    files.cut(selection)
                    onClose(false)
                },
            )
            selection.singleOrNull()?.takeIf { files.isArchive(it) }?.let { archive ->
                val parent = archive.parentFile
                if (parent != null) {
                    add(
                        L10n.s(R.string.files_extract_here) to {
                            files.closeActions()
                            files.extractInto(archive, parent)
                        },
                    )
                }
                add(
                    L10n.s(R.string.files_extract_to) to {
                        files.pickExtractSource(archive)
                        onClose(false)
                    },
                )
            }
            selection.singleOrNull()?.let { single ->
                addProtected(L10n.s(R.string.files_rename), Protection.renameRefusal(single, files.roots)?.let { L10n.s(R.string.files_cant_rename, single.name, it) }) {
                    // The panel takes the focus itself.
                    files.closeActions()
                    files.openRename(single)
                }
            }
            val trashRefusal = selection.firstNotNullOfOrNull { item -> Protection.trashRefusal(item, files.roots)?.let { "${item.name}: $it" } }
            addProtected(L10n.s(R.string.files_move_to_trash), trashRefusal?.let { L10n.s(R.string.files_cant_trash, it) }) {
                // Asks first (Cancel has the focus); the panel takes the focus itself.
                files.closeActions()
                files.askTrash(selection)
            }
        }
        val open = files.dir
        if (clipboard != null && open != null && !menu.fromPlace) {
            val what = clipboard.items.singleOrNull()?.name ?: L10n.s(R.string.files_n_items, clipboard.items.size)
            add(
                L10n.s(R.string.files_paste_here, what) to {
                    // The paste panel takes the focus itself.
                    files.closeActions()
                    files.pasteInto(open)
                },
            )
        }
        val extractSource = files.extractSource
        if (extractSource != null && open != null && !menu.fromPlace) {
            add(
                L10n.s(R.string.files_extract_named_here, extractSource.name) to {
                    files.closeActions()
                    files.extractInto(extractSource, open)
                },
            )
            add(
                L10n.s(R.string.files_cancel_extract) to {
                    files.cancelExtractSource()
                    onClose(false)
                },
            )
        }
        val waiting = files.restoreWaiting
        if (waiting != null && open != null && !menu.fromPlace) {
            val what = waiting.info?.name ?: waiting.file.name
            add(
                L10n.s(R.string.files_restore_here, what) to {
                    files.closeActions()
                    files.restoreInto(open)
                    onClose(false)
                },
            )
            add(
                L10n.s(R.string.files_cancel_restore) to {
                    files.cancelRestore()
                    onClose(false)
                },
            )
        }
        if (!menu.fromPlace) {
            add(
                L10n.s(R.string.files_new_folder) to {
                    files.closeActions()
                    files.openNewFolder()
                },
            )
        }
        if (selection.isNotEmpty()) {
            add(
                L10n.s(R.string.files_properties) to {
                    // The panel takes the focus itself.
                    files.closeActions()
                    files.showProperties(selection)
                },
            )
        }
        if (!menu.fromPlace) {
            if (!Marks.allMarked(files.marked, files.shown)) {
                add(
                    L10n.s(R.string.files_mark_all) to {
                        files.markAll()
                        onClose(false)
                    },
                )
            }
            if (files.marked.isNotEmpty()) {
                add(
                    L10n.s(R.string.files_mark_none) to {
                        files.markNone()
                        onClose(false)
                    },
                )
            }
        }
        val scanLabel = if (folder == files.dir && !menu.fromPlace) L10n.s(R.string.files_scan_this) else L10n.s(R.string.files_scan_name, name)
        addProtected(scanLabel, Protection.scanRefusal(folder, files.roots)?.let { L10n.s(R.string.files_cant_scan, name, it) }) {
            onClose(false)
            openScan(folder, files, actions)
        }
        add(
            (if (pinned) L10n.s(R.string.files_unpin, name) else L10n.s(R.string.files_pin, name)) to {
                files.togglePin(folder)
                onClose(pinned)
                actions.onNotice(if (pinned) L10n.s(R.string.files_unpinned, name) else L10n.s(R.string.files_pinned, name), false)
            },
        )
        if (!isDefault) {
            add(
                L10n.s(R.string.files_set_default_scan) to {
                    files.setDefaultScan(folder)
                    onClose(false)
                    actions.onNotice(L10n.s(R.string.files_is_default_scan_now, name), false)
                },
            )
        }
    }
    val requesters = remember(items.size) { List(items.size) { FocusRequester() } }
    val focusedIndex = remember { mutableStateOf(0) }
    LaunchedEffect(menu) { focusSoon(requesters[0]) }
    // Pop-in (Animations on): fades in and moves up 8 dp in 120 ms, in the graphics layer only (no
    // layout, no recomposition per frame). Off: shown at once. Focus does not wait for it.
    val appear = remember(menu) { Animatable(if (animations) 0f else 1f) }
    LaunchedEffect(menu) { if (animations) appear.animateTo(1f, tween(MENU_POP_MILLIS)) }
    Column(
        modifier
            .graphicsLayer {
                alpha = appear.value
                translationY = (1f - appear.value) * MENU_POP_DP.dp.toPx()
            }
            .width(370.du)
            .panel(ThorShapes.PcCard, background = ThorColors.Panel, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
            .onPreviewKeyEvent { event ->
                // Focus stays in the menu: up/down move by item, left/right do nothing.
                val step = when (event.key) {
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    Key.DirectionLeft, Key.DirectionRight -> 0
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown && step != 0) {
                    val next = (focusedIndex.value + step).coerceIn(0, requesters.lastIndex)
                    runCatching { requesters[next].requestFocus() }
                }
                true
            }
            // Long menus (marks, clipboard, folder actions) scroll; the focused item stays in view.
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.du, vertical = 14.du),
        verticalArrangement = Arrangement.spacedBy(6.du),
    ) {
        BasicText(title, Modifier.padding(start = 10.du, bottom = 4.du), style = ThorType.style(13, color = ThorColors.Mute), maxLines = 1, overflow = TextOverflow.Ellipsis)
        items.forEachIndexed { i, (label, act) ->
            MenuItem(label, act, Modifier.focusRequester(requesters[i]).onFocusChanged { if (it.isFocused) focusedIndex.value = i }, dimmed = i in dimmed)
        }
        if (isDefault) {
            BasicText(L10n.s(R.string.files_is_default_scan), Modifier.padding(start = 10.du, top = 4.du), style = ThorType.style(12, color = ThorColors.Mute))
        }
    }
}

/** Unpacking an archive: progress (B stops, what was written is removed), then the result. */
@Composable
private fun ExtractPanel(state: ExtractState, files: FilesController, onClose: () -> Unit, modifier: Modifier) {
    val (title, lines) = when (state) {
        is ExtractState.Working -> {
            val detail = buildList {
                if (state.bytesTotal > 0) add(L10n.s(R.string.files_bytes_of, FileNames.human(state.bytes), FileNames.human(state.bytesTotal)))
                add(if (state.stopping) L10n.s(R.string.files_stopping) else L10n.s(R.string.extract_b_stops))
            }
            L10n.s(R.string.scan_unpacking, state.name) to detail
        }
        is ExtractState.Done -> state.title to problemLines(state.lines)
        ExtractState.Idle -> "" to emptyList()
    }
    val buttons = when (state) {
        is ExtractState.Working -> listOf(L10n.s(R.string.hint_stop) to files::stopExtract)
        else -> listOf(L10n.s(R.string.hint_close) to onClose)
    }
    PanelWithButtons(L10n.s(R.string.files_label_extract), title, lines, buttons, focusKey = state::class, modifier = modifier)
}

/** Paste in progress (B stops, the file being copied is rolled back), then the result with Undo for a cut. */
@Composable
private fun PastePanel(state: PasteState, files: FilesController, onClose: () -> Unit, modifier: Modifier) {
    val copy = (state as? PasteState.Working)?.mode == Transfer.Mode.Copy || (state as? PasteState.Done)?.mode == Transfer.Mode.Copy ||
        (state as? PasteState.Undone)?.toTrash == true
    val undoable = remember(state) {
        (state as? PasteState.Done)?.let { if (it.mode == Transfer.Mode.Cut) it.log?.isUndoable == true else it.log?.isCopyUndoable == true } ?: false
    }
    val (title, lines) = when (state) {
        is PasteState.Working -> {
            val detail = buildList {
                if (state.current.isNotEmpty()) add(state.current)
                if (state.bytesTotal > 0) add(L10n.s(R.string.files_bytes_of, FileNames.human(state.bytes), FileNames.human(state.bytesTotal)))
                add(if (state.stopping) L10n.s(R.string.files_stopping) else L10n.s(R.string.files_b_stops))
            }
            (if (copy) L10n.s(R.string.paste_copying_n, (state.done + 1).coerceAtMost(state.total), state.total) else L10n.s(R.string.paste_moving_n, (state.done + 1).coerceAtMost(state.total), state.total)) to detail
        }
        is PasteState.Done -> {
            val head = when {
                state.stopped && copy -> L10n.s(R.string.paste_stopped_copied, state.ok, state.total)
                state.stopped -> L10n.s(R.string.paste_stopped_moved, state.ok, state.total)
                copy -> L10n.s(R.string.paste_copied, state.ok, state.total)
                else -> L10n.s(R.string.paste_moved, state.ok, state.total)
            }
            head to problemLines(state.problems) + if (copy && undoable) listOf(L10n.s(R.string.files_undo_copies)) else emptyList()
        }
        PasteState.Undoing -> L10n.s(R.string.files_putting_back) to emptyList()
        is PasteState.Undone -> (if (state.toTrash) L10n.s(R.string.files_moved_to_trash_n, state.restored) else L10n.s(R.string.files_put_back_n, state.restored)) to problemLines(state.problems)
        PasteState.Idle -> "" to emptyList()
    }
    val buttons = buildList<Pair<String, () -> Unit>> {
        when (state) {
            is PasteState.Working -> add(L10n.s(R.string.hint_stop) to files::stopPaste)
            is PasteState.Done -> {
                if (undoable) add(L10n.s(R.string.hint_undo) to files::undoPaste)
                add(L10n.s(R.string.hint_close) to onClose)
            }
            PasteState.Undoing -> add(L10n.s(R.string.files_please_wait) to {})
            else -> add(L10n.s(R.string.hint_close) to onClose)
        }
    }
    PanelWithButtons(if (copy) L10n.s(R.string.files_label_copy) else L10n.s(R.string.files_label_move), title, lines, buttons, focusKey = state::class, modifier = modifier)
}

private fun problemLines(problems: List<String>): List<String> =
    problems.take(5) + if (problems.size > 5) listOf(L10n.s(R.string.paste_more_problems, problems.size - 5)) else emptyList()

/** A small panel where the menu was: label, title, text lines and buttons (focus stays inside). */
@Composable
private fun PanelWithButtons(label: String, title: String, lines: List<String>, buttons: List<Pair<String, () -> Unit>>, focusKey: Any, modifier: Modifier) {
    val requesters = remember(buttons.size) { List(buttons.size) { FocusRequester() } }
    val focusedIndex = remember { mutableStateOf(0) }
    LaunchedEffect(focusKey, buttons.size) { focusSoon(requesters[0]) }
    Column(
        modifier
            .width(420.du)
            .panel(ThorShapes.PcCard, background = ThorColors.Panel, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
            .onPreviewKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    Key.DirectionLeft, Key.DirectionRight -> 0
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown && step != 0) {
                    val next = (focusedIndex.value + step).coerceIn(0, requesters.lastIndex)
                    requesters[next].tryFocus()
                }
                true
            }
            .padding(horizontal = 12.du, vertical = 14.du),
        verticalArrangement = Arrangement.spacedBy(6.du),
    ) {
        BasicText(label, Modifier.padding(start = 10.du), style = ThorType.style(13, color = ThorColors.Mute))
        BasicText(title, Modifier.padding(start = 10.du, bottom = 4.du), style = ThorType.style(17, FontWeight.SemiBold, ThorColors.Ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
        // No line limit: the rename warning must be readable in full (device test: cut after two lines).
        for (line in lines) {
            BasicText(line, Modifier.padding(start = 10.du), style = ThorType.style(14, color = ThorColors.Body))
        }
        // Room for the focus ring of the first button, so it does not cover the last line.
        Spacer(Modifier.height(8.du))
        buttons.forEachIndexed { i, (text, act) ->
            MenuItem(text, act, Modifier.focusRequester(requesters[i]).onFocusChanged { if (it.isFocused) focusedIndex.value = i })
        }
    }
}

/** New folder in the open folder: a name field (A or Done creates), Create and Cancel. */
@Composable
private fun NewFolderPanel(files: FilesController, onClose: () -> Unit, modifier: Modifier) {
    var value by remember { mutableStateOf(TextFieldValue(L10n.s(R.string.files_new_folder), TextRange(0, L10n.s(R.string.files_new_folder).length))) }
    val field = remember { FocusRequester() }
    val create = remember { FocusRequester() }
    val cancel = remember { FocusRequester() }
    val order = remember { listOf(field, create, cancel) }
    val focusedIndex = remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { focusSoon(field) }
    val shape = SmallShape.shape()
    val done = {
        files.createFolder(value.text)
        Unit
    }
    Column(
        modifier
            .width(420.du)
            .panel(ThorShapes.PcCard, background = ThorColors.Panel, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
            .onPreviewKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) {
                    val next = (focusedIndex.value + step).coerceIn(0, order.lastIndex)
                    order[next].tryFocus()
                }
                true
            }
            .padding(horizontal = 12.du, vertical = 14.du),
        verticalArrangement = Arrangement.spacedBy(6.du),
    ) {
        BasicText(L10n.s(R.string.files_new_folder_in, files.dir?.name ?: ""), Modifier.padding(start = 10.du, bottom = 4.du), style = ThorType.style(13, color = ThorColors.Mute), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            textStyle = ThorType.style(16, FontWeight.SemiBold, ThorColors.Ink),
            cursorBrush = SolidColor(ThorColors.Orange),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { done() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRing(shape, lift = false)
                .focusRequester(field)
                .onFocusChanged { if (it.isFocused) focusedIndex.value = 0 }
                .border(ThorDimens.Outline, ThorColors.Orange, shape)
                .padding(horizontal = 12.du, vertical = 8.du),
        )
        MenuItem(L10n.s(R.string.files_create), done, Modifier.focusRequester(create).onFocusChanged { if (it.isFocused) focusedIndex.value = 1 })
        MenuItem(L10n.s(R.string.hint_cancel), onClose, Modifier.focusRequester(cancel).onFocusChanged { if (it.isFocused) focusedIndex.value = 2 })
    }
}

/**
 * Rename of one entry: the name field (the part before the extension selected), what will really be
 * saved (FAT-safe) or why not, then Rename and Cancel. A taken name is refused ("X already exists").
 */
@Composable
private fun RenamePanel(target: File, files: FilesController, onClose: () -> Unit, modifier: Modifier) {
    val stemEnd = if (target.isDirectory) target.name.length else target.name.lastIndexOf('.').takeIf { it > 0 } ?: target.name.length
    var value by remember(target) { mutableStateOf(TextFieldValue(target.name, TextRange(0, stemEnd))) }
    val field = remember { FocusRequester() }
    val ok = remember { FocusRequester() }
    val cancel = remember { FocusRequester() }
    val order = remember { listOf(field, ok, cancel) }
    val focusedIndex = remember { mutableStateOf(0) }
    LaunchedEffect(target) { focusSoon(field) }
    val shape = SmallShape.shape()
    val check = Renames.check(value.text)
    val taken = (check as? Renames.Check.Ok)?.let { c -> Renames.clashes(target.name, c.name) { n -> files.entries.any { it.name.equals(n, ignoreCase = true) } } } ?: false
    val hint = when {
        check is Renames.Check.Invalid -> check.reason
        check is Renames.Check.Ok && taken -> L10n.s(R.string.files_already_exists, check.name)
        check is Renames.Check.Ok && check.changed -> L10n.s(R.string.files_saved_as, check.name)
        else -> null
    }
    val warn = check is Renames.Check.Invalid || taken
    val done = {
        if (!warn) files.rename(target, value.text)
        Unit
    }
    Column(
        modifier
            .width(420.du)
            .panel(ThorShapes.PcCard, background = ThorColors.Panel, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
            .onPreviewKeyEvent { event ->
                val step = when (event.key) {
                    Key.DirectionUp -> -1
                    Key.DirectionDown -> 1
                    else -> return@onPreviewKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) {
                    val next = (focusedIndex.value + step).coerceIn(0, order.lastIndex)
                    order[next].tryFocus()
                }
                true
            }
            .padding(horizontal = 12.du, vertical = 14.du),
        verticalArrangement = Arrangement.spacedBy(6.du),
    ) {
        BasicText(L10n.s(R.string.files_rename_label, target.name), Modifier.padding(start = 10.du, bottom = 4.du), style = ThorType.style(13, color = ThorColors.Mute), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            textStyle = ThorType.style(16, FontWeight.SemiBold, ThorColors.Ink),
            cursorBrush = SolidColor(ThorColors.Orange),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { done() }),
            modifier = Modifier
                .fillMaxWidth()
                .focusRing(shape, lift = false)
                .focusRequester(field)
                .onFocusChanged { if (it.isFocused) focusedIndex.value = 0 }
                .border(ThorDimens.Outline, ThorColors.Orange, shape)
                .padding(horizontal = 12.du, vertical = 8.du),
        )
        if (hint != null) {
            BasicText(hint, Modifier.padding(start = 10.du), style = ThorType.style(13, color = if (warn) ThorColors.Orange else ThorColors.Mute), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        MenuItem(L10n.s(R.string.files_rename), done, Modifier.focusRequester(ok).onFocusChanged { if (it.isFocused) focusedIndex.value = 1 }, dimmed = warn)
        MenuItem(L10n.s(R.string.hint_cancel), onClose, Modifier.focusRequester(cancel).onFocusChanged { if (it.isFocused) focusedIndex.value = 2 })
    }
}

/** The Trash of every mounted storage, newest first, in place of the open folder. A or Select: the item's menu. */
@Composable
private fun TrashView(files: FilesController, entry: FocusRequester, area: MutableState<FocusArea>, listEntry: ListEntry, optionsEntry: OptionsEntry) {
    val items = files.trashItems ?: return Text(L10n.s(R.string.files_opening), style = ThorType.body(), modifier = Modifier.padding(4.du))
    LaunchedEffect(items) { if (!files.overlayOpen) focusSoon(entry) }
    // Back from the left bar or the options bar: the remembered row (it carries [entry]).
    DisposableEffect(listEntry) {
        val enter = { files.trashItems?.isNotEmpty() == true && entry.tryFocus() }
        listEntry.enter = enter
        onDispose { if (listEntry.enter === enter) listEntry.enter = null }
    }
    Column(Modifier.fillMaxSize()) {
        // Empty trash is in the options bar.
        val total = items.sumOf { it.info?.size ?: 0L }
        BasicText(
            if (items.isEmpty()) L10n.s(R.string.trash_is_empty) else L10n.s(R.string.trash_summary, L10n.p(R.plurals.items_count, items.size, items.size), FileNames.human(total)),
            Modifier.fillMaxWidth().padding(start = 4.du, end = 4.du, bottom = 6.du),
            style = ThorType.style(13, color = ThorColors.Mute),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LazyColumn(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                // Right goes to the options bar (Empty trash); the other directions are left to Compose.
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown || event.key != Key.DirectionRight) return@onPreviewKeyEvent false
                    optionsEntry.enter?.invoke()
                    true
                },
            contentPadding = PaddingValues(horizontal = ThorDimens.ScrollBleed, vertical = ListEdge),
            verticalArrangement = Arrangement.spacedBy(2.du),
        ) {
            itemsIndexed(items, key = { _, it -> it.file.path }) { index, item ->
                TrashRow(
                    item,
                    files,
                    onFocused = {
                        files.trashFocus = index
                        area.value = FocusArea.List
                    },
                    modifier = if (index == files.trashFocus.coerceIn(0, items.lastIndex)) Modifier.focusEntry(entry) else Modifier,
                )
            }
        }
    }
}

@Composable
private fun TrashRow(item: TrashItem, files: FilesController, onFocused: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.GameRow.shape()
    val info = item.info
    val detail = buildList {
        add(files.originText(item)?.let { L10n.s(R.string.files_from, it) } ?: L10n.s(R.string.files_origin_unknown_on, files.storageLabel(item)))
        if (info != null) {
            add(FolderListing.formatDate(info.deletedAt))
            add(FileNames.human(info.size))
        }
    }.joinToString(" · ")
    Row(
        modifier
            .fillMaxWidth()
            .focusRing(shape)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .controllerClickable(interaction, { files.openTrashMenu(item) })
            .padding(horizontal = 14.du, vertical = 6.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.du),
    ) {
        if (item.isDir) FolderIcon(30.du) else Spacer(Modifier.size(30.du))
        Column(Modifier.weight(1f)) {
            BasicText(info?.name ?: item.file.name, style = ThorType.style(16, FontWeight.SemiBold, ThorColors.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(detail, style = ThorType.style(12, color = ThorColors.Mute), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The menu of one Trash item: Restore, Empty trash, Close. */
@Composable
private fun TrashItemPanel(item: TrashItem, files: FilesController, onClose: () -> Unit, modifier: Modifier) {
    val lines = listOf(files.originText(item)?.let { L10n.s(R.string.files_from_cap, it) } ?: L10n.s(R.string.files_origin_unknown_ask), L10n.s(R.string.files_on, files.storageLabel(item)))
    val buttons = listOf<Pair<String, () -> Unit>>(
        L10n.s(R.string.files_restore) to { files.restore(item) },
        L10n.s(R.string.files_empty_trash) to files::askEmpty,
        L10n.s(R.string.hint_close) to onClose,
    )
    PanelWithButtons(L10n.s(R.string.files_label_trash), item.info?.name ?: item.file.name, lines, buttons, focusKey = item, modifier = modifier)
}

/** Empty trash asks first: what will be deleted per storage, items of unknown origin by name. Cancel has the focus. */
@Composable
private fun EmptyTrashPanel(items: List<TrashItem>, files: FilesController, onClose: () -> Unit, modifier: Modifier) {
    val lines = buildList {
        for ((root, group) in items.groupBy { it.storageRoot }) {
            val bytes = group.sumOf { it.info?.size ?: 0L }
            add(L10n.s(if (group.any { it.info == null }) R.string.trash_group_more else R.string.trash_group, files.storageLabel(group.first()), L10n.p(R.plurals.items_count, group.size, group.size), FileNames.human(bytes)))
        }
        val unknown = items.filter { it.info == null }
        if (unknown.isNotEmpty()) add(L10n.s(R.string.trash_origin_unknown_list, unknown.take(4).joinToString(", ") { it.file.name }) + if (unknown.size > 4) L10n.s(R.string.and_n_more, unknown.size - 4) else "")
        add(L10n.s(R.string.files_cant_undo))
    }
    val buttons = listOf<Pair<String, () -> Unit>>(
        L10n.s(R.string.hint_cancel) to onClose,
        L10n.p(R.plurals.trash_delete_for_good, items.size, items.size) to files::confirmEmpty,
    )
    PanelWithButtons(L10n.s(R.string.files_label_empty_trash), L10n.s(R.string.files_delete_everything_q), lines, buttons, focusKey = items, modifier = modifier)
}

/** A special place (emulator data, the library, Azahar, ThorBro/) asks first: a warning, not a block. Cancel has the focus. */
@Composable
private fun ProtectionAskPanel(ask: FilesController.ProtectionAsk, files: FilesController, onClose: () -> Unit, modifier: Modifier) {
    val buttons = listOf<Pair<String, () -> Unit>>(
        L10n.s(R.string.hint_cancel) to onClose,
        ask.goLabel to {
            files.confirmProtectionAsk()
            onClose()
        },
    )
    PanelWithButtons(L10n.s(R.string.files_label_careful), ask.title, ask.lines, buttons, focusKey = ask, modifier = modifier)
}

/**
 * Move to Trash asks first, for touch and controller alike, so one stray tap or press moves nothing.
 * Cancel has the focus.
 */
@Composable
private fun MoveToTrashPanel(items: List<File>, files: FilesController, onClose: () -> Unit, modifier: Modifier) {
    val title = items.singleOrNull()?.let { L10n.s(R.string.trash_move_one_q, it.name) } ?: L10n.s(R.string.trash_move_n_q, items.size)
    val lines = buildList {
        if (items.size > 1) add(items.take(3).joinToString(", ") { it.name } + if (items.size > 3) L10n.s(R.string.and_n_more, items.size - 3) else "")
        addAll(Protection.warnings(items, null, files.roots))
        add(L10n.p(R.plurals.trash_restore_puts_back, items.size))
    }
    val buttons = listOf<Pair<String, () -> Unit>>(
        L10n.s(R.string.hint_cancel) to onClose,
        L10n.s(R.string.files_move_to_trash) to {
            files.confirmTrash()
            onClose()
        },
    )
    PanelWithButtons(L10n.s(R.string.files_label_move_to_trash), title, lines, buttons, focusKey = items, modifier = modifier)
}

/** Properties of the selection, where the menu was: size (folders counted in the background), contents, place. */
@Composable
private fun PropertiesPanel(props: Properties, onClose: () -> Unit, modifier: Modifier) {
    val close = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusSoon(close) }
    val totals = props.totals
    val lines = buildList {
        add(L10n.s(R.string.props_in) to props.location)
        add(L10n.s(R.string.props_size) to if (totals == null) L10n.s(R.string.props_counting) else L10n.s(R.string.props_size_value, FileNames.human(totals.bytes), String.format(Locale.ROOT, "%,d", totals.bytes)))
        if (totals != null && (totals.folders > 0 || props.items.size > 1)) {
            add(L10n.s(R.string.props_contains) to L10n.s(R.string.props_contains_value, L10n.p(R.plurals.files_count, totals.files, totals.files), L10n.p(R.plurals.folders_count, totals.folders, totals.folders)))
        }
        props.modified?.let { add(L10n.s(R.string.files_col_changed) to FolderListing.formatDate(it)) }
    }
    Column(
        modifier
            .width(370.du)
            .panel(ThorShapes.PcCard, background = ThorColors.Panel, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
            // Focus stays on Close.
            .onPreviewKeyEvent { it.key.direction() != null }
            .padding(horizontal = 12.du, vertical = 14.du),
        verticalArrangement = Arrangement.spacedBy(6.du),
    ) {
        BasicText(L10n.s(R.string.props_label), Modifier.padding(start = 10.du), style = ThorType.style(13, color = ThorColors.Mute))
        BasicText(props.title, Modifier.padding(start = 10.du, bottom = 4.du), style = ThorType.style(17, FontWeight.SemiBold, ThorColors.Ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
        for ((label, value) in lines) {
            Row(Modifier.padding(start = 10.du), horizontalArrangement = Arrangement.spacedBy(10.du)) {
                BasicText(label, Modifier.width(80.du), style = ThorType.style(13, color = ThorColors.Mute))
                BasicText(value, style = ThorType.style(14, color = ThorColors.Ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        MenuItem(L10n.s(R.string.hint_close), onClose, Modifier.padding(top = 10.du).focusRequester(close))
    }
}

@Composable
private fun MenuItem(label: String, onActivate: () -> Unit, modifier: Modifier, dimmed: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.GameRow.shape()
    Box(
        modifier
            .fillMaxWidth()
            .focusRing(shape)
            .controllerClickable(interaction, onActivate)
            .padding(horizontal = 16.du, vertical = 10.du),
    ) {
        BasicText(label, style = ThorType.style(17, FontWeight.SemiBold, if (dimmed) ThorColors.Mute else ThorColors.Ink), maxLines = 1)
    }
}

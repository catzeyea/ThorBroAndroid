package dev.catzeyea.thorbro.android.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.art.CoverLoader
import dev.catzeyea.thorbro.android.saves.Backup
import dev.catzeyea.thorbro.android.saves.EmulatorRunning
import dev.catzeyea.thorbro.android.saves.EmulatorSpec
import dev.catzeyea.thorbro.android.saves.Ps2MemoryCard
import dev.catzeyea.thorbro.android.saves.SaveBackups
import dev.catzeyea.thorbro.android.saves.SaveEntry
import dev.catzeyea.thorbro.android.saves.UsageAccess
import dev.catzeyea.thorbro.android.ui.components.ButtonGlyph
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.EnterFrom
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.LocalScreenTransition
import dev.catzeyea.thorbro.android.ui.components.OptionButton
import dev.catzeyea.thorbro.android.ui.components.OptionItem
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.controllerClickable
import dev.catzeyea.thorbro.android.ui.components.entrance
import dev.catzeyea.thorbro.android.ui.components.focusRing
import dev.catzeyea.thorbro.android.ui.components.hardShadow
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.components.rememberScreenTransition
import dev.catzeyea.thorbro.android.ui.components.screenTransition
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.FocusHold
import dev.catzeyea.thorbro.android.ui.navigation.GridNavigation
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.SectionGridNavigation
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.navigation.focusEntry
import dev.catzeyea.thorbro.android.ui.navigation.tryFocus
import dev.catzeyea.thorbro.android.ui.theme.LocalMotion
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------------------------------------------------------------------------------------------
// Dates and placeholders
// ---------------------------------------------------------------------------------------------

/** "22.11." for a tile. */
private fun shortDate(time: Long): String = SimpleDateFormat("dd.MM.", Locale.ROOT).format(Date(time))

/** "Today, 16:52" or "22.11.2026, 21:10" for the backup list. */
fun backupLabel(time: Long, now: Long = System.currentTimeMillis()): String {
    val day = { t: Long -> Calendar.getInstance().apply { timeInMillis = t }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) } }
    val clock = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(time))
    return if (day(time) == day(now)) L10n.s(R.string.saves_today, clock) else SimpleDateFormat("dd.MM.yyyy, HH:mm", Locale.ROOT).format(Date(time))
}

/** "Cult of the Lamb" -> "CO", "Hades" -> "H" (first letters of the first two words). */
fun initials(name: String): String =
    name.split(' ', '-', ':', '_').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }

/**
 * The line under a memory card's tile: "1 game", "3 games", "no games" (formatted, nothing on it),
 * "empty" (never formatted) or "can't read this card". Null for every other save.
 */
fun cardSummary(save: SaveEntry): String? = when (save.cardStatus) {
    null -> null
    Ps2MemoryCard.Status.Formatted -> if (save.contents.isEmpty()) L10n.s(R.string.saves_no_games) else SaveNoun.Game.count(save.contents.size)
    Ps2MemoryCard.Status.Unformatted, Ps2MemoryCard.Status.Unreadable -> save.backUpNote
}

/** The picture of a save: a drawn memory card for a card (slot number from its name), else the game's cover. */
@Composable
private fun SaveCover(save: SaveEntry, cover: CoverRef?, loader: CoverLoader, size: Dp) {
    if (save.cardStatus != null) {
        MemoryCardArt(CARD_NUMBER.find(save.name)?.groupValues?.get(1), size)
    } else {
        CoverImage(save.name, cover, loader, size)
    }
}

/** "PS2 Memory Card 2" -> "2". */
private val CARD_NUMBER = Regex(" ([0-9]+)$")

private val PLACEHOLDER_COLORS get() = listOf(ThorColors.Sage, ThorColors.Orange, ThorColors.Danger, Color(0xFFD9CFA8), Color(0xFF8FA7A0), Color(0xFFC9A27E))

/**
 * A square cover: iiSU's icon if there is one, else initials on a colour. The first frame draws
 * what is in memory (or the initials); a missing cover is loaded in the background and swapped in.
 */
@Composable
fun CoverImage(name: String, cover: CoverRef?, loader: CoverLoader, size: Dp) {
    val bitmap by produceState(cover?.let { loader.cached(it.key) }, cover) {
        if (value == null && cover != null) value = loader.load(cover.file, cover.key)
    }
    val shape = ThorShapes.GameRow.shape()
    Box(Modifier.size(size).clip(shape), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().background(PLACEHOLDER_COLORS[Math.floorMod(name.hashCode(), PLACEHOLDER_COLORS.size)]), contentAlignment = Alignment.Center) {
                Text(initials(name), style = ThorType.style(40, FontWeight.Bold, ThorColors.OnAccent))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// The tab: level 1 console cards, level 2 the games of one console
// ---------------------------------------------------------------------------------------------

/** Width of the Saves focus outline on covers and console cards (thicker than elsewhere, so it shows on a picture). */
private val SavesFocusWidth = 4.dp

/** Width of the options bar on level 2 (a bit wider than in Files, for "Mark games with X" and "Mark cards with X"). */
private const val SAVES_OPTIONS_WIDTH = 170

/**
 * Saves tab. Level 1: one card per console; A opens it. Level 2: the console's games as covers and
 * the options bar on the right; A opens a game, X marks it, B clears the marks and then goes back to
 * level 1 (focus on the console it came from). Where the user is lives in [SavesController.browse].
 */
@Composable
fun SavesScreen(state: AppUiState, saves: SavesController, entry: FocusRequester, actions: AppActions) {
    LaunchedEffect(Unit) { saves.refreshIfStale() }
    val open by remember { derivedStateOf { saves.browse.open } }
    DisposableEffect(Unit) { onDispose { saves.optionsFocused = false } }

    // A new level takes focus once it is composed: the card or cover remembered for it. (Requesting
    // it right on the key press would still find the old level's element and lose focus with it.)
    LaunchedEffect(open) { focusSoon(entry) }

    // B: clear the marks, else back to level 1.
    val back: () -> Boolean = { saves.back() }
    OnControllerKeys { button ->
        when (button) {
            ControllerButton.B -> back()
            ControllerButton.X -> {
                // Level 1 (console cards): back up everything in one go.
                if (saves.browse.open == null) {
                    saves.backUpAll()
                    return@OnControllerKeys true
                }
                val console = saves.consoles.firstOrNull { it.console == saves.browse.open } ?: return@OnControllerKeys false
                if (!saves.optionsFocused) {
                    saves.browse.shown(console).getOrNull(saves.browse.focusIndex(console))?.let { saves.toggleMark(it) }
                }
                true
            }
            else -> false
        }
    }
    val canGoBack by remember { derivedStateOf { saves.browse.canGoBack } }
    BackHandler(enabled = state.subScreen == null && canGoBack) { back() }

    val problem = saves.problem
    if (problem != null) return EmptySaves(state, problem, actions)
    val consoles = saves.consoles
    if (consoles.isEmpty()) {
        // First load still running (about 1.4 s on the Thor): say so instead of showing an empty tab (issue #105).
        if (saves.loading) {
            Column(Modifier.fillMaxSize()) {
                if (!state.allFilesAccess) AccessBanner(actions)
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(L10n.s(R.string.saves_searching), style = ThorType.small())
                }
            }
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        if (!state.allFilesAccess) AccessBanner(actions)
        val console = consoles.firstOrNull { it.console == open }
        // A on a console: its games grow into place. B: the cards shrink back into place (ThorMotion.kt).
        val level = rememberScreenTransition(open, LocalMotion.current) { old, new ->
            when {
                old == null && new != null -> EnterFrom.Deeper
                old != null && new == null -> EnterFrom.Back
                else -> null
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().screenTransition(level)) {
            CompositionLocalProvider(LocalScreenTransition provides level) {
                if (console == null) {
                    ConsoleCards(consoles, saves, entry, onOpen = { card ->
                        if (card.canOpen) saves.browse = saves.browse.open(card)
                    })
                } else {
                    ConsoleGames(console, saves, entry, actions, onBack = { back() })
                }
            }
        }
        if (saves.notes.isNotEmpty()) Text(saves.notes.joinToString(" "), style = ThorType.small())
    }
}

/** D-pad keys as grid directions (null for other keys). */
private fun Key.gridDirection(): GridNavigation.Direction? = when (this) {
    Key.DirectionUp -> GridNavigation.Direction.Up
    Key.DirectionDown -> GridNavigation.Direction.Down
    Key.DirectionLeft -> GridNavigation.Direction.Left
    Key.DirectionRight -> GridNavigation.Direction.Right
    else -> null
}

// --- Level 1 -------------------------------------------------------------------------------------

/**
 * Level 1: the console cards in a fixed grid (4 columns, 5 when the Other card is there), filling the
 * tab without scrolling. The D-pad moves by card ([GridNavigation]); up from the first row goes to
 * the tab bar. Cards that can't be opened are pale but can take focus, so their status can be read.
 */
@Composable
private fun ConsoleCards(consoles: List<ConsoleSaves>, saves: SavesController, entry: FocusRequester, onOpen: (ConsoleSaves) -> Unit) {
    val columns = if (consoles.size > 8) 5 else 4
    val requesters = remember(consoles.size) { List(consoles.size) { FocusRequester() } }
    val focusIndex by remember(consoles) { derivedStateOf { consoles.indexOfFirst { it.console == saves.browse.consoleFocus }.coerceAtLeast(0) } }
    // The card focus goes to when this level is shown: other cards' focus events don't count until it has it.
    val hold = remember { FocusHold().apply { hold(focusIndex) } }
    // Rows share the height when it is enough; when it is not (font scale, "All files access" banner)
    // they keep the height their content needs and the grid scrolls instead of clipping the cards.
    val rowCount = (consoles.size + columns - 1) / columns
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val rowMin = ((maxHeight - ThorDimens.ScrollBleed * 2 - 20.du * (rowCount - 1)) / rowCount).coerceAtLeast(0.du)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val direction = event.key.gridDirection() ?: return@onPreviewKeyEvent false
                hold.release()
                when (val step = GridNavigation.step(focusIndex, consoles.size, columns, direction)) {
                    GridNavigation.Step.LeaveUp -> false
                    is GridNavigation.Step.To -> {
                        requesters[step.index].tryFocus()
                        true
                    }
                    else -> true
                }
            }
            .padding(ThorDimens.ScrollBleed),
        verticalArrangement = Arrangement.spacedBy(20.du),
    ) {
        consoles.chunked(columns).forEachIndexed { row, chunk ->
            Row(Modifier.heightIn(min = rowMin).height(IntrinsicSize.Min).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.du)) {
                chunk.forEachIndexed { column, card ->
                    val index = row * columns + column
                    ConsoleCard(
                        card,
                        onOpen = { onOpen(card) },
                        onFocused = {
                            saves.optionsFocused = false
                            if (hold.accept(index)) saves.browse = saves.browse.focusConsole(card.console)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .entrance(index)
                            .focusRequester(requesters[index])
                            // focusEntry: on the first visit the cards appear only after the scan, later than the tab.
                            .then(if (index == focusIndex) Modifier.focusEntry(entry) else Modifier),
                    )
                }
                repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    }
}

/** A console card: picture ([ConsoleArt]), name, its emulators and "x of y backed up". */
@Composable
private fun ConsoleCard(card: ConsoleSaves, onOpen: () -> Unit, onFocused: () -> Unit, modifier: Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.PcCard.shape()
    var focused by remember { mutableStateOf(false) }
    val usable = card.canOpen
    Column(
        modifier
            .focusRing(shape, outside = true, width = SavesFocusWidth, press = usable, glow = usable)
            .hardShadow(ThorShapes.PcCardShadow, shape)
            .background(ThorColors.Panel, shape)
            .border(ThorDimens.Outline, if (usable) ThorColors.InkLine else ThorColors.InkHairline, shape)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .controllerClickable(interaction, onOpen)
            .padding(horizontal = 18.du, vertical = 16.du),
        verticalArrangement = Arrangement.spacedBy(8.du),
    ) {
        val pale = if (usable) Modifier else Modifier.alpha(0.45f)
        ConsoleArt(card.console, 96.du, pale)
        NamePill(card.console.label, focused, size = 20, maxLines = 1, modifier = pale)
        if (card.emulatorNames.isNotEmpty()) {
            Text(card.emulatorNames, style = ThorType.style(14, color = ThorColors.Body), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = pale)
        }
        Spacer(Modifier.weight(1f))
        val statusColor = when {
            !usable -> ThorColors.Mute
            card.status == L10n.s(R.string.saves_location_not_found) -> ThorColors.Orange
            card.total > 0 && card.backedUp == card.total -> ThorColors.Sage
            else -> ThorColors.Mute
        }
        Text(card.status, style = ThorType.style(14, FontWeight.SemiBold, statusColor), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A name that sits on a light pill with dark text while its card or cover has focus. The padding is
 * the same with and without the pill, so nothing moves when focus comes or goes.
 */
@Composable
private fun NamePill(text: String, focused: Boolean, size: Int, maxLines: Int, modifier: Modifier = Modifier) {
    val shape = ThorShapes.StatusChip.shape()
    Text(
        text,
        style = ThorType.style(size, FontWeight.Bold, if (focused) ThorColors.OnAccent else ThorColors.Ink),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .then(if (focused) Modifier.background(ThorColors.Ink, shape) else Modifier)
            .padding(horizontal = 8.du, vertical = 2.du),
    )
}

// --- Level 2 -------------------------------------------------------------------------------------

/** How focus goes from the options bar back into the grid (Left), and from the grid into the bar (Right). */
private class LevelEntries {
    var grid: (() -> Boolean)? = null
    var options: (() -> Boolean)? = null
}

/** Level 2: title row, the console's games as covers (in sections per emulator), the options bar on the right. */
@Composable
private fun ConsoleGames(console: ConsoleSaves, saves: SavesController, entry: FocusRequester, actions: AppActions, onBack: () -> Unit) {
    val entries = remember { LevelEntries() }
    val shown = console.saves
    Row(Modifier.fillMaxSize().padding(bottom = 6.du), horizontalArrangement = Arrangement.spacedBy(18.du)) {
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.du)) {
            TitleRow(console, shown.size, saves, onBack)
            val missing = saves.missingFiles.filter { m -> console.groups.any { it.emulator == m.emulator } }
            if (missing.isNotEmpty()) {
                Column(Modifier.padding(horizontal = ThorDimens.ScrollBleed)) {
                    missing.forEach { Text("⚠ ${it.text}", style = ThorType.style(14, color = ThorColors.Orange), maxLines = 2) }
                }
            }
            if (shown.isEmpty()) {
                EmptyConsole(console)
            } else {
                GamesGrid(console, saves, entry, actions, entries)
            }
        }
        SavesOptionsBar(console, shown, saves, entry, actions, entries, Modifier.width(SAVES_OPTIONS_WIDTH.du).fillMaxHeight())
    }
}

/**
 * "‹ B  Switch · Eden, Eden Duo, Peanuts · 15 games · 2 marked" ("2 cards" on PS2). "‹ B" is B for
 * touch (it can't take focus).
 */
@Composable
private fun TitleRow(console: ConsoleSaves, games: Int, saves: SavesController, onBack: () -> Unit) {
    val marked by remember { derivedStateOf { saves.browse.marked.size } }
    Row(
        Modifier.fillMaxWidth().padding(start = ThorDimens.ScrollBleed, end = ThorDimens.ScrollBleed, top = 2.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.du),
    ) {
        Row(
            Modifier
                .border(ThorDimens.Outline, ThorColors.InkSoft, ThorShapes.StatusChip.shape())
                .pointerInput(Unit) { detectTapGestures { onBack() } }
                .padding(start = 10.du, end = 6.du, top = 3.du, bottom = 3.du),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.du),
        ) {
            Text("‹", style = ThorType.style(20, FontWeight.Bold))
            ButtonGlyph("B", diameter = 24.du, fontSize = 13)
        }
        Text(console.console.label, style = ThorType.style(24, FontWeight.Bold), maxLines = 1)
        val parts = listOfNotNull(
            console.emulatorNames.takeIf { it.isNotEmpty() },
            console.noun.count(games),
            L10n.s(R.string.saves_marked, marked).takeIf { marked > 0 },
        )
        Text(parts.joinToString(" · "), style = ThorType.style(16, color = ThorColors.Mute), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (saves.busy) Text(L10n.s(R.string.saves_working), style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange))
    }
}

/** Level 2 without games: why (no saves yet, or the save location was not found). */
@Composable
private fun EmptyConsole(console: ConsoleSaves) {
    val missing = console.groups.filter { it.missing }
    Column(Modifier.fillMaxSize().padding(24.du), verticalArrangement = Arrangement.spacedBy(10.du)) {
        if (missing.isNotEmpty()) {
            Text(missing.joinToString { it.emulator.label } + L10n.s(R.string.saves_location_not_found_suffix), style = ThorType.style(20, FontWeight.Bold, ThorColors.Orange))
            Text(L10n.s(R.string.saves_choose_folder_body), style = ThorType.style(16, color = ThorColors.Body))
        } else if (console.noun == SaveNoun.Card) {
            Text(L10n.s(R.string.saves_no_cards), style = ThorType.style(22, FontWeight.Bold))
            Text(L10n.s(R.string.saves_no_cards_body), style = ThorType.style(16, color = ThorColors.Body))
        } else {
            Text(L10n.s(R.string.saves_none), style = ThorType.style(22, FontWeight.Bold))
            Text(L10n.s(R.string.saves_none_body), style = ThorType.style(16, color = ThorColors.Body))
        }
    }
}

/** Room a section heading takes above its first row of covers (heading and the gap below it). */
private const val HEADING_ROOM = 56

/**
 * The covers, in one section per emulator ([ConsoleSaves.sections]). With saves from two or more
 * emulators each section has a heading (emulator, line, "n games") that can't take focus; with one
 * there is none and it is a plain grid. The same game in two emulators shows up once in each section.
 *
 * Not a lazy grid: a console has a few dozen saves, and with every cover composed each one has its
 * focus requester, so the D-pad never waits for a cover to be created; the scrolling column brings
 * the focused cover into view. The D-pad moves by cover ([SectionGridNavigation]), over a heading
 * into the section before or after; up from the first row goes to the tab bar, right from the last
 * column into the options bar, left from the first column stays.
 */
@Composable
private fun GamesGrid(console: ConsoleSaves, saves: SavesController, entry: FocusRequester, actions: AppActions, entries: LevelEntries) {
    val sections = console.sections
    val headings = console.showsHeadings
    val all = remember(console) { sections.flatMap { it.saves } }
    val sizes = remember(console) { sections.map { it.saves.size } }
    val requesters = remember(console) { List(all.size) { FocusRequester() } }
    val focusIndex by remember(console) { derivedStateOf { saves.browse.focusIndex(console).coerceAtLeast(0) } }
    // The cover focus goes to when the grid is shown: other covers' focus events don't count until it has it.
    val hold = remember(console) { FocusHold().apply { hold(focusIndex) } }
    val gap = 20.du
    val bleed = ThorDimens.ScrollBleed

    // A reload (issue #205) can move the focused cover to another row, where it is composed anew and
    // loses focus: give it back. Read while composing, before the old cover is gone.
    val gridFocus = remember { BooleanArray(1) }
    val hadFocus = remember(console) { gridFocus[0] }
    LaunchedEffect(console) {
        if (!hadFocus) return@LaunchedEffect
        withFrameNanos { }
        requesters.getOrNull(focusIndex)?.tryFocus()
    }

    fun focusCell(target: Int) {
        hold.release()
        saves.browse = saves.browse.focusGame(all[target].key)
        requesters[target].tryFocus()
    }

    DisposableEffect(entries, console) {
        val enter = {
            if (all.isNotEmpty()) focusCell(focusIndex.coerceIn(0, all.size - 1))
            all.isNotEmpty()
        }
        entries.grid = enter
        onDispose { if (entries.grid === enter) entries.grid = null }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = ((maxWidth - bleed * 2 + gap) / (TILE + gap)).toInt().coerceAtLeast(1)
        val cell = (maxWidth - bleed * 2 - gap * (columns - 1)) / columns
        Column(
            Modifier
                .fillMaxSize()
                .onFocusChanged { gridFocus[0] = it.hasFocus }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val direction = event.key.gridDirection() ?: return@onPreviewKeyEvent false
                    hold.release()
                    when (val step = SectionGridNavigation.step(focusIndex, sizes, columns, direction)) {
                        GridNavigation.Step.LeaveUp -> false
                        GridNavigation.Step.LeaveLeft, GridNavigation.Step.Stay -> true
                        GridNavigation.Step.LeaveRight -> {
                            entries.options?.invoke()
                            true
                        }
                        is GridNavigation.Step.To -> {
                            focusCell(step.index)
                            true
                        }
                    }
                }
                .verticalScroll(rememberScrollState())
                .padding(start = bleed, top = bleed, end = bleed, bottom = 40.du),
            verticalArrangement = Arrangement.spacedBy(16.du),
        ) {
            var start = 0
            for (section in sections) {
                val first = start
                if (headings) SectionHeading(section.emulator, section.saves.size)
                section.saves.chunked(columns).forEachIndexed { row, chunk ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        chunk.forEachIndexed { column, save ->
                            val index = first + row * columns + column
                            key(save.key) {
                                val isEntry by remember(index, console) { derivedStateOf { focusIndex == index } }
                                val marked by remember(save.key) { derivedStateOf { save.key in saves.browse.marked } }
                                SaveTile(
                                    save,
                                    entranceIndex = index,
                                    saves.coverFiles[save.key],
                                    saves.covers,
                                    size = cell,
                                    marked = marked,
                                    // The first row of a section also brings its heading into view.
                                    headroom = if (headings && row == 0) HEADING_ROOM.du else 0.dp,
                                    onOpen = { actions.onOpenSubScreen(SubScreen.SaveGame(save.key)) },
                                    onToggleMark = { saves.toggleMark(save) },
                                    onFocused = {
                                        saves.optionsFocused = false
                                        if (hold.accept(index)) saves.browse = saves.browse.focusGame(save.key)
                                    },
                                    modifier = Modifier.focusRequester(requesters[index]).then(if (isEntry) Modifier.focusEntry(entry) else Modifier),
                                )
                            }
                        }
                    }
                }
                start += section.saves.size
            }
        }
    }
}

/** Heading of an emulator's section: its name on a pill in its colour, a thin line, "n games" (or "n cards"). Can't take focus. */
@Composable
private fun SectionHeading(emulator: EmulatorSpec, games: Int) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.du),
    ) {
        Text(
            emulator.label,
            style = ThorType.style(18, FontWeight.Bold, ThorColors.OnAccent),
            maxLines = 1,
            modifier = Modifier
                .background(emulatorColor(emulator), ThorShapes.StatusChip.shape())
                .padding(horizontal = 14.du, vertical = 4.du),
        )
        Box(Modifier.weight(1f).height(1.5.dp).background(ThorColors.InkHairline))
        Text(emulator.noun.count(games), style = ThorType.style(15, color = ThorColors.Mute), maxLines = 1)
    }
}

private val TILE: Dp @Composable get() = 150.du

/**
 * A game: cover, name, last backup. A memory card has the same tile, with what is on it ("1 game",
 * "empty") on a small label in the cover's bottom corner ([CardLabel]), not in the picture itself,
 * so [MemoryCardArt] stays replaceable. Focus: a 4 dp light outline directly outside the cover (it keeps
 * its size) and the name on a light pill. Marked: an orange outline on the cover's edge and an orange
 * check circle in its top-right corner, so focus and mark show at the same time. On focus the whole
 * tile (and [headroom] above it, for a section heading) is scrolled into view.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SaveTile(
    save: SaveEntry,
    entranceIndex: Int,
    cover: CoverRef?,
    loader: CoverLoader,
    size: Dp,
    marked: Boolean,
    headroom: Dp,
    onOpen: () -> Unit,
    onToggleMark: () -> Unit,
    onFocused: () -> Unit,
    modifier: Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.GameRow.shape()
    var focused by remember { mutableStateOf(false) }
    val viewRequester = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var tileSize by remember { mutableStateOf(IntSize.Zero) }
    Column(
        Modifier
            .width(size)
            .entrance(entranceIndex)
            .bringIntoViewRequester(viewRequester)
            .onSizeChanged { tileSize = it },
        verticalArrangement = Arrangement.spacedBy(4.du),
    ) {
        Box(
            modifier
                .focusRing(shape, outside = true, width = SavesFocusWidth)
                .drawWithContent {
                    drawContent()
                    if (marked) drawMark(shape)
                }
                .hardShadow(ThorShapes.PcCardShadow, shape)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) {
                        onFocused()
                        // Name, date and the outline outside the cover stay on screen too.
                        val margin = with(density) { SavesFocusWidth.toPx() * 2 }
                        val above = with(density) { headroom.toPx() }
                        val area = Rect(-margin, -margin - above, tileSize.width + margin, tileSize.height + margin)
                        scope.launch { viewRequester.bringIntoView(area) }
                    }
                }
                .controllerClickable(interaction, onOpen, onLongPress = onToggleMark)
                .border(ThorDimens.Outline, ThorColors.InkLine, shape),
        ) {
            SaveCover(save, cover, loader, size)
            cardSummary(save)?.let { CardLabel(it, save.canBackUp, Modifier.align(Alignment.BottomStart).padding(10.du)) }
        }
        // Keeps the name clear of the cover's hard shadow and the focus outline.
        Spacer(Modifier.height(8.dp))
        NamePill(save.name, focused, size = 15, maxLines = 2)
        EmulatorChip(save.emulator.label, Modifier.padding(start = 8.du))
        val last = save.lastBackup
        Text(
            when {
                last == null -> L10n.s(R.string.saves_no_backup_yet)
                save.changed -> L10n.s(R.string.saves_changed_since, shortDate(last))
                else -> "✓ ${shortDate(last)}"
            },
            style = ThorType.style(
                13,
                color = when {
                    last == null -> ThorColors.Mute
                    save.changed -> ThorColors.Orange
                    else -> ThorColors.Sage
                },
            ),
            modifier = Modifier.padding(start = 8.du),
        )
    }
}

/** The emulator of a save as a small outlined chip under the title (same chip as on the game's detail screen, smaller). */
@Composable
private fun EmulatorChip(label: String, modifier: Modifier = Modifier) {
    Text(
        label,
        style = ThorType.style(12, FontWeight.SemiBold, ThorColors.Body),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .border(ThorDimens.Outline, ThorColors.InkSoft, ThorShapes.StatusChip.shape())
            .padding(horizontal = 8.du, vertical = 1.du),
    )
}

/** What is on a memory card, on its cover: light for a card that can be backed up, faint for an empty or unreadable one. */
@Composable
private fun CardLabel(text: String, usable: Boolean, modifier: Modifier) {
    val shape = ThorShapes.StatusChip.shape()
    Text(
        text,
        style = ThorType.style(13, FontWeight.SemiBold, if (usable) ThorColors.OnAccent else ThorColors.Ink),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(if (usable) ThorColors.Ink else ThorColors.Panel, shape)
            .border(ThorDimens.Outline, if (usable) ThorColors.Ink else ThorColors.InkLine, shape)
            .padding(horizontal = 8.du, vertical = 2.du),
    )
}

/** The mark of a cover: an orange outline on the edge and an orange check circle in the top-right corner. */
private fun DrawScope.drawMark(shape: Shape) {
    val ring = 3.dp.toPx()
    val inset = ring / 2
    val outline = shape.createOutline(Size(size.width - ring, size.height - ring), layoutDirection, this)
    translate(inset, inset) { drawOutline(outline, ThorColors.Orange, style = Stroke(ring)) }
    val radius = 13.dp.toPx()
    val center = Offset(size.width - radius - 6.dp.toPx(), radius + 6.dp.toPx())
    drawCircle(ThorColors.Orange, radius, center)
    drawCircle(ThorColors.OnAccent, radius, center, style = Stroke(2.dp.toPx()))
    val check = Path().apply {
        moveTo(center.x - radius * 0.45f, center.y + radius * 0.02f)
        lineTo(center.x - radius * 0.1f, center.y + radius * 0.38f)
        lineTo(center.x + radius * 0.48f, center.y - radius * 0.32f)
    }
    drawPath(check, ThorColors.OnAccent, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/**
 * The options bar of level 2: Back up (n), Restore, Mark all,
 * Choose folder (only for emulators with saves next to the ROMs). Up/Down move between the buttons
 * and stop at the ends, Left goes back to the covers, Right stays. B is handled by [SavesScreen].
 */
@Composable
private fun SavesOptionsBar(
    console: ConsoleSaves,
    shown: List<SaveEntry>,
    saves: SavesController,
    entry: FocusRequester,
    actions: AppActions,
    entries: LevelEntries,
    modifier: Modifier,
) {
    val browse = saves.browse
    val targets = browse.backupTargets(console)
    val restore = browse.restoreTarget(console)
    val items = buildList {
        add(OptionItem(if (targets.isEmpty()) L10n.s(R.string.hint_back_up) else L10n.s(R.string.saves_back_up_n, targets.size), active = false, enabled = targets.isNotEmpty() && !saves.busy, onClick = {
            saves.backUpMany(saves.browse.backupTargets(console))
        }))
        add(OptionItem(L10n.s(R.string.saves_restore_short), active = false, enabled = restore != null, onClick = {
            saves.browse.restoreTarget(console)?.let { actions.onOpenSubScreen(SubScreen.SaveGame(it.key)) }
        }))
        add(OptionItem(L10n.s(R.string.files_mark_all), active = false, enabled = shown.isNotEmpty() && !browse.allShownMarked(console), onClick = {
            saves.browse = saves.browse.markAll(console)
        }))
        console.groups.firstOrNull { it.canChooseFolder }?.let { group ->
            add(OptionItem(L10n.s(R.string.hint_choose_folder), active = false, onClick = {
                saves.chooserDir = null
                actions.onOpenSubScreen(SubScreen.ChooseSaveFolder(group.emulator.packageName))
            }))
        }
    }
    val requesters = remember { List(4) { FocusRequester() } }
    // The button focused last: where D-pad Right from the covers comes back to.
    val last = remember { mutableIntStateOf(0) }
    val count by rememberUpdatedState(items.size)
    DisposableEffect(entries) {
        val enter = { requesters[last.intValue.coerceIn(0, count - 1)].tryFocus() }
        entries.options = enter
        onDispose { if (entries.options === enter) entries.options = null }
    }
    Column(
        modifier
            .panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                val current = last.intValue.coerceIn(0, items.size - 1)
                when (event.key) {
                    Key.DirectionUp -> if (current > 0) requesters[current - 1].tryFocus()
                    Key.DirectionDown -> if (current < items.size - 1) requesters[current + 1].tryFocus()
                    Key.DirectionLeft -> entries.grid?.invoke()
                    Key.DirectionRight -> Unit
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .padding(horizontal = 14.du, vertical = 14.du),
        verticalArrangement = Arrangement.spacedBy(9.du),
    ) {
        Text(L10n.s(R.string.files_side_options), style = ThorType.label(), modifier = Modifier.padding(start = 4.du, bottom = 2.du))
        items.forEachIndexed { index, item ->
            OptionButton(
                item,
                onFocused = {
                    last.intValue = index
                    saves.optionsFocused = true
                },
                modifier = Modifier
                    .focusRequester(requesters[index])
                    // Without covers the first button is the level's first element.
                    .then(if (index == 0 && shown.isEmpty()) Modifier.focusEntry(entry) else Modifier),
            )
            if (index == 0 && targets.isEmpty()) {
                Text(markHint(console.noun), style = ThorType.style(13, color = ThorColors.Mute), modifier = Modifier.padding(start = 4.du))
            }
        }
    }
}

/** The tab when the emulators' folders can't be read at all. */
@Composable
private fun EmptySaves(state: AppUiState, problem: String, actions: AppActions) {
    Box(Modifier.fillMaxSize().panel(ThorShapes.PcCard, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)) {
        Column(Modifier.fillMaxSize().padding(24.du)) {
            if (!state.allFilesAccess) AccessBanner(actions)
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(40.du, Alignment.CenterHorizontally),
            ) {
                Image(painterResource(R.drawable.thorbro_mood_wait_off), contentDescription = null, modifier = Modifier.size(170.du))
                Column(Modifier.widthIn(max = 560.du), verticalArrangement = Arrangement.spacedBy(12.du)) {
                    Text(L10n.s(R.string.saves_none), style = ThorType.style(32, FontWeight.Bold))
                    Text(problem, style = ThorType.style(17, color = ThorColors.Body, lineHeight = 1.45f))
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Game detail
// ---------------------------------------------------------------------------------------------

/**
 * One game: cover, emulator, backups (newest first). A backs up now (also on a backup row),
 * X restores the selected backup (asks first). The selection follows the focus.
 *
 * A memory card also lists the games on it (title, serial, time in the device's time zone) above
 * its backups; the rows only take focus, so the D-pad can scroll a long list. An empty or
 * unreadable card can't be backed up: "Back up now" is greyed out (it still takes focus, A does
 * nothing) with the reason below it.
 */
@Composable
fun SaveGameScreen(key: String, saves: SavesController, entry: FocusRequester, actions: AppActions) {
    val save = saves.byKey(key)
    var selected by remember(key) { mutableIntStateOf(0) }
    OnControllerKeys { button ->
        if (button != ControllerButton.X || save == null) return@OnControllerKeys false
        val backup = save.backups.getOrNull(selected)
        if (save.emulator.canRestore && backup != null && !saves.busy) actions.onOpenSubScreen(SubScreen.ConfirmRestore(save.key, backup.dir.path))
        true
    }
    if (save == null) {
        Text(L10n.s(R.string.saves_gone), style = ThorType.cardTitle())
        return
    }
    // File counts read the backup folders: off the main thread, shown when ready.
    val counts by produceState(emptyMap<String, Int>(), save.backups) {
        value = withContext(Dispatchers.IO) { save.backups.associate { it.dir.path to SaveBackups.fileCount(it.saveDir) } }
    }
    val isCard = save.emulator.noun == SaveNoun.Card
    // The last backup went to the Trash: its row had the focus, so "Back up now" takes it over.
    LaunchedEffect(save.backups.isEmpty()) {
        if (save.backups.isEmpty()) {
            withFrameNanos { }
            entry.tryFocus()
        }
    }
    Row(Modifier.fillMaxSize().padding(bottom = 6.du), horizontalArrangement = Arrangement.spacedBy(24.du)) {
        Column(
            Modifier
                .width(470.du)
                .fillMaxHeight()
                .panel(ThorShapes.SelectedGameCard, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
                .padding(22.du),
            verticalArrangement = Arrangement.spacedBy(14.du),
        ) {
            // Info part scrolls and takes the free height; the buttons below stay pinned. On the Thor's 768x432 dp
            // screen a long emulator warning (Peanuts) plus three buttons does not fit, and the buttons were cut off.
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.du)) {
                Row(horizontalArrangement = Arrangement.spacedBy(18.du), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.hardShadow(ThorShapes.PcCardShadow, ThorShapes.GameRow.shape()).border(ThorDimens.Outline, ThorColors.Ink, ThorShapes.GameRow.shape())) {
                        SaveCover(save, saves.coverFiles[save.key], saves.covers, 130.du)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.du)) {
                        Text(save.name, style = ThorType.style(26, FontWeight.Bold, lineHeight = 1.15f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(
                            save.emulator.label,
                            style = ThorType.style(16, FontWeight.Bold),
                            modifier = Modifier.border(ThorDimens.Outline, ThorColors.InkLine, ThorShapes.StatusChip.shape()).padding(horizontal = 14.du, vertical = 4.du),
                        )
                    }
                }
                Text(
                    L10n.s(if (isCard) R.string.saves_detail_body_card else R.string.saves_detail_body_save),
                    style = ThorType.style(15, color = ThorColors.Body, lineHeight = 1.45f),
                )
                (save.emulator.restoreNote ?: save.emulator.restoreWarning)?.let { Text(it, style = ThorType.style(14, FontWeight.SemiBold, ThorColors.Orange, lineHeight = 1.4f)) }
                if (saves.busy) Text(L10n.s(R.string.saves_working), style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange))
            }
            ThorButton(
                L10n.s(R.string.saves_back_up_now),
                { saves.backUp(save) },
                if (save.backups.isEmpty()) Modifier.focusRequester(entry) else Modifier,
                kind = ButtonKind.Main,
                fontSize = 20,
                enabled = save.canBackUp,
            )
            backUpReason(save)?.let { Text(it, style = ThorType.style(14, color = ThorColors.Mute, lineHeight = 1.4f)) }
            if (save.emulator.canRestore) {
                ThorButton(
                    L10n.s(R.string.saves_import),
                    { actions.onOpenSubScreen(SubScreen.ImportSave(save.key)) },
                    kind = ButtonKind.Secondary,
                    fontSize = 16,
                    enabled = !saves.busy,
                )
            }
            if (save.emulator.canRestore && save.backups.isNotEmpty()) {
                ThorButton(
                    L10n.s(R.string.hint_restore_selected),
                    { save.backups.getOrNull(selected)?.let { actions.onOpenSubScreen(SubScreen.ConfirmRestore(save.key, it.dir.path)) } },
                    kind = ButtonKind.Secondary,
                    badge = "X",
                )
            }
            if (save.backups.isNotEmpty()) {
                ThorButton(
                    L10n.s(R.string.saves_trash_backup),
                    { save.backups.getOrNull(selected)?.let { actions.onOpenSubScreen(SubScreen.ConfirmTrashBackup(save.key, it.dir.path)) } },
                    kind = ButtonKind.Secondary,
                    fontSize = 16,
                    enabled = !saves.busy,
                )
            }
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow)
                .padding(horizontal = 18.du, vertical = 18.du),
            verticalArrangement = Arrangement.spacedBy(4.du),
        ) {
            if (isCard) CardGames(save)
            Text(L10n.s(if (isCard) R.string.saves_backups_of_card else R.string.saves_backups_of_save), style = ThorType.label(), modifier = Modifier.padding(start = 10.du, bottom = 4.du))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ThorDimens.ScrollBleed), verticalArrangement = Arrangement.spacedBy(4.du)) {
                if (save.backups.isEmpty()) {
                    Text(if (save.canBackUp) L10n.s(R.string.saves_no_backup_press_a) else L10n.s(R.string.saves_no_backup), style = ThorType.body(), modifier = Modifier.padding(10.du))
                }
                save.backups.forEachIndexed { index, backup ->
                    ListRow(
                        backupLabel(backup.time) + if (backup.note.isNotEmpty()) " (${noteLabel(backup.note)})" else "",
                        onActivate = { if (save.canBackUp) saves.backUp(save) },
                        onTap = { selected = index },
                        trailing = counts[backup.dir.path]?.let { L10n.p(R.plurals.files_count, it, it) },
                        selected = index == selected,
                        onFocused = { selected = index },
                        titleSize = 18,
                        modifier = if (index == 0) Modifier.focusRequester(entry) else Modifier,
                    )
                }
            }
            Text(L10n.s(R.string.saves_stored_in, save.backups.firstOrNull()?.dir?.parentFile?.name ?: save.name), style = ThorType.small(), modifier = Modifier.padding(start = 10.du))
        }
    }
}

/**
 * The games on a memory card, for its detail: "on this card · 1 game" and one row per game (title or
 * folder, serial, time). Up to about half the panel; a longer list scrolls (the rows take focus).
 */
@Composable
private fun ColumnScope.CardGames(save: SaveEntry) {
    val games = save.contents
    Text(L10n.s(R.string.saves_on_this_card, cardSummary(save)), style = ThorType.label(), modifier = Modifier.padding(start = 10.du, bottom = 4.du))
    if (games.isEmpty()) {
        Spacer(Modifier.height(12.du))
        return
    }
    Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(ThorDimens.ScrollBleed),
        verticalArrangement = Arrangement.spacedBy(4.du),
    ) {
        for (game in games) {
            val line = cardGameLine(game)
            ListRow(line.title, onActivate = {}, subtitle = line.detail.ifEmpty { null }, titleSize = 18)
        }
    }
    Spacer(Modifier.height(16.du))
}

/**
 * "Restore selected" asks first. Focus starts on Cancel, so a double press of A restores nothing.
 *
 * For a memory card the dialog first shows what the restore does to each game ([restoreCompare]):
 * newer on card and only on card (lost), only in backup (comes back), the rest in one line. Both cards
 * are read off the main thread. Below that, always: the emulator's restore warning and close note.
 */
@Composable
fun ConfirmRestoreScreen(key: String, backupPath: String, saves: SavesController, entry: FocusRequester, actions: AppActions) {
    OnControllerKeys { false }
    val save = saves.byKey(key)
    val backup: Backup? = save?.backups?.firstOrNull { it.dir.path == backupPath }
    val isCard = save?.emulator?.noun == SaveNoun.Card
    val compare by produceState<RestoreCompare?>(null, save?.path, backup?.dir) {
        if (save != null && backup != null && isCard) {
            value = withContext(Dispatchers.IO) {
                restoreCompare(Ps2MemoryCard.read(save.path), Ps2MemoryCard.read(File(backup.saveDir, save.path.name)))
            }
        }
    }
    // Is the emulator probably still running? Needs usage access; without it there is a hint to grant it.
    // Both are read again on every return to the app: access may be granted now, the emulator closed.
    val context = LocalContext.current
    val activity = LocalActivity.current as? ComponentActivity
    var resumes by remember { mutableIntStateOf(0) }
    DisposableEffect(activity) {
        // A new observer on a resumed activity gets ON_RESUME at once, so opening the dialog counts as 1.
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumes++ }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }
    // Back in the app the focus is on Cancel again; the usage access button that had it may be gone.
    LaunchedEffect(resumes) {
        if (resumes > 1) runCatching { entry.requestFocus() }
    }
    val usageGranted = remember(resumes) { UsageAccess.granted(context) }
    val running by produceState(EmulatorRunning.Status.NotSeen, save?.emulator?.packageName, resumes) {
        val pkg = save?.emulator?.packageName ?: return@produceState
        value = withContext(Dispatchers.IO) { EmulatorRunning.status(UsageAccess.events(context, pkg), System.currentTimeMillis()) }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 820.du)
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Orange, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 32.du, vertical = 26.du)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.du),
        ) {
            Text(L10n.s(R.string.saves_label_restore), style = ThorType.label())
            if (save == null || backup == null) {
                Text(L10n.s(R.string.saves_backup_gone), style = ThorType.cardTitle())
                ThorButton(L10n.s(R.string.hint_close), actions.onCloseSubScreen, Modifier.focusRequester(entry))
                return@Column
            }
            Text(L10n.s(R.string.saves_restore_q, save.name), style = ThorType.cardTitle())
            Text(
                L10n.s(if (isCard) R.string.saves_restore_body_card else R.string.saves_restore_body_save, backupLabel(backup.time), save.emulator.label),
                style = ThorType.body(),
            )
            if (isCard) CardChanges(compare)
            save.emulator.restoreWarning?.let { Text(it, style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange, lineHeight = 1.4f)) }
            Text(
                save.emulator.closeNote ?: L10n.s(R.string.saves_close_emulator, save.emulator.label),
                style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange, lineHeight = 1.4f),
            )
            EmulatorRunning.warning(save.emulator.label, running)?.let {
                Text("⚠ $it", style = ThorType.style(15, FontWeight.Bold, ThorColors.Danger, lineHeight = 1.4f))
            }
            if (!usageGranted) {
                Text(L10n.s(R.string.saves_usage_access_body), style = ThorType.style(14, color = ThorColors.Mute))
                ThorButton(
                    L10n.s(R.string.saves_allow_usage),
                    { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) },
                    kind = ButtonKind.Small,
                    fontSize = 14,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.du), verticalAlignment = Alignment.CenterVertically) {
                ThorButton(L10n.s(R.string.hint_cancel), actions.onCloseSubScreen, Modifier.focusRequester(entry), kind = ButtonKind.Secondary)
                ThorButton(
                    if (running == EmulatorRunning.Status.NotSeen) L10n.s(R.string.files_restore) else L10n.s(R.string.saves_restore_anyway),
                    {
                        actions.onCloseSubScreen()
                        saves.restore(save, backup)
                    },
                    kind = ButtonKind.Main,
                    badge = null,
                )
            }
        }
    }
}

/** "Move backup to Trash" asks first. Focus starts on Cancel, so a double press of A removes nothing. */
@Composable
fun ConfirmTrashBackupScreen(key: String, backupPath: String, saves: SavesController, entry: FocusRequester, actions: AppActions) {
    OnControllerKeys { false }
    val save = saves.byKey(key)
    val backup: Backup? = save?.backups?.firstOrNull { it.dir.path == backupPath }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 820.du)
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Orange, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 32.du, vertical = 26.du)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.du),
        ) {
            Text(L10n.s(R.string.saves_label_trash), style = ThorType.label())
            if (save == null || backup == null) {
                Text(L10n.s(R.string.saves_backup_gone), style = ThorType.cardTitle())
                ThorButton(L10n.s(R.string.hint_close), actions.onCloseSubScreen, Modifier.focusRequester(entry))
                return@Column
            }
            Text(L10n.s(R.string.saves_trash_q, save.name), style = ThorType.cardTitle())
            val label = backupLabel(backup.time) + if (backup.note.isNotEmpty()) " (${noteLabel(backup.note)})" else ""
            Text(L10n.s(R.string.saves_trash_body, label), style = ThorType.body())
            Row(horizontalArrangement = Arrangement.spacedBy(16.du), verticalAlignment = Alignment.CenterVertically) {
                ThorButton(L10n.s(R.string.hint_cancel), actions.onCloseSubScreen, Modifier.focusRequester(entry), kind = ButtonKind.Secondary)
                ThorButton(
                    L10n.s(R.string.files_move_to_trash),
                    {
                        actions.onCloseSubScreen()
                        saves.trashBackup(backup)
                    },
                    kind = ButtonKind.Main,
                    badge = null,
                )
            }
        }
    }
}

/** Games shown per group of the restore dialog; the rest is "and n more", so the dialog never needs to scroll. */
private const val CHANGES_SHOWN = 3

/** The per-game part of the restore dialog for a memory card ("Reading the cards …" until both are read). */
@Composable
private fun CardChanges(compare: RestoreCompare?) {
    if (compare == null) {
        Text(L10n.s(R.string.saves_reading_cards), style = ThorType.style(15, color = ThorColors.Mute))
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .border(ThorDimens.Outline, ThorColors.InkHairline, ThorShapes.GameRow.shape())
            .padding(horizontal = 18.du, vertical = 12.du),
        verticalArrangement = Arrangement.spacedBy(6.du),
    ) {
        for (group in compare.groups) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.du), verticalAlignment = Alignment.CenterVertically) {
                Text(group.title, style = ThorType.style(16, FontWeight.Bold))
                Text(group.effect, style = ThorType.style(14, FontWeight.SemiBold, if (group.lost) ThorColors.Orange else ThorColors.Sage))
            }
            for (line in group.lines.take(CHANGES_SHOWN)) {
                Row(Modifier.padding(start = 14.du), horizontalArrangement = Arrangement.spacedBy(12.du), verticalAlignment = Alignment.CenterVertically) {
                    Text(line.title, style = ThorType.style(15, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (line.detail.isNotEmpty()) Text(line.detail, style = ThorType.style(13, color = ThorColors.Mute), maxLines = 1)
                }
            }
            val more = group.lines.size - CHANGES_SHOWN
            if (more > 0) Text(L10n.s(R.string.saves_and_more, more), style = ThorType.style(13, color = ThorColors.Mute), modifier = Modifier.padding(start = 14.du))
        }
        compare.summary?.let { Text(it, style = ThorType.style(14, color = ThorColors.Body)) }
        if (compare.groups.isEmpty() && compare.summary == null && compare.notes.isEmpty()) {
            Text(L10n.s(R.string.saves_no_games_card_backup), style = ThorType.style(14, color = ThorColors.Body))
        }
        for (note in compare.notes) Text(note, style = ThorType.style(14, FontWeight.SemiBold, ThorColors.Ink, lineHeight = 1.4f))
    }
}

/** A backup's note as stored in its meta.json ("before restore") in the current language. */
private fun noteLabel(note: String): String = when {
    note == "before restore" -> L10n.s(R.string.saves_note_before_restore)
    note.startsWith("imported from ") -> L10n.s(R.string.saves_note_imported_from, note.removePrefix("imported from "))
    else -> note
}

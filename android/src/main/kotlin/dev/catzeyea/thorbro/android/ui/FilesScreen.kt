package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.ScanGroup
import dev.catzeyea.thorbro.android.files.ScanItem
import dev.catzeyea.thorbro.android.files.ScanPlanner
import dev.catzeyea.thorbro.android.files.ScanResult
import dev.catzeyea.thorbro.android.files.SwitchKind
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.controllerClickable
import dev.catzeyea.thorbro.android.ui.components.focusRing
import dev.catzeyea.thorbro.android.ui.components.focusableCard
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.navigation.focusEntry
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import java.io.File
import kotlinx.coroutines.launch

/** Tries to focus [requester] now, then on the next few frames (a lazy row may not exist yet). */
suspend fun focusSoon(requester: FocusRequester, attempts: Int = 4) {
    repeat(attempts) {
        if (runCatching { requester.requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return
        withFrameNanos { }
    }
}

/** Shown while "All files access" is off: the app may still work (Thor firmware), but asks for it. */
@Composable
fun AccessBanner(actions: AppActions) {
    Row(
        Modifier.fillMaxWidth().border(ThorDimens.Outline, ThorColors.Orange, ThorShapes.StatusChip.shape()).padding(horizontal = 14.du, vertical = 4.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.du),
    ) {
        Text(
            L10n.s(R.string.files_access_off),
            style = ThorType.style(13, color = ThorColors.Body),
            modifier = Modifier.weight(1f),
        )
        ThorButton(L10n.s(R.string.files_allow), actions.onOpenAllFilesAccess, kind = ButtonKind.Small, fontSize = 14, minHeight = 40.dp)
    }
}

// ---------------------------------------------------------------------------------------------
// Scan: preview, moving, result
// ---------------------------------------------------------------------------------------------

@Composable
fun ScanScreen(files: FilesController, entry: FocusRequester, actions: AppActions) {
    OnControllerKeys { button ->
        if (button != ControllerButton.B) return@OnControllerKeys false
        when (files.scan) {
            is ScanState.Moving -> {
                files.stopMove()
                true
            }
            ScanState.Undoing -> true
            else -> false // closes the screen (MainActivity also resets the scan)
        }
    }
    when (val scan = files.scan) {
        ScanState.Idle -> Unit
        is ScanState.Scanning -> MessagePanel(L10n.s(R.string.scan_label_scanning), L10n.s(R.string.scan_looking, scan.folder.name), L10n.s(R.string.scan_nothing_moved_while))
        is ScanState.Preview -> PreviewScreen(scan, files, entry, actions)
        is ScanState.Moving -> MovingPanel(scan)
        is ScanState.Done -> DonePanel(scan, files, entry, actions)
        ScanState.Undoing -> MessagePanel(L10n.s(R.string.scan_label_undo), L10n.s(R.string.scan_putting_back), L10n.s(R.string.scan_nothing_overwritten))
        is ScanState.Undone -> MessagePanel(
            L10n.s(R.string.scan_label_undo),
            L10n.s(R.string.scan_put_back_n, scan.restored),
            scan.problems.joinToString("\n").ifEmpty { L10n.s(R.string.scan_all_back) },
            button = { ThorButton(L10n.s(R.string.hint_close), actions.onCloseSubScreen, Modifier.focusRequester(entry)) },
        )
    }
}

@Composable
private fun MessagePanel(label: String, title: String, text: String, button: (@Composable () -> Unit)? = null) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 760.du)
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 32.du, vertical = 28.du),
            verticalArrangement = Arrangement.spacedBy(14.du),
        ) {
            Text(label, style = ThorType.label())
            Text(title, style = ThorType.cardTitle())
            Text(text, style = ThorType.body())
            button?.invoke()
        }
    }
}

@Composable
private fun PreviewScreen(scan: ScanState.Preview, files: FilesController, entry: FocusRequester, actions: AppActions) {
    val result = scan.result
    val selected = scan.selectedItems
    val inPlace = result.group(ScanGroup.InPlace).size
    val questions = result.group(ScanGroup.Ask).mapNotNull { it.askGroup }.distinct().size
    Row(Modifier.fillMaxSize().padding(bottom = 6.du), horizontalArrangement = Arrangement.spacedBy(24.du)) {
        PreviewList(scan, files, Modifier.weight(1f).fillMaxHeight())
        Column(
            Modifier
                .width(400.du)
                .fillMaxHeight()
                .panel(ThorShapes.SelectedGameCard, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
                .padding(26.du),
            verticalArrangement = Arrangement.spacedBy(12.du),
        ) {
            Text(L10n.s(R.string.scan_nothing_moved_yet), style = ThorType.label())
            when {
                result.toMove.isEmpty() && questions > 0 -> {
                    Text(L10n.p(R.plurals.scan_questions, questions, questions), style = ThorType.style(28, FontWeight.Bold))
                    Text(
                        L10n.s(R.string.scan_questions_body),
                        style = ThorType.body(),
                    )
                    Spacer(Modifier.weight(1f))
                    ThorButton(L10n.s(R.string.hint_close), actions.onCloseSubScreen, Modifier.focusEntryButton(entry, files), kind = ButtonKind.Secondary)
                }
                result.toMove.isEmpty() -> {
                    Text(L10n.s(R.string.scan_nothing_to_move), style = ThorType.style(28, FontWeight.Bold))
                    Text(
                        if (inPlace > 0) {
                            L10n.p(R.plurals.scan_all_in_place, inPlace, inPlace)
                        } else {
                            L10n.s(R.string.scan_none_recognized)
                        },
                        style = ThorType.body(),
                    )
                    Spacer(Modifier.weight(1f))
                    ThorButton(L10n.s(R.string.hint_close), actions.onCloseSubScreen, Modifier.focusEntryButton(entry, files), kind = ButtonKind.Secondary)
                }
                selected.isEmpty() -> {
                    Text(L10n.s(R.string.scan_none_on), style = ThorType.style(28, FontWeight.Bold))
                    Text(L10n.s(R.string.scan_none_on_body), style = ThorType.body())
                    Spacer(Modifier.weight(1f))
                    ThorButton(L10n.s(R.string.hint_cancel), actions.onCloseSubScreen, Modifier.focusEntryButton(entry, files), kind = ButtonKind.Secondary, fontSize = 18)
                }
                else -> {
                    // The texts take the free space and scroll when they are long (a longer language, many
                    // copies), so the buttons below are never cut off (issue #56). Only texts scroll here:
                    // a button inside would lose its hard shadow at the edge.
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.du),
                    ) {
                        Text(L10n.p(R.plurals.scan_move_q, selected.size, selected.size), style = ThorType.style(28, FontWeight.Bold))
                        // First below the question, so it is seen without scrolling (issue #159).
                        scan.warnings.forEach { warning ->
                            val label = files.storages.firstOrNull { it.root == warning.storage }?.label
                            Text(
                                if (label != null) "$label: ${warning.message}" else warning.message,
                                style = ThorType.style(15, FontWeight.Bold, ThorColors.Orange, lineHeight = 1.4f),
                            )
                        }
                        Text(
                            L10n.s(R.string.scan_move_body, FileNames.human(selected.sumOf { it.size })),
                            style = ThorType.body(),
                        )
                        if (scan.copies > 0) {
                            Text(
                                L10n.s(R.string.scan_copies, scan.copies),
                                style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange, lineHeight = 1.4f),
                            )
                        }
                        if (scan.hasExtract) {
                            Text(
                                L10n.s(R.string.scan_archives),
                                style = ThorType.style(15, color = ThorColors.Body, lineHeight = 1.4f),
                            )
                        }
                    }
                    if (scan.hasExtract) {
                        ThorButton(
                            L10n.s(R.string.scan_delete_archive, if (scan.deleteArchives) L10n.s(R.string.scan_delete_archive_on) else L10n.s(R.string.settings_off)),
                            files::toggleDeleteArchives,
                            Modifier.onFocusChanged { if (it.isFocused) files.previewFocus = PreviewFocus.Button },
                            kind = ButtonKind.Secondary,
                            fontSize = 18,
                        )
                    }
                    ThorButton(
                        L10n.p(R.plurals.scan_move_button, selected.size, selected.size),
                        files::confirmMove,
                        Modifier.focusEntryButton(entry, files),
                        kind = ButtonKind.Main,
                        fontSize = 22,
                    )
                    ThorButton(L10n.s(R.string.hint_cancel), actions.onCloseSubScreen, Modifier.onFocusChanged { if (it.isFocused) files.previewFocus = PreviewFocus.Button }, kind = ButtonKind.Secondary, fontSize = 18)
                }
            }
        }
    }
}

/**
 * The first button of the preview, and tells the hint bar where focus is. The scan screen asks for
 * focus while it still shows "Scanning" (no button yet); [focusEntry] gives the button that focus as
 * soon as it is placed, so the focus ring is there in the first frame of the preview.
 */
@Composable
private fun Modifier.focusEntryButton(entry: FocusRequester, files: FilesController) =
    focusEntry(entry).onFocusChanged { if (it.isFocused) files.previewFocus = PreviewFocus.Button }

/** One line of the preview list: a group heading, a file, a question or the Eden hint. */
private sealed interface PreviewLine {
    data class Heading(val group: ScanGroup, val count: Int, val target: String) : PreviewLine
    data class FileLine(val item: ScanItem) : PreviewLine

    /** One game without title ID: all its files and the current answer (null = "Don't know"). */
    data class Question(val key: String, val title: String, val items: List<ScanItem>, val answer: SwitchKind?) : PreviewLine
    data object EdenHint : PreviewLine
}

/** The answer a question group has now, read from where its files are listed. */
private fun answerOf(items: List<ScanItem>): SwitchKind? = when (items.first().group) {
    ScanGroup.Games, ScanGroup.InPlace -> SwitchKind.Game
    ScanGroup.Updates -> SwitchKind.Update
    ScanGroup.Dlc -> SwitchKind.Dlc
    else -> null
}

private fun previewLines(result: ScanResult): List<PreviewLine> {
    val library = result.library
    val lines = mutableListOf<PreviewLine>()
    var hintShown = false
    for (group in ScanGroup.entries) {
        // The questions stay visible after an answer (the answer can be changed until Move); answered
        // files are listed in their group as well.
        if (group == ScanGroup.Ask) {
            val asked = result.items.filter { it.askGroup != null }.groupBy { it.askGroup!! }
            if (asked.isEmpty()) continue
            lines += PreviewLine.Heading(group, asked.values.sumOf { it.size }, L10n.s(R.string.scan_one_answer))
            asked.forEach { (key, items) -> lines += PreviewLine.Question(key, ScanPlanner.askTitle(items.map { it.file.name }), items, answerOf(items)) }
            continue
        }
        val items = result.group(group)
        if (items.isEmpty()) continue
        val target = when (group) {
            ScanGroup.Review -> L10n.s(R.string.scan_stays_review, result.folder.name)
            ScanGroup.Mods -> items.mapNotNull { it.target }.distinct().takeIf { it.isNotEmpty() }
                ?.joinToString(", ") { t -> t.path } ?: L10n.s(R.string.scan_stays_not_moved, result.folder.name)
            ScanGroup.Skipped -> L10n.s(R.string.scan_ignored)
            ScanGroup.InPlace -> L10n.s(R.string.scan_nothing_to_do)
            else -> items.mapNotNull { it.target }.distinct().joinToString(", ") { t -> library?.let { relativeTarget(it.path, t) } ?: t.path }
        }
        lines += PreviewLine.Heading(group, items.size, target)
        if ((group == ScanGroup.Updates || group == ScanGroup.Dlc) && !hintShown && result.showsEdenHint) {
            lines += PreviewLine.EdenHint
            hintShown = true
        }
        items.forEach { lines += PreviewLine.FileLine(it) }
    }
    return lines
}

/**
 * The scan result, grouped. Every file row can take focus (so the D-pad scrolls through the list);
 * A switches a file that can move on or off. Files that can't move have no switch.
 */
@Composable
private fun PreviewList(scan: ScanState.Preview, files: FilesController, modifier: Modifier) {
    val result = scan.result
    val lines = remember(result) { previewLines(result) }
    Column(modifier.panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow).padding(horizontal = 18.du, vertical = 18.du)) {
        Text(L10n.s(R.string.scan_result_for, result.folder.name), style = ThorType.label(), modifier = Modifier.padding(start = 8.du))
        Text(L10n.s(R.string.scan_files_found, result.items.size), style = ThorType.style(30, FontWeight.Bold), modifier = Modifier.padding(start = 8.du, bottom = 4.du))
        if (result.library == null) {
            Text(L10n.s(R.string.scan_no_library), style = ThorType.small(), modifier = Modifier.padding(start = 8.du))
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(ThorDimens.ScrollBleed),
            verticalArrangement = Arrangement.spacedBy(2.du),
        ) {
            itemsIndexed(lines, key = { index, line ->
                when (line) {
                    is PreviewLine.FileLine -> line.item.file.path
                    is PreviewLine.Question -> "q:${line.key}"
                    else -> "h$index"
                }
            }) { _, line ->
                when (line) {
                    is PreviewLine.Heading -> PreviewHeading(line)
                    is PreviewLine.Question -> PreviewQuestion(
                        line,
                        onAnswer = { files.answer(line.key, it) },
                        onFocused = { files.previewFocus = PreviewFocus.Question },
                    )
                    PreviewLine.EdenHint -> Text(
                        HelpTexts.EDEN_UPDATES,
                        style = ThorType.style(14, color = ThorColors.Body, lineHeight = 1.4f),
                        modifier = Modifier.padding(start = 8.du, end = 8.du, bottom = 4.du),
                    )
                    is PreviewLine.FileLine -> {
                        val movable = line.item.target != null
                        PreviewFileRow(
                            line.item,
                            checked = if (movable) line.item.file in scan.selected else null,
                            onToggle = { files.toggle(line.item.file) },
                            onFocused = { files.previewFocus = PreviewFocus.Row },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewHeading(line: PreviewLine.Heading) {
    val color = when (line.group) {
        ScanGroup.Review, ScanGroup.Skipped, ScanGroup.Mods, ScanGroup.Ask -> ThorColors.Orange
        else -> ThorColors.Sage
    }
    Row(Modifier.padding(top = 12.du, start = 8.du, bottom = 2.du), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.du)) {
        Text("${line.group.title} · ${line.count}", style = ThorType.style(20, FontWeight.Bold, if (line.group == ScanGroup.InPlace) ThorColors.Sage else ThorColors.Ink))
        Text("→ ${line.target}", style = ThorType.style(15, color = color), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * One question of the preview: the game, all its files, and four answers in a row (Left / Right
 * between them, A chooses). The chosen answer is orange, like List / Grid in the options bar.
 */
@Composable
private fun PreviewQuestion(line: PreviewLine.Question, onAnswer: (SwitchKind?) -> Unit, onFocused: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.du, vertical = 6.du), verticalArrangement = Arrangement.spacedBy(4.du)) {
        val count = line.items.size
        Text(L10n.s(R.string.scan_question_line, line.title, L10n.p(R.plurals.files_count, count, count)), style = ThorType.style(17, FontWeight.SemiBold))
        line.items.forEach {
            BasicText(it.file.name, style = ThorType.style(13, color = ThorColors.Mute), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.padding(top = 4.du), horizontalArrangement = Arrangement.spacedBy(10.du)) {
            AnswerChip(L10n.s(R.string.scan_answer_game), line.answer == SwitchKind.Game, { onAnswer(SwitchKind.Game) }, onFocused)
            AnswerChip(L10n.s(R.string.scan_answer_update), line.answer == SwitchKind.Update, { onAnswer(SwitchKind.Update) }, onFocused)
            AnswerChip(L10n.s(R.string.scan_answer_dlc), line.answer == SwitchKind.Dlc, { onAnswer(SwitchKind.Dlc) }, onFocused)
            AnswerChip(L10n.s(R.string.scan_answer_dont_know), line.answer == null, { onAnswer(null) }, onFocused, isLast = true)
        }
    }
}

/**
 * One answer of a question: outlined, orange when chosen. Focus: outline and light fill on top.
 * [isLast]: Right stays on this answer instead of jumping out of the list.
 */
@Composable
private fun AnswerChip(label: String, chosen: Boolean, onChoose: () -> Unit, onFocused: () -> Unit, isLast: Boolean = false) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.ButtonSecondary.shape()
    Box(
        Modifier
            .focusRing(shape)
            .then(if (chosen) Modifier.background(ThorColors.Orange, shape) else Modifier)
            .border(ThorDimens.Outline, ThorColors.InkLine, shape)
            .onFocusChanged { if (it.isFocused) onFocused() }
            // Before controllerClickable: focus properties only reach the focus target after them.
            .then(if (isLast) Modifier.focusProperties { right = FocusRequester.Cancel } else Modifier)
            .controllerClickable(interaction, onChoose)
            .padding(horizontal = 16.du, vertical = 8.du),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = ThorType.style(15, FontWeight.SemiBold, if (chosen) ThorColors.OnAccent else ThorColors.Ink), maxLines = 1)
    }
}

/** [checked]: null = this file can't move (no switch). */
@Composable
private fun PreviewFileRow(item: ScanItem, checked: Boolean?, onToggle: () -> Unit, onFocused: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.GameRow.shape()
    Row(
        Modifier
            .fillMaxWidth()
            .focusRing(shape)
            .onFocusChanged { if (it.isFocused) onFocused() }
            .controllerClickable(interaction, onActivate = { if (checked != null) onToggle() })
            .padding(horizontal = 10.du, vertical = 5.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.du),
    ) {
        if (checked != null) CheckBox(checked) else Spacer(Modifier.width(22.du))
        Column(Modifier.weight(1f)) {
            BasicText(item.file.name, style = ThorType.style(15, color = ThorColors.Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(
                if (checked == false && !item.onByDefault) L10n.s(R.string.scan_off_not_sure, item.reason) else item.reason,
                style = ThorType.style(13, color = ThorColors.Mute),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (item.size > 0) BasicText(FileNames.human(item.size), style = ThorType.style(15, color = ThorColors.Ink))
    }
}

/** A small checkbox, drawn (no Material checkbox, it has its own focus handling). */
@Composable
fun CheckBox(checked: Boolean, fill: Color = ThorColors.Sage) {
    Canvas(Modifier.size(22.du)) {
        val stroke = ThorDimens.Outline.toPx()
        val radius = CornerRadius(4.dp.toPx())
        if (checked) {
            drawRoundRect(fill, cornerRadius = radius)
            val check = Path().apply {
                moveTo(size.width * 0.22f, size.height * 0.52f)
                lineTo(size.width * 0.42f, size.height * 0.72f)
                lineTo(size.width * 0.78f, size.height * 0.30f)
            }
            drawPath(check, ThorColors.OnAccent, style = Stroke(stroke * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        drawRoundRect(ThorColors.Ink, cornerRadius = radius, style = Stroke(stroke))
    }
}

/** "ROMs/switch/update" for a target inside the library. */
private fun relativeTarget(libraryPath: File, target: File): String =
    "${libraryPath.name}/${target.relativeTo(libraryPath).path}"

@Composable
private fun MovingPanel(scan: ScanState.Moving) {
    val detail = buildString {
        append(scan.current)
        if (scan.copying && scan.bytesTotal > 0) append(L10n.s(R.string.scan_copying, FileNames.human(scan.bytes), FileNames.human(scan.bytesTotal)))
        append(if (scan.stopping) L10n.s(R.string.scan_stopping) else L10n.s(R.string.scan_press_b))
    }
    MessagePanel(L10n.s(R.string.scan_label_moving), L10n.s(R.string.scan_moving_n, scan.done + 1, scan.total), detail)
}

@Composable
private fun DonePanel(scan: ScanState.Done, files: FilesController, entry: FocusRequester, actions: AppActions) {
    val title = if (scan.stopped) L10n.s(R.string.scan_stopped, scan.moved, scan.total) else L10n.s(R.string.scan_moved, scan.moved, scan.total)
    val text = scan.problems.joinToString("\n").ifEmpty { L10n.s(R.string.scan_all_done) }
    MessagePanel(L10n.s(R.string.scan_label_done), title, text) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.du)) {
            ThorButton(L10n.s(R.string.hint_close), actions.onCloseSubScreen, Modifier.focusRequester(entry))
            if (scan.log != null) ThorButton(L10n.s(R.string.hint_undo), files::undo, kind = ButtonKind.Secondary)
        }
    }
}

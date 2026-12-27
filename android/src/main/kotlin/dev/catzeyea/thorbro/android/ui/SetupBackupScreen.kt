package dev.catzeyea.thorbro.android.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.saves.EmulatorRunning
import dev.catzeyea.thorbro.android.saves.SetupBackup
import dev.catzeyea.thorbro.android.saves.UsageAccess
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * "Back up setup" (issue #54): tick the folders (ES-DE gamelists, favorites, collections, settings;
 * emulator settings), make a backup, or restore an earlier one (with a preview first). Same zip
 * format as the PC app, so a backup from either app restores with the other. Saves are not in it.
 */
@Composable
fun SetupBackupScreen(setup: SetupBackupController, entry: FocusRequester, actions: AppActions) {
    OnControllerKeys { false }
    LaunchedEffect(Unit) { setup.refresh() }
    val candidates = setup.candidates
    Column(Modifier.fillMaxSize().padding(bottom = 6.du), verticalArrangement = Arrangement.spacedBy(18.du)) {
        Column(
            Modifier
                .fillMaxWidth()
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 28.du, vertical = 20.du),
            verticalArrangement = Arrangement.spacedBy(10.du),
        ) {
            Text(L10n.s(R.string.sb_label), style = ThorType.label())
            Text(L10n.s(R.string.sb_title), style = ThorType.cardTitle())
            Text(
                L10n.s(R.string.sb_intro),
                style = ThorType.style(15, color = ThorColors.Body, lineHeight = 1.45f),
            )
            ThorButton(
                if (setup.busy) L10n.s(R.string.saves_working) else L10n.p(R.plurals.sb_back_up_folders, setup.ticked.size, setup.ticked.size),
                setup::backUp,
                Modifier.focusRequester(entry),
                kind = ButtonKind.Main,
                fontSize = 20,
                enabled = !setup.busy && setup.ticked.isNotEmpty(),
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow).padding(horizontal = 18.du, vertical = 18.du),
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ThorDimens.ScrollBleed), verticalArrangement = Arrangement.spacedBy(4.du)) {
                Text(L10n.s(R.string.sb_folders_found), style = ThorType.label(), modifier = Modifier.padding(start = 10.du, bottom = 4.du))
                when {
                    candidates == null -> Text(L10n.s(R.string.sb_reading), style = ThorType.body(), modifier = Modifier.padding(10.du))
                    candidates.isEmpty() -> Text(L10n.s(R.string.sb_none_found), style = ThorType.body(), modifier = Modifier.padding(10.du))
                }
                candidates.orEmpty().forEach { c ->
                    ListRow(
                        c.label,
                        onActivate = { setup.toggle(c.id) },
                        subtitle = "${c.path.path} · ${FileNames.human(c.size)}",
                        trailing = if (c.id in setup.ticked) L10n.s(R.string.sb_on) else L10n.s(R.string.sb_off),
                        selected = c.id in setup.ticked,
                        titleSize = 18,
                    )
                }
                Text(L10n.s(R.string.sb_backups_label), style = ThorType.label(), modifier = Modifier.padding(start = 10.du, top = 14.du, bottom = 4.du))
                if (setup.backups.isEmpty()) Text(L10n.s(R.string.sb_no_backup), style = ThorType.body(), modifier = Modifier.padding(10.du))
                setup.backups.forEach { file ->
                    ListRow(
                        file.name,
                        onActivate = {
                            setup.openPreview(file)
                            actions.onOpenSubScreen(SubScreen.ConfirmSetupRestore(file.path))
                        },
                        trailing = FileNames.human(file.length()),
                        titleSize = 16,
                    )
                }
            }
        }
    }
}

/**
 * What restoring a setup backup changes, per folder, and the Restore button (focus starts on Cancel).
 * "Move to Trash" asks a second time, also for a zip that can't be read; B or Cancel goes back.
 */
@Composable
fun ConfirmSetupRestoreScreen(backupPath: String, setup: SetupBackupController, entry: FocusRequester, actions: AppActions) {
    var confirmTrash by remember(backupPath) { mutableStateOf(false) }
    OnControllerKeys { button ->
        val back = confirmTrash && button == ControllerButton.B
        if (back) confirmTrash = false
        back
    }
    // The focused button goes away when the question changes: focus Cancel again.
    LaunchedEffect(confirmTrash) { focusSoon(entry) }
    DisposableEffect(Unit) { onDispose { setup.close() } }
    val file = File(backupPath)
    val shown = setup.preview?.takeIf { it.first == file }?.second
    // Is ES-DE or an affected emulator probably still running? It could overwrite the restored files.
    val context = LocalContext.current
    val usageGranted = remember { UsageAccess.granted(context) }
    val apps = remember(shown) {
        shown.orEmpty().filter { !it.missingRoot && it.files > 0 }.mapNotNull { SetupBackup.appFor(it.item.path) }.distinct()
    }
    val running by produceState(emptyList<Pair<SetupBackup.App, EmulatorRunning.Status>>(), apps) {
        value = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            apps.map { it to EmulatorRunning.status(UsageAccess.events(context, it.packageName, now), now) }
        }
    }
    val warnings = running.mapNotNull { (app, status) -> EmulatorRunning.warning(app.name, status, setup = true) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 820.du)
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Orange, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 32.du, vertical = 26.du)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.du),
        ) {
            if (confirmTrash) {
                Text(L10n.s(R.string.saves_label_trash), style = ThorType.label())
                Text(L10n.s(R.string.sb_trash_q, file.name), style = ThorType.cardTitle())
                Text(L10n.s(R.string.sb_trash_body), style = ThorType.body())
                Row(horizontalArrangement = Arrangement.spacedBy(16.du), verticalAlignment = Alignment.CenterVertically) {
                    ThorButton(L10n.s(R.string.hint_cancel), { confirmTrash = false }, Modifier.focusRequester(entry), kind = ButtonKind.Secondary)
                    ThorButton(
                        L10n.s(R.string.files_move_to_trash),
                        {
                            actions.onCloseSubScreen()
                            setup.trash(file)
                        },
                        kind = ButtonKind.Main,
                        badge = null,
                        enabled = !setup.busy,
                    )
                }
                return@Column
            }
            Text(L10n.s(R.string.sb_restore_label), style = ThorType.label())
            Text(L10n.s(R.string.saves_restore_q_file, file.name), style = ThorType.cardTitle())
            when {
                setup.previewError != null -> Text(setup.previewError ?: "", style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Danger, lineHeight = 1.4f))
                shown == null -> Text(L10n.s(R.string.sb_reading_backup), style = ThorType.body())
                // Scrolls when long, so the warnings and buttons below stay on screen.
                else -> Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.du),
                ) {
                    shown.forEach { p ->
                        val skip = if (p.missingRoot) L10n.s(R.string.sb_skip_suffix) else ""
                        Text(
                            L10n.s(R.string.sb_preview_line, p.item.label, p.new, p.changed, p.same) + skip,
                            style = ThorType.style(15, if (p.changed > 0) FontWeight.SemiBold else FontWeight.Normal, lineHeight = 1.4f),
                        )
                    }
                    Text(
                        L10n.s(R.string.sb_restore_body),
                        style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange, lineHeight = 1.4f),
                    )
                }
            }
            warnings.forEach {
                Text("⚠ $it", style = ThorType.style(15, FontWeight.Bold, ThorColors.Danger, lineHeight = 1.4f))
            }
            if (!usageGranted && apps.isNotEmpty()) {
                Text(L10n.s(R.string.sb_usage_access_body), style = ThorType.style(14, color = ThorColors.Mute))
                ThorButton(
                    L10n.s(R.string.saves_allow_usage),
                    { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                    kind = ButtonKind.Small,
                    fontSize = 14,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.du), verticalAlignment = Alignment.CenterVertically) {
                ThorButton(L10n.s(R.string.hint_cancel), actions.onCloseSubScreen, Modifier.focusRequester(entry), kind = ButtonKind.Secondary)
                if (shown != null) {
                    ThorButton(
                        if (warnings.isEmpty()) L10n.s(R.string.files_restore) else L10n.s(R.string.saves_restore_anyway),
                        {
                            actions.onCloseSubScreen()
                            setup.restore(file)
                        },
                        kind = ButtonKind.Main,
                        badge = null,
                    )
                }
                ThorButton(L10n.s(R.string.files_move_to_trash), { confirmTrash = true }, kind = ButtonKind.Secondary, enabled = !setup.busy)
            }
        }
    }
}

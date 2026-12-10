package dev.catzeyea.thorbro.android.ui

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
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
            Text("setup backup", style = ThorType.label())
            Text("Back up your setup", style = ThorType.cardTitle())
            Text(
                "ES-DE gamelists, favorites and collections are ticked; emulator settings are not (tick the ones you want). " +
                    "Saves have their own backups, covers and videos are not included. The zip goes to ThorBro/SetupBackups and " +
                    "also restores with the PC app.",
                style = ThorType.style(15, color = ThorColors.Body, lineHeight = 1.45f),
            )
            ThorButton(
                if (setup.busy) "Working …" else "Back up ${setup.ticked.size} ${if (setup.ticked.size == 1) "folder" else "folders"}",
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
                Text("folders found · A ticks or unticks", style = ThorType.label(), modifier = Modifier.padding(start = 10.du, bottom = 4.du))
                when {
                    candidates == null -> Text("Reading …", style = ThorType.body(), modifier = Modifier.padding(10.du))
                    candidates.isEmpty() -> Text("No ES-DE or emulator settings folders found.", style = ThorType.body(), modifier = Modifier.padding(10.du))
                }
                candidates.orEmpty().forEach { c ->
                    ListRow(
                        c.label,
                        onActivate = { setup.toggle(c.id) },
                        subtitle = "${c.path.path} · ${FileNames.human(c.size)}",
                        trailing = if (c.id in setup.ticked) "on" else "off",
                        selected = c.id in setup.ticked,
                        titleSize = 18,
                    )
                }
                Text("backups · A restores (asks first)", style = ThorType.label(), modifier = Modifier.padding(start = 10.du, top = 14.du, bottom = 4.du))
                if (setup.backups.isEmpty()) Text("No setup backup yet.", style = ThorType.body(), modifier = Modifier.padding(10.du))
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

/** What restoring a setup backup changes, per folder, and the Restore button (focus starts on Cancel). */
@Composable
fun ConfirmSetupRestoreScreen(backupPath: String, setup: SetupBackupController, entry: FocusRequester, actions: AppActions) {
    OnControllerKeys { false }
    DisposableEffect(Unit) { onDispose { setup.close() } }
    val file = File(backupPath)
    val shown = setup.preview?.takeIf { it.first == file }?.second
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .widthIn(max = 820.du)
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Orange, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 32.du, vertical = 26.du)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.du),
        ) {
            Text("restore setup", style = ThorType.label())
            Text("Restore ${file.name}?", style = ThorType.cardTitle())
            when {
                setup.previewError != null -> Text(setup.previewError ?: "", style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Danger, lineHeight = 1.4f))
                shown == null -> Text("Reading the backup …", style = ThorType.body())
                else -> {
                    shown.forEach { p ->
                        val skip = if (p.missingRoot) " · storage not found, skipped" else ""
                        Text(
                            "${p.item.label}: ${p.new} new, ${p.changed} changed, ${p.same} look the same$skip",
                            style = ThorType.style(15, if (p.changed > 0) FontWeight.SemiBold else FontWeight.Normal, lineHeight = 1.4f),
                        )
                    }
                    Text(
                        "Files in the backup replace files with the same name; files only on the Thor stay. " +
                            "First ThorBro saves what is there now, in the same folders, as another backup. Close ES-DE and the emulators first.",
                        style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange, lineHeight = 1.4f),
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.du), verticalAlignment = Alignment.CenterVertically) {
                ThorButton("Cancel", actions.onCloseSubScreen, Modifier.focusRequester(entry), kind = ButtonKind.Secondary)
                if (shown != null) {
                    ThorButton(
                        "Restore",
                        {
                            actions.onCloseSubScreen()
                            setup.restore(file)
                        },
                        kind = ButtonKind.Main,
                        badge = null,
                    )
                }
            }
        }
    }
}

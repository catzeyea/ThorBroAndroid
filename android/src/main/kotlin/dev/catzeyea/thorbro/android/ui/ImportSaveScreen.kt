package dev.catzeyea.thorbro.android.ui

import android.os.Environment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.saves.SaveImport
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * "Import save from file, archive or folder" (issue #70): lists the archives (.zip, .7z) and folders in
 * Downloads, for a save file or memory card also the files of its type, newest first. A takes one and adds it as a backup of this game ([SaveImport]); the live
 * save stays as it is, and the normal Restore puts the backup in (after backing up the current save).
 * "Other folder" opens a folder browser. Only reads until A is pressed.
 */
@Composable
fun ImportSaveScreen(saveKey: String, saves: SavesController, entry: FocusRequester, actions: AppActions) {
    OnControllerKeys { false }
    val save = saves.byKey(saveKey)
    if (save == null) {
        Column(Modifier.fillMaxSize().padding(bottom = 6.du), verticalArrangement = Arrangement.spacedBy(18.du)) {
            Text(L10n.s(R.string.saves_gone), style = ThorType.cardTitle())
            ThorButton(L10n.s(R.string.hint_close), actions.onCloseSubScreen, Modifier.focusRequester(entry))
        }
        return
    }
    val download = remember { File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS) }
    val candidates by produceState<List<File>?>(null) { value = withContext(Dispatchers.IO) { SaveImport.candidates(download, save) } }
    val isFile = remember(save.path) { save.path.isFile }
    val isCard = save.emulator.noun == SaveNoun.Card
    Column(Modifier.fillMaxSize().padding(bottom = 6.du), verticalArrangement = Arrangement.spacedBy(18.du)) {
        Column(
            Modifier
                .fillMaxWidth()
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 28.du, vertical = 20.du),
            verticalArrangement = Arrangement.spacedBy(10.du),
        ) {
            Text(L10n.s(R.string.imp_label), style = ThorType.label())
            Text(L10n.s(if (isCard) R.string.imp_which_card else R.string.imp_which_save, save.name), style = ThorType.cardTitle())
            Text(
                L10n.s(if (isCard) R.string.imp_body_card else R.string.imp_body_save, save.name, save.emulator.label),
                style = ThorType.style(15, color = ThorColors.Body, lineHeight = 1.45f),
            )
            ThorButton(
                L10n.s(R.string.imp_other_folder),
                { actions.onOpenSubScreen(SubScreen.ImportSaveFolder(saveKey)) },
                kind = ButtonKind.Secondary,
                fontSize = 16,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow).padding(horizontal = 18.du, vertical = 18.du),
        ) {
            Text(L10n.s(R.string.imp_in_downloads), style = ThorType.label(), modifier = Modifier.padding(start = 10.du, bottom = 4.du))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ThorDimens.ScrollBleed), verticalArrangement = Arrangement.spacedBy(4.du)) {
                val list = candidates
                when {
                    list == null -> Text(L10n.s(R.string.sb_reading), style = ThorType.body(), modifier = Modifier.padding(10.du))
                    list.isEmpty() -> Text(L10n.s(if (isFile) R.string.imp_nothing_file else R.string.imp_nothing),style = ThorType.body(), modifier = Modifier.padding(10.du))
                }
                list.orEmpty().forEachIndexed { index, file ->
                    ListRow(
                        file.name,
                        onActivate = {
                            actions.onCloseSubScreen()
                            saves.importSave(save, file)
                        },
                        subtitle = if (file.isDirectory) L10n.s(R.string.imp_folder) else FileNames.human(file.length()),
                        titleSize = 18,
                        modifier = if (index == 0) Modifier.focusRequester(entry) else Modifier,
                    )
                }
            }
        }
    }
}

/** "Other folder" of the import: the folder you open and take with X (or "Use this folder") is the source. */
@Composable
fun ImportSaveFolderScreen(saveKey: String, saves: SavesController, entry: FocusRequester, actions: AppActions) {
    val save = saves.byKey(saveKey)
    // The browser starts at the storages, not where an earlier "Choose folder" left it.
    LaunchedEffect(Unit) { saves.chooserDir = null }
    if (save == null) {
        OnControllerKeys { false }
        Column(Modifier.fillMaxSize().padding(bottom = 6.du), verticalArrangement = Arrangement.spacedBy(18.du)) {
            Text(L10n.s(R.string.saves_gone), style = ThorType.cardTitle())
            ThorButton(L10n.s(R.string.hint_close), actions.onCloseSubScreen, Modifier.focusRequester(entry))
        }
        return
    }
    FolderBrowser(
        heading = L10n.s(R.string.imp_open_folder_for, save.name),
        hint = L10n.s(R.string.imp_open_hint),
        note = L10n.s(R.string.imp_only_read),
        dir = saves.chooserDir,
        onDirChange = { saves.chooserDir = it },
        entry = entry,
        onChoose = { folder ->
            actions.onCloseSubScreen()
            saves.importSave(save, folder)
        },
    )
}

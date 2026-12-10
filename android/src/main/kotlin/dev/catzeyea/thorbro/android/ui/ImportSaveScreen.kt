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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * "Import save from archive or folder" (issue #70): lists the archives (.zip, .7z) and folders in
 * Downloads, newest first. A takes one and adds it as a backup of this game ([SaveImport]); the live
 * save stays as it is, and the normal Restore puts the backup in (after backing up the current save).
 * "Other folder" opens a folder browser. Only reads until A is pressed.
 */
@Composable
fun ImportSaveScreen(saveKey: String, saves: SavesController, entry: FocusRequester, actions: AppActions) {
    OnControllerKeys { false }
    val save = saves.byKey(saveKey)
    if (save == null) {
        Column(Modifier.fillMaxSize().padding(bottom = 6.du), verticalArrangement = Arrangement.spacedBy(18.du)) {
            Text("This save is gone.", style = ThorType.cardTitle())
            ThorButton("Close", actions.onCloseSubScreen, Modifier.focusRequester(entry))
        }
        return
    }
    val download = remember { File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS) }
    val candidates by produceState<List<File>?>(null) { value = withContext(Dispatchers.IO) { SaveImport.candidates(download) } }
    val what = if (save.emulator.noun == SaveNoun.Card) "card" else "save"
    Column(Modifier.fillMaxSize().padding(bottom = 6.du), verticalArrangement = Arrangement.spacedBy(18.du)) {
        Column(
            Modifier
                .fillMaxWidth()
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 28.du, vertical = 20.du),
            verticalArrangement = Arrangement.spacedBy(10.du),
        ) {
            Text("import save", style = ThorType.label())
            Text("Which file or folder holds the $what for ${save.name}?", style = ThorType.cardTitle())
            Text(
                "ThorBro adds it as a backup of ${save.name} (${save.emulator.label}). Your current $what is not touched: " +
                    "to use the imported one, choose it in the backup list and press Restore, which backs up the current $what first. " +
                    "A $what for another game or emulator will not work, so choose carefully.",
                style = ThorType.style(15, color = ThorColors.Body, lineHeight = 1.45f),
            )
            ThorButton(
                "Other folder …",
                { actions.onOpenSubScreen(SubScreen.ImportSaveFolder(saveKey)) },
                kind = ButtonKind.Secondary,
                fontSize = 16,
            )
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow).padding(horizontal = 18.du, vertical = 18.du),
        ) {
            Text("in Downloads · newest first", style = ThorType.label(), modifier = Modifier.padding(start = 10.du, bottom = 4.du))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ThorDimens.ScrollBleed), verticalArrangement = Arrangement.spacedBy(4.du)) {
                val list = candidates
                when {
                    list == null -> Text("Reading …", style = ThorType.body(), modifier = Modifier.padding(10.du))
                    list.isEmpty() -> Text("No .zip, .7z or folder in Downloads. Use \"Other folder\".", style = ThorType.body(), modifier = Modifier.padding(10.du))
                }
                list.orEmpty().forEachIndexed { index, file ->
                    ListRow(
                        file.name,
                        onActivate = {
                            actions.onCloseSubScreen()
                            saves.importSave(save, file)
                        },
                        subtitle = if (file.isDirectory) "folder" else FileNames.human(file.length()),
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
            Text("This save is gone.", style = ThorType.cardTitle())
            ThorButton("Close", actions.onCloseSubScreen, Modifier.focusRequester(entry))
        }
        return
    }
    FolderBrowser(
        heading = "Open the folder with the save for ${save.name}",
        hint = "Open the folder that holds the save files and press X.",
        note = " It is only read: ThorBro copies it into a new backup, nothing is moved or deleted.",
        dir = saves.chooserDir,
        onDirChange = { saves.chooserDir = it },
        entry = entry,
        onChoose = { folder ->
            actions.onCloseSubScreen()
            saves.importSave(save, folder)
        },
    )
}

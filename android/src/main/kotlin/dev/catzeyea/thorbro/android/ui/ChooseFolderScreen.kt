package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import dev.catzeyea.thorbro.android.files.FolderChooser
import dev.catzeyea.thorbro.android.pick.PickConsoles
import dev.catzeyea.thorbro.android.pick.PickFolders
import dev.catzeyea.thorbro.android.pick.PickSlot
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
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
 * "Choose folder" in the Saves tab: pick the save folder of an emulator with [FolderBrowser].
 * The chosen path is stored in [AppSettings].
 */
@Composable
fun ChooseSaveFolderScreen(packageName: String, saves: SavesController, entry: FocusRequester, actions: AppActions) {
    val emulator = Emulators.ALL.firstOrNull { it.packageName == packageName }
    if (emulator == null) {
        UnknownTarget(L10n.s(R.string.cf_unknown_emu), entry, actions)
        return
    }
    FolderBrowser(
        heading = L10n.s(R.string.cf_where_saves, emulator.label),
        hint = emulator.chooseFolderHint ?: L10n.s(R.string.cf_sav_hint),
        note = L10n.s(R.string.cf_also_looks),
        dir = saves.chooserDir,
        onDirChange = { saves.chooserDir = it },
        entry = entry,
        onChoose = { folder ->
            actions.onCloseSubScreen()
            saves.chooseFolder(emulator, folder)
        },
    )
}

/**
 * "Choose folder" in the Settings tab: pick the folder of one [slotId] ([dev.catzeyea.thorbro.android.pick.PickSlot])
 * of the picker console [consoleId]. Only reads folders; the path is stored in [AppSettings].
 */
@Composable
fun ChoosePickFolderScreen(consoleId: String, slotId: String, settings: AppSettings, entry: FocusRequester, actions: AppActions) {
    val console = PickConsoles.byId(consoleId)
    val slot = PickSlot.entries.firstOrNull { it.id == slotId }
    if (console == null || slot == null) {
        UnknownTarget(L10n.s(R.string.cf_unknown_setting), entry, actions)
        return
    }
    FolderBrowser(
        heading = "${console.label}: ${slot.label}",
        hint = if (slot == PickSlot.GameDir) L10n.s(R.string.cf_game_dir_hint) else L10n.s(R.string.cf_start_dir_hint),
        note = L10n.s(R.string.cf_only_reads),
        dir = settings.pickChooserDir,
        onDirChange = { settings.pickChooserDir = it },
        entry = entry,
        onChoose = { folder ->
            actions.onCloseSubScreen()
            settings.updatePickFolder(PickFolders.key(console.id, slot), folder.path)
        },
    )
}

@Composable
private fun UnknownTarget(text: String, entry: FocusRequester, actions: AppActions) {
    OnControllerKeys { false }
    Column(Modifier.fillMaxSize().padding(bottom = 6.du), verticalArrangement = Arrangement.spacedBy(18.du)) {
        Text(text, style = ThorType.cardTitle())
        ThorButton(L10n.s(R.string.hint_close), actions.onCloseSubScreen, Modifier.focusRequester(entry))
    }
}

/**
 * A small folder browser. It starts with the storages; A opens a folder, X (or "Use this folder")
 * takes the open folder, B goes one folder up and closes the screen at the storages. It only reads
 * folder listings: nothing is created, moved, copied or deleted. [dir] is the open folder (null =
 * the storages), kept by the caller so the hint bar can see it.
 */
@Composable
internal fun FolderBrowser(
    heading: String,
    hint: String,
    note: String,
    dir: File?,
    onDirChange: (File?) -> Unit,
    entry: FocusRequester,
    onChoose: (File) -> Unit,
) {
    val context = LocalContext.current
    val storages = remember { Storages.list(context) }
    // When going up, focus goes to the folder we came from.
    var cameFrom by remember { mutableStateOf<File?>(null) }
    var folders by remember(dir) { mutableStateOf(if (dir == null) storages.map { it.root } else null) }
    var loaded by remember(dir) { mutableStateOf(dir == null) }

    fun open(folder: File) {
        cameFrom = null
        onDirChange(folder)
    }

    fun up(from: File) {
        cameFrom = from
        onDirChange(if (storages.any { it.root.absoluteFile == from.absoluteFile }) null else from.parentFile)
    }

    OnControllerKeys { button ->
        when (button) {
            ControllerButton.B -> if (dir != null) {
                up(dir)
                true
            } else {
                false // closes the screen
            }
            ControllerButton.X -> {
                if (dir != null) onChoose(dir)
                true
            }
            else -> false
        }
    }

    LaunchedEffect(dir) {
        if (dir != null) {
            folders = withContext(Dispatchers.IO) { FolderChooser.folders(dir) }
            loaded = true
        }
    }
    // Focus into the new listing once it is there (the old rows are gone).
    LaunchedEffect(dir, loaded) {
        if (loaded) {
            withFrameNanos { }
            entry.tryFocus()
        }
    }

    val list = folders.orEmpty()
    val focusIndex = list.indexOfFirst { it.absoluteFile == cameFrom?.absoluteFile }.coerceAtLeast(0)
    Column(Modifier.fillMaxSize().padding(bottom = 6.du), verticalArrangement = Arrangement.spacedBy(18.du)) {
        Column(
            Modifier
                .fillMaxWidth()
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 28.du, vertical = 20.du),
            verticalArrangement = Arrangement.spacedBy(10.du),
        ) {
            Text(L10n.s(R.string.cf_label), style = ThorType.label())
            Text(heading, style = ThorType.cardTitle())
            Text(hint + note, style = ThorType.style(15, color = ThorColors.Body, lineHeight = 1.45f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.du)) {
                Text(
                    dir?.path ?: L10n.s(R.string.cf_storages),
                    style = ThorType.style(15, FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (dir != null && (!loaded || folders != null)) {
                    ThorButton(
                        L10n.s(R.string.cf_use_this),
                        { onChoose(dir) },
                        if (loaded && list.isEmpty()) Modifier.focusRequester(entry) else Modifier,
                        kind = ButtonKind.Small,
                        badge = "X",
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
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ThorDimens.ScrollBleed), verticalArrangement = Arrangement.spacedBy(4.du)) {
                when {
                    !loaded -> Text(L10n.s(R.string.sb_reading), style = ThorType.body(), modifier = Modifier.padding(10.du))
                    folders == null -> Text(L10n.s(R.string.cf_cant_read), style = ThorType.body(), modifier = Modifier.padding(10.du))
                    list.isEmpty() -> Text(L10n.s(R.string.cf_no_folders), style = ThorType.body(), modifier = Modifier.padding(10.du))
                }
                list.forEachIndexed { index, folder ->
                    val storage = if (dir == null) storages.getOrNull(index) else null
                    ListRow(
                        storage?.label ?: folder.name,
                        onActivate = { open(folder) },
                        subtitle = storage?.root?.path,
                        titleSize = 18,
                        modifier = if (index == focusIndex) Modifier.focusRequester(entry) else Modifier,
                    )
                }
            }
        }
    }
}

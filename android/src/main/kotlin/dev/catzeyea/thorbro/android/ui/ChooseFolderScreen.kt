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
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.FolderChooser
import dev.catzeyea.thorbro.android.saves.EmulatorSpec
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * "Choose folder" in the Saves tab: a small folder browser for an emulator's save folder. It starts
 * with the storages; A opens a folder, X (or "Use this folder") takes the open folder, B goes one
 * folder up and closes the screen at the storages. It only reads folder listings: nothing is
 * created, moved, copied or deleted. The chosen path is stored in [AppSettings].
 */
@Composable
fun ChooseSaveFolderScreen(packageName: String, saves: SavesController, entry: FocusRequester, actions: AppActions) {
    val emulator = Emulators.ALL.firstOrNull { it.packageName == packageName }
    val context = LocalContext.current
    val storages = remember { Storages.list(context) }
    val dir = saves.chooserDir
    // When going up, focus goes to the folder we came from.
    var cameFrom by remember { mutableStateOf<File?>(null) }
    var folders by remember(dir) { mutableStateOf(if (dir == null) storages.map { it.root } else null) }
    var loaded by remember(dir) { mutableStateOf(dir == null) }

    fun open(folder: File) {
        cameFrom = null
        saves.chooserDir = folder
    }

    fun up(from: File) {
        cameFrom = from
        saves.chooserDir = if (storages.any { it.root.absoluteFile == from.absoluteFile }) null else from.parentFile
    }

    fun choose(folder: File, emulator: EmulatorSpec) {
        actions.onCloseSubScreen()
        saves.chooseFolder(emulator, folder)
    }

    OnControllerKeys { button ->
        val current = saves.chooserDir
        when (button) {
            ControllerButton.B -> if (current != null) {
                up(current)
                true
            } else {
                false // closes the screen
            }
            ControllerButton.X -> {
                if (current != null && emulator != null) choose(current, emulator)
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
            Text("choose folder", style = ThorType.label())
            if (emulator == null) {
                Text("This emulator is unknown.", style = ThorType.cardTitle())
                ThorButton("Close", actions.onCloseSubScreen, Modifier.focusRequester(entry))
                return@Column
            }
            Text("Where are the ${emulator.label} saves?", style = ThorType.cardTitle())
            Text(
                (emulator.chooseFolderHint ?: "Open the folder with the .sav files and press X.") +
                    " ThorBro then also looks there. It only reads this folder: nothing is moved, copied or deleted.",
                style = ThorType.style(15, color = ThorColors.Body, lineHeight = 1.45f),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.du)) {
                Text(
                    dir?.path ?: "Storages",
                    style = ThorType.style(15, FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (dir != null && (!loaded || folders != null)) {
                    ThorButton(
                        "Use this folder",
                        { choose(dir, emulator) },
                        if (loaded && list.isEmpty()) Modifier.focusRequester(entry) else Modifier,
                        kind = ButtonKind.Small,
                        badge = "X",
                    )
                }
            }
        }
        if (emulator == null) return@Column
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .panel(ThorShapes.GamesList, shadow = ThorShapes.PcCardShadow)
                .padding(horizontal = 18.du, vertical = 18.du),
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(ThorDimens.ScrollBleed), verticalArrangement = Arrangement.spacedBy(4.du)) {
                when {
                    !loaded -> Text("Reading …", style = ThorType.body(), modifier = Modifier.padding(10.du))
                    folders == null -> Text("Can't read this folder. Press B to go back.", style = ThorType.body(), modifier = Modifier.padding(10.du))
                    list.isEmpty() -> Text("No folders in here.", style = ThorType.body(), modifier = Modifier.padding(10.du))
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

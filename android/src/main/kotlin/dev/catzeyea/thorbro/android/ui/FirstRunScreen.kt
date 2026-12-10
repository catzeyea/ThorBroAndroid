package dev.catzeyea.thorbro.android.ui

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.apps.KnownApps
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.GameLibrary
import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * First-run setup assistant (issue #49): one scrolling page with four steps, each showing its state
 * right now, so it can be run again at any time. Everything has a button, so it works with the Thor's
 * buttons (D-pad down to the next button, A presses). Nothing here is required: "Done" (or B) closes it.
 *
 * 1. "All files access" with the reason.
 * 2. The ES-DE library found (path and console folders); "Game folders" to adjust.
 * 3. Moonlight installed or not, with the download link.
 * 4. How pairing with Sunshine works and how to send the profile from ThorBro on the PC.
 */
@Composable
fun FirstRunScreen(state: AppUiState, settings: AppSettings, entry: FocusRequester, actions: AppActions) {
    val context = LocalContext.current
    var library by remember { mutableStateOf<GameLibrary?>(null) }
    var searched by remember { mutableStateOf(false) }
    LaunchedEffect(state.allFilesAccess) {
        library = withContext(Dispatchers.IO) { Libraries.find(Storages.list(context)).firstOrNull() }
        searched = true
    }
    // Shown once: it opens by itself only on the first start, however it is closed.
    LaunchedEffect(Unit) { settings.firstRunDone = true }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = ThorDimens.ScrollBleed),
        verticalArrangement = Arrangement.spacedBy(18.du),
    ) {
        Text("Setup assistant", style = ThorType.cardTitle())
        Text("Four quick steps. Nothing is required, and you can open this again from the ThorBro tab or the menu.", style = ThorType.body())

        Step("1  All files access", ok = state.allFilesAccess) {
            Text(
                if (state.allFilesAccess) "Allowed. ThorBro can sort files and back up saves."
                else "ThorBro needs it to see and move your game files and to read the emulators' save folders. It never uploads anything. The only network feature is Receive from PC, and it is off until you start it.",
                style = ThorType.body(),
            )
            if (!state.allFilesAccess) ThorButton("Allow all files access", actions.onOpenAllFilesAccess, Modifier.focusRequester(entry), kind = ButtonKind.Small, fontSize = 14)
        }

        Step("2  Game library", ok = library != null) {
            val found = library
            Text(
                when {
                    !searched -> "Looking …"
                    found == null -> "No ES-DE ROMs folder found yet. It is the folder called ROMs at the top of internal storage or the SD card, with one folder per console in it."
                    else -> "Found ${found.path.path} (${found.label}) with ${found.systems.size} console folders: " +
                        found.systems.keys.take(MAX_SHOWN).joinToString(", ") + if (found.systems.size > MAX_SHOWN) " …" else ""
                },
                style = ThorType.body(),
            )
            ThorButton("Game folders", { actions.onOpenSubScreen(SubScreen.GameFolders) }, kind = ButtonKind.Small, fontSize = 14)
        }

        Step("3  Moonlight", ok = state.moonlight.installed) {
            Text(
                if (state.moonlight.installed) "Installed${state.moonlight.versionName?.let { " ($it)" } ?: ""}."
                else "Moonlight plays your PC games on the Thor. It is not installed yet.",
                style = ThorType.body(),
            )
            if (!state.moonlight.installed) ThorButton("Get Moonlight", { actions.onOpenUrl(KnownApps.MOONLIGHT_WEBSITE) }, kind = ButtonKind.Small, fontSize = 14)
        }

        Step("4  Pair with your PC", ok = null) {
            Text(
                "On the PC, install Sunshine and open ThorBro. In Moonlight, add your PC and enter the PIN in Sunshine's web page to pair. " +
                    "Then plug the Thor into the PC and send the stream profile from ThorBro on the PC: your games show up in the Stream tab.",
                style = ThorType.body(),
            )
        }

        ThorButton("Done", actions.onCloseSubScreen, if (state.allFilesAccess) Modifier.focusRequester(entry) else Modifier)
    }
}

private const val MAX_SHOWN = 12

/** A step card: title with a state mark (done, open, or none for a plain explanation) and its content. */
@Composable
private fun Step(title: String, ok: Boolean?, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().panel(ThorShapes.SetupCards[0], shadow = ThorShapes.PcCardShadow).padding(horizontal = 24.du, vertical = 20.du),
        verticalArrangement = Arrangement.spacedBy(10.du),
    ) {
        val mark = when (ok) { true -> "  ✓"; false -> ""; null -> "" }
        Text(title + mark, style = ThorType.style(22, FontWeight.Bold, lineHeight = 1.2f))
        content()
    }
}

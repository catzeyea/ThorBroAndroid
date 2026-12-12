package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.apps.KnownApps
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.GameLibrary
import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.focusableCard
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
        Text(L10n.s(R.string.fr_title), style = ThorType.cardTitle())
        Text(L10n.s(R.string.fr_intro), style = ThorType.body())

        Step(L10n.s(R.string.fr_step1), ok = state.allFilesAccess, Modifier.focusRequester(entry)) {
            Text(
                if (state.allFilesAccess) L10n.s(R.string.fr_access_ok)
                else L10n.s(R.string.fr_access_why),
                style = ThorType.body(),
            )
            if (!state.allFilesAccess) ThorButton(L10n.s(R.string.fr_allow_access), actions.onOpenAllFilesAccess, kind = ButtonKind.Small, fontSize = 14)
        }

        Step(L10n.s(R.string.fr_step2), ok = library != null) {
            val found = library
            Text(
                when {
                    !searched -> L10n.s(R.string.fr_looking)
                    found == null -> L10n.s(R.string.fr_no_library)
                    else -> L10n.s(R.string.fr_found_library, found.path.path, found.label, found.systems.size) +
                        found.systems.keys.take(MAX_SHOWN).joinToString(", ") + if (found.systems.size > MAX_SHOWN) " …" else ""
                },
                style = ThorType.body(),
            )
            ThorButton(L10n.s(R.string.fr_game_folders), { actions.onOpenSubScreen(SubScreen.GameFolders) }, kind = ButtonKind.Small, fontSize = 14)
        }

        Step(L10n.s(R.string.fr_step3), ok = state.moonlight.installed) {
            Text(
                if (state.moonlight.installed) L10n.s(R.string.fr_installed, state.moonlight.versionName?.let { " ($it)" } ?: "")
                else L10n.s(R.string.fr_moonlight_missing),
                style = ThorType.body(),
            )
            if (!state.moonlight.installed) ThorButton(L10n.s(R.string.fr_get_moonlight), { actions.onOpenUrl(KnownApps.MOONLIGHT_WEBSITE) }, kind = ButtonKind.Small, fontSize = 14)
        }

        Step(L10n.s(R.string.fr_step4), ok = null) {
            Text(
                L10n.s(R.string.fr_pair_body),
                style = ThorType.body(),
            )
        }

        ThorButton(L10n.s(R.string.fr_done), actions.onCloseSubScreen)
        // Room for the button's hard shadow and focus ring below it, so "Done" is not cut off (issue #107).
        Spacer(Modifier.height(ThorDimens.ScrollBleed))
    }
}

private const val MAX_SHOWN = 12

/** A step card: title with a state mark (done, open, or none for a plain explanation) and its content. */
@Composable
private fun Step(title: String, ok: Boolean?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val corners = ThorShapes.SetupCards[0]
    Column(
        modifier.fillMaxWidth().focusableCard(corners.shape(), interaction).panel(corners, shadow = ThorShapes.PcCardShadow).padding(horizontal = 24.du, vertical = 20.du),
        verticalArrangement = Arrangement.spacedBy(10.du),
    ) {
        val mark = when (ok) { true -> "  ✓"; false -> ""; null -> "" }
        Text(title + mark, style = ThorType.style(22, FontWeight.Bold, lineHeight = 1.2f))
        content()
    }
}

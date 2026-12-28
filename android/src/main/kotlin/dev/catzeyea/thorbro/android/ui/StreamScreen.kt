package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.InfoRow
import dev.catzeyea.thorbro.android.ui.components.StatusChip
import dev.catzeyea.thorbro.android.ui.components.StepNumber
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

/**
 * Stream tab: the PC from the profile on the left; on the right step 1 (Tailscale) and step 2
 * (Connect to PC) with the PC's games, so a game can be started directly. Without a profile the PC
 * card points to Setup.
 *
 * X or a long press on a game (or on Connect to PC, which starts the Desktop entry) asks the
 * launcher for a home-screen shortcut to it (issue #32, launch/GameShortcuts.kt).
 */
@Composable
fun StreamScreen(state: AppUiState, entry: FocusRequester, actions: AppActions) {
    // The Sunshine app that X would put on the home screen: the focused game button, or null.
    var shortcutTarget by remember { mutableStateOf<String?>(null) }
    OnControllerKeys { button ->
        val game = shortcutTarget
        if (button == ControllerButton.X && game != null) {
            actions.onPinShortcut(game)
            true
        } else {
            false
        }
    }
    val overview = StreamModel.overview(state.storedProfile)
    val openSetup = { actions.onOpenSubScreen(SubScreen.Setup) }
    Row(Modifier.fillMaxSize().padding(bottom = 6.du), horizontalArrangement = Arrangement.spacedBy(24.du)) {
        PcCard(overview, state.importMessage, entry, openSetup, Modifier.width(340.du).fillMaxHeight())
        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(18.du)) {
            TailscaleStep(tailscaleInstalled = state.tailscale.installed, onOpen = actions.onOpenTailscale)
            ConnectStep(state, overview, entry, actions, Modifier.weight(1f), shortcutTarget = { shortcutTarget }, onShortcutTarget = { shortcutTarget = it })
        }
    }
}

@Composable
private fun PcCard(overview: StreamOverview, importMessage: ImportMessage?, entry: FocusRequester, onOpenSetup: () -> Unit, modifier: Modifier) {
    Column(
        modifier
            .panel(ThorShapes.PcCard, shadow = ThorShapes.PcCardShadow)
            .padding(horizontal = 22.du, vertical = 22.du),
        verticalArrangement = Arrangement.spacedBy(12.du),
    ) {
        Text(L10n.s(R.string.stream_your_pc), style = ThorType.label())
        when (overview) {
            StreamOverview.NoProfile -> {
                Text(L10n.s(R.string.stream_no_profile), style = ThorType.cardTitle())
                Text(L10n.s(R.string.stream_no_profile_body), style = ThorType.body())
                ImportError(importMessage)
                // The Setup hint: gets the first focus while there is no profile.
                ThorButton(L10n.s(R.string.stream_open_setup), onOpenSetup, Modifier.focusRequester(entry))
            }
            is StreamOverview.Ready -> {
                Text(overview.pcName, style = ThorType.bigTitle())
                StatusChip(L10n.s(R.string.stream_profile_received))
                ImportError(importMessage)
                Column(Modifier.padding(top = 8.du), verticalArrangement = Arrangement.spacedBy(10.du)) {
                    InfoRow(L10n.s(R.string.stream_tailscale_address), overview.tailscaleAddress ?: L10n.s(R.string.stream_not_in_profile))
                    InfoRow(L10n.s(R.string.stream_home_network), overview.homeAddress ?: L10n.s(R.string.stream_not_in_profile), divider = false)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text(L10n.s(R.string.stream_wrong_pc), style = ThorType.small())
    }
}

/** Shows why the last profile was rejected. A successful import is already visible as the profile itself. */
@Composable
private fun ImportError(message: ImportMessage?) {
    if (message != null && message.isError) {
        Text(message.text, style = ThorType.style(14, FontWeight.SemiBold, ThorColors.Danger, lineHeight = 1.4f))
    }
}

@Composable
private fun TailscaleStep(tailscaleInstalled: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .panel(ThorShapes.StepCardQuiet, shadow = ThorShapes.StepQuietShadow)
            .padding(horizontal = 20.du, vertical = 14.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.du),
    ) {
        StepNumber(1, ThorColors.Sage, diameter = 46, fontSize = 22)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.du)) {
            Text(L10n.s(R.string.stream_turn_on_tailscale), style = ThorType.style(21, FontWeight.Bold))
            Text(L10n.s(R.string.stream_skip_tailscale), style = ThorType.style(15, color = ThorColors.Body))
            if (!tailscaleInstalled) NotInstalled("Tailscale")
        }
        ThorButton(L10n.s(R.string.stream_open_tailscale), onOpen, fontSize = 17)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectStep(
    state: AppUiState,
    overview: StreamOverview,
    entry: FocusRequester,
    actions: AppActions,
    modifier: Modifier,
    shortcutTarget: () -> String?,
    onShortcutTarget: (String?) -> Unit,
) {
    // Reports the game behind a focused button (for X). When focus leaves it, the target is cleared,
    // unless another button already set its own (the order of the two focus events doesn't matter).
    fun Modifier.shortcutFor(game: String) = onFocusChanged { focus ->
        if (focus.isFocused) onShortcutTarget(game) else if (shortcutTarget() == game) onShortcutTarget(null)
    }
    Column(
        modifier
            .fillMaxWidth()
            .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.du, vertical = 18.du),
        verticalArrangement = Arrangement.spacedBy(14.du),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.du)) {
            StepNumber(2, ThorColors.Orange, diameter = 46, fontSize = 22)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.du)) {
                Text(L10n.s(R.string.stream_connect_title), style = ThorType.style(25, FontWeight.Bold))
                Text(L10n.s(R.string.stream_connect_body), style = ThorType.style(15, color = ThorColors.Body))
                if (!state.moonlight.installed) NotInstalled("Moonlight")
                if (overview is StreamOverview.NoProfile) {
                    Text(L10n.s(R.string.stream_needs_profile), style = ThorType.style(14, FontWeight.SemiBold, ThorColors.Orange))
                }
            }
            if (overview is StreamOverview.Ready) {
                val desktop = (overview.connect as? ConnectAction.StartApp)?.appName
                ThorButton(
                    L10n.s(R.string.stream_connect),
                    actions.onConnect,
                    (if (desktop != null) Modifier.shortcutFor(desktop) else Modifier).focusRequester(entry),
                    kind = ButtonKind.Main,
                    fontSize = 21,
                    onLongPress = desktop?.let { { actions.onPinShortcut(it) } },
                )
            }
        }
        when (val games = StreamModel.games(state.storedProfile, state.lastPcGame)) {
            is GamesContent.Games -> {
                Text(L10n.s(R.string.stream_or_game), style = ThorType.label())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.du), verticalArrangement = Arrangement.spacedBy(10.du)) {
                    games.games.forEach { game ->
                        // key: when the order changes, focus (and with it X) stays with its game.
                        key(game) {
                            ThorButton(
                                game,
                                { actions.onLaunchGame(game) },
                                Modifier.shortcutFor(game),
                                kind = ButtonKind.Secondary,
                                fontSize = 17,
                                onLongPress = { actions.onPinShortcut(game) },
                            )
                        }
                    }
                }
            }
            is GamesContent.NoGames -> Text(
                L10n.s(R.string.stream_no_games, games.pcName),
                style = ThorType.small(),
            )
            GamesContent.NoProfile -> Unit
        }
        ThorButton(L10n.s(R.string.stream_open_moonlight_only), actions.onOpenMoonlight, kind = ButtonKind.Small, fontSize = 15)
    }
}

@Composable
private fun NotInstalled(appName: String) {
    Text(
        L10n.s(R.string.stream_not_installed, appName),
        style = ThorType.style(14, FontWeight.SemiBold, ThorColors.Danger, lineHeight = 1.4f),
    )
}

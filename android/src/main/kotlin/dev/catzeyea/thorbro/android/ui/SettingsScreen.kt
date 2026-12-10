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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.pick.PickConsoles
import dev.catzeyea.thorbro.android.pick.PickFolders
import dev.catzeyea.thorbro.android.pick.PickSlot
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

/**
 * Settings tab (issue #46): where ThorBro opens when another app asks it to pick a file for a game.
 * Per console one row for each of Update, DLC, Mods, Gamesave and the game directory. A on a row
 * opens "Choose folder"; the row shows the folder, or "not set". A folder that is not set only means
 * the picker asks first (it never blocks anything).
 */
@Composable
fun SettingsScreen(settings: AppSettings, entry: FocusRequester, actions: AppActions) {
    val folders = settings.pickFolders
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = ThorDimens.ScrollBleed),
        verticalArrangement = Arrangement.spacedBy(22.du),
    ) {
        Text(
            "When another app asks for a file (for example an update or DLC in Eden), ThorBro opens in the folder set here.",
            style = ThorType.body(),
        )
        PickConsoles.ALL.forEachIndexed { consoleIndex, console ->
            Column(
                Modifier.fillMaxWidth().panel(ThorShapes.SetupCards[consoleIndex % ThorShapes.SetupCards.size], shadow = ThorShapes.PcCardShadow).padding(horizontal = 24.du, vertical = 20.du),
                verticalArrangement = Arrangement.spacedBy(6.du),
            ) {
                Text(console.label, style = ThorType.style(22, FontWeight.Bold, lineHeight = 1.2f))
                PickSlot.entries.forEachIndexed { index, slot ->
                    ListRow(
                        slot.label,
                        onActivate = {
                            settings.pickChooserDir = null
                            actions.onOpenSubScreen(SubScreen.ChoosePickFolder(console.id, slot.id))
                        },
                        subtitle = folders[PickFolders.key(console.id, slot)] ?: "not set",
                        trailing = "Choose",
                        titleSize = 18,
                        modifier = if (consoleIndex == 0 && index == 0) Modifier.focusRequester(entry) else Modifier,
                    )
                }
            }
        }
    }
}

package dev.catzeyea.thorbro.android.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.ui.AppActions
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

@Composable
internal fun MenuOverlay(entry: FocusRequester, actions: AppActions, modifier: Modifier) {
    OnControllerKeys { false }
    Column(
        modifier
            .width(300.du)
            .panel(ThorShapes.PcCard, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
            .padding(16.du),
        verticalArrangement = Arrangement.spacedBy(6.du),
    ) {
        Text(L10n.s(R.string.menu_label), style = ThorType.label(), modifier = Modifier.padding(start = 8.du, bottom = 4.du))
        ListRow(L10n.s(R.string.menu_setup), onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.Setup) }, modifier = Modifier.focusRequester(entry))
        ListRow(L10n.s(R.string.fr_title), onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.FirstRun) })
        ListRow(L10n.s(R.string.fr_game_folders), onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.GameFolders) })
        ListRow(L10n.s(R.string.remap_title), onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.ControllerRemap) })
        ListRow(L10n.s(R.string.menu_about), onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.About) })
        ListRow(L10n.s(R.string.menu_how), onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.Help) })
    }
}

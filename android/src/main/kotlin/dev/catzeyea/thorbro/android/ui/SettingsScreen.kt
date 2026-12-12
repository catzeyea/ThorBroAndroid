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
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.catzeyea.thorbro.android.apps.checkInstalled
import dev.catzeyea.thorbro.android.saves.EmulatorLinks
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.pick.PickConsoles
import dev.catzeyea.thorbro.android.pick.PickFolders
import dev.catzeyea.thorbro.android.pick.PickSlot
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorThemes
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
    val context = LocalContext.current
    // Which emulators are installed: read when the tab is shown, not polled.
    val installed = remember { Emulators.ALL.associate { it.packageName to context.packageManager.checkInstalled(it.packageName) } }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = ThorDimens.ScrollBleed),
        verticalArrangement = Arrangement.spacedBy(22.du),
    ) {
        Text(
            "When another app asks for a file (for example an update or DLC in Eden), ThorBro opens in the folder set here.",
            style = ThorType.body(),
        )
        Column(
            Modifier.fillMaxWidth().panel(ThorShapes.SetupCards[3], shadow = ThorShapes.PcCardShadow).padding(horizontal = 24.du, vertical = 20.du),
            verticalArrangement = Arrangement.spacedBy(6.du),
        ) {
            Text("Theme", style = ThorType.style(22, FontWeight.Bold, lineHeight = 1.2f))
            Text("Pick the colors of the whole app. It changes at once and is remembered.", style = ThorType.small())
            ThorThemes.All.forEachIndexed { index, palette ->
                ListRow(
                    palette.label,
                    onActivate = { settings.updateTheme(palette) },
                    trailing = if (settings.theme.id == palette.id) "active" else null,
                    selected = settings.theme.id == palette.id,
                    titleSize = 18,
                    modifier = if (index == 0) Modifier.focusRequester(entry) else Modifier,
                )
            }
        }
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
                        modifier = Modifier,
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().panel(ThorShapes.SetupCards[2], shadow = ThorShapes.PcCardShadow).padding(horizontal = 24.du, vertical = 20.du),
            verticalArrangement = Arrangement.spacedBy(6.du),
        ) {
            Text("Notifications", style = ThorType.style(22, FontWeight.Bold, lineHeight = 1.2f))
            Text(
                "Once an hour ThorBro looks at the names of the files in your default scan folder (Download unless you changed it). " +
                    "If new games arrived it shows one notification that opens the scan preview. Nothing is moved by itself. " +
                    "Needs All files access and the notification permission.",
                style = ThorType.small(),
            )
            ListRow(
                "Notify about new downloads",
                onActivate = { actions.onSetWatchDownloads(!settings.watchDownloads) },
                trailing = if (settings.watchDownloads) "on" else "off",
                selected = settings.watchDownloads,
                titleSize = 18,
            )
        }
        Column(
            Modifier.fillMaxWidth().panel(ThorShapes.SetupCards[1], shadow = ThorShapes.PcCardShadow).padding(horizontal = 24.du, vertical = 20.du),
            verticalArrangement = Arrangement.spacedBy(6.du),
        ) {
            Text("Emulators", style = ThorType.style(22, FontWeight.Bold, lineHeight = 1.2f))
            Text("A opens an installed emulator, or its download page if it is missing. ThorBro never installs anything.", style = ThorType.small())
            Emulators.ALL.forEach { emulator ->
                val app = installed.getValue(emulator.packageName)
                val link = EmulatorLinks.downloadPage(emulator.packageName)
                ListRow(
                    emulator.label,
                    onActivate = {
                        when {
                            app.installed -> actions.onOpenApp(emulator.packageName, emulator.label)
                            link != null -> actions.onOpenUrl(link)
                        }
                    },
                    subtitle = (if (app.installed) "installed" + (app.versionName?.let { " · $it" } ?: "") else "not installed") + " · " + emulator.packageName,
                    trailing = when {
                        app.installed -> "Open"
                        link != null -> "Get"
                        else -> null
                    },
                    titleSize = 18,
                )
            }
        }
    }
}

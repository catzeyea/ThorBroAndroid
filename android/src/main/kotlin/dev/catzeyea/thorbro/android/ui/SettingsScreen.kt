package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.catzeyea.thorbro.android.apps.checkInstalled
import dev.catzeyea.thorbro.android.saves.EmulatorLinks
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.pick.PickConsoles
import dev.catzeyea.thorbro.android.pick.PickFolders
import dev.catzeyea.thorbro.android.pick.PickSlot
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.SectionPanel
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.theme.CustomColors
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.hex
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
fun SettingsScreen(settings: AppSettings, files: FilesController, entry: FocusRequester, actions: AppActions) {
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
        SectionPanel("Theme", 3) {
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
            // Custom colors: A on a color row steps to the next swatch of that color; the theme switches to "Custom colors" at once.
            ListRow(
                "Custom colors",
                onActivate = { settings.updateCustomColors(settings.customColors) },
                trailing = if (settings.theme.id == "custom") "active" else null,
                selected = settings.theme.id == "custom",
                titleSize = 18,
            )
            CustomColors.Field.entries.forEach { field ->
                val current = settings.customColors.get(field)
                ListRow(
                    field.label,
                    onActivate = {
                        val presets = field.presets
                        val next = presets[(presets.indexOf(current) + 1).mod(presets.size)]
                        settings.updateCustomColors(settings.customColors.with(field, next))
                    },
                    subtitle = hex(current) + " · A for the next color",
                    trailing = "Change",
                    titleSize = 16,
                )
            }
            ListRow(
                "Reset custom colors",
                onActivate = { settings.updateCustomColors(CustomColors.Default) },
                titleSize = 16,
            )
            settings.customColors.contrastWarnings().forEach { warning ->
                Text("Warning: $warning", style = ThorType.small().copy(color = ThorColors.Danger))
            }
        }
        SectionPanel("Appearance", 0) {
            Text("Size, tabs and cards. Changes apply at once and are remembered. Hidden tabs are brought back here.", style = ThorType.small())
            ListRow(
                "Density",
                onActivate = { settings.updateDensity(Density.entries[(settings.density.ordinal + 1) % Density.entries.size]) },
                subtitle = "Text size and spacing of the whole app",
                trailing = settings.density.label,
                titleSize = 18,
            )
            ListRow(
                "Files: start in",
                onActivate = { files.showGrid(!files.grid) },
                subtitle = "The view Files opens in (the List / Grid buttons change it too)",
                trailing = if (files.grid) "Grid" else "List",
                titleSize = 18,
            )
            ListRow(
                "Files: tile size",
                onActivate = { files.updateTileSize(TileSize.entries[(files.tileSize.ordinal + 1) % TileSize.entries.size]) },
                subtitle = "Tiles in the Files grid: small = 8 per row, large = 4",
                trailing = files.tileSize.label,
                titleSize = 18,
            )
            LayoutOptions.HIDEABLE_TABS.forEach { tab ->
                val shown = tab.name !in settings.hiddenTabs
                ListRow(
                    "Tab: ${tab.title}",
                    onActivate = { settings.toggleTab(tab) },
                    trailing = if (shown) "shown" else "hidden",
                    selected = shown,
                    titleSize = 18,
                )
            }
            LayoutOptions.HIDEABLE_CARDS.forEach { gauge ->
                val shown = gauge.name !in settings.hiddenStartCards
                ListRow(
                    "Start card: ${gauge.name}",
                    onActivate = { settings.toggleStartCard(gauge) },
                    trailing = if (shown) "shown" else "hidden",
                    selected = shown,
                    titleSize = 18,
                )
            }
        }
        PickConsoles.ALL.forEachIndexed { consoleIndex, console ->
            SectionPanel(console.label, consoleIndex) {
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
        SectionPanel("Pictures", 4) {
            Text("In the Files grid the picture can fill the whole tile. Choose when a tile shows its name.", style = ThorType.small())
            ListRow(
                "Show titles in the Files grid",
                onActivate = { files.updateGridTitles(files.gridTitles.next()) },
                trailing = files.gridTitles.label,
                titleSize = 18,
            )
        }
        SectionPanel("Notifications", 2) {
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
        SectionPanel("Emulators", 1) {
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

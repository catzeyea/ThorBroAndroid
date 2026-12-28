package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.apps.checkInstalled
import dev.catzeyea.thorbro.android.health.Gauge
import dev.catzeyea.thorbro.android.pick.PickConsoles
import dev.catzeyea.thorbro.android.pick.PickFolders
import dev.catzeyea.thorbro.android.pick.PickSlot
import dev.catzeyea.thorbro.android.saves.EmulatorLinks
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.SectionPanel
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.theme.CustomColors
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorThemes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import dev.catzeyea.thorbro.android.ui.theme.hex

/**
 * Settings tab (issue #46): where ThorBro opens when another app asks it to pick a file for a game.
 * Per console one row for each of Update, DLC, Mods, Gamesave and the game directory. A on a row
 * opens "Choose folder"; the row shows the folder, or "not set". A folder that is not set only means
 * the picker asks first (it never blocks anything).
 */
@Composable
fun SettingsScreen(settings: AppSettings, files: FilesController, entry: FocusRequester, actions: AppActions, notificationsEnabled: Boolean) {
    val folders = settings.pickFolders
    val context = LocalContext.current
    // Which emulators are installed: read when the tab is shown, not polled.
    val installed = remember { Emulators.ALL.associate { it.packageName to context.packageManager.checkInstalled(it.packageName) } }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = ThorDimens.ScrollBleed),
        verticalArrangement = Arrangement.spacedBy(22.du),
    ) {
        // One page per category instead of one long list: the buttons on top pick the page.
        var page by rememberSaveable { mutableIntStateOf(0) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.du)) {
            SettingsPage.entries.forEachIndexed { i, p ->
                ThorButton(
                    L10n.s(p.title),
                    onClick = { page = i },
                    kind = if (page == i) ButtonKind.Main else ButtonKind.Secondary,
                    badge = null,
                    fontSize = 16,
                    minHeight = 52.dp,
                    modifier = Modifier.weight(1f).then(if (i == 0) Modifier.focusRequester(entry) else Modifier),
                )
            }
        }
        val current = SettingsPage.entries[page]
        if (current == SettingsPage.Theme) {
        SectionPanel(L10n.s(R.string.settings_theme), 3) {
            Text(L10n.s(R.string.settings_theme_body), style = ThorType.small())
            ThorThemes.All.forEach { palette ->
                ListRow(
                    if (palette.id == "contrast") L10n.s(R.string.theme_high_contrast) else palette.label,
                    onActivate = { settings.updateTheme(palette) },
                    trailing = if (settings.theme.id == palette.id) L10n.s(R.string.settings_active) else null,
                    selected = settings.theme.id == palette.id,
                    titleSize = 18,
                )
            }
            // Custom colors: A on a color row steps to the next swatch of that color; the theme switches to "Custom colors" at once.
            ListRow(
                L10n.s(R.string.settings_custom_colors),
                onActivate = { settings.updateCustomColors(settings.customColors) },
                trailing = if (settings.theme.id == "custom") L10n.s(R.string.settings_active) else null,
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
                    subtitle = hex(current) + L10n.s(R.string.settings_next_color),
                    trailing = L10n.s(R.string.settings_change),
                    titleSize = 16,
                )
            }
            ListRow(
                L10n.s(R.string.settings_reset_colors),
                onActivate = { settings.updateCustomColors(CustomColors.Default) },
                titleSize = 16,
            )
            settings.customColors.contrastWarnings().forEach { warning ->
                Text(L10n.s(R.string.settings_warning, warning), style = ThorType.small().copy(color = ThorColors.Danger))
            }
        }
        }
        if (current == SettingsPage.Layout) SectionPanel(L10n.s(R.string.settings_appearance), 0) {
            Text(L10n.s(R.string.settings_appearance_body), style = ThorType.small())
            ListRow(
                L10n.s(R.string.settings_density),
                onActivate = { settings.updateDensity(Density.entries[(settings.density.ordinal + 1) % Density.entries.size]) },
                subtitle = L10n.s(R.string.settings_density_sub),
                trailing = settings.density.label,
                titleSize = 18,
            )
            LayoutOptions.HIDEABLE_TABS.forEach { tab ->
                val shown = tab.name !in settings.hiddenTabs
                ListRow(
                    L10n.s(R.string.settings_tab, tab.title),
                    onActivate = { settings.toggleTab(tab) },
                    trailing = if (shown) L10n.s(R.string.settings_shown) else L10n.s(R.string.settings_hidden),
                    selected = shown,
                    titleSize = 18,
                )
            }
            LayoutOptions.HIDEABLE_CARDS.forEach { gauge ->
                val shown = gauge.name !in settings.hiddenStartCards
                ListRow(
                    L10n.s(R.string.settings_start_card, gaugeLabel(gauge)),
                    onActivate = { settings.toggleStartCard(gauge) },
                    trailing = if (shown) L10n.s(R.string.settings_shown) else L10n.s(R.string.settings_hidden),
                    selected = shown,
                    titleSize = 18,
                )
            }
        }
        if (current == SettingsPage.Files) SectionPanel(L10n.s(R.string.settings_pictures), 4) {
            Text(L10n.s(R.string.settings_pictures_body), style = ThorType.small())
            ListRow(
                L10n.s(R.string.settings_files_start),
                onActivate = { files.showGrid(!files.grid) },
                subtitle = L10n.s(R.string.settings_files_start_sub),
                trailing = if (files.grid) L10n.s(R.string.settings_grid) else L10n.s(R.string.settings_list),
                titleSize = 18,
            )
            ListRow(
                L10n.s(R.string.settings_tile_size),
                onActivate = { files.updateTileSize(TileSize.entries[(files.tileSize.ordinal + 1) % TileSize.entries.size]) },
                subtitle = L10n.s(R.string.settings_tile_size_sub),
                trailing = files.tileSize.label,
                titleSize = 18,
            )
            ListRow(
                L10n.s(R.string.settings_show_titles),
                onActivate = { files.updateGridTitles(files.gridTitles.next()) },
                trailing = files.gridTitles.label,
                titleSize = 18,
            )
        }
        if (current == SettingsPage.Alerts) SectionPanel(L10n.s(R.string.settings_notifications), 2) {
            Text(
                L10n.s(R.string.settings_notify_body),
                style = ThorType.small(),
            )
            ListRow(
                L10n.s(R.string.settings_notify_downloads),
                onActivate = { actions.onSetWatchDownloads(!settings.watchDownloads) },
                trailing = when {
                    !settings.watchDownloads -> L10n.s(R.string.settings_off)
                    !notificationsEnabled -> L10n.s(R.string.settings_blocked)
                    else -> L10n.s(R.string.settings_on)
                },
                selected = settings.watchDownloads,
                titleSize = 18,
            )
        }
        if (current == SettingsPage.Emulators) SectionPanel(L10n.s(R.string.settings_emulators), 1) {
            Text(L10n.s(R.string.settings_emulators_body), style = ThorType.small())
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
                    subtitle = (if (app.installed) L10n.s(R.string.settings_installed) + (app.versionName?.let { " · $it" } ?: "") else L10n.s(R.string.settings_not_installed)) + " · " + emulator.packageName,
                    trailing = when {
                        app.installed -> L10n.s(R.string.settings_open)
                        link != null -> L10n.s(R.string.settings_get)
                        else -> null
                    },
                    titleSize = 18,
                )
            }
        }
        if (current == SettingsPage.Folders) Text(L10n.s(R.string.settings_picker_intro), style = ThorType.body())
        if (current == SettingsPage.Folders) PickConsoles.ALL.forEachIndexed { consoleIndex, console ->
            SectionPanel(console.label, consoleIndex) {
                PickSlot.entries.forEachIndexed { index, slot ->
                    ListRow(
                        slot.label,
                        onActivate = {
                            settings.pickChooserDir = null
                            actions.onOpenSubScreen(SubScreen.ChoosePickFolder(console.id, slot.id))
                        },
                        subtitle = folders[PickFolders.key(console.id, slot)] ?: L10n.s(R.string.settings_not_set),
                        trailing = L10n.s(R.string.settings_choose),
                        titleSize = 18,
                        modifier = Modifier,
                    )
                }
            }
        }
    }
}

/** The pages of the Settings tab, in button order. */
private enum class SettingsPage(val title: Int) {
    Theme(R.string.settings_page_theme),
    Layout(R.string.settings_page_layout),
    Files(R.string.settings_page_files),
    Alerts(R.string.settings_page_alerts),
    Emulators(R.string.settings_emulators),
    Folders(R.string.settings_page_folders),
}

/** The Start cards by name, for the Appearance list. */
private fun gaugeLabel(gauge: Gauge): String = when (gauge) {
    Gauge.Battery -> L10n.s(R.string.gauge_battery)
    Gauge.Internal -> L10n.s(R.string.gauge_internal)
    Gauge.Sd -> L10n.s(R.string.gauge_sd)
    Gauge.Cpu -> L10n.s(R.string.gauge_cpu)
    Gauge.Ram -> L10n.s(R.string.gauge_ram)
    Gauge.Temp -> L10n.s(R.string.gauge_temp)
}

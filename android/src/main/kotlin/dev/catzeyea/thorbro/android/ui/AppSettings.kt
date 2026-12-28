package dev.catzeyea.thorbro.android.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.health.Gauge
import dev.catzeyea.thorbro.android.ui.navigation.AppTab
import dev.catzeyea.thorbro.android.ui.theme.CustomColors
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorPalette
import dev.catzeyea.thorbro.android.ui.theme.ThorThemes

/** App-wide settings from Setup, and save folders chosen in the Saves tab, stored in the app's private preferences. */
class AppSettings(context: Context) {

    private companion object {
        const val KEY_ANIMATIONS = "animations"
        const val KEY_THEME = "theme"
        const val KEY_DENSITY = "density"
        const val KEY_HIDDEN_TABS = "hiddenTabs"
        const val KEY_HIDDEN_CARDS = "hiddenStartCards"
        const val KEY_CUSTOM_COLORS = "customColors"
        const val KEY_SAVE_FOLDER = "saveFolder/"
        const val KEY_PICK_FOLDER = "pickFolder/"
        const val KEY_FIRST_RUN_DONE = "firstRunDone"
        const val KEY_LAST_PC_GAME = "lastPcGame"
    }

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** All motion of the app (see ThorMotion.kt): focus lift and press, thumbnail fade-in, menu pop-in, smooth scrolling. Off = everything appears or moves at once. Default on. */
    var animations by mutableStateOf(prefs.getBoolean(KEY_ANIMATIONS, true))
        private set

    fun updateAnimations(on: Boolean) {
        animations = on
        prefs.edit().putBoolean(KEY_ANIMATIONS, on).apply()
    }

    /** The color theme (Settings tab). Applying it also sets [ThorColors.palette], so the whole UI recolors at once. */
    var theme by mutableStateOf(ThorThemes.byId(prefs.getString(KEY_THEME, null), loadCustomColors()).also { ThorColors.palette = it })
        private set

    /** The five colors of the "Custom colors" theme (kept even while another theme is active). */
    var customColors by mutableStateOf(loadCustomColors())
        private set

    private fun loadCustomColors(): CustomColors = CustomColors.parse(prefs.getString(KEY_CUSTOM_COLORS, null)) ?: CustomColors.Default

    /** Saves new custom colors and switches to the "Custom colors" theme at once. */
    fun updateCustomColors(colors: CustomColors) {
        customColors = colors
        prefs.edit().putString(KEY_CUSTOM_COLORS, colors.encode()).apply()
        updateTheme(colors.toPalette())
    }

    fun updateTheme(palette: ThorPalette) {
        theme = palette
        ThorColors.palette = palette
        prefs.edit().putString(KEY_THEME, palette.id).apply()
    }

    /** Density of the whole app (Settings tab, Appearance). */
    var density by mutableStateOf(Density.byName(prefs.getString(KEY_DENSITY, null)))
        private set

    fun updateDensity(value: Density) {
        density = value
        prefs.edit().putString(KEY_DENSITY, value.name).apply()
    }

    /** Names of the tabs the user hid (see [LayoutOptions.HIDEABLE_TABS]). */
    var hiddenTabs by mutableStateOf(LayoutOptions.decode(prefs.getString(KEY_HIDDEN_TABS, null)))
        private set

    fun toggleTab(tab: AppTab) {
        hiddenTabs = LayoutOptions.toggle(hiddenTabs, tab.name)
        prefs.edit().putString(KEY_HIDDEN_TABS, LayoutOptions.encode(hiddenTabs)).apply()
    }

    /** Names of the Start gauges the user hid. */
    var hiddenStartCards by mutableStateOf(LayoutOptions.decode(prefs.getString(KEY_HIDDEN_CARDS, null)))
        private set

    fun toggleStartCard(gauge: Gauge) {
        hiddenStartCards = LayoutOptions.toggle(hiddenStartCards, gauge.name)
        prefs.edit().putString(KEY_HIDDEN_CARDS, LayoutOptions.encode(hiddenStartCards)).apply()
    }

    /** "Notify about new downloads" (issue #53): off until the user switches it on. The hourly job reads the same keys. */
    var watchDownloads by mutableStateOf(prefs.getBoolean(dev.catzeyea.thorbro.android.watch.DownloadWatchJob.KEY_WATCH, false))
        private set

    fun updateWatchDownloads(on: Boolean) {
        watchDownloads = on
        prefs.edit().putBoolean(dev.catzeyea.thorbro.android.watch.DownloadWatchJob.KEY_WATCH, on).apply()
    }

    /** The PC game started last from this app (the Stream tab shows it first), or null. */
    var lastPcGame: String?
        get() = prefs.getString(KEY_LAST_PC_GAME, null)
        set(value) { prefs.edit().putString(KEY_LAST_PC_GAME, value).apply() }

    /** The setup assistant was shown once (it opens by itself only the first time). */
    var firstRunDone: Boolean
        get() = prefs.getBoolean(KEY_FIRST_RUN_DONE, false)
        set(value) { prefs.edit().putBoolean(KEY_FIRST_RUN_DONE, value).apply() }

    /** The save folder the user chose for the emulator [packageName] ("Choose folder" in the Saves tab), or null. */
    fun saveFolder(packageName: String): String? = prefs.getString(KEY_SAVE_FOLDER + packageName, null)

    fun updateSaveFolder(packageName: String, path: String) {
        prefs.edit().putString(KEY_SAVE_FOLDER + packageName, path).apply()
    }

    /** The folder set in the Settings tab for [key] (see PickFolders.key), or null. Changes are seen by the UI. */
    var pickFolders by mutableStateOf(loadPickFolders())
        private set

    /** The folder open in the Settings tab's "Choose folder" (null = the list of storages). Not stored. */
    var pickChooserDir by mutableStateOf<java.io.File?>(null)

    fun pickFolder(key: String): String? = pickFolders[key]

    fun updatePickFolder(key: String, path: String) {
        prefs.edit().putString(KEY_PICK_FOLDER + key, path).apply()
        pickFolders = pickFolders + (key to path)
    }

    fun clearPickFolder(key: String) {
        prefs.edit().remove(KEY_PICK_FOLDER + key).apply()
        pickFolders = pickFolders - key
    }

    private fun loadPickFolders(): Map<String, String> = prefs.all
        .filterKeys { it.startsWith(KEY_PICK_FOLDER) }
        .mapNotNull { (k, v) -> (v as? String)?.let { k.removePrefix(KEY_PICK_FOLDER) to it } }
        .toMap()
}

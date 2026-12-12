package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.health.Gauge
import dev.catzeyea.thorbro.android.ui.navigation.AppTab

// The layout choices of the Settings tab "Appearance" card (issue #92): density, which tabs and
// Start cards show, and the size of Files grid tiles. Plain logic, so it can be unit-tested.

/** Text size and spacing of the whole app: the design scale is multiplied by [factor]. */
enum class Density(private val labelId: Int, val factor: Float) {
    Compact(R.string.density_compact, 0.9f),
    Normal(R.string.density_normal, 1f),
    Roomy(R.string.density_roomy, 1.12f),
    ;

    val label: String get() = L10n.s(labelId)

    companion object {
        fun byName(name: String?): Density = entries.firstOrNull { it.name == name } ?: Normal
    }
}

/** Size of the tiles in the Files grid (more, smaller tiles or fewer, bigger ones). [Medium] is the old fixed layout. */
enum class TileSize(private val labelId: Int, val columns: Int, val tileHeight: Int) {
    Small(R.string.tile_small, 8, 84),
    Medium(R.string.tile_medium, 6, 108),
    Large(R.string.tile_large, 4, 140),
    ;

    val label: String get() = L10n.s(labelId)

    companion object {
        fun byName(name: String?): TileSize = entries.firstOrNull { it.name == name } ?: Medium
    }
}

object LayoutOptions {
    /** Tabs that can be hidden. Files and Settings always stay (Settings is where they are brought back). */
    val HIDEABLE_TABS = listOf(AppTab.Start, AppTab.Saves, AppTab.Stream, AppTab.ThorBro)

    /** Cards of the Start tab that can be hidden: the gauges. */
    val HIDEABLE_CARDS = Gauge.entries

    /** The tabs to show, in screen order, without the [hidden] ones (tab names). Files and Settings are never hidden. */
    fun visibleTabs(hidden: Set<String>): List<AppTab> =
        AppTab.entries.filter { it !in HIDEABLE_TABS || it.name !in hidden }

    /** The tab to show: [selected], or Files when it is hidden. */
    fun shownTab(selected: AppTab, hidden: Set<String>): AppTab = if (selected in visibleTabs(hidden)) selected else AppTab.Files

    /** [hidden] with [name] switched on or off. */
    fun toggle(hidden: Set<String>, name: String): Set<String> = if (name in hidden) hidden - name else hidden + name

    fun encode(names: Set<String>): String = names.sorted().joinToString(",")

    fun decode(text: String?): Set<String> = text?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet() ?: emptySet()
}

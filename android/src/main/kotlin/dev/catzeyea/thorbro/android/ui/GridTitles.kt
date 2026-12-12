package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R

/** When a Files grid tile shows its name (issue #91, picture first): the picture gets the whole tile, the name is a choice. */
enum class GridTitles(private val labelId: Int) {
    Never(R.string.grid_titles_never),
    Focused(R.string.grid_titles_focused),
    Always(R.string.grid_titles_always),
    ;

    val label: String get() = L10n.s(labelId)

    /** Whether the tile shows its name; [focused] = the D-pad is on it. */
    fun show(focused: Boolean): Boolean = when (this) {
        Never -> false
        Focused -> focused
        Always -> true
    }

    /** The next choice in the Settings row (A cycles). */
    fun next(): GridTitles = entries[(ordinal + 1) % entries.size]

    companion object {
        fun byName(name: String?): GridTitles = entries.firstOrNull { it.name == name } ?: Always
    }
}

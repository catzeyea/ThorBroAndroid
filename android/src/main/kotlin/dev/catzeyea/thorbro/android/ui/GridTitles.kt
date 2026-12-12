package dev.catzeyea.thorbro.android.ui

/** When a Files grid tile shows its name (issue #91, picture first): the picture gets the whole tile, the name is a choice. */
enum class GridTitles(val label: String) {
    Never("Never"),
    Focused("Focused tile only"),
    Always("Always"),
    ;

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

package dev.catzeyea.thorbro.android.ui.navigation

/**
 * Keeps the row a newly listed folder should focus (e.g. the folder B came from) until the list has
 * moved focus there. When the rows are swapped, the old focused row goes away and Compose hands focus
 * to the row at the same index; without the hold that row's focus event would overwrite the target
 * with the old row number.
 */
class FocusHold {
    /** The index that must get focus next, or null (every focus event counts). */
    var target: Int? = null
        private set

    /** A new list was shown; [index] gets focus. */
    fun hold(index: Int) {
        target = index
    }

    /** A row got focus: true if [index] becomes the focus index. Reaching the target ends the hold. */
    fun accept(index: Int): Boolean {
        val t = target ?: return true
        if (index == t) target = null
        return index == t
    }

    /** The list is done placing focus (or the user moved on): later focus events count again. */
    fun release() {
        target = null
    }
}

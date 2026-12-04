package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.saves.SaveEntry

/**
 * Where the user is in the Saves tab, as plain immutable state (unit-tested in SavesBrowseTest).
 *
 * Level 1 shows the console cards ([open] = null), level 2 the games of the [open] console. The
 * controller keeps it, so it survives the game detail (a sub-screen that replaces the tab) and
 * switching tabs with L1/R1.
 *
 * [consoleFocus]: the card that gets focus on level 1 (the console B came back from).
 * [gameFocus]: the game focused last, per console (save key). [marked]: save keys marked with X;
 * they belong to the open console. A save key holds the emulator's package, so the same game in
 * two emulators is two entries, each with its own focus and mark.
 */
data class SavesBrowse(
    val open: Console? = null,
    val consoleFocus: Console = Console.entries.first(),
    val gameFocus: Map<Console, String> = emptyMap(),
    val marked: Set<String> = emptySet(),
) {
    /** True if B does something here (clear the marks or go back to level 1). */
    val canGoBack: Boolean get() = open != null

    /** The game focused last in the open console. */
    val focusedGame: String? get() = open?.let { gameFocus[it] }

    /** A on a card: opens it, without marks. Cards that can't be opened stay closed. */
    fun open(console: ConsoleSaves): SavesBrowse =
        if (!console.canOpen) this else copy(open = console.console, consoleFocus = console.console, marked = emptySet())

    /** B: first clears the marks, then goes back to level 1 (focus on the console it came from). */
    fun back(): SavesBrowse = when {
        open == null -> this
        marked.isNotEmpty() -> copy(marked = emptySet())
        else -> copy(open = null, consoleFocus = open)
    }

    fun focusConsole(console: Console): SavesBrowse = if (consoleFocus == console) this else copy(consoleFocus = console)

    fun focusGame(key: String): SavesBrowse {
        val console = open ?: return this
        return if (gameFocus[console] == key) this else copy(gameFocus = gameFocus + (console to key))
    }

    /** X on a game of the open console. */
    fun toggleMark(key: String): SavesBrowse = when {
        open == null -> this
        key in marked -> copy(marked = marked - key)
        else -> copy(marked = marked + key)
    }

    /** X on [save]: a card that can't be backed up (empty, unreadable) can't be marked, only unmarked. */
    fun toggleMark(save: SaveEntry): SavesBrowse = if (!save.canBackUp && save.key !in marked) this else toggleMark(save.key)

    /** "Mark all": every entry of every section that can be backed up, added to the marks there are. */
    fun markAll(console: ConsoleSaves): SavesBrowse = copy(marked = marked + markable(console).map { it.key })

    fun clearMarks(): SavesBrowse = if (marked.isEmpty()) this else copy(marked = emptySet())

    /** True when every entry that can be marked is ("Mark all" has nothing left to do). */
    fun allShownMarked(console: ConsoleSaves): Boolean = markable(console).let { list -> list.isNotEmpty() && list.all { it.key in marked } }

    /** The entries X can mark: all but memory cards that can't be backed up. */
    private fun markable(console: ConsoleSaves): List<SaveEntry> = shown(console).filter { it.canBackUp }

    /** The games on screen, all sections in order (the same order as the console's saves). */
    fun shown(console: ConsoleSaves): List<SaveEntry> = console.saves

    /** "Back up (n)": the marked entries of the console that can be backed up, in screen order. */
    fun backupTargets(console: ConsoleSaves): List<SaveEntry> = console.saves.filter { it.key in marked && it.canBackUp }

    /**
     * "Restore" opens the game detail of one game: the marked one, or the focused one when nothing is
     * marked. Null (button greyed out) with several marks, for an emulator that can't restore
     * (Peanuts), and for a game without backups.
     */
    fun restoreTarget(console: ConsoleSaves): SaveEntry? {
        val key = when (marked.size) {
            0 -> focusedGame
            1 -> marked.single()
            else -> null
        } ?: return null
        return console.saves.firstOrNull { it.key == key }?.takeIf { it.emulator.canRestore && it.backups.isNotEmpty() }
    }

    /** Index of the game that gets focus in [shown]: the remembered one, else the first; -1 if none. */
    fun focusIndex(console: ConsoleSaves): Int {
        val list = shown(console)
        if (list.isEmpty()) return -1
        return list.indexOfFirst { it.key == focusedGame }.coerceAtLeast(0)
    }

    /**
     * After the saves were read again: marks of games that are gone (or can no longer be backed up)
     * are dropped, and a console that can no longer be opened goes back to level 1.
     */
    fun prune(consoles: List<ConsoleSaves>): SavesBrowse {
        val console = consoles.firstOrNull { it.console == open }
        if (open != null && console?.canOpen != true) return copy(open = null, consoleFocus = open, marked = emptySet())
        if (console == null) return this
        val keys = markable(console).mapTo(HashSet()) { it.key }
        val keptMarks = marked.filterTo(LinkedHashSet()) { it in keys }
        return if (keptMarks == marked) this else copy(marked = keptMarks)
    }
}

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
 * they belong to the open console. [filter]: the package of the one emulator shown, null = all.
 */
data class SavesBrowse(
    val open: Console? = null,
    val consoleFocus: Console = Console.entries.first(),
    val gameFocus: Map<Console, String> = emptyMap(),
    val marked: Set<String> = emptySet(),
    val filter: String? = null,
) {
    /** True if B does something here (clear the marks or go back to level 1). */
    val canGoBack: Boolean get() = open != null

    /** The game focused last in the open console. */
    val focusedGame: String? get() = open?.let { gameFocus[it] }

    /** A on a card: opens it, without marks and with all emulators. Cards that can't be opened stay closed. */
    fun open(console: ConsoleSaves): SavesBrowse =
        if (!console.canOpen) this else copy(open = console.console, consoleFocus = console.console, marked = emptySet(), filter = null)

    /** B: first clears the marks, then goes back to level 1 (focus on the console it came from). */
    fun back(): SavesBrowse = when {
        open == null -> this
        marked.isNotEmpty() -> copy(marked = emptySet())
        else -> copy(open = null, consoleFocus = open, filter = null)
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

    /** "Mark all": every game shown (with an emulator chosen: its games), added to the marks there are. */
    fun markAll(console: ConsoleSaves): SavesBrowse = copy(marked = marked + shown(console).map { it.key })

    fun clearMarks(): SavesBrowse = if (marked.isEmpty()) this else copy(marked = emptySet())

    fun allShownMarked(console: ConsoleSaves): Boolean = shown(console).let { list -> list.isNotEmpty() && list.all { it.key in marked } }

    /** The games on screen: the console's saves, or only those of the chosen emulator. */
    fun shown(console: ConsoleSaves): List<SaveEntry> =
        if (filter == null) console.saves else console.groups.filter { it.emulator.packageName == filter }.flatMap { it.saves }

    /** The "Emulator" button: All, then each emulator of the console in turn, then All again. */
    fun nextFilter(console: ConsoleSaves): SavesBrowse {
        if (!hasEmulatorChoice(console)) return this
        val packages = console.groups.map { it.emulator.packageName }
        val next = if (filter == null) packages.first() else packages.getOrNull(packages.indexOf(filter) + 1)
        return copy(filter = next)
    }

    /** For the title row: "All emulators", the chosen emulator, or the only one. */
    fun filterLabel(console: ConsoleSaves): String = when {
        filter != null -> console.groups.firstOrNull { it.emulator.packageName == filter }?.emulator?.label ?: "All emulators"
        hasEmulatorChoice(console) -> "All emulators"
        else -> console.groups.firstOrNull()?.emulator?.label ?: ""
    }

    /** "Back up (n)": the marked games of the console, also those the emulator choice hides, in screen order. */
    fun backupTargets(console: ConsoleSaves): List<SaveEntry> = console.saves.filter { it.key in marked }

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
     * After the saves were read again: marks of games that are gone are dropped, an emulator that is
     * gone falls back to All, and a console that can no longer be opened goes back to level 1.
     */
    fun prune(consoles: List<ConsoleSaves>): SavesBrowse {
        val console = consoles.firstOrNull { it.console == open }
        if (open != null && console?.canOpen != true) return copy(open = null, consoleFocus = open, marked = emptySet(), filter = null)
        if (console == null) return this
        val keys = console.saves.mapTo(HashSet()) { it.key }
        val keptMarks = marked.filterTo(LinkedHashSet()) { it in keys }
        val keptFilter = filter?.takeIf { f -> console.groups.any { it.emulator.packageName == f } }
        return if (keptMarks == marked && keptFilter == filter) this else copy(marked = keptMarks, filter = keptFilter)
    }

    companion object {
        /** The "Emulator" button is only there when the console has more than one installed emulator. */
        fun hasEmulatorChoice(console: ConsoleSaves): Boolean = console.groups.size > 1
    }
}

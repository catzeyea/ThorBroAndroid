package dev.catzeyea.thorbro.android.ui

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.saves.EmulatorSpec
import dev.catzeyea.thorbro.android.saves.Emulators
import dev.catzeyea.thorbro.android.saves.SaveEntry

// Level 1 of the Saves tab: one card per console. Plain logic (unit-tested in SaveConsolesTest).

/**
 * A console card of the Saves tab, in screen order. [systems]: the ES-DE system names
 * ([EmulatorSpec.system]) that belong to it. [Other] takes every system none of the others has; its
 * card is only shown when an installed emulator belongs to it.
 */
enum class Console(private val name0: String, val systems: Set<String>) {
    Switch("Switch", setOf("switch")),
    Vita("PS Vita", setOf("psvita")),
    Ds("Nintendo DS", setOf("nds")),
    N3ds("3DS", setOf("n3ds")),
    WiiGameCube("Wii/GameCube", setOf("wii", "gc")),
    Ps2("PS2", setOf("ps2")),
    WiiU("Wii U", setOf("wiiu")),
    Other("Other", emptySet());

    /** The card title; only "Other" is translated, the rest are console names (issue #56). */
    val label: String get() = if (this == Other) L10n.s(R.string.console_other) else name0

    companion object {
        fun forSystem(system: String): Console = entries.firstOrNull { system in it.systems } ?: Other
    }
}

/** Whether a console card can be opened, and why not. */
enum class ConsoleState {
    /** At least one of its emulators is installed. */
    Ready,

    /** ThorBro knows emulators for it, but none of them is installed. */
    NotInstalled,

    /** ThorBro does not know the saves of any emulator for it yet. */
    ComingLater,
}

/** One console card: its installed emulators (each with its saves, maybe none) in [Emulators.ALL] order. */
data class ConsoleSaves(val console: Console, val groups: List<EmulatorSaves>, val state: ConsoleState) {
    /** All saves of the console: per emulator, in the finder's order (by name). */
    val saves: List<SaveEntry> get() = groups.flatMap { it.saves }

    /** Level 2: one section per emulator that has saves, in [Emulators.ALL] order (same order as [saves]). */
    val sections: List<EmulatorSaves> get() = groups.filter { it.saves.isNotEmpty() }

    /** Sections get a heading (emulator, line, "n games") only when saves come from two or more emulators. */
    val showsHeadings: Boolean get() = sections.size > 1
    /** The saves "x of y backed up" counts ([EmulatorSaves.counted]). */
    val total: Int get() = groups.sumOf { it.counted.size }
    val backedUp: Int get() = groups.sumOf { it.backedUp }
    val canOpen: Boolean get() = state == ConsoleState.Ready

    /** An emulator of this console keeps its saves next to the ROMs: "Choose folder" is offered. */
    val canChooseFolder: Boolean get() = groups.any { it.canChooseFolder }

    /** "Eden, Eden Duo, Peanuts". */
    val emulatorNames: String get() = groups.joinToString(", ") { it.emulator.label }

    /** The status line of the card. */
    val status: String
        get() = when (state) {
            ConsoleState.ComingLater -> L10n.s(R.string.console_coming_later)
            ConsoleState.NotInstalled -> L10n.s(R.string.console_no_emulator)
            ConsoleState.Ready -> when {
                total > 0 -> L10n.s(R.string.console_backed_up_of, backedUp, total)
                groups.any { it.missing } -> L10n.s(R.string.saves_location_not_found)
                else -> L10n.s(R.string.console_no_saves)
            }
        }
}

/**
 * The console cards: always the seven named consoles, plus [Console.Other] when an installed
 * emulator belongs to it. [groups]: the saves per emulator ([groupSaves]); [installed]: the installed
 * emulators ([dev.catzeyea.thorbro.android.saves.SavesScan.installed]); an installed emulator
 * without a group gets an empty one. [known]: the emulators ThorBro supports.
 */
fun groupByConsole(groups: List<EmulatorSaves>, installed: List<EmulatorSpec>, known: List<EmulatorSpec> = Emulators.ALL): List<ConsoleSaves> {
    val byEmulator = groups.associateBy { it.emulator }
    val present = (installed + groups.map { it.emulator }).distinct().sortedBy { known.indexOf(it) }
    return Console.entries.mapNotNull { console ->
        val mine = present.filter { Console.forSystem(it.system) == console }.map { byEmulator[it] ?: EmulatorSaves(it, emptyList()) }
        val state = when {
            mine.isNotEmpty() -> ConsoleState.Ready
            known.any { Console.forSystem(it.system) == console } -> ConsoleState.NotInstalled
            else -> ConsoleState.ComingLater
        }
        if (console == Console.Other && mine.isEmpty()) null else ConsoleSaves(console, mine, state)
    }
}

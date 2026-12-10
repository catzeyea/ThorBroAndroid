package dev.catzeyea.thorbro.android.pick

import java.io.File

/** What the other app wants from ThorBro (first popup of the picker, issue #46). */
enum class PickPurpose(val id: String, val label: String) {
    Update("update", "Update"),
    Dlc("dlc", "DLC"),
    Mods("mods", "Mods"),
    Gamesave("gamesave", "Gamesave"),
}

/** A folder ThorBro can remember per console: one for each [PickPurpose] and the game directory. */
enum class PickSlot(val id: String, val label: String) {
    Update("update", "Update Folder"),
    Dlc("dlc", "DLC Folder"),
    Mods("mods", "Mods Folder"),
    Gamesave("gamesave", "Gamesave Folder"),
    GameDir("gamedir", "Game directory");

    companion object {
        fun of(purpose: PickPurpose): PickSlot = entries.first { it.id == purpose.id }
    }
}

/** A console in the second popup ("Which console?"). [system] is the ES-DE system name of its games. */
data class PickConsole(val id: String, val label: String, val system: String)

/** The consoles the picker offers. For now only Eden / Eden Duo; more follow. */
object PickConsoles {
    val ALL: List<PickConsole> = listOf(PickConsole("eden", "Eden / Eden Duo", "switch"))

    fun byId(id: String): PickConsole? = ALL.firstOrNull { it.id == id }
}

/**
 * Where the picker opens for a console and purpose. Pure: the folders come from [lookup] (the user's
 * Settings), only `isDirectory` is checked.
 *
 * 1. The folder set for the purpose, if it still exists: open it.
 * 2. Else the game directory, if set: [Start.AskGameDir], the screen asks whether to open that
 *    ("it is often nearby") and offers "Open Settings".
 * 3. Else [Start.NothingSet]: only "Open Settings" (and the normal start).
 */
object PickFolders {

    sealed interface Start {
        data class Folder(val folder: File) : Start
        data class AskGameDir(val gameDir: File) : Start
        data object NothingSet : Start
    }

    fun key(consoleId: String, slot: PickSlot): String = "$consoleId/${slot.id}"

    fun start(console: PickConsole, purpose: PickPurpose, lookup: (PickSlot) -> File?): Start {
        lookup(PickSlot.of(purpose))?.takeIf { it.isDirectory }?.let { return Start.Folder(it) }
        lookup(PickSlot.GameDir)?.takeIf { it.isDirectory }?.let { return Start.AskGameDir(it) }
        return Start.NothingSet
    }
}

package dev.catzeyea.thorbro.android.files

import java.io.File

/**
 * Special places in the Files tab: `Android/` (emulator data), `ThorBro/` (logs, save backups, Trash),
 * the library (`ROMs` itself, its system folders and loose files in it) and Azahar's data in the 3DS
 * folder ([AzaharData]; `load` and `cheats` contents are free). Path based, case-insensitive like the
 * Thor's shared storage.
 *
 * Nothing there is blocked: [cutWarning] and [pasteWarning] say what can go wrong and the Files tab
 * asks once before moving, renaming, trashing or pasting ([warnings]). Only what can't be done is
 * refused ([cutRefusal], [pasteRefusal]): a storage root, a path on no known storage.
 * Copying from anywhere is fine. Nothing in Azahar's data is scanned ([scanRefusal]).
 */
object Protection {
    const val ANDROID = "Android"
    const val THORBRO = "ThorBro"
    private const val AZAHAR_SCAN = "Azahar data is not sorted"

    /** The storage root [file] is on (the longest matching one), or null. */
    fun rootOf(file: File, roots: List<File>): File? = roots.filter { FileNames.isInside(it, file) }.maxByOrNull { it.path.length }

    /** The parts of [file] below its storage root, or null if it is on no known storage. */
    private fun partsOf(file: File, roots: List<File>): List<String>? {
        val root = rootOf(file, roots) ?: return null
        return file.absoluteFile.normalize().relativeTo(root.absoluteFile.normalize()).path.split('/').filter { it.isNotEmpty() }
    }

    private fun azaharArea(file: File, roots: List<File>): AzaharData.Area {
        val root = rootOf(file, roots) ?: return AzaharData.Area.Outside
        val parts = partsOf(file, roots) ?: return AzaharData.Area.Outside
        return AzaharData.area(root, parts)
    }

    private const val WARN_ANDROID = "Android/ holds the emulators' data. Changing it can break an emulator or lose its saves and settings."
    private const val WARN_THORBRO = "ThorBro/ holds this app's logs, save backups and the Trash. Changing it can lose backups or Trash items."
    private const val WARN_LIBRARY = "This is part of your games library (ROMs, a system folder or a file next to them). Moving or deleting it can make the frontend and the emulators lose their games."
    private const val WARN_AZAHAR = "This is Azahar's data (nand, sdmc, config …). Changing it can lose game saves or break the emulator."

    /** What can go wrong when [file] is taken away (moved, renamed, trashed), or null if nothing is special. */
    fun cutWarning(file: File, roots: List<File>): String? {
        val parts = partsOf(file, roots) ?: return null
        val top = parts.firstOrNull() ?: return null
        val azahar = azaharArea(file, roots)
        return when {
            top.equals(ANDROID, ignoreCase = true) -> WARN_ANDROID
            top.equals(THORBRO, ignoreCase = true) -> WARN_THORBRO
            top.equals(Libraries.ROMS, ignoreCase = true) && parts.size <= 2 -> WARN_LIBRARY
            azahar == AzaharData.Area.Locked || azahar == AzaharData.Area.OpenFolder -> WARN_AZAHAR
            else -> null
        }
    }

    /** What can go wrong when things are put into [dir], or null. */
    fun pasteWarning(dir: File, roots: List<File>): String? {
        val parts = partsOf(dir, roots) ?: return null
        val top = parts.firstOrNull() ?: return null
        return when {
            top.equals(ANDROID, ignoreCase = true) -> WARN_ANDROID
            top.equals(THORBRO, ignoreCase = true) -> WARN_THORBRO
            azaharArea(dir, roots) == AzaharData.Area.Locked -> WARN_AZAHAR
            else -> null
        }
    }

    /**
     * What to confirm before an action: [takenAway] (Cut/Paste, Rename, Trash) warns about the places
     * they are in, [into] (Paste) about the place they go to. One line per kind, no duplicates.
     */
    fun warnings(takenAway: List<File>, into: File?, roots: List<File>): List<String> =
        (takenAway.mapNotNull { if (cutRefusal(it, roots) == null) cutWarning(it, roots) else null } +
            listOfNotNull(into?.let { pasteWarning(it, roots) })).distinct()

    /** Why [file] can't be moved away at all, or null. Only a storage root or a path on no known storage. */
    fun cutRefusal(file: File, roots: List<File>): String? {
        val parts = partsOf(file, roots) ?: return "Not on a known storage"
        return if (parts.isEmpty()) "A storage can't be moved" else null
    }

    /** Why nothing can be put into [dir], or null. Only a path on no known storage. */
    fun pasteRefusal(dir: File, roots: List<File>): String? =
        if (partsOf(dir, roots) == null) "Not on a known storage" else null

    /** Why [file] can't go to the Trash, or null. Same as [cutRefusal]. */
    fun trashRefusal(file: File, roots: List<File>, createdByBatch: Boolean = false): String? = cutRefusal(file, roots)

    /** Why nothing in [dir] is offered to be moved by a scan, or null. Includes `load` and `cheats`. */
    fun scanRefusal(dir: File, roots: List<File>): String? =
        if (azaharArea(dir, roots) == AzaharData.Area.Outside) null else AZAHAR_SCAN

    /**
     * Why a Paste of the clipboard [items] can't start because of a source, as "name: reason", or
     * null. A cut source is checked again: it can have become protected since it was cut.
     */
    fun pasteSourcesRefusal(items: List<File>, mode: Transfer.Mode, roots: List<File>): String? {
        if (mode != Transfer.Mode.Cut) return null
        return items.firstNotNullOfOrNull { item -> cutRefusal(item, roots)?.let { "${item.name}: $it" } }
    }

    /** Why [file] can't be renamed, or null. Same as [cutRefusal]. */
    fun renameRefusal(file: File, roots: List<File>): String? = cutRefusal(file, roots)

    /**
     * Why an item can't be restored to the saved [origin] (an absolute path from the Trash json), or
     * null: no `.` or `..` steps, on [storageRoot] (the storage of its Trash), not a storage root.
     */
    fun restoreRefusal(origin: String, storageRoot: File, roots: List<File>): String? {
        val file = File(origin)
        if (!file.isAbsolute || origin.split('/').any { it == "." || it == ".." }) return "The saved place is not valid"
        if (rootOf(file, roots) != storageRoot) return "It came from another storage"
        val parent = file.parentFile ?: return "The saved place is not valid"
        if (file.absoluteFile.normalize() == storageRoot.absoluteFile.normalize()) return "The saved place is not valid"
        val parts = partsOf(parent, roots)
        if (parts != null && parts.size >= 2 && parts[0].equals(THORBRO, true) && parts[1].equals("trash", true)) return "The saved place is in the Trash"
        return pasteRefusal(parent, roots)
    }
}

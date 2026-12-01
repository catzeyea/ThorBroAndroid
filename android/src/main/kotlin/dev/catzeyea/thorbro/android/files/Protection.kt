package dev.catzeyea.thorbro.android.files

import java.io.File

/**
 * Places the Files tab must not take things away from (Cut) or put things into (Paste, New folder).
 * Path based (Azahar's data is also detected on disk), case-insensitive like the Thor's shared
 * storage. Protected from Cut:
 * - storage roots,
 * - `Android/` and `ThorBro/` (logs, save backups, Trash) and everything in them,
 * - the library: `ROMs` itself, its direct sub folders (systems) and loose files directly in it.
 *   Games deeper down (`ROMs/switch/x.nsp`) can be cut,
 * - Azahar's data in the 3DS folder ([AzaharData]); inside its `load` and `cheats` things can be cut.
 * Paste and New folder are refused inside `Android/`, `ThorBro/` and Azahar's data apart from `load`
 * and `cheats`. Copying from anywhere is fine. Nothing in Azahar's data is scanned.
 * Move to Trash and Rename use the Cut list; Restore uses the Paste list for its target.
 */
object Protection {
    const val ANDROID = "Android"
    const val THORBRO = "ThorBro"
    private const val AZAHAR_CUT = "Azahar data is protected"
    private const val AZAHAR_PASTE = "Nothing can be put into Azahar data"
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

    /** Why [file] can't be cut (moved away), or null. */
    fun cutRefusal(file: File, roots: List<File>): String? {
        val parts = partsOf(file, roots) ?: return "Not on a known storage"
        val top = parts.firstOrNull() ?: return "A storage can't be moved"
        val azahar = azaharArea(file, roots)
        return when {
            top.equals(ANDROID, ignoreCase = true) -> "Android/ is protected"
            top.equals(THORBRO, ignoreCase = true) -> "ThorBro/ is protected"
            top.equals(Libraries.ROMS, ignoreCase = true) && parts.size == 1 -> "The ROMs folder is protected"
            top.equals(Libraries.ROMS, ignoreCase = true) && parts.size == 2 -> "Things directly in ROMs are protected"
            azahar == AzaharData.Area.Locked || azahar == AzaharData.Area.OpenFolder -> AZAHAR_CUT
            else -> null
        }
    }

    /** Why nothing can be put into [dir] (Paste, New folder), or null. */
    fun pasteRefusal(dir: File, roots: List<File>): String? {
        val parts = partsOf(dir, roots) ?: return "Not on a known storage"
        val top = parts.firstOrNull() ?: return null
        return when {
            top.equals(ANDROID, ignoreCase = true) -> "Nothing can be put into Android/"
            top.equals(THORBRO, ignoreCase = true) -> "Nothing can be put into ThorBro/"
            azaharArea(dir, roots) == AzaharData.Area.Locked -> AZAHAR_PASTE
            else -> null
        }
    }

    /**
     * Why [file] can't go to the Trash, or null. Same list as Cut. [createdByBatch]: the move log
     * proves the app created exactly this path (undo of a copy), so it may sit directly in `ROMs/`
     * or count as Azahar data; storage roots, `ROMs` itself, `Android/` and `ThorBro/` stay protected.
     */
    fun trashRefusal(file: File, roots: List<File>, createdByBatch: Boolean = false): String? {
        val refusal = cutRefusal(file, roots) ?: return null
        if (createdByBatch && refusal == AZAHAR_CUT) return null
        val parts = partsOf(file, roots) ?: return refusal
        val directlyInRoms = parts.size == 2 && parts[0].equals(Libraries.ROMS, ignoreCase = true)
        return if (createdByBatch && directlyInRoms) null else refusal
    }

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

    /** Why [file] can't be renamed, or null. Same list as Cut. */
    fun renameRefusal(file: File, roots: List<File>): String? = cutRefusal(file, roots)

    /**
     * Why an item can't be restored to the saved [origin] (an absolute path from the Trash json), or
     * null: no `.` or `..` steps, on [storageRoot] (the storage of its Trash), not a storage root, and
     * not into `Android/` or `ThorBro/`.
     */
    fun restoreRefusal(origin: String, storageRoot: File, roots: List<File>): String? {
        val file = File(origin)
        if (!file.isAbsolute || origin.split('/').any { it == "." || it == ".." }) return "The saved place is not valid"
        if (rootOf(file, roots) != storageRoot) return "It came from another storage"
        val parent = file.parentFile ?: return "The saved place is not valid"
        if (file.absoluteFile.normalize() == storageRoot.absoluteFile.normalize()) return "The saved place is not valid"
        return pasteRefusal(parent, roots)
    }
}

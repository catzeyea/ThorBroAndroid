package dev.catzeyea.thorbro.android.files

import java.io.File

/**
 * Places the Files tab must not take things away from (Cut) or put things into (Paste, New folder).
 * Path based, case-insensitive like the Thor's shared storage. Protected from Cut:
 * - storage roots,
 * - `Android/` and `ThorBro/` (logs, save backups, Trash) and everything in them,
 * - the library: `ROMs` itself, its direct sub folders (systems) and loose files directly in it.
 *   Games deeper down (`ROMs/switch/x.nsp`) can be cut.
 * Paste and New folder are refused inside `Android/` and `ThorBro/`. Copying from anywhere is fine.
 * Stage 4 (rename, Trash) uses the same list.
 */
object Protection {
    const val ANDROID = "Android"
    const val THORBRO = "ThorBro"

    /** The parts of [file] below its storage root, or null if it is on no known storage. */
    private fun partsOf(file: File, roots: List<File>): List<String>? {
        val root = roots.filter { FileNames.isInside(it, file) }.maxByOrNull { it.path.length } ?: return null
        return file.absoluteFile.normalize().relativeTo(root.absoluteFile.normalize()).path.split('/').filter { it.isNotEmpty() }
    }

    /** Why [file] can't be cut (moved away), or null. */
    fun cutRefusal(file: File, roots: List<File>): String? {
        val parts = partsOf(file, roots) ?: return "Not on a known storage"
        val top = parts.firstOrNull() ?: return "A storage can't be moved"
        return when {
            top.equals(ANDROID, ignoreCase = true) -> "Android/ is protected"
            top.equals(THORBRO, ignoreCase = true) -> "ThorBro/ is protected"
            top.equals(Libraries.ROMS, ignoreCase = true) && parts.size == 1 -> "The ROMs folder is protected"
            top.equals(Libraries.ROMS, ignoreCase = true) && parts.size == 2 -> "Things directly in ROMs are protected"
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
            else -> null
        }
    }
}

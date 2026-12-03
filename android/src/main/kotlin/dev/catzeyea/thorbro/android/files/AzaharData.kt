package dev.catzeyea.thorbro.android.files

import java.io.File

/**
 * Azahar's user folder inside the library. On the Thor it is `ROMs/n3ds` itself, with the games next
 * to Azahar's folders; it can also be a folder of its own directly in there.
 *
 * A folder counts as a user folder only if it holds both a `nand` and an `sdmc` folder. Checked are
 * the 3DS folders directly in `ROMs` and the folders directly in those, nothing else. Names are
 * compared ignoring case.
 */
object AzaharData {

    /** Where a path is, seen from Azahar's data. */
    enum class Area {
        Outside,

        /** Stays as it is: only looking and copying out. */
        Locked,

        /** `load` or `cheats` itself: stays where it is, but things can be put into it. */
        OpenFolder,

        /** Inside `load` or `cheats` (the user's mods, textures and cheats): free to change. */
        InOpenFolder,
    }

    /**
     * Folders Azahar keeps in its user folder (`src/common/common_paths.h` in the Azahar sources,
     * `gpu_drivers` from the Android `GpuDriverHelper.kt`), apart from [OPEN_FOLDERS].
     */
    private val LOCKED_FOLDERS = setOf("config", "nand", "sdmc", "sysdata", "shaders", "log", "gpu_drivers", "dump", "states")
    private val OPEN_FOLDERS = setOf("load", "cheats")

    /** The [Area] of the path made of [parts] below the storage [root]. */
    fun area(root: File, parts: List<String>): Area {
        if (parts.size < 3 || !parts[0].equals(Libraries.ROMS, ignoreCase = true)) return Area.Outside
        if (KnownSystems.byFolderName(parts[1])?.id != "n3ds") return Area.Outside
        val systemDir = File(File(root, parts[0]), parts[1])
        // A user folder of its own: all of it is locked, apart from its load and cheats.
        if (isUserFolder(File(systemDir, parts[2]))) {
            val name = parts.getOrNull(3)?.lowercase()
            return if (name in OPEN_FOLDERS) openArea(depth = parts.size - 3) else Area.Locked
        }
        // The 3DS folder is the user folder: only Azahar's folders, the games stay free.
        val name = parts[2].lowercase()
        if (name !in LOCKED_FOLDERS && name !in OPEN_FOLDERS) return Area.Outside
        if (!isUserFolder(systemDir)) return Area.Outside
        return if (name in OPEN_FOLDERS) openArea(depth = parts.size - 2) else Area.Locked
    }

    /** [depth]: 1 for `load` or `cheats` itself, more for things inside. */
    private fun openArea(depth: Int) = if (depth == 1) Area.OpenFolder else Area.InOpenFolder

    /**
     * Azahar's user folders in a 3DS system folder [systemDir]: the folder itself and the folders
     * directly in it that hold `nand` and `sdmc`, as [area] sees them (the saves engine reads them).
     */
    fun userFolders(systemDir: File): List<File> {
        val inside = systemDir.listFiles().orEmpty().filter { it.isDirectory }.sortedBy { it.name }
        return (listOf(systemDir) + inside).filter(::isUserFolder)
    }

    private fun isUserFolder(dir: File): Boolean {
        val names = dir.list() ?: return false
        return listOf("nand", "sdmc").all { wanted -> names.any { it.equals(wanted, ignoreCase = true) && File(dir, it).isDirectory } }
    }
}

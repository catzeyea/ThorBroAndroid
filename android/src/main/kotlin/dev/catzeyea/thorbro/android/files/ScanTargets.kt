package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.pick.PickSlot
import java.io.File

/**
 * Folders the user set in the Settings tab (Update, DLC and Mods folder of the Switch emulator).
 * The scan sorts matching files there instead of into the library; a slot that is not set (or whose
 * folder is gone) is null and the old behaviour applies (updates and DLC to `switch/update`, mods
 * stay where they are). Issue #73.
 */
data class ScanTargets(val update: File? = null, val dlc: File? = null, val mods: File? = null) {
    companion object {
        val NONE = ScanTargets()

        /** [lookup] gives the folder set for a slot; folders that don't exist (any more) are ignored. */
        fun of(lookup: (PickSlot) -> File?): ScanTargets {
            fun dir(slot: PickSlot) = lookup(slot)?.takeIf { it.isDirectory }
            return ScanTargets(update = dir(PickSlot.Update), dlc = dir(PickSlot.Dlc), mods = dir(PickSlot.Mods))
        }
    }
}

/** Why the copies to [storage] will not work out; [message] is the text of [Transfer.preflight]. */
data class ScanWarning(val storage: File, val message: String)

/**
 * Checks the [selected] files of a scan preview before anything moves (issue #159): the ones that
 * are copied to another storage ([otherStorage]) are grouped by target storage ([storageOf]) and
 * each group goes through [Transfer.preflight]. Renames need no room, and archives that are
 * unpacked are checked by the [Unpacker]. Only a warning, nothing is blocked.
 */
fun scanSpaceWarnings(
    selected: List<ScanItem>,
    otherStorage: Set<File>,
    storageOf: (File) -> File,
    freeSpace: (File) -> Long,
    isFat32: (File) -> Boolean,
): List<ScanWarning> =
    selected.filter { !it.extract && it.target != null && it.file in otherStorage }
        .groupBy { storageOf(it.target!!) }
        .mapNotNull { (storage, items) ->
            Transfer.preflight(items.sumOf { it.size }, freeSpace(storage), items.maxOf { it.size }, isFat32(storage))
                ?.let { ScanWarning(storage, it) }
        }

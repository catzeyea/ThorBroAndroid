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

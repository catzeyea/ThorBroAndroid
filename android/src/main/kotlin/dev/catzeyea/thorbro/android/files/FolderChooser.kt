package dev.catzeyea.thorbro.android.files

import java.io.File

/** What the folder chooser of the Saves tab shows. It only reads: nothing is created, moved or deleted. */
object FolderChooser {

    /** The sub folders of [dir] without hidden (dot) folders, in name order ([FolderListing.naturalNames]). Null if it can't be read. */
    fun folders(dir: File): List<File>? {
        if (!dir.isDirectory) return null
        val entries = dir.listFiles() ?: return null
        return entries.filter { it.isDirectory && !it.name.startsWith(".") }.sortedWith(compareBy(FolderListing.naturalNames) { it.name })
    }
}

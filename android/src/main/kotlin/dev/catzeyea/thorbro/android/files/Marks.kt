package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File

/**
 * Marks (X) of the open folder, by path, as plain logic (unit-tested). They belong to one folder:
 * opening another folder clears them; List/Grid, sort and the filter keep them.
 */
object Marks {

    fun toggle(marked: Set<File>, file: File): Set<File> = if (file in marked) marked - file else marked + file

    /** "Mark all": everything shown (with a filter: what matches), added to the marks there are. */
    fun all(marked: Set<File>, shown: List<FileEntry>): Set<File> = marked + shown.map { it.file }

    /** After the folder was read again: marks of entries that are gone are dropped. */
    fun prune(marked: Set<File>, entries: List<FileEntry>): Set<File> {
        if (marked.isEmpty()) return marked
        val present = entries.mapTo(HashSet()) { it.file }
        return marked.filterTo(LinkedHashSet()) { it in present }
    }

    /** True if every shown entry is marked ("Mark all" would change nothing). */
    fun allMarked(marked: Set<File>, shown: List<FileEntry>): Boolean = shown.isNotEmpty() && shown.all { it.file in marked }

    /**
     * The selection bar: "3 selected · 3.7 MB", "4 selected · 3.7 MB + 1 folder", "2 selected · 2 folders",
     * plus " · 1 not shown" for marks hidden by the filter. Folder sizes are not counted here (Properties).
     */
    fun summary(marked: Set<File>, entries: List<FileEntry>, shown: List<FileEntry>): String {
        val markedEntries = entries.filter { it.file in marked }
        val files = markedEntries.filter { !it.isDir }
        val folders = markedEntries.size - files.size
        val folderText = L10n.p(R.plurals.folders_count, folders, folders)
        val size = when {
            files.isEmpty() -> folderText
            folders == 0 -> FileNames.human(files.sumOf { it.size })
            else -> "${FileNames.human(files.sumOf { it.size })} + $folderText"
        }
        val visible = shown.count { it.file in marked }
        val hidden = markedEntries.size - visible
        return L10n.s(R.string.marks_selected, markedEntries.size, size) + if (hidden > 0) L10n.s(R.string.marks_not_shown, hidden) else ""
    }
}

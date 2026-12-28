package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.Unpacker
import java.io.File
import java.io.IOException

/**
 * Brings a save from outside (an archive, a folder or a loose save file, e.g. from Downloads) into the
 * backups of one game (issue #70). The user chooses the game (the [SaveEntry]) first, so the match to emulator and
 * game is the user's choice; this only checks that the content fits that save:
 *
 * - A save folder ([SaveEntry.path] is a folder): the content must hold at least one file. A wrapper
 *   folder named like the title ID, the game, or `save` (a ThorBro backup's `save/`) is stripped, so
 *   `Game/0100…/files…` and `files…` give the same backup.
 * - A save file or memory card ([SaveEntry.path] is a file): the content must hold exactly one file
 *   with the same extension (any name: it is stored under the save file's name). A loose file with
 *   that extension is such content itself (issue #187).
 *
 * It only adds a backup ([SaveBackups.addImported]); the live save is not touched. To use it, restore
 * it with the normal restore dialog, which backs up the current save first. Archives are unpacked
 * into [work] first (`.zip`, `.7z`), and [work] is emptied again afterwards.
 */
object SaveImport {

    sealed interface Result {
        data class Added(val backup: File) : Result
        data class Rejected(val why: String) : Result
    }

    /** Most candidates [candidates] lists. */
    const val MAX_CANDIDATES = 40

    /**
     * What to offer as a source for [save]: the archives (`.zip`, `.7z`) and folders directly in
     * [folder] (e.g. Downloads), and for a save file or memory card also the files with its extension,
     * newest first. Hidden entries are left out. Only reads.
     */
    fun candidates(folder: File, save: SaveEntry): List<File> =
        folder.listFiles().orEmpty()
            .filter { !it.name.startsWith(".") && (it.isDirectory || isArchive(it) || isLooseSave(it, save)) }
            .sortedByDescending { it.lastModified() }
            .take(MAX_CANDIDATES)

    fun isArchive(file: File): Boolean = file.isFile && Unpacker.supports(FileNames.extOf(file.name))

    /** A file that can be taken as it is: [save] is a file too, with the same extension. */
    private fun isLooseSave(file: File, save: SaveEntry): Boolean =
        file.isFile && save.path.isFile && FileNames.extOf(file.name).equals(FileNames.extOf(save.path.name), ignoreCase = true)

    fun import(
        source: File,
        save: SaveEntry,
        backups: SaveBackups,
        work: File,
        time: Long = System.currentTimeMillis(),
        freeSpace: ((File) -> Long)? = null,
    ): Result {
        val label = source.name
        val staging = File(work, "import-${time}")
        try {
            val content: File = when {
                source.isDirectory -> source
                isArchive(source) -> {
                    staging.mkdirs()
                    val unpacked = if (freeSpace != null) Unpacker.extract(source, staging, freeSpace = freeSpace) else Unpacker.extract(source, staging)
                    when (unpacked) {
                        is Unpacker.Result.Done -> if (unpacked.created.isDirectory) unpacked.created else staging
                        is Unpacker.Result.NoSpace -> return Result.Rejected(L10n.s(R.string.imp_no_space, label))
                        is Unpacker.Result.Failed -> return Result.Rejected(unpacked.reason)
                        Unpacker.Result.Cancelled -> return Result.Rejected(L10n.s(R.string.imp_stopped))
                    }
                }
                isLooseSave(source, save) -> source
                else -> return Result.Rejected(L10n.s(R.string.imp_not_archive, label))
            }
            val root = stripWrappers(content, save)
            val files = root.walkTopDown().filter { it.isFile }.toList()
            if (files.isEmpty()) return Result.Rejected(L10n.s(R.string.imp_no_files, label))
            return if (save.path.isFile) {
                val wanted = FileNames.extOf(save.path.name)
                val fit = files.filter { FileNames.extOf(it.name).equals(wanted, ignoreCase = true) }
                if (files.size != 1 || fit.size != 1) {
                    Result.Rejected(L10n.s(R.string.imp_wrong_files, save.name, wanted.ifEmpty { "–" }, label, L10n.p(R.plurals.files_count, files.size, files.size), fit.size))
                } else {
                    Result.Added(backups.addImported(save, fit.single(), source.path, time, "imported from $label"))
                }
            } else {
                Result.Added(backups.addImported(save, root, source.path, time, "imported from $label"))
            }
        } catch (e: IOException) {
            return Result.Rejected(e.message ?: L10n.s(R.string.imp_failed, label))
        } finally {
            // Only the folder this import made (inside the app's work folder).
            if (staging.exists()) staging.walkBottomUp().forEach { it.delete() }
        }
    }

    /** Steps into a single wrapper folder named like the title ID, the game or `save` (up to 3 levels). */
    private fun stripWrappers(start: File, save: SaveEntry): File {
        var dir = start
        repeat(3) {
            val children = dir.listFiles().orEmpty()
            val only = children.singleOrNull()?.takeIf { it.isDirectory } ?: return dir
            val names = setOf(save.titleId, save.name, SaveBackups.SAVE_DIR, save.path.name).map { it.lowercase() }
            if (only.name.lowercase() !in names) return dir
            dir = only
        }
        return dir
    }
}

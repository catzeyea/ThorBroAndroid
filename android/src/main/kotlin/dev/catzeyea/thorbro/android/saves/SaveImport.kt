package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.FileNames
import dev.catzeyea.thorbro.android.files.Unpacker
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * Brings a save from outside (an archive or a folder, e.g. from Downloads) into the backups of one
 * game (issue #70). The user chooses the game (the [SaveEntry]) first, so the match to emulator and
 * game is the user's choice; this only checks that the content fits that save:
 *
 * - A save folder ([SaveEntry.path] is a folder): the content must hold at least one file. A wrapper
 *   folder named like the title ID, the game, or `save` (a ThorBro backup's `save/`) is stripped, so
 *   `Game/0100…/files…` and `files…` give the same backup.
 * - A save file or memory card ([SaveEntry.path] is a file): the content must hold exactly one file
 *   with the same extension (any name: it is stored under the save file's name).
 *
 * Leftovers of macOS and Windows (`__MACOSX`, `._*`, `.DS_Store`, `Thumbs.db`, `desktop.ini`) are
 * ignored: they don't count and don't get into the backup.
 *
 * It only adds a backup ([SaveBackups.addImported]); the live save is not touched. To use it, restore
 * it with the normal restore dialog, which backs up the current save first. Archives are unpacked
 * into [work] first (`.zip`, `.7z`), as is the filtered copy of a folder with leftovers, and [work]
 * is emptied again afterwards.
 */
object SaveImport {

    sealed interface Result {
        data class Added(val backup: File) : Result
        data class Rejected(val why: String) : Result
    }

    /** Most candidates [candidates] lists. */
    const val MAX_CANDIDATES = 40

    /**
     * What to offer as a source: the archives (`.zip`, `.7z`) and folders directly in [folder] (e.g.
     * Downloads), newest first. Hidden entries are left out. Only reads.
     */
    fun candidates(folder: File): List<File> =
        folder.listFiles().orEmpty()
            .filter { !it.name.startsWith(".") && (it.isDirectory || isArchive(it)) }
            .sortedByDescending { it.lastModified() }
            .take(MAX_CANDIDATES)

    fun isArchive(file: File): Boolean = file.isFile && Unpacker.supports(FileNames.extOf(file.name))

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
                // The source is never changed: with leftovers in it, a filtered copy is imported instead.
                source.isDirectory -> if (source.walkTopDown().drop(1).any { isJunk(it.name) }) copyWithoutJunk(source, staging) else source
                isArchive(source) -> {
                    staging.mkdirs()
                    val unpacked = if (freeSpace != null) Unpacker.extract(source, staging, freeSpace = freeSpace) else Unpacker.extract(source, staging)
                    when (unpacked) {
                        is Unpacker.Result.Done -> (if (unpacked.created.isDirectory) unpacked.created else staging).also(::removeJunk)
                        is Unpacker.Result.NoSpace -> return Result.Rejected(L10n.s(R.string.imp_no_space, label))
                        is Unpacker.Result.Failed -> return Result.Rejected(unpacked.reason)
                        Unpacker.Result.Cancelled -> return Result.Rejected(L10n.s(R.string.imp_stopped))
                    }
                }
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

    /** Files and folders that macOS or Windows add on their own; never part of a save (issue #189). */
    private fun isJunk(name: String): Boolean =
        name.startsWith("._") || JUNK_NAMES.any { it.equals(name, ignoreCase = true) }

    private val JUNK_NAMES = listOf("__MACOSX", ".DS_Store", "Thumbs.db", "desktop.ini")

    /** Deletes the leftovers inside [dir]. Only for the folder an archive was unpacked into. */
    private fun removeJunk(dir: File) {
        dir.walkTopDown().drop(1).filter { isJunk(it.name) }.toList()
            .forEach { junk -> junk.walkBottomUp().forEach { it.delete() } }
    }

    /** Copies the folder [source] to [target] without the leftovers and returns [target]. */
    private fun copyWithoutJunk(source: File, target: File): File {
        Files.createDirectories(target.toPath())
        for (file in source.walkTopDown().onEnter { it == source || !isJunk(it.name) }) {
            if (file == source || isJunk(file.name)) continue
            val copy = File(target, file.relativeTo(source).path)
            if (file.isDirectory) {
                Files.createDirectories(copy.toPath())
            } else {
                Files.copy(file.toPath(), copy.toPath())
                if (copy.length() != file.length()) throw IOException(L10n.s(R.string.backup_incomplete_file, file.name))
            }
        }
        return target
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

package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File
import java.io.IOException
import java.nio.file.Files

/**
 * Copy or cut-and-paste of files and folders into one folder (the clipboard of the Files tab).
 * Built on [FileMover], with its rules: never overwrite, copy-check-delete across file systems,
 * FAT-safe names. On top:
 * - A name that is taken gets a counter: `a.txt` -> `a (2).txt` ([FileNames.keepBoth]).
 * - Folders: on the same file system a cut renames the whole folder; otherwise the folder is created
 *   at the target and filled file by file. A cut removes a source folder only once it is empty.
 * - Every step goes to [record] right after it happened (the undo log).
 * - The batch stops at the first failure or cancel (e.g. a full card): nothing after it is touched.
 */
class Transfer(
    private val sameFs: (File, File) -> Boolean,
    private val cancelled: () -> Boolean = { false },
    private val record: (MoveLog.Entry) -> Unit = {},
    /** Bytes copied so far in this batch (renames count nothing). */
    private val progress: (Long) -> Unit = {},
    /** The file that is copied or moved next (for the progress panel). */
    private val current: (File) -> Unit = {},
) {
    enum class Mode { Copy, Cut }

    sealed interface Result {
        /** [to]: the new path (a counter is added on a name clash). */
        data class Done(val from: File, val to: File) : Result
        data class Skipped(val file: File, val reason: String) : Result

        /** Stops the batch. */
        data class Failed(val file: File, val reason: String) : Result

        /** Stops the batch: the user cancelled; the file being copied was rolled back. */
        data class Cancelled(val file: File) : Result
    }

    private val mover = FileMover(cancelled, sameFs)
    private var bytesBefore = 0L

    /** Problems below the top level (a file inside a folder that was skipped). */
    val problems = mutableListOf<String>()

    /** Copies or moves [source] (file or folder) into [targetDir]. */
    fun run(source: File, targetDir: File, mode: Mode): Result {
        refusal(source, targetDir, mode)?.let { return Result.Skipped(source, it) }
        if (cancelled()) return Result.Cancelled(source)
        return if (source.isDirectory) folder(source, targetDir, mode) else file(source, targetDir, mode)
    }

    private fun freeTarget(dir: File, name: String, isDir: Boolean): File =
        File(dir, FileNames.keepBoth(FileNames.safeName(name), isDir) { File(dir, it).exists() })

    private fun file(source: File, dir: File, mode: Mode): Result {
        current(source)
        // A second try covers a file that appeared between choosing the name and writing it.
        repeat(3) {
            val target = freeTarget(dir, source.name, isDir = false)
            val size = source.length()
            val outcome = when (mode) {
                Mode.Copy -> mover.copyTo(source, target) { progress(bytesBefore + it) }
                Mode.Cut -> mover.moveTo(source, target) { progress(bytesBefore + it) }
            }
            when (outcome) {
                is MoveOutcome.Copied -> {
                    bytesBefore += size
                    record(MoveLog.Entry(source, outcome.to, size, copied = true, kind = MoveLog.Kind.Copy))
                    // A cut whose original could not be removed: both exist now, stop here.
                    if (mode == Mode.Cut) return Result.Failed(source, L10n.s(R.string.tr_copied_not_removed))
                    return Result.Done(source, outcome.to)
                }
                is MoveOutcome.Moved -> {
                    if (outcome.copied) bytesBefore += size
                    record(MoveLog.Entry(source, outcome.to, size, outcome.copied))
                    return Result.Done(source, outcome.to)
                }
                is MoveOutcome.Skipped -> if (outcome.reason != FileMover.ALREADY_EXISTS) return Result.Skipped(source, outcome.reason)
                is MoveOutcome.Failed -> return Result.Failed(source, outcome.reason)
                is MoveOutcome.Cancelled -> return Result.Cancelled(source)
            }
        }
        return Result.Skipped(source, L10n.s(R.string.tr_no_free_name))
    }

    private fun folder(source: File, dir: File, mode: Mode): Result {
        if (mode == Mode.Cut && sameFs(source, dir)) {
            val target = freeTarget(dir, source.name, isDir = true)
            return when (val outcome = mover.moveTo(source, target)) {
                is MoveOutcome.Moved -> {
                    record(MoveLog.Entry(source, outcome.to, 0, copied = false))
                    Result.Done(source, outcome.to)
                }
                is MoveOutcome.Skipped -> Result.Skipped(source, outcome.reason)
                is MoveOutcome.Failed -> Result.Failed(source, outcome.reason)
                is MoveOutcome.Cancelled -> Result.Cancelled(source)
                is MoveOutcome.Copied -> Result.Failed(source, L10n.s(R.string.tr_unexpected_copy))
            }
        }
        val target = freeTarget(dir, source.name, isDir = true)
        try {
            Files.createDirectories(dir.toPath())
            Files.createDirectory(target.toPath())
        } catch (e: IOException) {
            return Result.Failed(source, e.message ?: L10n.s(R.string.tr_cant_create_folder))
        }
        record(MoveLog.Entry(source, target, 0, copied = true, kind = MoveLog.Kind.Mkdir))
        val children = source.listFiles()?.sortedBy { it.name.lowercase() }
            ?: return Result.Failed(source, L10n.s(R.string.tr_cant_read_folder))
        for (child in children) {
            if (cancelled()) return Result.Cancelled(child)
            if (Files.isSymbolicLink(child.toPath())) {
                problems += L10n.s(R.string.tr_link, child.name)
                continue
            }
            val result = if (child.isDirectory) folder(child, target, mode) else file(child, target, mode)
            when (result) {
                is Result.Done -> Unit
                is Result.Skipped -> problems += "${child.name}: ${result.reason}"
                is Result.Failed, is Result.Cancelled -> return result
            }
        }
        if (mode == Mode.Cut) {
            // Only an empty folder can be removed (Files.delete fails otherwise): nothing is lost.
            try {
                Files.delete(source.toPath())
                record(MoveLog.Entry(source, target, 0, copied = true, kind = MoveLog.Kind.Rmdir))
            } catch (e: IOException) {
                problems += L10n.s(R.string.tr_kept, source.name)
            }
        }
        return Result.Done(source, target)
    }

    companion object {
        /** Why [source] can't go to [targetDir], or null. */
        fun refusal(source: File, targetDir: File, mode: Mode): String? {
            val parent = source.absoluteFile.parentFile
            return when {
                !source.exists() -> L10n.s(R.string.trash_r_gone)
                source.isDirectory && FileNames.isInside(source, targetDir) -> L10n.s(R.string.tr_into_itself)
                mode == Mode.Cut && parent != null && parent.normalize() == targetDir.absoluteFile.normalize() -> L10n.s(R.string.tr_already_here)
                else -> null
            }
        }

        /** Size of a file, or of everything in a folder (no links followed). [stop] ends early. */
        fun sizeOf(file: File, stop: () -> Boolean = { false }): Totals {
            if (!file.isDirectory) return Totals(file.length(), 1, 0)
            var bytes = 0L
            var files = 0
            var folders = 0
            val pending = ArrayDeque(listOf(file))
            while (pending.isNotEmpty() && !stop()) {
                val dir = pending.removeFirst()
                for (child in dir.listFiles() ?: continue) {
                    if (Files.isSymbolicLink(child.toPath())) continue
                    if (child.isDirectory) {
                        folders++
                        pending += child
                    } else {
                        files++
                        bytes += child.length()
                    }
                }
            }
            return Totals(bytes, files, folders)
        }

        /** Bytes that must really be written to [targetDir] (copies, and cuts to another file system). */
        fun bytesToWrite(sources: List<File>, targetDir: File, mode: Mode, sameFs: (File, File) -> Boolean): Long =
            sources.sumOf { if (mode == Mode.Copy || !sameFs(it, targetDir)) sizeOf(it).bytes else 0L }

        /** Kept free on the target, so the card is never filled to the last byte. */
        const val RESERVE = 64L * 1000 * 1000
        const val FAT32_LIMIT = 4L * 1024 * 1024 * 1024 - 1

        /**
         * Why the batch can't start (not enough room, file too big for FAT32), or null. A batch that
         * writes nothing ([bytes] = 0, e.g. a cut on the same storage) needs no room, even on a full card.
         */
        fun preflight(bytes: Long, free: Long, largest: Long, fat32: Boolean): String? = when {
            fat32 && largest > FAT32_LIMIT -> L10n.s(R.string.tr_fat32)
            bytes > 0 && bytes + RESERVE > free -> L10n.s(R.string.tr_needs_space, FileNames.human(bytes), FileNames.human((free - RESERVE).coerceAtLeast(0)))
            else -> null
        }

        /** The largest single file in [sources] (for the FAT32 check). */
        fun largestFile(sources: List<File>): Long = sources.maxOfOrNull { largestIn(it) } ?: 0L

        private fun largestIn(file: File): Long =
            if (!file.isDirectory) file.length() else (file.listFiles() ?: emptyArray()).filter { !Files.isSymbolicLink(it.toPath()) }.maxOfOrNull { largestIn(it) } ?: 0L
    }

    data class Totals(val bytes: Long, val files: Int, val folders: Int)
}

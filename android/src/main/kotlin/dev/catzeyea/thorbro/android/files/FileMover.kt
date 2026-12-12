package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files

/** Result of moving one file. */
sealed interface MoveOutcome {
    data class Moved(val from: File, val to: File, val copied: Boolean) : MoveOutcome
    data class Skipped(val file: File, val reason: String) : MoveOutcome
    data class Failed(val file: File, val reason: String) : MoveOutcome

    /** A copy (the source stays). */
    data class Copied(val from: File, val to: File) : MoveOutcome

    /** Stopped by the user while copying: the partial copy is gone, the source untouched. */
    data class Cancelled(val file: File) : MoveOutcome
}

/**
 * Moves files without ever overwriting anything.
 *
 * - Same storage: `Files.move` without REPLACE_EXISTING (fails if the target exists). Never
 *   `File.renameTo`: on the Thor it silently overwrites an existing target.
 * - Different storage: copy to `<name>.thorbro-copy` in the target folder, check the size, rename to
 *   the final name (again without replacing), then delete the source. A failed copy only removes
 *   its own temporary file.
 * - Target names are made FAT-safe ([FileNames.safeName]).
 *
 * [sameStorage] decides between rename and copy; on the Thor it compares the file systems
 * ([dev.catzeyea.thorbro.android.device.FileSystems]). [cancelled] is asked after every 1 MB copied:
 * true stops the copy, removes the partial copy and keeps the source.
 */
class FileMover(private val cancelled: () -> Boolean = { false }, private val sameStorage: (File, File) -> Boolean) {

    companion object {
        const val COPY_SUFFIX = ".thorbro-copy"
        const val RENAME_SUFFIX = ".thorbro-rename"
        val ALREADY_EXISTS: String get() = L10n.s(R.string.fm_already_exists)
        private const val BUFFER = 1 shl 20
    }

    private class CopyCancelled : IOException("Cancelled")

    /**
     * Moves [source] into [targetDir]. [progress] gets copied bytes (only for copies);
     * [expectedSize] / [expectedModified]: the move is skipped if the file changed since the scan.
     */
    fun move(
        source: File,
        targetDir: File,
        expectedSize: Long? = null,
        expectedModified: Long? = null,
        progress: (Long) -> Unit = {},
    ): MoveOutcome = moveTo(source, File(targetDir, FileNames.safeName(source.name)), expectedSize, expectedModified, progress)

    /**
     * Like [move], but to an exact target file (used by undo, which restores the original name).
     * A folder is moved only by a rename on the same file system (else skipped; [Transfer] moves
     * folders across file systems file by file).
     */
    fun moveTo(
        source: File,
        target: File,
        expectedSize: Long? = null,
        expectedModified: Long? = null,
        progress: (Long) -> Unit = {},
    ): MoveOutcome {
        val isDir = source.isDirectory
        if (!isDir && !source.isFile) return MoveOutcome.Skipped(source, L10n.s(R.string.trash_r_gone))
        if (expectedSize != null && source.length() != expectedSize ||
            expectedModified != null && source.lastModified() != expectedModified
        ) {
            return MoveOutcome.Skipped(source, L10n.s(R.string.fm_changed_since))
        }
        val targetDir = target.parentFile ?: return MoveOutcome.Failed(source, L10n.s(R.string.fm_invalid_target))
        if (target.exists()) return MoveOutcome.Skipped(source, ALREADY_EXISTS)
        return try {
            Files.createDirectories(targetDir.toPath())
            if (sameStorage(source, targetDir)) {
                // Never ATOMIC_MOVE: rename(2) replaces an existing target, Files.move without options does not.
                Files.move(source.toPath(), target.toPath())
                MoveOutcome.Moved(source, target, copied = false)
            } else if (isDir) {
                MoveOutcome.Skipped(source, L10n.s(R.string.fm_other_storage))
            } else {
                copyChecked(source, target, progress)
                // The checked copy exists now; if the original can't be removed, report it as a copy.
                if (runCatching { Files.delete(source.toPath()) }.isFailure) return MoveOutcome.Copied(source, target)
                MoveOutcome.Moved(source, target, copied = true)
            }
        } catch (e: FileAlreadyExistsException) {
            MoveOutcome.Skipped(source, ALREADY_EXISTS)
        } catch (e: CopyCancelled) {
            MoveOutcome.Cancelled(source)
        } catch (e: IOException) {
            MoveOutcome.Failed(source, reasonOf(e))
        }
    }

    /** Copies the file [source] to exactly [target] (copy, check, rename); the source stays. Never overwrites. */
    fun copyTo(source: File, target: File, progress: (Long) -> Unit = {}): MoveOutcome {
        if (!source.isFile) return MoveOutcome.Skipped(source, L10n.s(R.string.trash_r_gone))
        val targetDir = target.parentFile ?: return MoveOutcome.Failed(source, L10n.s(R.string.fm_invalid_target))
        if (target.exists()) return MoveOutcome.Skipped(source, ALREADY_EXISTS)
        return try {
            Files.createDirectories(targetDir.toPath())
            copyChecked(source, target, progress)
            MoveOutcome.Copied(source, target)
        } catch (e: FileAlreadyExistsException) {
            MoveOutcome.Skipped(source, ALREADY_EXISTS)
        } catch (e: CopyCancelled) {
            MoveOutcome.Cancelled(source)
        } catch (e: IOException) {
            MoveOutcome.Failed(source, reasonOf(e))
        }
    }

    private fun reasonOf(e: IOException): String {
        val message = e.message ?: e.javaClass.simpleName
        return if ("ENOSPC" in message || "No space left" in message) L10n.s(R.string.fm_no_space) else message
    }

    /**
     * Copy to `<target>.thorbro-copy`, sync, check, then rename to [target] without replacing.
     * The check compares the copy with the bytes really read, not with the reported size: on the
     * Thor a `.nomedia` that MediaProvider wrote its folder path into reports 0 bytes but reads 54.
     * A source whose reported size changes while it is copied (still being written) fails.
     */
    private fun copyChecked(source: File, target: File, progress: (Long) -> Unit) {
        val temp = File(target.parentFile, target.name + COPY_SUFFIX)
        // A leftover of an earlier, interrupted copy by this app: only our own suffix is removed.
        if (temp.exists()) Files.delete(temp.toPath())
        val sizeBefore = source.length()
        try {
            var copied = 0L
            FileInputStream(source).use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        if (cancelled()) throw CopyCancelled()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        copied += read
                        progress(copied)
                    }
                    output.fd.sync()
                }
            }
            if (source.length() != sizeBefore) throw IOException(L10n.s(R.string.fm_changed_while))
            if (temp.length() != copied) throw IOException(L10n.s(R.string.fm_incomplete, temp.length(), copied))
            Files.move(temp.toPath(), target.toPath())
        } catch (e: IOException) {
            temp.delete()
            throw e
        }
        target.setLastModified(source.lastModified())
    }

    /**
     * Renames [file] to [newName] in the same folder, never overwriting. A rename that only changes
     * upper/lower case goes through a temporary name: shared storage on the Thor ignores case, so a
     * direct rename "succeeds" but keeps the old name.
     */
    fun rename(file: File, newName: String): File {
        val target = File(file.parentFile, newName)
        if (file.name == newName) return file
        if (file.name.equals(newName, ignoreCase = true)) {
            val temp = File(file.parentFile, file.name + RENAME_SUFFIX)
            if (temp.exists()) throw FileAlreadyExistsException(temp.path)
            Files.move(file.toPath(), temp.toPath())
            Files.move(temp.toPath(), target.toPath())
            return target
        }
        Files.move(file.toPath(), target.toPath())
        return target
    }
}

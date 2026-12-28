package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.device.FileSystems
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.ZipFile
import org.apache.commons.compress.archivers.sevenz.SevenZFile

/**
 * Unpacks `.zip` and `.7z` archives for the scan (issue #72). `.rar` is not supported (no library
 * that could be tested here); the scan keeps sending it to Review.
 *
 * Rules (same idea as the PC app's unpacking):
 * - Names are made SD-card safe ([FileNames.safeName], per path part); `..`, absolute paths and
 *   anything that would end outside the destination are skipped (zip slip).
 * - An archive with exactly one file is extracted directly into the target folder. Anything else goes
 *   into a new folder named like the archive (without extension), so a multi-file game stays together.
 * - Nothing is overwritten: a name that is taken gets a counter ([FileNames.keepBoth]).
 * - The free space of the target is checked first (a safety margin of [SPACE_MARGIN] on top).
 * - A stopped or failed extraction removes what it wrote itself; the archive is never touched.
 */
object Unpacker {

    val EXTENSIONS = setOf(".zip", ".7z")

    /** Free space kept on top of the unpacked size. */
    const val SPACE_MARGIN = 64L * 1024 * 1024

    fun supports(ext: String): Boolean = ext.lowercase() in EXTENSIONS

    data class Entry(val path: String, val size: Long, val isDir: Boolean)

    sealed interface Result {
        /** [created]: the folder (or the single file) that was written, [files] files, [bytes] unpacked. */
        data class Done(val created: File, val files: Int, val bytes: Long) : Result
        data class NoSpace(val needed: Long, val free: Long) : Result
        data class Failed(val reason: String) : Result
        data object Cancelled : Result
    }

    private class Stopped : IOException("Cancelled")

    /** The entries of [archive], or null if it can't be read (also: wrong password, damaged). */
    fun list(archive: File): List<Entry>? = runCatching {
        when (FileNames.extOf(archive.name)) {
            ".zip" -> ZipFile(archive).use { zip -> zip.entries().asSequence().map { Entry(it.name, it.size.coerceAtLeast(0), it.isDirectory) }.toList() }
            ".7z" -> SevenZFile.builder().setFile(archive).get().use { sz -> sz.entries.map { Entry(it.name, it.size.coerceAtLeast(0), it.isDirectory) } }
            else -> null
        }
    }.getOrNull()

    /** Name of the largest file inside [archive] (zip or 7z), or null. */
    fun largestEntry(archive: File): String? = list(archive)?.filter { !it.isDir }?.maxByOrNull { it.size }?.path

    /** One path part, SD-card safe; null for parts that must not be written (`.`, `..`, empty). */
    private fun cleanPart(part: String): String? {
        if (part.isEmpty() || part == "." || part == "..") return null
        return FileNames.safeName(part)
    }

    /** The safe relative parts of an entry path, or null if the path is unusable (absolute, `..`). */
    fun safeParts(path: String): List<String>? {
        val normalized = path.replace('\\', '/')
        if (normalized.startsWith("/") || Regex("^[A-Za-z]:/").containsMatchIn(normalized)) return null
        val raw = normalized.split('/').filter { it.isNotEmpty() && it != "." }
        if (raw.isEmpty() || raw.any { it == ".." }) return null
        return raw.map { cleanPart(it) ?: return null }
    }

    /**
     * Unpacks [archive] into [targetDir] (see the object doc). [freeSpace] gives the free bytes of a
     * folder, [fat32] whether it is on a FAT32 card (both injectable for tests). [progress] gets the
     * bytes unpacked so far.
     */
    fun extract(
        archive: File,
        targetDir: File,
        cancelled: () -> Boolean = { false },
        freeSpace: (File) -> Long = { dir -> generateSequence(dir) { it.parentFile }.firstOrNull { it.exists() }?.usableSpace ?: 0L },
        progress: (Long) -> Unit = {},
        fat32: (File) -> Boolean = { FileSystems.isFat32(it, FileSystems.readMounts()) },
    ): Result {
        val entries = list(archive) ?: return Result.Failed(L10n.s(R.string.un_cant_read, archive.name))
        val usable = entries.mapNotNull { e -> safeParts(e.path)?.let { e to it } }
        val files = usable.filter { !it.first.isDir }
        if (files.isEmpty()) return Result.Failed(L10n.s(R.string.un_no_files, archive.name))
        // Before the space check, like Transfer.preflight: freeing space would not help here.
        if (files.maxOf { it.first.size } > Transfer.FAT32_LIMIT && fat32(targetDir)) return Result.Failed(L10n.s(R.string.tr_fat32))
        val total = files.sumOf { it.first.size }
        val free = freeSpace(targetDir)
        if (total + SPACE_MARGIN > free) return Result.NoSpace(total + SPACE_MARGIN, free)

        val single = files.size == 1
        val root: File
        val created = mutableListOf<File>()
        try {
            targetDir.mkdirs()
            root = if (single) targetDir else uniqueDir(targetDir, FileNames.safeName(archive.name.dropLast(FileNames.extOf(archive.name).length)))
            if (!single) {
                if (!root.mkdir()) return Result.Failed(L10n.s(R.string.trash_r_cant_create_root, root.name))
                created += root
            }
            var done = 0L
            var count = 0
            val dirs = linkedSetOf<File>()
            val reporter = { bytes: Long -> done += bytes; progress(done) }
            val writeEntry = { parts: List<String>, input: InputStream ->
                if (cancelled()) throw Stopped()
                val relative = if (single) listOf(parts.last()) else parts
                val parent = relative.dropLast(1).fold(root) { dir, p -> File(dir, p) }
                if (!FileNames.isInside(root, parent)) throw IOException(L10n.s(R.string.un_unsafe, parts.joinToString("/")))
                if (dirs.add(parent) && !parent.exists()) {
                    parent.mkdirs()
                    if (parent != root) created += parent
                }
                val target = File(parent, FileNames.keepBoth(relative.last(), false) { File(parent, it).exists() })
                created += target
                FileOutputStream(target).use { out ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        reporter(n.toLong())
                        if (cancelled()) throw Stopped()
                    }
                }
                count++
            }
            when (FileNames.extOf(archive.name)) {
                ".zip" -> ZipFile(archive).use { zip ->
                    for (entry in zip.entries()) {
                        if (entry.isDirectory) continue
                        val parts = safeParts(entry.name) ?: continue
                        // ZipFile does not check the CRC itself (issue #153).
                        val crc = CRC32()
                        CheckedInputStream(zip.getInputStream(entry), crc).use { writeEntry(parts, it) }
                        if (entry.crc != -1L && crc.value != entry.crc) throw IOException(L10n.s(R.string.un_bad_crc, entry.name))
                    }
                }
                ".7z" -> SevenZFile.builder().setFile(archive).get().use { sz ->
                    while (true) {
                        val entry = sz.nextEntry ?: break
                        if (entry.isDirectory) continue
                        val parts = safeParts(entry.name) ?: continue
                        val stream = object : InputStream() {
                            override fun read(): Int = sz.read()
                            override fun read(b: ByteArray, off: Int, len: Int): Int = sz.read(b, off, len)
                        }
                        writeEntry(parts, stream)
                    }
                }
                else -> return Result.Failed(L10n.s(R.string.un_not_supported, archive.name))
            }
            return Result.Done(if (single) created.last() else root, count, done)
        } catch (e: Stopped) {
            rollBack(created)
            return Result.Cancelled
        } catch (e: Exception) {
            // Not only IOException: the archive libraries also throw RuntimeExceptions on damaged data.
            rollBack(created)
            return Result.Failed(e.message ?: L10n.s(R.string.un_failed, archive.name))
        }
    }

    private fun uniqueDir(parent: File, name: String): File {
        var dir = File(parent, name)
        var n = 2
        while (dir.exists()) dir = File(parent, "$name ($n)").also { n++ }
        return dir
    }

    /** Removes what this extraction wrote itself (files first, then the folders it made), never anything else. */
    private fun rollBack(created: List<File>) {
        created.asReversed().forEach { runCatching { it.delete() } }
    }

    private const val BUFFER = 64 * 1024
}

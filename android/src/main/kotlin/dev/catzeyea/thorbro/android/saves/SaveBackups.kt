package dev.catzeyea.thorbro.android.saves

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.FileNames
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Backups of saves: list, back up, restore. No sync with the PC, no import.
 *
 * Layout: `ThorBro/SaveBackups/<game>/<yyyy-MM-dd_HH-mm-ss>/` with the save in `save/` and a
 * `backup.json` that says where it came from. A save folder's content goes into `save/`; a save
 * that is one file goes in as `save/<file name>`. backup.json has the fields titleId, name,
 * emulator, source, time and note, in this order (the format of the first Switch-only version).
 * Reading ignores fields it doesn't know, so a later version can add optional ones. A 3DS save's
 * extdata ([SaveEntry.extdata]), when it exists, goes into `extdata/` next to `save/`, and backup.json
 * then gets the optional field extdataSource.
 */
class SaveBackups(private val backupRoot: File) {

    companion object {
        const val META = "backup.json"
        const val SAVE_DIR = "save"
        const val EXTDATA_DIR = "extdata"
        const val NEW_SUFFIX = ".thorbro-new"
        const val OLD_SUFFIX = ".thorbro-old"
        /** Ending of a file or backup folder that is still being written; such a backup folder is not a backup yet. */
        const val PART_SUFFIX = ".thorbro-part"
        /** File in the backup folder that lists the targets being swapped right now, one path per line ([recover]). */
        const val PENDING = ".restore-pending"

        /** Shared by all instances: a swap and [recover] never run at the same time. */
        private val swapLock = Any()

        fun folderSize(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

        fun fileCount(dir: File): Int = dir.walkTopDown().count { it.isFile }

        /**
         * Key of a save's backups in [backupIndex]: "<package>/<ID>", the ID in upper case (Switch IDs
         * are hex; file names on the Thor's storage are case-insensitive).
         */
        fun indexKey(packageName: String, id: String): String = "$packageName/${id.uppercase()}"

        const val NOMEDIA = ".nomedia"

        /**
         * Makes sure `<backupRoot>/.nomedia` exists, so Android's MediaStore doesn't list the images inside
         * backups in the gallery or the file picker (deleting them there would damage the backup, issue #122).
         * Never throws: a failure must not stop a backup. Returns true when the file was created just now.
         */
        fun ensureNoMedia(backupRoot: File): Boolean = runCatching {
            backupRoot.mkdirs()
            File(backupRoot, NOMEDIA).createNewFile()
        }.getOrDefault(false)
    }

    /**
     * All backups by [indexKey], newest first. One pass over the backup folder: every
     * backup.json is read once, never per save.
     */
    fun backupIndex(): Map<String, List<Backup>> {
        val result = mutableMapOf<String, MutableList<Backup>>()
        for (game in backupRoot.listFiles().orEmpty()) {
            for (dir in game.listFiles().orEmpty()) {
                if (dir.name.endsWith(PART_SUFFIX)) continue
                val meta = runCatching { Json.parseToJsonElement(File(dir, META).readText()).jsonObject }.getOrNull() ?: continue
                val id = meta["titleId"]?.jsonPrimitive?.content ?: continue
                val pkg = meta["emulator"]?.jsonPrimitive?.content ?: continue
                val time = meta["time"]?.jsonPrimitive?.content?.toLongOrNull() ?: continue
                if (!File(dir, SAVE_DIR).isDirectory) continue
                result.getOrPut(indexKey(pkg, id)) { mutableListOf() } += Backup(dir, time, meta["note"]?.jsonPrimitive?.content.orEmpty())
            }
        }
        return result.mapValues { (_, list) -> list.sortedByDescending { it.time } }
    }

    /**
     * Whether [save] has backups but its content is in none of them (issue #141): file list and sizes
     * are compared first, then the bytes. Any backup counts, not only the newest, so a restored old
     * state is backed up. Extdata, when the save has files there, must be in a backup too (not
     * necessarily the same one: a restore without extdata leaves the current one). File times and empty
     * folders don't matter. A save that can't be read counts as changed; one without backups doesn't.
     */
    fun isChanged(save: SaveEntry): Boolean {
        if (save.backups.isEmpty()) return false
        return runCatching {
            val isFile = save.path.isFile
            val live = if (isFile) mapOf(save.path.name to save.path) else filesIn(save.path)
            val saveBackedUp = save.backups.any { backup ->
                val copy = if (isFile) {
                    File(backup.saveDir, save.path.name).takeIf { it.isFile }?.let { mapOf(it.name to it) }.orEmpty()
                } else {
                    filesIn(backup.saveDir)
                }
                sameFiles(live, copy)
            }
            val extdata = save.extdata?.let(::filesIn).orEmpty()
            val extdataBackedUp = extdata.isEmpty() || save.backups.any { sameFiles(extdata, filesIn(it.extdataDir)) }
            !(saveBackedUp && extdataBackedUp)
        }.getOrDefault(true)
    }

    /** All files below [dir] by their path relative to it; empty when [dir] is missing. */
    private fun filesIn(dir: File): Map<String, File> =
        dir.walkTopDown().filter { it.isFile }.associateBy { it.relativeTo(dir).path }

    private fun sameFiles(a: Map<String, File>, b: Map<String, File>): Boolean =
        a.keys == b.keys &&
            a.all { (path, file) -> file.length() == b.getValue(path).length() } &&
            a.all { (path, file) -> sameBytes(file, b.getValue(path)) }

    /** Compares the content of two files of the same size. */
    private fun sameBytes(a: File, b: File): Boolean = a.inputStream().use { first ->
        DataInputStream(b.inputStream()).use { second ->
            val left = ByteArray(64 * 1024)
            val right = ByteArray(left.size)
            var same = true
            while (same) {
                val count = first.read(left)
                if (count < 0) break
                second.readFully(right, 0, count)
                same = left.copyOf(count).contentEquals(right.copyOf(count))
            }
            same
        }
    }

    private fun gameDir(name: String) = File(backupRoot, FileNames.safeName(name))

    /**
     * Copies the save into a new backup folder and checks the copy. Returns the backup folder.
     * Refused (nothing is written) when the save can't be backed up ([SaveEntry.backUpNote]: a memory
     * card that is empty or can't be read).
     */
    fun backUp(save: SaveEntry, time: Long = System.currentTimeMillis(), note: String = ""): File {
        save.backUpNote?.let { throw IOException(it) }
        return copyToBackup(save, time, note)
    }

    /**
     * Adds [content] as a new backup of [save] without touching the live save (issue #70). [content] is
     * a folder whose files become `save/` (save folders) or the one save file ([SaveEntry.path] is a
     * file: it goes in as `save/<name of the save file>`, so Restore finds it). Same layout and
     * backup.json as [backUp]; [source] is where the data came from (shown as `source`).
     */
    fun addImported(save: SaveEntry, content: File, source: String, time: Long = System.currentTimeMillis(), note: String = ""): File {
        ensureNoMedia(backupRoot)
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date(time))
        var dir = File(gameDir(save.name), stamp)
        var n = 2
        while (dir.exists()) dir = File(gameDir(save.name), "$stamp.${n++}")
        val target = File(dir, SAVE_DIR)
        try {
            if (save.path.isFile) {
                Files.createDirectories(target.toPath())
                copyFileChecked(content, File(target, save.path.name))
            } else {
                copyTreeChecked(content, target)
            }
            val meta = JsonObject(
                mapOf(
                    "titleId" to JsonPrimitive(save.titleId),
                    "name" to JsonPrimitive(save.name),
                    "emulator" to JsonPrimitive(save.emulator.packageName),
                    "source" to JsonPrimitive(source),
                    "time" to JsonPrimitive(time.toString()),
                    "note" to JsonPrimitive(note),
                ),
            )
            File(dir, META).writeText(meta.toString())
        } catch (e: IOException) {
            // Only the half-written new backup folder (made just now above) is removed.
            if (dir.exists()) dir.walkBottomUp().forEach { it.delete() }
            throw e
        }
        return dir
    }

    /** [backUp] without the check: the "before restore" copy keeps whatever is there, also an empty or unreadable card. */
    private fun copyToBackup(save: SaveEntry, time: Long, note: String): File {
        ensureNoMedia(backupRoot)
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date(time))
        var dir = File(gameDir(save.name), stamp)
        var n = 2
        while (dir.exists()) dir = File(gameDir(save.name), "$stamp.${n++}")
        val target = File(dir, SAVE_DIR)
        try {
            if (save.path.isFile) {
                Files.createDirectories(target.toPath())
                copyFileChecked(save.path, File(target, save.path.name))
            } else {
                copyTreeChecked(save.path, target)
            }
            val extdata = save.extdata?.takeIf { it.isDirectory }
            if (extdata != null) copyTreeChecked(extdata, File(dir, EXTDATA_DIR))
            val meta = JsonObject(
                mapOf(
                    "titleId" to JsonPrimitive(save.titleId),
                    "name" to JsonPrimitive(save.name),
                    "emulator" to JsonPrimitive(save.emulator.packageName),
                    "source" to JsonPrimitive(save.path.path),
                    "time" to JsonPrimitive(time.toString()),
                    "note" to JsonPrimitive(note),
                ) + listOfNotNull(extdata?.let { "extdataSource" to JsonPrimitive(it.path) }),
            )
            File(dir, META).writeText(meta.toString())
        } catch (e: IOException) {
            // Only the half-written new backup folder (made just now above) is removed.
            if (dir.exists()) dir.walkBottomUp().forEach { it.delete() }
            throw e
        }
        return dir
    }

    /**
     * Puts [backup] back. First backs up the current save (note "before restore"), then builds the
     * new save next to the old one (`<name>.thorbro-new`), checks it, and only then swaps them (the
     * old one becomes `<name>.thorbro-old` and is deleted at the end). If the swap fails, the old
     * save is put back. Works for save folders and save files (a memory card is one file: the whole
     * card is replaced). Not for emulators with a [EmulatorSpec.restoreNote]. With a [EmulatorSpec.mirrorSuffix]
     * (Peanuts) the second copy next to the save gets the same content, so the emulator can't load an old one.
     *
     * A backup with extdata ([Backup.extdataDir]) puts it back the same way, after the save, into
     * [SaveEntry.extdata] (made if it is missing). A backup without extdata leaves the current one as it is.
     */
    fun restore(save: SaveEntry, backup: Backup, time: Long = System.currentTimeMillis()) {
        if (!save.emulator.canRestore) throw IOException(save.emulator.restoreNote)
        val isFile = save.path.isFile
        val source = if (isFile) File(backup.saveDir, save.path.name) else backup.saveDir
        if (if (isFile) !source.isFile else !source.isDirectory) throw IOException(L10n.s(R.string.backup_gone))
        val extdata = save.extdata?.takeIf { backup.extdataDir.isDirectory }
        copyToBackup(save, time, note = "before restore")
        replace(save.path, source, isFile)
        save.emulator.mirrorSuffix?.let { suffix ->
            val mirror = File(save.path.parentFile!!, save.path.name + suffix)
            if (!isFile && mirror.isDirectory) replace(mirror, source, isFile = false)
        }
        if (extdata != null) {
            if (extdata.exists()) {
                replace(extdata, backup.extdataDir, isFile = false)
            } else {
                Files.createDirectories(extdata.parentFile!!.toPath())
                copyTreeChecked(backup.extdataDir, extdata)
            }
        }
    }

    /**
     * Repairs swaps of [replace] that were cut off (the app was ended in the middle, issue #137), for
     * the targets noted in [PENDING]. A missing target gets its `.thorbro-old` back. When both are
     * there, the new save is in place and the old one is removed (it was backed up as "before
     * restore"). A `.thorbro-old` without a note is never touched. Never throws; a target that
     * can't be repaired now (also: not reachable) stays noted for the next call.
     */
    fun recover() = synchronized(swapLock) {
        for (path in pendingSwaps()) {
            runCatching {
                val target = File(path)
                val parent = target.parentFile ?: return@runCatching
                val old = File(parent, target.name + OLD_SUFFIX)
                if (old.exists()) {
                    if (target.exists()) deleteTree(old, parent) else Files.move(old.toPath(), target.toPath())
                }
                if (target.exists()) notePending(target, pending = false)
            }
        }
    }

    private fun pendingSwaps(): List<String> {
        val file = File(backupRoot, PENDING)
        return if (file.isFile) file.readLines().filter { it.isNotBlank() } else emptyList()
    }

    /** Adds [target] to [PENDING] or removes it. The file is replaced in one step, so it is never half written. */
    private fun notePending(target: File, pending: Boolean) {
        val others = pendingSwaps() - target.absolutePath
        val paths = if (pending) others + target.absolutePath else others
        val file = File(backupRoot, PENDING)
        if (paths.isEmpty()) {
            Files.deleteIfExists(file.toPath())
            return
        }
        backupRoot.mkdirs()
        val temp = File(backupRoot, PENDING + PART_SUFFIX)
        temp.writeText(paths.joinToString("\n"))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    /** Swaps [target] for a checked copy of [source], via `.thorbro-new` and `.thorbro-old` next to it ([restore]). */
    private fun replace(target: File, source: File, isFile: Boolean) {
        val parent = target.parentFile ?: throw IOException(L10n.s(R.string.backup_invalid_folder))
        val fresh = File(parent, target.name + NEW_SUFFIX)
        val old = File(parent, target.name + OLD_SUFFIX)
        if (fresh.exists()) deleteTree(fresh, parent)
        if (old.exists()) throw IOException(L10n.s(R.string.backup_left_over, old.name))
        try {
            if (isFile) copyFileChecked(source, fresh) else copyTreeChecked(source, fresh)
        } catch (e: IOException) {
            // No half copy stays with the emulator (issue #155); the copy's error is the one reported.
            runCatching { deleteTree(fresh, parent) }.onFailure { e.addSuppressed(it) }
            throw e
        }
        // Locked, so [recover] (a load running next to this restore) never sees a swap half done.
        synchronized(swapLock) {
            // Noted before the swap: if the app ends in between, [recover] finishes the job.
            notePending(target, pending = true)
            Files.move(target.toPath(), old.toPath())
            try {
                Files.move(fresh.toPath(), target.toPath())
            } catch (e: IOException) {
                Files.move(old.toPath(), target.toPath())
                throw e
            }
            deleteTree(old, parent)
            notePending(target, pending = false)
        }
    }

    /** Copies one file; fails if the target exists or the copy has another size. */
    private fun copyFileChecked(from: File, to: File) {
        if (to.exists()) throw IOException(L10n.s(R.string.backup_exists, to.path))
        Files.copy(from.toPath(), to.toPath())
        if (to.length() != from.length()) throw IOException(L10n.s(R.string.backup_incomplete_from, from.name))
    }

    /** Copies a folder tree; fails if the target exists, a folder can't be listed or a copied file has another size. */
    private fun copyTreeChecked(from: File, to: File) {
        if (to.exists()) throw IOException(L10n.s(R.string.backup_exists, to.path))
        // Without onFail the walk silently leaves out what is in a folder it can't list (issue #213).
        for (file in from.walkTopDown().onFail { _, e -> throw e }) {
            val relative = file.relativeTo(from)
            val target = File(to, relative.path)
            if (file.isDirectory) {
                Files.createDirectories(target.toPath())
            } else {
                Files.copy(file.toPath(), target.toPath())
                if (target.length() != file.length()) throw IOException(L10n.s(R.string.backup_incomplete_file, file.name))
            }
        }
    }

    /** Deletes [dir] (a folder or a file), but only if it is a `.thorbro-new` / `.thorbro-old` entry inside [parent]. */
    private fun deleteTree(dir: File, parent: File) {
        val ours = dir.name.endsWith(NEW_SUFFIX) || dir.name.endsWith(OLD_SUFFIX)
        require(ours && dir.parentFile?.absoluteFile == parent.absoluteFile) { "Refusing to delete ${dir.path}" }
        dir.walkBottomUp().forEach { Files.deleteIfExists(it.toPath()) }
    }
}

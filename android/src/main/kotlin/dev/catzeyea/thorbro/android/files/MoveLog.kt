package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * The undo log: one JSON-lines file per batch in `ThorBro/logs` on internal storage, so it is
 * visible and can be read by hand. Every step is appended right after it happened, so even an
 * interrupted batch is fully recorded.
 *
 * Lines: `{"type":"batch","op":"move"|"copy",...}`, then one line per step:
 * `{"type":"move"|"copy"|"mkdir"|"rmdir","from":..,"to":..,"size":..,"copied":..}`, and
 * `{"type":"undo","time":..}` once the batch was undone. Old logs (no "op", only "move") still read.
 * - move: a file (or a whole folder, by rename) went from `from` to `to`.
 * - copy: `to` is a new copy of `from` (not undone: that would be a delete, Stage 4).
 * - mkdir: the batch created folder `to` (as the copy of folder `from`).
 * - rmdir: the batch removed the emptied source folder `from` after moving its contents to `to`.
 * - extract: the archive `from` was unpacked; `to` is the folder (or the single file) it created.
 *   Undo moves `to` to the Trash; unpacking never touches the archive.
 * - trashed-archive: after unpacking, the archive `from` went into the Trash as `to` ("delete
 *   archive"). Undo moves it back, unless the Trash was emptied since.
 */
class MoveLog(val file: File) {

    enum class Kind(val type: String) { Move("move"), Copy("copy"), Mkdir("mkdir"), Rmdir("rmdir"), Extract("extract"), TrashedArchive("trashed-archive") }

    data class Entry(val from: File, val to: File, val size: Long, val copied: Boolean, val kind: Kind = Kind.Move)

    fun begin(folder: File, time: Long, op: String = "move", target: File? = null) = append(
        JsonObject(
            buildMap {
                put("type", JsonPrimitive("batch"))
                put("op", JsonPrimitive(op))
                put("time", JsonPrimitive(time))
                put("folder", JsonPrimitive(folder.path))
                if (target != null) put("target", JsonPrimitive(target.path))
            },
        ),
    )

    fun moved(entry: Entry) = append(
        JsonObject(
            mapOf(
                "type" to JsonPrimitive(entry.kind.type),
                "from" to JsonPrimitive(entry.from.path),
                "to" to JsonPrimitive(entry.to.path),
                "size" to JsonPrimitive(entry.size),
                "copied" to JsonPrimitive(entry.copied),
            ),
        ),
    )

    fun undone(time: Long) = append(JsonObject(mapOf("type" to JsonPrimitive("undo"), "time" to JsonPrimitive(time))))

    private fun append(line: JsonObject) {
        file.parentFile?.mkdirs()
        file.appendText(line.toString() + "\n")
    }

    private fun lines(): List<JsonObject> =
        if (!file.isFile) emptyList() else file.readLines().filter { it.isNotBlank() }.mapNotNull { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }

    fun entries(): List<Entry> = lines().mapNotNull { line ->
        val kind = Kind.entries.firstOrNull { it.type == line.str("type") } ?: return@mapNotNull null
        val from = line.str("from") ?: return@mapNotNull null
        val to = line.str("to") ?: return@mapNotNull null
        Entry(File(from), File(to), line["size"]?.jsonPrimitive?.longOrNull ?: 0, line["copied"]?.jsonPrimitive?.booleanOrNull ?: false, kind)
    }

    val isUndone: Boolean get() = lines().any { it.str("type") == "undo" }

    /** A batch can be undone if it moved something (copies: [isCopyUndoable]). */
    val isUndoable: Boolean get() = !isUndone && entries().any { it.kind == Kind.Move || it.kind == Kind.Extract }

    /** "move" or "copy" from the batch line (null in old logs, which only moved). */
    val op: String? get() = lines().firstOrNull { it.str("type") == "batch" }?.str("op")

    /** A copy batch that created something and was not undone: its copies can go to the Trash. */
    val isCopyUndoable: Boolean get() = !isUndone && op == "copy" && entries().any { it.kind == Kind.Copy || it.kind == Kind.Mkdir }

    /** When the batch started (`time` of its first line), null for an old or broken log. */
    val time: Long? get() = lines().firstOrNull { it.str("type") == "batch" }?.str("time")?.toLongOrNull()

    /** The folder the batch worked on (a scan: the scanned folder; a paste: the source folder). */
    val folder: String? get() = lines().firstOrNull { it.str("type") == "batch" }?.str("folder")

    /** Target folder of a paste; a scan has none (each file has its own target). */
    val target: String? get() = lines().firstOrNull { it.str("type") == "batch" }?.str("target")

    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.content

    companion object {
        private const val PREFIX = "moves-"
        private const val SUFFIX = ".jsonl"

        fun create(logDir: File, time: Long): MoveLog {
            val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(Date(time))
            var file = File(logDir, "$PREFIX$stamp$SUFFIX")
            var n = 2
            while (file.exists()) file = File(logDir, "$PREFIX$stamp.${n++}$SUFFIX")
            return MoveLog(file)
        }

        /** All batch logs in [logDir], newest first (the file names start with the time). */
        fun all(logDir: File): List<MoveLog> =
            logDir.listFiles { f -> f.name.startsWith(PREFIX) && f.name.endsWith(SUFFIX) }
                ?.sortedByDescending { it.name }
                ?.map(::MoveLog)
                .orEmpty()

        /**
         * True if every `from` and `to` of [entries] is on a storage that is there: a path under
         * `/storage/` has to be inside one of [roots] (an SD card that was taken out is not).
         */
        fun storagesPresent(entries: List<Entry>, roots: List<File>): Boolean =
            entries.asSequence().flatMap { sequenceOf(it.from, it.to) }.all { path ->
                !path.absoluteFile.normalize().path.startsWith("/storage/") || roots.any { FileNames.isInside(it, path) }
            }

        /** The newest batch that moved something and was not undone yet. */
        fun lastUndoable(logDir: File): MoveLog? = all(logDir).firstOrNull { it.isUndoable }
    }
}

/**
 * What the undo of a copy batch puts into the Trash: exactly the paths the batch created, top level
 * only (a folder it created goes as a whole, with everything copied into it).
 */
object CopyUndo {
    fun created(log: MoveLog): List<File> {
        val made = log.entries().filter { it.kind == MoveLog.Kind.Copy || it.kind == MoveLog.Kind.Mkdir }
        val folders = made.filter { it.kind == MoveLog.Kind.Mkdir }.map { it.to }
        return made.map { it.to }
            .filter { path -> folders.none { it != path && FileNames.isInside(it, path) } }
            .distinct()
    }

    /**
     * Puts what [log] created and still exists into the Trash with [moveToTrash] and marks the batch
     * undone. Null, with nothing done, if a storage of the batch is not in [roots].
     */
    fun <T> run(log: MoveLog, roots: List<File>, time: Long = System.currentTimeMillis(), moveToTrash: (File) -> T): List<T>? {
        if (!MoveLog.storagesPresent(log.entries(), roots)) return null
        val results = created(log).filter { Files.exists(it.toPath(), LinkOption.NOFOLLOW_LINKS) }.map(moveToTrash)
        log.undone(time)
        return results
    }
}

/**
 * Undoes a move batch, newest step first, never overwriting: moved files and folders go back to
 * their original paths, removed source folders are created again, and folders the batch created
 * are removed only if they are empty by then. Copies stay (removing them would be a delete).
 */
object Undo {
    /** [storageMissing]: a storage of the batch is not there, so nothing was done. */
    data class Result(val restored: Int, val problems: List<String>, val storageMissing: Boolean = false)

    /**
     * Does nothing and leaves the batch undoable if a path of it is on a storage not in [roots].
     * [trashExtracted] puts what an unpacking created into the Trash (true = done); the default keeps
     * it and says so, so nothing is ever deleted here.
     */
    fun run(log: MoveLog, mover: FileMover, time: Long = System.currentTimeMillis(), roots: List<File> = emptyList(), trashExtracted: (File) -> Boolean = { false }): Result {
        val entries = log.entries()
        if (!MoveLog.storagesPresent(entries, roots)) return Result(0, emptyList(), storageMissing = true)
        var restored = 0
        val problems = mutableListOf<String>()
        for (entry in entries.asReversed()) {
            when (entry.kind) {
                MoveLog.Kind.Move -> when (val outcome = mover.moveTo(entry.to, entry.from)) {
                    is MoveOutcome.Moved -> restored++
                    is MoveOutcome.Skipped -> problems += "${entry.to.name}: ${outcome.reason}"
                    is MoveOutcome.Failed -> problems += "${entry.to.name}: ${outcome.reason}"
                    is MoveOutcome.Cancelled -> problems += L10n.s(R.string.ml_stopped, entry.to.name)
                    is MoveOutcome.Copied -> Unit
                }
                MoveLog.Kind.Rmdir -> entry.from.mkdirs()
                MoveLog.Kind.Mkdir -> {
                    // Files.delete removes a folder only if it is empty.
                    if (entry.to.isDirectory) runCatching { Files.delete(entry.to.toPath()) }
                        .onFailure { problems += L10n.s(R.string.ml_folder_kept, entry.to.name) }
                }
                MoveLog.Kind.Copy -> Unit
                // Not counted as restored: together with its unpacking it is one file of the batch.
                // The size check keeps a later item that got the same name in an emptied Trash where it is.
                MoveLog.Kind.TrashedArchive -> if (!entry.to.isFile || entry.to.length() != entry.size) {
                    problems += "${entry.from.name}: ${L10n.s(R.string.trash_r_not_in_trash_now)}"
                } else {
                    when (val outcome = mover.moveTo(entry.to, entry.from)) {
                        is MoveOutcome.Moved, is MoveOutcome.Copied -> Unit
                        is MoveOutcome.Skipped -> problems += "${entry.from.name}: ${outcome.reason}"
                        is MoveOutcome.Failed -> problems += "${entry.from.name}: ${outcome.reason}"
                        is MoveOutcome.Cancelled -> problems += L10n.s(R.string.ml_stopped, entry.from.name)
                    }
                }
                MoveLog.Kind.Extract -> if (entry.to.exists()) {
                    if (trashExtracted(entry.to)) restored++ else problems += L10n.s(R.string.ml_unpacked_kept, entry.to.name)
                }
            }
        }
        log.undone(time)
        return Result(restored, problems)
    }
}

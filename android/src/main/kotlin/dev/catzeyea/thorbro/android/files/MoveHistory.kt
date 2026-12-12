package dev.catzeyea.thorbro.android.files

import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import java.io.File

/**
 * The last scans and pastes, read from the move logs in `ThorBro/logs` (one file per batch, see
 * [MoveLog]). Shown in the ThorBro tab, where the newest batch that can still be undone gets an
 * Undo button. Reads only; pure Kotlin, so it runs in the JVM tests.
 */
object MoveHistory {

    enum class Kind(private val labelId: Int) {
        /** "Scan this folder": op move, no common target. */
        Scan(R.string.mh_scan),
        /** Cut and paste. */
        Cut(R.string.mh_move),
        /** Copy and paste. */
        Copy(R.string.mh_copy),
        ;

        val label: String get() = L10n.s(labelId)
    }

    data class Batch(
        val log: MoveLog,
        val kind: Kind,
        /** Start of the batch, null for a log without a time. */
        val time: Long?,
        /** The scanned folder, or the folder the files came from. */
        val folder: String?,
        /** Where a paste went; null for a scan. */
        val target: String?,
        /** Files and folders the batch moved or copied (folders it only created are not counted). */
        val count: Int,
        val bytes: Long,
        val undone: Boolean,
        /** Undo would put something back (a move or scan that moved files, or a copy that made files). */
        val undoable: Boolean,
    )

    /** How many batches the tab lists. */
    const val SHOWN = 4

    /** The newest [limit] batches that did something, newest first. Empty batches (cancelled before the first file) are left out. */
    fun recent(logDir: File, limit: Int = SHOWN): List<Batch> =
        MoveLog.all(logDir).asSequence().mapNotNull(::batch).take(limit).toList()

    fun batch(log: MoveLog): Batch? {
        val entries = log.entries()
        val done = entries.filter { it.kind == MoveLog.Kind.Move || it.kind == MoveLog.Kind.Copy || it.kind == MoveLog.Kind.Extract }
        if (done.isEmpty()) return null
        val target = log.target
        val kind = when {
            log.op == "copy" -> Kind.Copy
            target == null -> Kind.Scan
            else -> Kind.Cut
        }
        return Batch(
            log = log,
            kind = kind,
            time = log.time,
            folder = log.folder,
            target = target,
            count = done.size,
            bytes = done.sumOf { it.size },
            undone = log.isUndone,
            undoable = if (kind == Kind.Copy) log.isCopyUndoable else log.isUndoable,
        )
    }

    /**
     * The batch the Undo button undoes: the newest batch not undone yet, if it moved files (a scan or a
     * cut). Older ones only after it, so undos run newest first. A copy is undone in Files right after
     * pasting (its copies go to the Trash); the tab does not offer that.
     */
    fun undoTarget(batches: List<Batch>): Batch? =
        batches.firstOrNull { !it.undone }?.takeIf { it.undoable && it.kind != Kind.Copy }

    /** "Scan of Download: 12 files" / "Move to ROMs/switch: 1 file". */
    fun title(batch: Batch): String {
        val files = L10n.p(R.plurals.files_count, batch.count, batch.count)
        return when (batch.kind) {
            Kind.Scan -> L10n.s(R.string.mh_title_scan, batch.kind.label, batch.folder?.let(::lastPart) ?: L10n.s(R.string.mh_a_folder), files)
            Kind.Cut, Kind.Copy -> L10n.s(R.string.mh_title_to, batch.kind.label, batch.target?.let(::lastPart) ?: L10n.s(R.string.mh_a_folder), files)
        }
    }

    private fun lastPart(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }
}

package dev.catzeyea.thorbro.android.ui

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.device.AdbState
import dev.catzeyea.thorbro.android.device.FileSystems
import dev.catzeyea.thorbro.android.files.FileMover
import dev.catzeyea.thorbro.android.files.MoveHistory
import dev.catzeyea.thorbro.android.files.Undo
import dev.catzeyea.thorbro.android.saves.SaveBackups
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Save backups at a glance: how many games have backups, how many backups, the newest one. */
data class BackupSummary(val games: Int, val backups: Int, val newest: Long?)

/**
 * State of the ThorBro tab (issue #30): adb state, the last scans and pastes with Undo, and the
 * save backups. Everything is read again each time the tab is shown ([refresh]); nothing polls.
 */
class ThorBroController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val notify: (String, Boolean) -> Unit,
) {
    private val internal: File = Environment.getExternalStorageDirectory()
    // Same folders as FilesController.logDir and SavesController.backupRoot.
    private val logDir = File(internal, "ThorBro/logs")
    private val backupRoot = File(internal, "ThorBro/SaveBackups")

    var adb by mutableStateOf(AdbState(null, null))
        private set
    var history by mutableStateOf<List<MoveHistory.Batch>>(emptyList())
        private set
    var backups by mutableStateOf<BackupSummary?>(null)
        private set

    /** Undo asks first: true while "Undo N files?" is shown. */
    var confirmUndo by mutableStateOf(false)
    var undoing by mutableStateOf(false)
        private set

    val undoTarget: MoveHistory.Batch? get() = MoveHistory.undoTarget(history)

    fun refresh() {
        adb = AdbState.read(context.contentResolver)
        scope.launch {
            val (batches, summary) = withContext(Dispatchers.IO) {
                val batches = runCatching { MoveHistory.recent(logDir) }.getOrDefault(emptyList())
                val index = runCatching { SaveBackups(backupRoot).backupIndex() }.getOrDefault(emptyMap())
                val all = index.values.flatten()
                batches to BackupSummary(index.count { it.value.isNotEmpty() }, all.size, all.maxOfOrNull { it.time })
            }
            history = batches
            backups = summary
        }
    }

    /** Puts the files of [undoTarget] back. Never overwrites: a file whose old place is taken stays and is reported. */
    fun undo() {
        val batch = undoTarget ?: return
        if (undoing) return
        confirmUndo = false
        undoing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { Undo.run(batch.log, FileMover(sameStorage = FileSystems::same)) }
            }
            undoing = false
            result.onSuccess { r ->
                val files = if (r.restored == 1) "1 file" else "${r.restored} files"
                if (r.problems.isEmpty()) notify("Put back $files.", false) else notify("Put back $files, ${r.problems.size} could not be put back.", true)
            }.onFailure { notify("Undo failed: ${it.message}", true) }
            refresh()
        }
    }
}

package dev.catzeyea.thorbro.android.ui

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.saves.SetupBackup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * State of "Back up setup" (issue #54, [SetupBackup]): the folders that could go into a backup (ES-DE
 * on, emulator settings off), the backups made so far, and the preview of a restore. The backups
 * are in `ThorBro/SetupBackups` on internal storage.
 */
class SetupBackupController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val notify: (String, Boolean) -> Unit,
    private val version: () -> String,
) {
    private val internal: File = Environment.getExternalStorageDirectory()
    val backupDir = File(internal, "ThorBro/SetupBackups")

    var candidates by mutableStateOf<List<SetupBackup.Candidate>?>(null)
        private set
    var ticked by mutableStateOf<Set<String>>(emptySet())
        private set
    var backups by mutableStateOf<List<File>>(emptyList())
        private set
    var busy by mutableStateOf(false)
        private set

    /** The preview of the restore the user is looking at: the backup file and what it would do (null until read). */
    var preview by mutableStateOf<Pair<File, List<SetupBackup.ItemPreview>>?>(null)
        private set
    var previewError by mutableStateOf<String?>(null)
        private set

    fun refresh() {
        scope.launch {
            val (found, list) = withContext(Dispatchers.IO) {
                SetupBackup.candidates(Storages.list(context), internal) to SetupBackup.list(backupDir)
            }
            candidates = found
            backups = list
            if (ticked.isEmpty()) ticked = found.filter { it.defaultOn }.map { it.id }.toSet()
        }
    }

    fun toggle(id: String) {
        ticked = if (id in ticked) ticked - id else ticked + id
    }

    fun backUp() {
        val chosen = candidates.orEmpty().filter { it.id in ticked }
        if (busy || chosen.isEmpty()) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { SetupBackup.backup(chosen, internal, backupDir, version()) } }
            busy = false
            result.onSuccess { notify("Backed up ${chosen.size} ${if (chosen.size == 1) "folder" else "folders"} to ThorBro/SetupBackups/${it.name}.", false) }
                .onFailure { notify(it.message ?: "Backup failed", true) }
            refresh()
        }
    }

    /** Reads what restoring [file] would do (nothing changes). */
    fun openPreview(file: File) {
        preview = null
        previewError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { SetupBackup.preview(file, internal) } }
            result.onSuccess { preview = file to it }.onFailure { previewError = it.message ?: "Can't read this backup" }
        }
    }

    fun restore(file: File) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { SetupBackup.restore(file, internal, backupDir, version()) } }
            busy = false
            result.onSuccess {
                val extra = if (it.skipped.isEmpty()) "" else " ${it.skipped.size} skipped."
                notify("Restored ${it.written} files.$extra The state before is in ThorBro/SetupBackups.", it.skipped.isNotEmpty())
            }.onFailure { notify(it.message ?: "Restore failed", true) }
            refresh()
        }
    }

    fun close() {
        preview = null
        previewError = null
    }
}

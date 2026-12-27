package dev.catzeyea.thorbro.android.ui

import android.content.Context
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.device.FileSystems
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.Trash
import dev.catzeyea.thorbro.android.saves.SetupBackup
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
            result.onSuccess { notify(L10n.p(R.plurals.sb_backed_up, chosen.size, chosen.size, it.name), false) }
                .onFailure { notify(it.message ?: L10n.s(R.string.sb_backup_failed), true) }
            refresh()
        }
    }

    /** Reads what restoring [file] would do (nothing changes). */
    fun openPreview(file: File) {
        preview = null
        previewError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { SetupBackup.preview(file, internal) } }
            result.onSuccess { preview = file to it }.onFailure { previewError = it.message ?: L10n.s(R.string.sb_cant_read) }
        }
    }

    fun restore(file: File) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { SetupBackup.restore(file, internal, backupDir, version()) } }
            busy = false
            result.onSuccess {
                val extra = if (it.skipped.isEmpty()) "" else L10n.s(R.string.sb_n_skipped, it.skipped.size)
                notify(L10n.s(R.string.sb_restored, it.written, extra), it.skipped.isNotEmpty())
            }.onFailure { notify(it.message ?: L10n.s(R.string.sb_restore_failed), true) }
            refresh()
        }
    }

    /** Moves the backup [file] into the Trash of its storage; it can be restored from there. */
    fun trash(file: File) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { Trash(FileSystems::same).moveIn(file, Storages.list(context).map { it.root }) }
            }
            busy = false
            result.onSuccess {
                when (it) {
                    is Trash.Result.Refused -> notify(it.reason, true)
                    is Trash.Result.Failed -> notify(it.reason, true)
                    else -> notify(L10n.s(R.string.sb_trashed, file.name), false)
                }
            }.onFailure { notify(it.message ?: L10n.s(R.string.sb_trash_failed), true) }
            refresh()
        }
    }

    fun close() {
        preview = null
        previewError = null
    }
}

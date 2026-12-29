package dev.catzeyea.thorbro.android.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.apps.KnownApps
import dev.catzeyea.thorbro.android.apps.checkInstalled
import dev.catzeyea.thorbro.android.device.AdbState
import dev.catzeyea.thorbro.android.device.FileSystems
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.FileMover
import dev.catzeyea.thorbro.android.files.Libraries
import dev.catzeyea.thorbro.android.files.MoveHistory
import dev.catzeyea.thorbro.android.files.Trash
import dev.catzeyea.thorbro.android.files.Undo
import dev.catzeyea.thorbro.android.saves.SaveBackups
import dev.catzeyea.thorbro.android.support.DebugInfo
import dev.catzeyea.thorbro.android.support.RecentErrors
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    private val settings: AppSettings,
) {
    private val internal: File = Environment.getExternalStorageDirectory()
    // Same folders as FilesController.logDir and SavesController.backupRoot.
    private val logDir = File(internal, "ThorBro/logs")
    private val backupRoot = File(internal, "ThorBro/SaveBackups")

    /** "Receive from PC" over Wi-Fi (issue #52). Off until started in the ThorBro tab. */
    val receive = dev.catzeyea.thorbro.android.receive.ReceiveController(
        context,
        appVersion = { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?" },
        notify = notify,
    )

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

    /** A refresh is running: quick tab switches must not stack file reads (issue #100). */
    private var refreshing = false
    private var refreshAgain = false

    fun refresh() {
        adb = AdbState.read(context.contentResolver)
        if (refreshing) {
            refreshAgain = true
            return
        }
        refreshing = true
        scope.launch {
            val (batches, summary) = try { withContext(Dispatchers.IO) {
                val batches = runCatching { MoveHistory.recent(logDir) }.getOrDefault(emptyList())
                val index = runCatching { SaveBackups(backupRoot).backupIndex() }.getOrDefault(emptyMap())
                val all = index.values.flatten()
                batches to BackupSummary(index.count { it.value.isNotEmpty() }, all.size, all.maxOfOrNull { it.time })
            } } finally { refreshing = false }
            history = batches
            backups = summary
            if (refreshAgain) {
                refreshAgain = false
                refresh()
            }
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
                runCatching {
                    val roots = Storages.list(context).map { it.root }
                    Undo.run(batch.log, FileMover(sameStorage = FileSystems::same), roots = roots, trashExtracted = { Trash(FileSystems::same).moveIn(it, roots, createdByBatch = true) is Trash.Result.Trashed })
                }
            }
            undoing = false
            result.onSuccess { r ->
                if (r.storageMissing) {
                    notify(L10n.s(R.string.undo_insert_sd), true)
                    return@onSuccess
                }
                val files = L10n.p(R.plurals.files_count, r.restored, r.restored)
                if (r.problems.isEmpty()) notify(L10n.s(R.string.tb_put_back_done, files), false) else notify(L10n.s(R.string.tb_put_back_partly, files, r.problems.size), true)
            }.onFailure { notify(L10n.s(R.string.tb_undo_failed, it.message), true) }
            refresh()
        }
    }

    /**
     * "Copy debug info" (issue #55): builds the text ([DebugInfo]), puts it on the clipboard and also
     * writes it to ThorBro/debug-info.txt, so it can be fetched with the PC or shared as a file.
     */
    fun copyDebugInfo() {
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                val storages = Storages.list(context)
                val roots = storages.map { it.root.path }.toTypedArray()
                val libraries = Libraries.find(storages).associate { it.label to it.systems.keys.toList() }
                val backupCount = runCatching { SaveBackups(backupRoot).backupIndex().values.sumOf { it.size } }.getOrNull()
                val adbState = AdbState.read(context.contentResolver)
                val packages = context.packageManager
                val info = DebugInfo.Input(
                    appVersion = runCatching { packages.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?",
                    androidVersion = "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                    device = "${Build.MANUFACTURER} ${Build.MODEL}",
                    allFilesAccess = Environment.isExternalStorageManager(),
                    usbDebugging = adbState.usbDebugging,
                    wirelessDebugging = adbState.wirelessDebugging,
                    moonlightInstalled = packages.checkInstalled(KnownApps.MOONLIGHT_PACKAGE).installed,
                    tailscaleInstalled = packages.checkInstalled(KnownApps.TAILSCALE_PACKAGE).installed,
                    animations = settings.animations,
                    libraries = libraries,
                    saveBackupCount = backupCount,
                    recentProblems = RecentErrors.all().map { DebugInfo.scrub(it, *roots) },
                )
                DebugInfo.text(info)
            }
            val clipboard = context.getSystemService(ClipboardManager::class.java)
            clipboard.setPrimaryClip(ClipData.newPlainText("ThorBro debug info", text))
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(internal, "ThorBro/debug-info.txt")
                    file.parentFile?.mkdirs()
                    file.writeText(text)
                }.isSuccess
            }
            notify(if (written) L10n.s(R.string.tb_debug_copied_saved) else L10n.s(R.string.tb_debug_copied), false)
        }
    }
}

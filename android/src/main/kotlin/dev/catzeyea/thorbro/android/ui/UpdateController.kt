package dev.catzeyea.thorbro.android.ui

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.update.AppUpdateInfo
import dev.catzeyea.thorbro.android.update.UpdateChannel
import dev.catzeyea.thorbro.android.update.UpdateCheck
import dev.catzeyea.thorbro.android.update.UpdateInstaller
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * State and work behind [UpdateInfo], so About and the ThorBro tab show the same and a download goes on
 * when the screen is left. One per process ([get]): a new Activity must not start a second download,
 * which would delete the file the first one is still writing.
 */
class UpdateController private constructor(private val context: Context) {
    private val scope: CoroutineScope = MainScope()
    private var checkJob: Job? = null

    var channel by mutableStateOf(UpdateInstaller.channel(context))
        private set
    var found by mutableStateOf<AppUpdateInfo?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    var downloading by mutableStateOf(false)
        private set

    /** Switches the channel; a check still running for the old one is dropped. Not while downloading. */
    fun pick(next: UpdateChannel) {
        if (downloading) return
        checkJob?.cancel()
        checking = false
        channel = next
        UpdateInstaller.setChannel(context, next)
        found = null
        message = null
    }

    fun check(appVersion: String) {
        if (checking || downloading) return
        checking = true
        message = null
        val asked = channel
        checkJob = scope.launch {
            // Cancelled by pick(): withContext then throws instead of returning the old result.
            val result = withContext(Dispatchers.IO) { UpdateInstaller.check(appVersion, asked) }
            checking = false
            when (result) {
                is UpdateCheck.Available -> found = result.update
                UpdateCheck.UpToDate -> message = L10n.s(R.string.upd_up_to_date)
                is UpdateCheck.Failed -> message = L10n.s(R.string.upd_failed, result.reason)
            }
        }
    }

    /** Downloads the found update and then opens the installer. */
    fun download() {
        val update = found ?: return
        if (downloading) return
        downloading = true
        message = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { UpdateInstaller.download(context, update) } }
            downloading = false
            val apk = result.getOrNull()
            message = when {
                apk == null -> L10n.s(R.string.upd_failed, result.exceptionOrNull()?.message ?: "?")
                UpdateInstaller.install(context, apk) -> L10n.s(R.string.upd_confirm)
                else -> L10n.s(R.string.upd_allow)
            }
        }
    }

    companion object {
        // Holds the application context only, so nothing leaks.
        @SuppressLint("StaticFieldLeak")
        private var instance: UpdateController? = null

        /** Call on the main thread. */
        fun get(context: Context): UpdateController =
            instance ?: UpdateController(context.applicationContext).also { instance = it }
    }
}

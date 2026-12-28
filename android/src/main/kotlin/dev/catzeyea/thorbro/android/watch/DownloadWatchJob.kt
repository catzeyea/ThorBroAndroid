package dev.catzeyea.thorbro.android.watch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Environment
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.MainActivity
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.device.Storages
import dev.catzeyea.thorbro.android.files.DownloadWatch
import dev.catzeyea.thorbro.android.files.FolderPrefsStore
import dev.catzeyea.thorbro.android.files.Libraries
import java.io.File

/**
 * The opt-in "new downloads" check (issue #53). Android runs this job about once an hour (a
 * [JobScheduler] job, not a service that stays alive); each run looks at the file names of the
 * default scan folder once ([DownloadWatch]) and, if there are new games, shows one notification
 * "3 new games in Download. Sort them now?" that opens the scan preview. Nothing is moved by the job.
 * It does nothing without "All files access" or while the setting is off.
 */
class DownloadWatchJob : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        // The check reads one folder: a short background thread, then the job is finished.
        Thread {
            runCatching { check(applicationContext) }
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val JOB_ID = 5300
        private const val CHANNEL = "new_downloads"
        private const val NOTIFICATION_ID = 5301
        private const val PERIOD_MILLIS = 60 * 60 * 1000L
        const val PREFS = "settings"
        const val KEY_WATCH = "watchDownloads"
        const val KEY_SINCE = "watchSince"
        /** From when the last shown notification counts. */
        private const val KEY_OPEN_SINCE = "watchOpenSince"

        /** Turns the hourly check on (after the user switched it on) or off. */
        fun schedule(context: Context, on: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!on) {
                scheduler.cancel(JOB_ID)
                // Switching on again starts afresh: what arrived in the meantime is not new.
                prefs.edit().remove(KEY_SINCE).remove(KEY_OPEN_SINCE).apply()
                return
            }
            // Only files that arrive from now on count: the first run must not announce the whole folder.
            if (prefs.getLong(KEY_SINCE, 0L) == 0L) prefs.edit().putLong(KEY_SINCE, System.currentTimeMillis()).apply()
            val job = JobInfo.Builder(JOB_ID, ComponentName(context, DownloadWatchJob::class.java))
                .setPeriodic(PERIOD_MILLIS)
                .setPersisted(true)
                .setRequiresBatteryNotLow(true)
                .build()
            scheduler.schedule(job)
        }

        private fun check(context: Context) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!prefs.getBoolean(KEY_WATCH, false) || !Environment.isExternalStorageManager()) return
            val download = File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS)
            val folder = File(FolderPrefsStore(File(context.filesDir, "folders.json"), download).load().defaultScan).takeIf { it.isDirectory } ?: download
            val now = System.currentTimeMillis()
            val lastRun = prefs.getLong(KEY_SINCE, now)
            val library = Libraries.find(Storages.list(context)).firstOrNull()
            // Gone from the list once the user tapped or swiped it away.
            val shown = context.getSystemService(NotificationManager::class.java)
                .activeNotifications.any { it.id == NOTIFICATION_ID }
            val openSince = if (shown && prefs.contains(KEY_OPEN_SINCE)) prefs.getLong(KEY_OPEN_SINCE, lastRun) else null
            val report = DownloadWatch.report(folder, library, lastRun, openSince, now)
            // Files younger than the settle time are looked at again next time.
            prefs.edit().putLong(KEY_SINCE, now - DownloadWatch.SETTLE_MILLIS).apply()
            if (report == null) return
            prefs.edit().putLong(KEY_OPEN_SINCE, report.since).apply()
            notify(context, folder, report.games.size)
        }

        private fun notify(context: Context, folder: File, count: Int) {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (!manager.areNotificationsEnabled()) return
            manager.createNotificationChannel(NotificationChannel(CHANNEL, L10n.s(R.string.watch_channel), NotificationManager.IMPORTANCE_DEFAULT))
            val open = Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_SCAN_FOLDER, folder.path)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pending = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("ThorBro")
                .setContentText(DownloadWatch.message(count, folder.name))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        }
    }
}

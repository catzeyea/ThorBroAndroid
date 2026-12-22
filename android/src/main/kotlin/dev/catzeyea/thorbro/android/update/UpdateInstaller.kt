package dev.catzeyea.thorbro.android.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * The part of "Update now" that needs Android: asks GitHub, downloads the APK and hands it to the
 * system installer. Only on the user's tap (nothing runs in the background), and only the app's own
 * releases (AppUpdate.isOurApk). Android always asks the user once more to confirm the install.
 * The parsing and comparing is in AppUpdate.kt (unit-tested).
 */
object UpdateInstaller {
    private const val PREFS = "updates"
    private const val KEY_CHANNEL = "channel"
    private const val TIMEOUT_MS = 15_000
    private const val MAX_APK = 200L * 1024 * 1024

    fun channel(context: Context): UpdateChannel =
        if (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CHANNEL, null) == "nightly") UpdateChannel.NIGHTLY else UpdateChannel.RELEASE

    fun setChannel(context: Context, channel: UpdateChannel) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_CHANNEL, if (channel == UpdateChannel.NIGHTLY) "nightly" else "release").apply()
    }

    /** Asks GitHub (blocking, call off the main thread). */
    fun check(installedVersion: String, channel: UpdateChannel): UpdateCheck = try {
        val json = get(AppUpdate.releaseApiUrl(channel)).readBytes().toString(Charsets.UTF_8)
        AppUpdate.evaluate(json, installedVersion, channel)
    } catch (e: Exception) {
        UpdateCheck.Failed(e.message ?: e.javaClass.simpleName)
    }

    /** Downloads the APK (blocking, call off the main thread). Returns null if the address isn't one of ours. */
    fun download(context: Context, update: AppUpdateInfo): File? {
        if (!AppUpdate.isOurApk(update.apkUrl)) return null
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, "ThorBro-update.apk")
        get(update.apkUrl).use { input ->
            file.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    require(total <= MAX_APK) { "download too large" }
                    out.write(buffer, 0, n)
                }
            }
        }
        return file
    }

    /**
     * Opens the system installer for [apk]. Without the "install unknown apps" permission it opens that
     * settings page for ThorBro instead and returns false; the user comes back and taps Update again.
     */
    fun install(context: Context, apk: File): Boolean {
        if (!context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return false
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        return true
    }

    /** GET with redirects (GitHub release downloads redirect to another host). */
    private fun get(address: String): java.io.InputStream {
        var url = URL(address)
        repeat(5) {
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "ThorBro-Android")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val next = connection.getHeaderField("Location") ?: error("redirect without target")
                connection.disconnect()
                url = URL(url, next)
                require(url.protocol == "https") { "not https" }
                return@repeat
            }
            require(code == 200) { "GitHub answered $code" }
            return connection.inputStream
        }
        error("too many redirects")
    }
}

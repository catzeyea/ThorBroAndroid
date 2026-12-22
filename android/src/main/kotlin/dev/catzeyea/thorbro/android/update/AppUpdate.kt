package dev.catzeyea.thorbro.android.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Which builds the app looks at. Release is the default; Nightly is the opt-in channel (every build of main). */
enum class UpdateChannel { RELEASE, NIGHTLY }

/** A newer build that can be installed. [apkUrl] is the direct download of the APK. */
data class AppUpdateInfo(val latest: String, val current: String, val apkUrl: String, val channel: UpdateChannel)

/** What a check found. */
sealed class UpdateCheck {
    object UpToDate : UpdateCheck()
    data class Available(val update: AppUpdateInfo) : UpdateCheck()
    data class Failed(val reason: String) : UpdateCheck()
}

/**
 * Decides whether a newer ThorBro app exists, from the GitHub release JSON. No Android classes here, so
 * the unit tests run on the PC's JVM; the download and the install are in UpdateInstaller.kt.
 *
 * Release channel: the latest published release, compared by version number (v0.2.1 > 0.2.0).
 * Nightly channel: the rolling pre-release `nightly`, rebuilt by CI on every push to main. Its body
 * says `commit: <sha>` and the nightly APK carries the same sha in its versionName after a `+`
 * (0.2.0+1a2b3c4), so "other commit" means "update" (see .github/workflows/nightly.yml).
 */
object AppUpdate {
    const val REPO = "catzeyea/ThorBroAndroid"
    const val NIGHTLY_TAG = "nightly"

    /** The GitHub API address of the release to look at. */
    fun releaseApiUrl(channel: UpdateChannel): String = when (channel) {
        UpdateChannel.RELEASE -> "https://api.github.com/repos/$REPO/releases/latest"
        UpdateChannel.NIGHTLY -> "https://api.github.com/repos/$REPO/releases/tags/$NIGHTLY_TAG"
    }

    /** Only APKs of our own releases are ever downloaded and handed to the installer. */
    fun isOurApk(url: String): Boolean {
        val prefix = "https://github.com/$REPO/releases/download/"
        val rest = url.removePrefix(prefix)
        if (rest == url) return false
        val parts = rest.split('/')
        return parts.size == 2 && parts.all { it.isNotEmpty() && !it.startsWith(".") && it.all { c -> c.isLetterOrDigit() || c in "._-+" } } && parts[1].endsWith(".apk")
    }

    /** `0.2.0+1a2b3c4` -> `1a2b3c4`; null without a `+`. */
    fun commitOfVersion(versionName: String): String? = versionName.substringAfter('+', "").trim().ifEmpty { null }

    /** The sha of the `commit: <sha>` line in a nightly release body. */
    fun nightlyCommit(body: String): String? {
        val sha = body.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("commit:") }?.removePrefix("commit:")?.trim() ?: return null
        return sha.lowercase().takeIf { it.length >= 7 && it.all { c -> c in '0'..'9' || c in 'a'..'f' } }
    }

    /** `v0.3.10` -> [0, 3, 10]; null if it isn't a plain version number. */
    fun parseVersion(text: String): List<Int>? {
        val core = text.trim().trimStart('v', 'V').split('-', '+').first()
        val parts = core.split('.').map { it.toIntOrNull() ?: return null }
        return parts.takeIf { it.isNotEmpty() }
    }

    /** Is [latest] a higher version than [current]? Unknown versions never count as newer. */
    fun isNewerVersion(latest: String, current: String): Boolean {
        val a = parseVersion(latest)?.toMutableList() ?: return false
        val b = parseVersion(current)?.toMutableList() ?: return false
        while (a.size < b.size) a.add(0)
        while (b.size < a.size) b.add(0)
        for (i in a.indices) if (a[i] != b[i]) return a[i] > b[i]
        return false
    }

    /** Do the first 7 characters differ? Anything shorter (a build without a commit) never counts. */
    fun isOtherCommit(latest: String, current: String): Boolean = latest.length >= 7 && current.length >= 7 && latest.take(7) != current.take(7)

    /**
     * Reads a GitHub release JSON and compares it with the installed [installedVersion] (versionName).
     * Never throws: broken or unexpected JSON is a Failed result.
     */
    fun evaluate(json: String, installedVersion: String, channel: UpdateChannel): UpdateCheck {
        val release = try {
            Json.parseToJsonElement(json).jsonObject
        } catch (e: Exception) {
            return UpdateCheck.Failed("no release data")
        }
        val apk = apkUrl(release) ?: return UpdateCheck.Failed("no APK in the release")
        return when (channel) {
            UpdateChannel.RELEASE -> {
                val tag = release["tag_name"]?.jsonPrimitive?.content ?: return UpdateCheck.Failed("no version in the release")
                if (isNewerVersion(tag, installedVersion)) UpdateCheck.Available(AppUpdateInfo(tag.trimStart('v', 'V'), installedVersion, apk, channel)) else UpdateCheck.UpToDate
            }
            UpdateChannel.NIGHTLY -> {
                val latest = nightlyCommit(release["body"]?.jsonPrimitive?.content.orEmpty()) ?: return UpdateCheck.Failed("no commit in the nightly release")
                // A build without a commit (local or a normal release) is older than any nightly.
                val current = commitOfVersion(installedVersion).orEmpty()
                if (current.length < 7 || isOtherCommit(latest, current)) UpdateCheck.Available(AppUpdateInfo(latest.take(7), current.take(7).ifEmpty { installedVersion }, apk, channel)) else UpdateCheck.UpToDate
            }
        }
    }

    private fun apkUrl(release: JsonObject): String? {
        val assets: JsonArray = release["assets"]?.jsonArray ?: return null
        return assets.map { it.jsonObject }
            .mapNotNull { asset -> asset["browser_download_url"]?.jsonPrimitive?.content }
            .firstOrNull { isOurApk(it) }
    }
}

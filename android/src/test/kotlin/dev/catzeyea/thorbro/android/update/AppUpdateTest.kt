package dev.catzeyea.thorbro.android.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the app offers an update on each channel, and which downloads it accepts. */
class AppUpdateTest {

    private fun release(tag: String, body: String, apk: String = "https://github.com/catzeyea/ThorBroAndroid/releases/download/$tag/ThorBro.apk") =
        """{"tag_name":"$tag","body":${'"'}${body.replace("\n", "\\n")}${'"'},"assets":[{"name":"x.txt","browser_download_url":"https://example.com/x.txt"},{"name":"ThorBro.apk","browser_download_url":"$apk"}]}"""

    @Test
    fun releaseNeedsAHigherVersion() {
        val json = release("v0.2.1", "notes")
        val found = AppUpdate.evaluate(json, "0.2.0", UpdateChannel.RELEASE) as UpdateCheck.Available
        assertEquals("0.2.1", found.update.latest)
        assertTrue(found.update.apkUrl.endsWith("ThorBro.apk"))
        assertEquals(UpdateCheck.UpToDate, AppUpdate.evaluate(json, "0.2.1", UpdateChannel.RELEASE))
        assertEquals(UpdateCheck.UpToDate, AppUpdate.evaluate(json, "0.2.1+abcdef1", UpdateChannel.RELEASE))
        assertEquals(UpdateCheck.UpToDate, AppUpdate.evaluate(json, "0.3.0", UpdateChannel.RELEASE))
    }

    @Test
    fun nightlyNeedsAnotherCommit() {
        val json = release("nightly", "Rolling build.\ncommit: 0123456789abcdef0123456789abcdef01234567")
        assertEquals(UpdateCheck.UpToDate, AppUpdate.evaluate(json, "0.2.0+0123456789abcdef", UpdateChannel.NIGHTLY))
        val other = AppUpdate.evaluate(json, "0.2.0+aaaaaaa", UpdateChannel.NIGHTLY) as UpdateCheck.Available
        assertEquals("0123456", other.update.latest)
        assertEquals("aaaaaaa", other.update.current)
        // A normal release or local build has no commit: any nightly is an update.
        assertTrue(AppUpdate.evaluate(json, "0.2.0", UpdateChannel.NIGHTLY) is UpdateCheck.Available)
    }

    @Test
    fun brokenDataIsAFailureNotACrash() {
        assertTrue(AppUpdate.evaluate("not json", "0.2.0", UpdateChannel.RELEASE) is UpdateCheck.Failed)
        assertTrue(AppUpdate.evaluate("""{"tag_name":"v9","assets":[]}""", "0.2.0", UpdateChannel.RELEASE) is UpdateCheck.Failed)
        assertTrue(AppUpdate.evaluate(release("nightly", "no sha here"), "0.2.0", UpdateChannel.NIGHTLY) is UpdateCheck.Failed)
    }

    @Test
    fun onlyOurApksAreDownloaded() {
        assertTrue(AppUpdate.isOurApk("https://github.com/catzeyea/ThorBroAndroid/releases/download/nightly/ThorBro-nightly.apk"))
        assertFalse(AppUpdate.isOurApk("https://github.com/evil/ThorBroAndroid/releases/download/nightly/a.apk"))
        assertFalse(AppUpdate.isOurApk("https://github.com/catzeyea/ThorBroAndroid/releases/download/nightly/a.zip"))
        assertFalse(AppUpdate.isOurApk("https://github.com/catzeyea/ThorBroAndroid/releases/download/nightly/../a.apk"))
        assertFalse(AppUpdate.isOurApk("http://github.com/catzeyea/ThorBroAndroid/releases/download/nightly/a.apk"))
    }

    @Test
    fun versionHelpers() {
        assertEquals(listOf(0, 3, 10), AppUpdate.parseVersion("v0.3.10"))
        assertNull(AppUpdate.parseVersion("latest"))
        assertTrue(AppUpdate.isNewerVersion("v0.3.10", "0.3.9"))
        assertFalse(AppUpdate.isNewerVersion("0.3.0", "0.3"))
        assertEquals("1a2b3c4", AppUpdate.commitOfVersion("0.2.0+1a2b3c4"))
        assertNull(AppUpdate.commitOfVersion("0.2.0"))
    }
}

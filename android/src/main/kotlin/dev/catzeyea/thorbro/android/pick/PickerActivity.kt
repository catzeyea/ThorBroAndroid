package dev.catzeyea.thorbro.android.pick

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import dev.catzeyea.thorbro.android.ui.AppSettings
import dev.catzeyea.thorbro.android.ui.navigation.AppTab
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.ControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.KeyRouter
import dev.catzeyea.thorbro.android.ui.navigation.LocalKeyRouter
import dev.catzeyea.thorbro.android.ui.theme.ThorBroTheme
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import java.io.File

/** What the other app asked for. */
data class PickRequest(
    /** Package of the app that asked, or null if Android doesn't say. */
    val callerPackage: String?,
    /** Its name as shown on the device ("Eden"), or null. */
    val callerLabel: String?,
    /** The system it plays ("switch"), or null if unknown. */
    val system: String?,
    /** MIME types it accepts (see [MimeFilter]). */
    val mimeTypes: List<String>,
    /** It accepts several files at once (EXTRA_ALLOW_MULTIPLE). */
    val multiple: Boolean,
)

/**
 * ThorBro as a file picker for other apps.
 *
 * When an app asks for a file with ACTION_GET_CONTENT (the "pick a file" request), Android offers
 * every app that can answer it, ThorBro included. ThorBro then opens in the folder it guesses for the
 * asking app ([PickTarget]), the user picks a file, and the app gets a content:// link to it with read
 * access (from the FileProvider that Files already uses for "open in another app").
 *
 * Not covered: apps that ask with ACTION_OPEN_DOCUMENT or ACTION_OPEN_DOCUMENT_TREE always get
 * Android's own picker. ThorBro shows up there as a place on the left ([LibraryDocumentsProvider]),
 * but can't open on its own, and doesn't learn which app asked.
 *
 * Why there is no OPEN_DOCUMENT_TREE filter here (issue #65, checked on the Thor on 2026-12-12):
 * Eden and Eden Duo pick files with OPEN_DOCUMENT and folders with OPEN_DOCUMENT_TREE, never with
 * GET_CONTENT. Android's DocumentsUI answers both with intent-filter priority 100, while an app that
 * isn't part of the system is held at 0. When the best match has a higher priority than the rest,
 * Android starts it straight away without a chooser, so a filter here would never be offered (tried:
 * with the filter installed, Eden's "Folder" button still opened DocumentsUI directly). Folders reach
 * apps through the provider instead: in DocumentsUI, "ThorBro · Game library" → a folder → "Use this
 * folder" hands the app a tree URI that the provider serves, and Eden lists the games through it.
 */
class PickerActivity : ComponentActivity() {

    private val keyRouter = KeyRouter()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(ThorColors.Bg.toArgb()))

        val caller = callerPackage()
        val request = PickRequest(
            callerPackage = caller,
            callerLabel = appLabel(caller),
            system = PickTarget.systemFor(caller),
            mimeTypes = buildList {
                intent.type?.let(::add)
                intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.let { addAll(it) }
            },
            multiple = intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false),
        )
        val memory = PickMemory(applicationContext)
        val download = File(Environment.getExternalStorageDirectory(), Environment.DIRECTORY_DOWNLOADS)

        // Same switch as in the app: Setup → Animations and Android's "Remove animations".
        val settings = AppSettings(applicationContext)
        val motion = settings.animations && ThorMotion.systemAnimationsOn()

        setContent {
            CompositionLocalProvider(LocalKeyRouter provides keyRouter) {
                ThorBroTheme(motion = motion) {
                    PickFlowScreen(
                        request = request,
                        remembered = memory.lastFolder(caller)?.let { File(it) },
                        download = download,
                        settings = settings,
                        onPick = { files -> deliver(files, request, memory) },
                        onCancel = ::cancel,
                        onOpenSettings = ::openSettings,
                    )
                }
            }
        }
    }

    /**
     * Controller buttons: A and the D-pad go on to Compose (focus and the focused row). B, X, Select
     * and Start go to the screen; B on the places page cancels. L1, R1 and Y do nothing here.
     *
     * Lint: `androidx.core.app.ComponentActivity` re-declares `dispatchKeyEvent` with `@RestrictTo`,
     * so lint reports RestrictedApi here. The method is public API of `android.app.Activity`; the
     * suppression only silences that false positive.
     */
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val button = ControllerKeys.buttonFor(event.keyCode) ?: return super.dispatchKeyEvent(event)
        if (button == ControllerButton.A) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            val used = keyRouter.handle(button)
            if (!used && button == ControllerButton.B) cancel()
        }
        return true
    }

    /**
     * The app that asked. getCallingPackage() is set when the app waits for a result, which is always
     * the case for ACTION_GET_CONTENT. The referrer is a fallback ("android-app://<package>").
     */
    private fun callerPackage(): String? {
        callingPackage?.let { return it }
        val ref: Uri = referrer ?: return null
        return if (ref.scheme == "android-app") ref.host else null
    }

    private fun appLabel(pkg: String?): String? {
        if (pkg == null) return null
        return try {
            val info = packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            packageManager.getApplicationLabel(info).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
    }

    /** Hands [files] to the asking app as content:// links with read access, then closes. */
    private fun deliver(files: List<File>, request: PickRequest, memory: PickMemory) {
        val uris = files.mapNotNull { file ->
            try {
                FileProvider.getUriForFile(this, "$packageName.files", file)
            } catch (e: IllegalArgumentException) {
                null // outside the FileProvider paths (res/xml/file_paths.xml)
            }
        }
        if (uris.isEmpty()) {
            cancel()
            return
        }
        files.first().parentFile?.let { memory.updateLastFolder(request.callerPackage, it.path) }
        val result = Intent().setData(uris.first()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (request.multiple) {
            // Apps that allow several files read them from ClipData; the grant flag covers every item.
            val clip = ClipData.newRawUri(null, uris.first())
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            result.clipData = clip
        }
        setResult(RESULT_OK, result)
        finish()
    }

    /** "Open Settings": the app on its Settings tab; this request is cancelled (the other app asks again). */
    private fun openSettings() {
        startActivity(
            Intent(this, dev.catzeyea.thorbro.android.MainActivity::class.java)
                .putExtra(dev.catzeyea.thorbro.android.MainActivity.EXTRA_OPEN_TAB, AppTab.Settings.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        cancel()
    }

    private fun cancel() {
        setResult(RESULT_CANCELED)
        finish()
    }
}

/** The folder each app last picked from, so the picker can start there next time. App-private preferences. */
class PickMemory(context: Context) {

    private companion object {
        const val KEY_LAST = "lastFolder/"
        const val UNKNOWN_CALLER = "?"
    }

    private val prefs = context.getSharedPreferences("picker", Context.MODE_PRIVATE)

    fun lastFolder(callerPackage: String?): String? = prefs.getString(KEY_LAST + (callerPackage ?: UNKNOWN_CALLER), null)

    fun updateLastFolder(callerPackage: String?, path: String) {
        prefs.edit().putString(KEY_LAST + (callerPackage ?: UNKNOWN_CALLER), path).apply()
    }
}

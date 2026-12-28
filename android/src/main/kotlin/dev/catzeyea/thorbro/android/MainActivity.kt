package dev.catzeyea.thorbro.android

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import dev.catzeyea.thorbro.android.apps.AppOpener
import dev.catzeyea.thorbro.android.apps.InstalledApp
import dev.catzeyea.thorbro.android.apps.KnownApps
import dev.catzeyea.thorbro.android.apps.OpenAppResult
import dev.catzeyea.thorbro.android.apps.checkInstalled
import dev.catzeyea.thorbro.android.device.PcConnection
import dev.catzeyea.thorbro.android.launch.GameShortcutPinner
import dev.catzeyea.thorbro.android.launch.LaunchOutcome
import dev.catzeyea.thorbro.android.launch.MoonlightLauncher
import dev.catzeyea.thorbro.android.profile.ParseResult
import dev.catzeyea.thorbro.android.profile.ProfileStore
import dev.catzeyea.thorbro.android.remap.ControllerRemapService
import dev.catzeyea.thorbro.android.ui.AppActions
import dev.catzeyea.thorbro.android.ui.AppSettings
import dev.catzeyea.thorbro.android.ui.AppUiState
import dev.catzeyea.thorbro.android.ui.ConnectAction
import dev.catzeyea.thorbro.android.ui.Controllers
import dev.catzeyea.thorbro.android.ui.FilesController
import dev.catzeyea.thorbro.android.ui.GameFoldersController
import dev.catzeyea.thorbro.android.ui.HealthController
import dev.catzeyea.thorbro.android.ui.ImportMessage
import dev.catzeyea.thorbro.android.ui.SavesController
import dev.catzeyea.thorbro.android.ui.ThorBroController
import dev.catzeyea.thorbro.android.ui.ScanState
import dev.catzeyea.thorbro.android.ui.StreamModel
import dev.catzeyea.thorbro.android.ui.StreamOverview
import dev.catzeyea.thorbro.android.ui.ThorBroApp
import dev.catzeyea.thorbro.android.ui.components.Notice
import dev.catzeyea.thorbro.android.ui.LayoutOptions
import dev.catzeyea.thorbro.android.ui.navigation.AppTab
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.ControllerNavigation
import dev.catzeyea.thorbro.android.ui.navigation.DpadRepeat
import dev.catzeyea.thorbro.android.ui.navigation.KeyRouter
import dev.catzeyea.thorbro.android.ui.navigation.NavCommand
import dev.catzeyea.thorbro.android.ui.SetupBackupController
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.watch.DownloadWatchJob
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.files.ScanTargets
import dev.catzeyea.thorbro.android.pick.PickFolders
import java.io.File
import java.io.IOException

/**
 * The app's only screen. An Activity is one "window" of an Android app; Android creates it, and calls
 * methods like onCreate / onResume / onNewIntent when things happen.
 *
 * It also receives the stream profile from ThorBro: an Intent is a message that starts an activity,
 * and it can carry "extras" (key/value pairs). ThorBro sends the profile as the extra [EXTRA_PROFILE_B64].
 */
class MainActivity : ComponentActivity() {

    companion object {
        /** Name of the string extra that carries the base64-encoded profile JSON. */
        const val EXTRA_PROFILE_B64 = "profile_b64"

        /** Value for `adb shell am start -n ...`: applicationId/full class name. */
        const val COMPONENT_FOR_ADB = "dev.catzeyea.thorbro/dev.catzeyea.thorbro.android.MainActivity"

        /** Key for the selected tab in the saved instance state. */
        private const val STATE_TAB = "selected_tab"

        /** Extra that makes the app open on the tab with this [AppTab] name ("Settings"). */
        const val EXTRA_OPEN_TAB = "open_tab"
        /** Set by the "new downloads" notification: the folder to scan (opens the scan preview). */
        const val EXTRA_SCAN_FOLDER = "scan_folder"
        private const val REQUEST_NOTIFICATIONS = 53

        /** The font license shipped in the APK (src/main/assets), shown from About. */
        private const val FONT_LICENSE_ASSET = "licenses/JetBrainsMono-OFL.txt"
    }

    private lateinit var profileStore: ProfileStore
    private lateinit var controllers: Controllers
    private val keyRouter = KeyRouter()
    private var usbReceiver: BroadcastReceiver? = null

    // `mutableStateOf` makes this value observable: when it changes, Compose redraws the UI.
    private var uiState by mutableStateOf(
        AppUiState(
            moonlight = InstalledApp(false, null),
            tailscale = InstalledApp(false, null),
            storedProfile = null,
            importMessage = null,
            appVersion = "",
        ),
    )

    private var selectedTab by mutableStateOf(AppTab.START)

    /** Even D-pad repeat; its repeats go through dispatchKeyEvent like real ones (RestrictedApi: see there). */
    @SuppressLint("RestrictedApi")
    private val dpadRepeat = DpadRepeat { dispatchKeyEvent(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Draw behind transparent system bars in the app's background color (the UI pads itself).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(ThorColors.Bg.toArgb()))

        // filesDir = this app's private folder, readable by no other app.
        profileStore = ProfileStore(filesDir)
        uiState = uiState.copy(storedProfile = profileStore.load(), appVersion = readAppVersion())
        selectedTab = AppTab.fromName(savedInstanceState?.getString(STATE_TAB))

        val settings = AppSettings(applicationContext)
        uiState = uiState.copy(lastPcGame = settings.lastPcGame)
        controllers = Controllers(
            health = HealthController(applicationContext),
            files = FilesController(applicationContext, lifecycleScope, ::showNotice) {
                // The Update / DLC / Mods folders of Eden (Settings tab) are where the scan sorts those files.
                ScanTargets.of { slot -> settings.pickFolder(PickFolders.key("eden", slot))?.let(::File) }
            },
            saves = SavesController(applicationContext, lifecycleScope, settings, ::showNotice),
            thorbro = ThorBroController(applicationContext, lifecycleScope, ::showNotice, settings),
            gameFolders = GameFoldersController(applicationContext, lifecycleScope, ::showNotice),
            settings = settings,
            setupBackup = SetupBackupController(applicationContext, lifecycleScope, ::showNotice) { readAppVersion() },
        )

        // First start: the setup assistant opens once (issue #49).
        if (savedInstanceState == null && !settings.firstRunDone) openSubScreen(SubScreen.FirstRun)

        // "PC connected" = USB data connection to a computer (see PcConnection).
        val (connected, receiver) = PcConnection.register(this) { uiState = uiState.copy(pcConnected = it) }
        usbReceiver = receiver
        uiState = uiState.copy(pcConnected = connected)

        // savedInstanceState != null means Android re-created the activity (e.g. after rotation) and
        // hands us the same Intent again. Import only on the first start, so it is not imported twice.
        if (savedInstanceState == null) handleIncomingIntent(intent)

        val actions = AppActions(
            onConnect = ::connectToPc,
            onLaunchGame = ::launchGame,
            onOpenTailscale = { openApp(KnownApps.TAILSCALE_PACKAGE, "Tailscale") },
            onOpenMoonlight = { openApp(KnownApps.MOONLIGHT_PACKAGE, "Moonlight") },
            onOpenUrl = ::openUrl,
            onOpenApp = ::openApp,
            onShowFontLicense = ::showFontLicense,
            onOpenSubScreen = ::openSubScreen,
            onCloseSubScreen = ::closeSubScreen,
            onNoticeExpired = { uiState = uiState.copy(notice = null) },
            onNotice = ::showNotice,
            onOpenAllFilesAccess = ::openAllFilesAccess,
            onOpenFile = ::openFile,
            onOpenDeveloperOptions = ::openDeveloperOptions,
            onPinShortcut = ::pinShortcut,
            onSetWatchDownloads = ::setWatchDownloads,
            onCleanUp = { sdCard -> controllers.files.openForCleanUp(sdCard) },
        )
        setContent {
            ThorBroApp(
                state = uiState,
                selectedTab = selectedTab,
                onSelectTab = {
                    selectedTab = it
                    if (it == AppTab.Files) controllers.files.refreshIfChanged()
                },
                actions = actions,
                controllers = controllers,
                keyRouter = keyRouter,
            )
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Focus, not just "resumed": with a game on the other screen, ThorBro stays resumed.
        ControllerRemapService.thorBroFocused = hasFocus
        // Android's settings on the other screen leave ThorBro resumed: only the focus comes back.
        if (hasFocus) refreshNotificationsEnabled()
        // The key-up of a held D-pad can get lost when another window takes focus.
        if (!hasFocus) dpadRepeat.stop()
    }

    override fun onPause() {
        dpadRepeat.stop()
        ControllerRemapService.thorBroFocused = false
        super.onPause()
    }

    override fun onDestroy() {
        if (::controllers.isInitialized) controllers.thorbro.receive.shutdown()
        usbReceiver?.let { unregisterReceiver(it) }
        usbReceiver = null
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TAB, selectedTab.name)
    }

    /** Called instead of onCreate when the app is already open and a new Intent arrives (launchMode singleTop). */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    /** Called every time the app comes to the front: apps may have been installed, access granted, an SD card inserted. */
    override fun onResume() {
        super.onResume()
        // The window can still have the focus from before the pause; then no focus change follows.
        ControllerRemapService.thorBroFocused = hasWindowFocus()
        uiState = uiState.copy(
            moonlight = packageManager.checkInstalled(KnownApps.MOONLIGHT_PACKAGE),
            tailscale = packageManager.checkInstalled(KnownApps.TAILSCALE_PACKAGE),
            allFilesAccess = Environment.isExternalStorageManager(),
            // A home screen shortcut may have started a game meanwhile (GameShortcutActivity).
            lastPcGame = controllers.settings.lastPcGame,
        )
        refreshNotificationsEnabled()
        controllers.files.refreshPlaces()
        // Back in the app: a download may have finished while the Files tab was open (issue #106).
        if (selectedTab == AppTab.Files) controllers.files.refreshIfChanged()
        // Back from Developer options: USB debugging may have changed.
        if (selectedTab == AppTab.ThorBro) controllers.thorbro.refresh()
    }

    /**
     * Controller buttons before any view sees them: L1/R1 switch tabs, Y opens the menu, B goes back,
     * X and Select go to the current screen. D-pad, stick and A go on to Compose, where focus moves
     * and the focused element handles A.
     *
     * Lint: `androidx.core.app.ComponentActivity` re-declares `dispatchKeyEvent` with `@RestrictTo`,
     * so lint reports RestrictedApi here. The method is public API of `android.app.Activity`; the
     * suppression only silences that false positive.
     */
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // "Controller buttons" is waiting for a press (also when the remap service is off).
        if (dev.catzeyea.thorbro.android.remap.RemapLearn.capture(event)) return true
        // D-pad held: our own even repeat instead of Android's (DpadRepeat).
        val motion = controllers.settings.animations && ThorMotion.systemAnimationsOn()
        if (dpadRepeat.onKey(event, enabled = motion)) return true
        val command = ControllerNavigation.commandFor(
            keyCode = event.keyCode,
            currentTab = selectedTab,
            openSubScreen = uiState.subScreen,
            visibleTabs = LayoutOptions.visibleTabs(controllers.settings.hiddenTabs),
        ) ?: return super.dispatchKeyEvent(event)

        // Act once per press; the matching key-up and auto-repeats are swallowed too.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            when (command) {
                is NavCommand.ShowTab -> { selectedTab = command.tab; if (command.tab == AppTab.Files) controllers.files.refreshIfChanged() }
                NavCommand.Back -> if (!keyRouter.handle(ControllerButton.B)) closeSubScreen()
                NavCommand.OpenMenu -> openSubScreen(SubScreen.Menu)
                NavCommand.CloseMenu -> closeSubScreen()
                is NavCommand.ScreenKey -> keyRouter.handle(command.button)
                NavCommand.Consume -> Unit
            }
        }
        return true
    }

    private fun openSubScreen(screen: SubScreen) {
        uiState = uiState.copy(subScreens = uiState.subScreens + screen)
    }

    /**
     * The Settings switch "Notify about new downloads" (issue #53). Turning it on asks for the
     * notification permission (Android 13+) and needs "All files access"; the hourly check starts
     * either way, it just stays silent while a permission is missing.
     */
    private fun setWatchDownloads(on: Boolean) {
        controllers.settings.updateWatchDownloads(on)
        DownloadWatchJob.schedule(applicationContext, on)
        if (!on) return
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        }
        if (!Environment.isExternalStorageManager()) {
            showNotice(L10n.s(R.string.main_check_needs_access), true)
        }
    }

    /** The answer to the notification permission dialog; a refusal is explained, or nothing would ever show up. */
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQUEST_NOTIFICATIONS) return
        refreshNotificationsEnabled()
        // Empty = the request was interrupted, not refused.
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_DENIED) {
            showNotice(L10n.s(R.string.main_notifications_denied), isError = true)
        }
    }

    private fun refreshNotificationsEnabled() {
        val enabled = getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        uiState = uiState.copy(notificationsEnabled = enabled)
    }

    /** Closes the top sub-screen. While files are being moved, the scan screen stays (B stops instead). */
    private fun closeSubScreen() {
        val top = uiState.subScreen ?: return
        if (top == SubScreen.Scan) {
            when (controllers.files.scan) {
                is ScanState.Moving, ScanState.Undoing -> return
                else -> controllers.files.closeScan()
            }
        }
        uiState = uiState.copy(subScreens = uiState.subScreens.dropLast(1))
    }

    /** If the Intent carries a profile, validate it and save it. A normal app start has no extra. */
    private fun handleIncomingIntent(intent: Intent?) {
        // The picker's "Open Settings" starts the app on a tab (see pick/PickFlowScreen.kt).
        intent?.getStringExtra(EXTRA_OPEN_TAB)?.let {
            selectedTab = AppTab.fromName(it)
            intent.removeExtra(EXTRA_OPEN_TAB)
        }
        intent?.getStringExtra(EXTRA_SCAN_FOLDER)?.let { path ->
            intent.removeExtra(EXTRA_SCAN_FOLDER)
            val folder = File(path)
            if (folder.isDirectory) {
                selectedTab = AppTab.Files
                controllers.files.startScan(folder)
                // Already open (e.g. a running move): a second one would stay behind, empty, after closing.
                if (uiState.subScreen != SubScreen.Scan) openSubScreen(SubScreen.Scan)
            }
        }
        val encoded = intent?.getStringExtra(EXTRA_PROFILE_B64) ?: return
        // Remove the extra, so the same profile is not imported again later from this Intent.
        intent.removeExtra(EXTRA_PROFILE_B64)

        // importBase64 saves only a valid profile; a rejected one leaves the saved profile untouched.
        val message = try {
            when (val result = profileStore.importBase64(encoded)) {
                is ParseResult.Failure ->
                    ImportMessage(isError = true, text = L10n.s(R.string.main_profile_rejected, result.message))
                is ParseResult.Success -> {
                    val profile = result.profile
                    ImportMessage(
                        isError = false,
                        text = L10n.s(R.string.main_profile_received, profile.games.size, profile.pc.displayName),
                    )
                }
            }
        } catch (e: IOException) {
            ImportMessage(isError = true, text = L10n.s(R.string.main_profile_not_saved, e.message))
        }
        uiState = uiState.copy(storedProfile = profileStore.load(), importMessage = message)
    }

    /**
     * "Connect to PC": starts the profile's Desktop entry through Moonlight (same path as a game),
     * or opens Moonlight if the profile has no Desktop entry. See [StreamModel.connectAction].
     */
    private fun connectToPc() {
        when (val overview = StreamModel.overview(uiState.storedProfile)) {
            // The button is not shown without a profile; just in case, lead the user to Setup.
            StreamOverview.NoProfile -> openSubScreen(SubScreen.Setup)
            is StreamOverview.Ready -> when (val action = overview.connect) {
                is ConnectAction.StartApp -> launchGame(action.appName)
                ConnectAction.OpenMoonlight -> openApp(KnownApps.MOONLIGHT_PACKAGE, "Moonlight")
            }
        }
    }

    private fun launchGame(gameName: String) {
        val pc = uiState.storedProfile?.profile?.pc ?: return
        when (val outcome = MoonlightLauncher.launch(this, pc, gameName)) {
            // Moonlight takes over the screen from here; back in the app, this game is listed first.
            LaunchOutcome.Started -> {
                controllers.settings.lastPcGame = gameName
                uiState = uiState.copy(lastPcGame = gameName)
            }
            is LaunchOutcome.Failed -> openSubScreen(SubScreen.LaunchError(outcome.message))
        }
    }

    /** X on a game in the Stream tab: the launcher asks the user, then the game is on the home screen. */
    private fun pinShortcut(gameName: String) {
        val pcName = uiState.storedProfile?.profile?.pc?.displayName ?: return
        when (val result = GameShortcutPinner.pin(this, gameName, pcName)) {
            GameShortcutPinner.Result.Requested -> Unit // The launcher shows its own dialog.
            GameShortcutPinner.Result.AlreadyThere -> showNotice(L10n.s(R.string.main_already_home, gameName), isError = false)
            is GameShortcutPinner.Result.Failed -> showNotice(result.message, isError = true)
        }
    }

    /** Opens another app (Tailscale, Moonlight) at its start screen, like tapping its icon. */
    private fun openApp(packageName: String, appName: String) {
        val message = when (
            val result = AppOpener.open(packageName, appName, packageManager::getLaunchIntentForPackage, ::startActivity)
        ) {
            OpenAppResult.Opened -> return
            is OpenAppResult.NotInstalled -> result.message
            is OpenAppResult.Failed -> result.message
        }
        showNotice(message, isError = true)
    }

    /** Opens a web link in the browser (an *implicit* Intent: Android picks the app that handles http links). */
    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            showNotice(L10n.s(R.string.main_no_browser, url), isError = true)
        }
    }

    /**
     * Android's "All files access" page for this app. The Thor firmware lets every app read and write
     * shared storage anyway, but a firmware update could close that, so the app asks for it.
     */
    /** Developer options, where USB debugging is switched on. Hidden until "Build number" was tapped seven times. */
    private fun openDeveloperOptions() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            showNotice(L10n.s(R.string.main_open_dev), isError = true)
        }
    }

    private fun openAllFilesAccess() {
        val perApp = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        try {
            startActivity(perApp)
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (e2: ActivityNotFoundException) {
                showNotice(L10n.s(R.string.main_open_access), isError = true)
            }
        }
    }

    /**
     * Opens [file] in the app Android picks for its type (Gallery for images, a chooser when several
     * apps fit). Other apps get a content:// link from our FileProvider with read access for this one
     * request; a file:// link would crash (FileUriExposedException). Measured on the Thor 2026-11-28.
     */
    private fun openFile(file: File) {
        val ext = file.extension.lowercase()
        if (ext == "apk") {
            // Installing would need the "install unknown apps" permission, which ThorBro doesn't ask for.
            showNotice(L10n.s(R.string.main_no_apk), isError = true)
            return
        }
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        if (mime == null) {
            showNotice(if (ext.isEmpty()) L10n.s(R.string.main_no_app_file, file.name) else L10n.s(R.string.main_no_app_ext, ext), isError = true)
            return
        }
        val uri = try {
            FileProvider.getUriForFile(this, "$packageName.files", file)
        } catch (e: IllegalArgumentException) {
            showNotice(L10n.s(R.string.main_cant_share, file.name), isError = true)
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            showNotice(L10n.s(R.string.main_no_app_opens, file.name), isError = true)
        }
    }

    private fun showFontLicense() {
        val text = try {
            assets.open(FONT_LICENSE_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: IOException) {
            L10n.s(R.string.main_license_missing)
        }
        openSubScreen(SubScreen.FontLicense(text))
    }

    /** A short message in the hint bar, in the app's own font (instead of a system Toast). */
    private fun showNotice(text: String, isError: Boolean) {
        if (isError) dev.catzeyea.thorbro.android.support.RecentErrors.add(text)
        uiState = uiState.copy(notice = Notice(text, isError, id = SystemClock.uptimeMillis()))
    }

    private fun readAppVersion(): String = try {
        packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            .versionName ?: "?"
    } catch (e: PackageManager.NameNotFoundException) {
        "?"
    }
}

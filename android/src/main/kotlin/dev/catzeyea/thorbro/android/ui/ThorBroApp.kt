package dev.catzeyea.thorbro.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.TransformOrigin
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.apps.InstalledApp
import dev.catzeyea.thorbro.android.profile.StoredProfile
import dev.catzeyea.thorbro.android.ui.components.EnterFrom
import dev.catzeyea.thorbro.android.ui.components.FocusScroll
import dev.catzeyea.thorbro.android.ui.components.FocusTracker
import dev.catzeyea.thorbro.android.ui.components.Hint
import dev.catzeyea.thorbro.android.ui.components.HintBar
import dev.catzeyea.thorbro.android.ui.components.KeepScreenOn
import dev.catzeyea.thorbro.android.ui.components.LocalFocusTracker
import dev.catzeyea.thorbro.android.ui.components.LocalScreenTransition
import dev.catzeyea.thorbro.android.ui.components.Notice
import dev.catzeyea.thorbro.android.ui.components.edgeNudge
import dev.catzeyea.thorbro.android.ui.components.overlayPop
import dev.catzeyea.thorbro.android.ui.components.rememberScreenTransition
import dev.catzeyea.thorbro.android.ui.components.screenTransition
import dev.catzeyea.thorbro.android.ui.navigation.AppTab
import dev.catzeyea.thorbro.android.ui.navigation.KeyRouter
import dev.catzeyea.thorbro.android.ui.navigation.LocalKeyRouter
import dev.catzeyea.thorbro.android.ui.navigation.LocalPendingFocus
import dev.catzeyea.thorbro.android.ui.navigation.PendingFocus
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.navigation.tryFocus
import dev.catzeyea.thorbro.android.ui.shell.Header
import dev.catzeyea.thorbro.android.ui.shell.MenuOverlay
import dev.catzeyea.thorbro.android.ui.theme.ThorBroTheme
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.du
import kotlinx.coroutines.delay

/** A short message about the last profile handoff (success or error). */
data class ImportMessage(val isError: Boolean, val text: String)

/** Everything the screens show that MainActivity owns. The UI only reads it. */
data class AppUiState(
    val moonlight: InstalledApp,
    val tailscale: InstalledApp,
    val storedProfile: StoredProfile?,
    val importMessage: ImportMessage?,
    val appVersion: String,
    /** The PC game started last (see AppSettings.lastPcGame). */
    val lastPcGame: String? = null,
    /** Screens on top of the tabs, last = shown. */
    val subScreens: List<SubScreen> = emptyList(),
    /** Short message in the hint bar; disappears after a few seconds. */
    val notice: Notice? = null,
    /** PC connected over USB; null = can't be read. */
    val pcConnected: Boolean? = null,
    /** "All files access" granted (Settings). */
    val allFilesAccess: Boolean = false,
) {
    val subScreen: SubScreen? get() = subScreens.lastOrNull()
}

/** What the UI can ask MainActivity to do. */
class AppActions(
    val onConnect: () -> Unit,
    val onLaunchGame: (gameName: String) -> Unit,
    val onOpenTailscale: () -> Unit,
    val onOpenMoonlight: () -> Unit,
    val onOpenUrl: (url: String) -> Unit,
    /** Starts an installed app (Settings tab → Emulators). */
    val onOpenApp: (packageName: String, label: String) -> Unit,
    val onShowFontLicense: () -> Unit,
    val onOpenSubScreen: (SubScreen) -> Unit,
    val onCloseSubScreen: () -> Unit,
    val onNoticeExpired: () -> Unit,
    val onNotice: (text: String, isError: Boolean) -> Unit,
    val onOpenAllFilesAccess: () -> Unit,
    /** Opens a file in another app (A on a file in Files). */
    val onOpenFile: (java.io.File) -> Unit,
    /** Settings → Developer options (USB debugging), from the ThorBro tab. */
    val onOpenDeveloperOptions: () -> Unit,
    /** X on a game in the Stream tab: ask the launcher for a home-screen shortcut (issue #32). */
    val onPinShortcut: (gameName: String) -> Unit,
    /** The Settings switch "Notify about new downloads" (issue #53). */
    val onSetWatchDownloads: (Boolean) -> Unit,
    /** "Clean up" on the Start tab: Files at the top of the full storage (issue #179). */
    val onCleanUp: (sdCard: Boolean) -> Unit,
)

/** The state holders of the tabs. */
class Controllers(
    val health: HealthController,
    val files: FilesController,
    val saves: SavesController,
    val thorbro: ThorBroController,
    val gameFolders: GameFoldersController,
    val settings: AppSettings,
    val setupBackup: SetupBackupController,
    val update: UpdateController,
)

private const val NOTICE_MILLIS = 4_000L

/** Work that must not be cut off by the screen turning off. */
internal fun isLongRunning(
    paste: PasteState,
    scan: ScanState,
    savesBusy: Boolean,
    receiving: Boolean,
    thorbroUndoing: Boolean,
    setupBackupBusy: Boolean,
    downloading: Boolean,
): Boolean =
    paste is PasteState.Working || paste is PasteState.Undoing ||
        scan is ScanState.Moving || scan is ScanState.Undoing ||
        savesBusy || receiving || thorbroUndoing || setupBackupBusy || downloading

/**
 * Root of the UI: header with tabs, the current tab (or a sub-screen), hint bar.
 *
 * Focus: every screen attaches [contentEntry] to its first element. It gets focus in the same frame
 * the new screen is composed (SideEffect below, before layout and draw); together with the focus ring
 * that is drawn from focus state at draw time, the ring appears in the same frame as the new screen.
 * Measured on a Thor: ring in the 1st drawn frame after L1/R1 (before this: the 3rd).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ThorBroApp(
    state: AppUiState,
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    actions: AppActions,
    controllers: Controllers,
    keyRouter: KeyRouter,
) {
    // Setup → Animations, and Android's "Remove animations". Read again whenever the root recomposes
    // (e.g. a tab switch), so a changed system setting applies without restarting the app.
    val motion = controllers.settings.animations && ThorMotion.systemAnimationsOn()
    // Here at the root, so it also holds after a tab switch. derivedStateOf: the copy progress changes
    // all the time, the root only needs to know when the work starts and ends.
    val longRunning by remember(controllers) {
        derivedStateOf {
            isLongRunning(
                paste = controllers.files.paste,
                scan = controllers.files.scan,
                savesBusy = controllers.saves.busy,
                receiving = controllers.thorbro.receive.transferring,
                thorbroUndoing = controllers.thorbro.undoing,
                setupBackupBusy = controllers.setupBackup.busy,
                downloading = controllers.update.downloading,
            )
        }
    }
    KeepScreenOn(longRunning)
    CompositionLocalProvider(LocalKeyRouter provides keyRouter) {
        ThorBroTheme(motion = motion, density = controllers.settings.density.factor) {
            // A hidden tab (Settings, Appearance) is not shown; Files takes its place.
            val hiddenTabs = controllers.settings.hiddenTabs
            val shownTab = LayoutOptions.shownTab(selectedTab, hiddenTabs)
            val contentEntry = remember { FocusRequester() }
            val menuEntry = remember { FocusRequester() }
            // Bumped when a tab is activated again, so focus moves into its content even if the tab did not change.
            var focusTick by remember { mutableIntStateOf(0) }
            val subScreen = state.subScreen
            val menuOpen = subScreen == SubScreen.Menu
            val activateTab: (AppTab) -> Unit = { tab ->
                if (state.subScreens.isEmpty()) {
                    onSelectTab(tab)
                    focusTick++
                }
            }

            val pendingFocus = remember { PendingFocus() }
            val focusKey = listOf(shownTab, subScreen, focusTick)
            val requester = if (menuOpen) menuEntry else contentEntry
            // Runs right after the new screen was applied, in the same frame and before it is laid out
            // and drawn: its focus targets exist already. (A LaunchedEffect would start one frame later.)
            SideEffect {
                if (pendingFocus.key != focusKey) {
                    pendingFocus.key = focusKey
                    // Not there yet (a lazy list row, or a list that is still loading): the element takes
                    // focus when it is placed (Modifier.focusEntry), or one of the next frames does it.
                    pendingFocus.armed = !requester.tryFocus()
                }
            }
            LaunchedEffect(focusKey) {
                repeat(FOCUS_ATTEMPTS) {
                    if (!pendingFocus.armed) return@LaunchedEffect
                    withFrameNanos { }
                    if (requester.tryFocus()) pendingFocus.armed = false
                }
            }

            // L1/R1: the new tab's content slides in from the side of the switch. A sub-screen opening
            // grows into place, closing one (B) shrinks back into the screen below (ThorMotion.kt).
            // The Y menu is an overlay with its own pop-in, not a level.
            val depth = state.subScreens.count { it != SubScreen.Menu }
            val transition = rememberScreenTransition(shownTab to depth, motion) { old, new ->
                when {
                    new.first.ordinal > old.first.ordinal -> EnterFrom.Right
                    new.first.ordinal < old.first.ordinal -> EnterFrom.Left
                    new.second > old.second -> EnterFrom.Deeper
                    new.second < old.second -> EnterFrom.Back
                    else -> null
                }
            }

            LaunchedEffect(state.notice) {
                if (state.notice != null) {
                    delay(NOTICE_MILLIS)
                    actions.onNoticeExpired()
                }
            }

            // System back gesture / button: closes a sub-screen. On the main tabs it keeps Android's default.
            BackHandler(enabled = subScreen != null) { actions.onCloseSubScreen() }

            // Edge nudge: a D-pad press that doesn't move focus nudges the focused element (ThorMotion.kt).
            val scope = rememberCoroutineScope()
            val tracker = remember(scope) { FocusTracker(scope) }
            // Lists scroll with focus and keep a row of room to the edge (FocusScroll); off = Compose's default.
            val scrollSpec = if (motion) FocusScroll else LocalBringIntoViewSpec.current
            CompositionLocalProvider(
                LocalPendingFocus provides pendingFocus,
                LocalFocusTracker provides tracker,
                LocalBringIntoViewSpec provides scrollSpec,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (motion) Modifier.edgeNudge(tracker) else Modifier)
                        .background(ThorColors.Bg)
                        .safeDrawingPadding()
                        .padding(start = 40.du, end = 40.du, top = 20.du, bottom = 18.du),
                ) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(22.du)) {
                        Header(
                            selectedTab = shownTab,
                            tabs = LayoutOptions.visibleTabs(hiddenTabs),
                            tabsEnabled = state.subScreens.isEmpty(),
                            pcConnected = state.pcConnected,
                            onActivateTab = activateTab,
                            onOpenMenu = { actions.onOpenSubScreen(SubScreen.Menu) },
                            contentEntry = contentEntry,
                            motion = motion,
                        )
                        Box(Modifier.weight(1f).fillMaxWidth().screenTransition(transition)) {
                            val covering = state.subScreens.lastOrNull { it != SubScreen.Menu }
                            CompositionLocalProvider(LocalScreenTransition provides transition) {
                                when {
                                    covering != null -> SubScreenContent(covering, state, contentEntry, actions, controllers)
                                    else -> when (shownTab) {
                                        AppTab.Start -> StartScreen(state, controllers.health, controllers.settings, contentEntry) { sdCard ->
                                            actions.onCleanUp(sdCard)
                                            // Like activating the tab: focus moves into the Files content.
                                            activateTab(AppTab.Files)
                                        }
                                        AppTab.Files -> FilesScreen(state, controllers.files, contentEntry, actions, motion)
                                        AppTab.Saves -> SavesScreen(state, controllers.saves, contentEntry, actions)
                                        AppTab.Stream -> StreamScreen(state, contentEntry, actions)
                                        AppTab.ThorBro -> ThorBroScreen(state, controllers.thorbro, controllers.update, contentEntry, actions)
                                        AppTab.Settings -> SettingsScreen(controllers.settings, controllers.files, contentEntry, actions)
                                    }
                                }
                            }
                            if (menuOpen) {
                                // The screen behind the menu dims a little (only with motion on, so off looks as before).
                                if (motion) Box(Modifier.matchParentSize().background(ThorColors.Shadow.copy(alpha = ThorMotion.OVERLAY_SCRIM_ALPHA)))
                                MenuOverlay(menuEntry, actions, Modifier.align(Alignment.TopEnd).overlayPop(TransformOrigin(1f, 0f)))
                            }
                        }
                        HintBar(hints = hintsFor(shownTab, subScreen, controllers), notice = state.notice)
                    }
                }
            }
        }
    }
}

private const val FOCUS_ATTEMPTS = 4

private val A = listOf("A")
private val B = listOf("B")
private val X = listOf("X")
private val Y = listOf("Y")
private val SELECT = listOf("Select")
private val START = listOf("Start")
private val SHOULDERS = listOf("L1", "R1")
/** D-pad Right (shown as a chip, like Select). */
private val RIGHT = listOf("▶")

/** Files tab: the actions menu, the search field, the options bar, a filter, or the plain list. */
private fun filesHints(files: FilesController, switchTab: Hint): List<Hint> = when {
    files.paste is PasteState.Working -> listOf(Hint(B, L10n.s(R.string.hint_stop)))
    files.extract is ExtractState.Working -> listOf(Hint(B, L10n.s(R.string.hint_stop)))
    files.extract != ExtractState.Idle -> listOf(Hint(A, L10n.s(R.string.hint_choose)), Hint(B, L10n.s(R.string.hint_close)))
    files.paste is PasteState.Undoing -> emptyList()
    files.paste != PasteState.Idle -> listOf(Hint(A, L10n.s(R.string.hint_choose)), Hint(B, L10n.s(R.string.hint_close)))
    files.newFolderOpen || files.renaming != null -> listOf(Hint(A, L10n.s(R.string.hint_choose)), Hint(B, L10n.s(R.string.hint_cancel)))
    files.emptyConfirm != null || files.trashMenu != null || files.trashConfirm != null || files.protectionAsk != null -> listOf(Hint(A, L10n.s(R.string.hint_choose)), Hint(B, L10n.s(R.string.hint_close)))
    files.properties != null -> listOf(Hint(A, L10n.s(R.string.hint_close)), Hint(B, L10n.s(R.string.hint_close)))
    files.actions != null -> listOf(Hint(A, L10n.s(R.string.hint_choose)), Hint(B, L10n.s(R.string.hint_close)))
    files.optionsFocused && !files.searchOpen -> {
        // B goes back to the list; with no row to go back to it does what it does there.
        val listEmpty = if (files.trashOpen) files.trashItems.isNullOrEmpty() else files.shown.isEmpty()
        val back = when {
            !listEmpty -> L10n.s(R.string.hint_back_to_list)
            files.trashOpen -> L10n.s(R.string.hint_back)
            else -> L10n.s(R.string.hint_up)
        }
        listOf(Hint(A, L10n.s(R.string.hint_select)), Hint(B, back), switchTab)
    }
    files.trashOpen -> listOf(Hint(A, L10n.s(R.string.hint_restore_empty_trash)), Hint(B, L10n.s(R.string.hint_back)), Hint(RIGHT, L10n.s(R.string.hint_options_bar)), switchTab)
    files.marked.isNotEmpty() -> listOf(Hint(A, L10n.s(R.string.hint_open)), Hint(B, L10n.s(R.string.hint_clear_selection)), Hint(X, L10n.s(R.string.hint_mark)), Hint(SELECT, L10n.s(R.string.hint_actions)), switchTab)
    files.searchOpen -> listOf(Hint(B, L10n.s(R.string.hint_clear_search)), switchTab)
    files.query.isNotEmpty() -> listOf(Hint(A, L10n.s(R.string.hint_open)), Hint(B, L10n.s(R.string.hint_clear_filter)), Hint(SELECT, L10n.s(R.string.hint_actions)), switchTab)
    else -> listOf(
        Hint(A, L10n.s(R.string.hint_open)),
        Hint(B, L10n.s(R.string.hint_up)),
        Hint(X, L10n.s(R.string.hint_mark)),
        Hint(SELECT, L10n.s(R.string.hint_actions)),
        Hint(START, if (files.grid) L10n.s(R.string.hint_list) else L10n.s(R.string.hint_grid)),
        Hint(RIGHT, L10n.s(R.string.hint_options_bar)),
        switchTab,
    )
}

/** Saves tab: level 1 (console cards), level 2 in the covers or in the options bar. */
private fun savesHints(saves: SavesController, switchTab: Hint): List<Hint> {
    val browse = saves.browse
    if (browse.open == null) return listOf(Hint(A, L10n.s(R.string.hint_open_console)), Hint(X, L10n.s(R.string.hint_back_up_everything)), Hint(Y, L10n.s(R.string.hint_menu)), switchTab)
    val back = Hint(B, if (browse.marked.isNotEmpty()) L10n.s(R.string.hint_clear_marks) else L10n.s(R.string.hint_back))
    return if (saves.optionsFocused) {
        listOf(Hint(A, L10n.s(R.string.hint_select)), back, switchTab)
    } else {
        val noun = saves.consoles.firstOrNull { it.console == browse.open }?.noun ?: SaveNoun.Game
        listOf(Hint(A, openHint(noun)), back, Hint(X, L10n.s(R.string.hint_mark)), Hint(RIGHT, L10n.s(R.string.hint_options_bar)), Hint(Y, L10n.s(R.string.hint_menu)), switchTab)
    }
}

private fun hintsFor(tab: AppTab, subScreen: SubScreen?, controllers: Controllers): List<Hint> {
    val switchTab = Hint(SHOULDERS, L10n.s(R.string.hint_switch_tab))
    return when (subScreen) {
        null -> when (tab) {
            AppTab.Start -> listOf(Hint(Y, L10n.s(R.string.hint_menu)), switchTab)
            AppTab.Files -> filesHints(controllers.files, switchTab)
            AppTab.Saves -> savesHints(controllers.saves, switchTab)
            AppTab.Stream -> listOf(Hint(A, L10n.s(R.string.hint_select)), Hint(X, L10n.s(R.string.hint_home_shortcut)), Hint(Y, L10n.s(R.string.hint_menu)), switchTab)
            AppTab.Settings -> listOf(Hint(A, L10n.s(R.string.hint_choose_folder)), Hint(Y, L10n.s(R.string.hint_menu)), switchTab)
            AppTab.ThorBro ->
                if (controllers.thorbro.confirmUndo) listOf(Hint(A, L10n.s(R.string.hint_select)), Hint(B, L10n.s(R.string.hint_cancel))) else listOf(Hint(A, L10n.s(R.string.hint_select)), Hint(Y, L10n.s(R.string.hint_menu)), switchTab)
        }
        SubScreen.Menu -> listOf(Hint(A, L10n.s(R.string.hint_open)), Hint(B, L10n.s(R.string.hint_close)))
        SubScreen.Scan -> when (controllers.files.scan) {
            is ScanState.Preview -> {
                val scan = controllers.files.scan as ScanState.Preview
                when {
                    // "A Move" only when something can move.
                    controllers.files.previewFocus == PreviewFocus.Row -> listOf(Hint(A, L10n.s(R.string.hint_switch_file)), Hint(B, L10n.s(R.string.hint_cancel)))
                    controllers.files.previewFocus == PreviewFocus.Question -> listOf(Hint(A, L10n.s(R.string.hint_choose)), Hint(B, L10n.s(R.string.hint_cancel)))
                    scan.selected.isNotEmpty() -> listOf(Hint(A, L10n.s(R.string.hint_move)), Hint(B, L10n.s(R.string.hint_cancel)))
                    else -> listOf(Hint(A, L10n.s(R.string.hint_close)), Hint(B, L10n.s(R.string.hint_close)))
                }
            }
            is ScanState.Moving -> listOf(Hint(B, L10n.s(R.string.hint_stop)))
            is ScanState.Done -> listOf(Hint(A, L10n.s(R.string.hint_select)), Hint(B, L10n.s(R.string.hint_close)))
            else -> listOf(Hint(B, L10n.s(R.string.hint_close)))
        }
        is SubScreen.ConfirmRestore, is SubScreen.ConfirmTrashBackup, is SubScreen.ConfirmSetupRestore -> listOf(Hint(A, L10n.s(R.string.hint_select)), Hint(B, L10n.s(R.string.hint_cancel)))
        SubScreen.SetupBackup -> listOf(Hint(A, L10n.s(R.string.hint_select)), Hint(B, L10n.s(R.string.hint_back)))
        is SubScreen.ChoosePickFolder ->
            if (controllers.settings.pickChooserDir == null) {
                listOf(Hint(A, L10n.s(R.string.hint_open)), Hint(B, L10n.s(R.string.hint_close)))
            } else {
                listOf(Hint(A, L10n.s(R.string.hint_open)), Hint(X, L10n.s(R.string.hint_use_folder)), Hint(B, L10n.s(R.string.hint_up)))
            }
        is SubScreen.ImportSave -> listOf(Hint(A, L10n.s(R.string.hint_import)), Hint(B, L10n.s(R.string.hint_back)))
        is SubScreen.ImportSaveFolder, is SubScreen.ChooseSaveFolder ->
            if (controllers.saves.chooserDir == null) {
                listOf(Hint(A, L10n.s(R.string.hint_open)), Hint(B, L10n.s(R.string.hint_close)))
            } else {
                listOf(Hint(A, L10n.s(R.string.hint_open)), Hint(X, L10n.s(R.string.hint_use_folder)), Hint(B, L10n.s(R.string.hint_up)))
            }
        is SubScreen.SaveGame -> {
            val save = controllers.saves.byKey(subScreen.saveKey)
            // An empty or unreadable card can't be backed up: A does nothing there.
            val backUp = Hint(A, L10n.s(R.string.hint_back_up)).takeIf { save?.canBackUp != false }
            val restore = Hint(X, L10n.s(R.string.hint_restore_selected)).takeIf { save != null && save.emulator.canRestore && save.backups.isNotEmpty() }
            listOfNotNull(backUp, restore, Hint(B, L10n.s(R.string.hint_back)))
        }
        is SubScreen.ScanInfo -> listOf(Hint(A, L10n.s(R.string.hint_scan)), Hint(B, L10n.s(R.string.hint_cancel)), Hint(SELECT, L10n.s(R.string.hint_dont_show)))
        is SubScreen.PicturePreview -> listOf(Hint(A, L10n.s(R.string.hint_name_size)), Hint(X, L10n.s(R.string.hint_open_in_app)), Hint(B, L10n.s(R.string.hint_close)))
        SubScreen.Help -> listOf(Hint(B, L10n.s(R.string.hint_back)))
        SubScreen.FirstRun -> listOf(Hint(A, L10n.s(R.string.hint_select)), Hint(B, L10n.s(R.string.hint_close)))
        else -> listOf(Hint(A, L10n.s(R.string.hint_select)), Hint(B, L10n.s(R.string.hint_back)))
    }
}

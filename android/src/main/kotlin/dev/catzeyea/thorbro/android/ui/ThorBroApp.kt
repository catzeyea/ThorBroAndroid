package dev.catzeyea.thorbro.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.apps.InstalledApp
import dev.catzeyea.thorbro.android.profile.StoredProfile
import dev.catzeyea.thorbro.android.ui.components.EnterFrom
import dev.catzeyea.thorbro.android.ui.components.FocusScroll
import dev.catzeyea.thorbro.android.ui.components.FocusTracker
import dev.catzeyea.thorbro.android.ui.components.Hint
import dev.catzeyea.thorbro.android.ui.components.HintBar
import dev.catzeyea.thorbro.android.ui.components.KeyChip
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.LocalFocusTracker
import dev.catzeyea.thorbro.android.ui.components.LocalScreenTransition
import dev.catzeyea.thorbro.android.ui.components.Notice
import dev.catzeyea.thorbro.android.ui.components.TabPlate
import dev.catzeyea.thorbro.android.ui.components.controllerClickable
import dev.catzeyea.thorbro.android.ui.components.edgeNudge
import dev.catzeyea.thorbro.android.ui.components.focusRing
import dev.catzeyea.thorbro.android.ui.components.hardShadow
import dev.catzeyea.thorbro.android.ui.components.overlayPop
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.components.rememberScreenTransition
import dev.catzeyea.thorbro.android.ui.components.screenTransition
import dev.catzeyea.thorbro.android.ui.components.tabPlate
import dev.catzeyea.thorbro.android.ui.navigation.AppTab
import dev.catzeyea.thorbro.android.ui.navigation.KeyRouter
import dev.catzeyea.thorbro.android.ui.navigation.LocalKeyRouter
import dev.catzeyea.thorbro.android.ui.navigation.LocalPendingFocus
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.PendingFocus
import dev.catzeyea.thorbro.android.ui.navigation.SubScreen
import dev.catzeyea.thorbro.android.ui.navigation.tryFocus
import dev.catzeyea.thorbro.android.ui.theme.ThorBroTheme
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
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
)

private const val NOTICE_MILLIS = 4_000L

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
    CompositionLocalProvider(LocalKeyRouter provides keyRouter) {
        ThorBroTheme(motion = motion) {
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
            val focusKey = listOf(selectedTab, subScreen, focusTick)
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
            val transition = rememberScreenTransition(selectedTab to depth, motion) { old, new ->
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
                            selectedTab = selectedTab,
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
                                    else -> when (selectedTab) {
                                        AppTab.Start -> StartScreen(state, controllers.health)
                                        AppTab.Files -> FilesScreen(state, controllers.files, contentEntry, actions, motion)
                                        AppTab.Saves -> SavesScreen(state, controllers.saves, contentEntry, actions)
                                        AppTab.Stream -> StreamScreen(state, contentEntry, actions)
                                        AppTab.ThorBro -> ThorBroScreen(state, controllers.thorbro, contentEntry, actions)
                                        AppTab.Settings -> SettingsScreen(controllers.settings, contentEntry, actions)
                                    }
                                }
                            }
                            if (menuOpen) {
                                // The screen behind the menu dims a little (only with motion on, so off looks as before).
                                if (motion) Box(Modifier.matchParentSize().background(ThorColors.Shadow.copy(alpha = ThorMotion.OVERLAY_SCRIM_ALPHA)))
                                MenuOverlay(menuEntry, actions, Modifier.align(Alignment.TopEnd).overlayPop(TransformOrigin(1f, 0f)))
                            }
                        }
                        HintBar(hints = hintsFor(selectedTab, subScreen, controllers), notice = state.notice)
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
    files.paste is PasteState.Working -> listOf(Hint(B, "Stop"))
    files.paste is PasteState.Undoing -> emptyList()
    files.paste != PasteState.Idle -> listOf(Hint(A, "Choose"), Hint(B, "Close"))
    files.newFolderOpen || files.renaming != null -> listOf(Hint(A, "Choose"), Hint(B, "Cancel"))
    files.emptyConfirm != null || files.trashMenu != null || files.trashConfirm != null || files.protectionAsk != null -> listOf(Hint(A, "Choose"), Hint(B, "Close"))
    files.properties != null -> listOf(Hint(A, "Close"), Hint(B, "Close"))
    files.actions != null -> listOf(Hint(A, "Choose"), Hint(B, "Close"))
    files.optionsFocused && !files.searchOpen -> {
        // B goes back to the list; with no row to go back to it does what it does there.
        val listEmpty = if (files.trashOpen) files.trashItems.isNullOrEmpty() else files.shown.isEmpty()
        val back = when {
            !listEmpty -> "Back to list"
            files.trashOpen -> "Back"
            else -> "Up"
        }
        listOf(Hint(A, "Select"), Hint(B, back), switchTab)
    }
    files.trashOpen -> listOf(Hint(A, "Restore, Empty trash"), Hint(B, "Back"), Hint(RIGHT, "Options bar"), switchTab)
    files.marked.isNotEmpty() -> listOf(Hint(A, "Open"), Hint(B, "Clear selection"), Hint(X, "Mark"), Hint(SELECT, "Actions"), switchTab)
    files.searchOpen -> listOf(Hint(B, "Clear search"), switchTab)
    files.query.isNotEmpty() -> listOf(Hint(A, "Open"), Hint(B, "Clear filter"), Hint(SELECT, "Actions"), switchTab)
    else -> listOf(
        Hint(A, "Open"),
        Hint(B, "Up"),
        Hint(X, "Mark"),
        Hint(SELECT, "Actions"),
        Hint(START, if (files.grid) "List" else "Grid"),
        Hint(RIGHT, "Options bar"),
        switchTab,
    )
}

/** Saves tab: level 1 (console cards), level 2 in the covers or in the options bar. */
private fun savesHints(saves: SavesController, switchTab: Hint): List<Hint> {
    val browse = saves.browse
    if (browse.open == null) return listOf(Hint(A, "Open console"), Hint(X, "Back up everything"), Hint(Y, "Menu"), switchTab)
    val back = Hint(B, if (browse.marked.isNotEmpty()) "Clear marks" else "Back")
    return if (saves.optionsFocused) {
        listOf(Hint(A, "Select"), back, switchTab)
    } else {
        val noun = saves.consoles.firstOrNull { it.console == browse.open }?.noun ?: SaveNoun.Game
        listOf(Hint(A, openHint(noun)), back, Hint(X, "Mark"), Hint(RIGHT, "Options bar"), Hint(Y, "Menu"), switchTab)
    }
}

private fun hintsFor(tab: AppTab, subScreen: SubScreen?, controllers: Controllers): List<Hint> {
    val switchTab = Hint(SHOULDERS, "Switch tab")
    return when (subScreen) {
        null -> when (tab) {
            AppTab.Start -> listOf(Hint(Y, "Menu"), switchTab)
            AppTab.Files -> filesHints(controllers.files, switchTab)
            AppTab.Saves -> savesHints(controllers.saves, switchTab)
            AppTab.Stream -> listOf(Hint(A, "Select"), Hint(X, "Home screen shortcut"), Hint(Y, "Menu"), switchTab)
            AppTab.Settings -> listOf(Hint(A, "Choose folder"), Hint(Y, "Menu"), switchTab)
            AppTab.ThorBro ->
                if (controllers.thorbro.confirmUndo) listOf(Hint(A, "Select"), Hint(B, "Cancel")) else listOf(Hint(A, "Select"), Hint(Y, "Menu"), switchTab)
        }
        SubScreen.Menu -> listOf(Hint(A, "Open"), Hint(B, "Close"))
        SubScreen.Scan -> when (controllers.files.scan) {
            is ScanState.Preview -> {
                val scan = controllers.files.scan as ScanState.Preview
                when {
                    // "A Move" only when something can move.
                    controllers.files.previewFocus == PreviewFocus.Row -> listOf(Hint(A, "Switch file on/off"), Hint(B, "Cancel"))
                    controllers.files.previewFocus == PreviewFocus.Question -> listOf(Hint(A, "Choose"), Hint(B, "Cancel"))
                    scan.selected.isNotEmpty() -> listOf(Hint(A, "Move"), Hint(B, "Cancel"))
                    else -> listOf(Hint(A, "Close"), Hint(B, "Close"))
                }
            }
            is ScanState.Moving -> listOf(Hint(B, "Stop"))
            is ScanState.Done -> listOf(Hint(A, "Select"), Hint(B, "Close"))
            else -> listOf(Hint(B, "Close"))
        }
        is SubScreen.ConfirmRestore, is SubScreen.ConfirmSetupRestore -> listOf(Hint(A, "Select"), Hint(B, "Cancel"))
        SubScreen.SetupBackup -> listOf(Hint(A, "Select"), Hint(B, "Back"))
        is SubScreen.ChoosePickFolder ->
            if (controllers.settings.pickChooserDir == null) {
                listOf(Hint(A, "Open"), Hint(B, "Close"))
            } else {
                listOf(Hint(A, "Open"), Hint(X, "Use this folder"), Hint(B, "Up"))
            }
        is SubScreen.ImportSave -> listOf(Hint(A, "Import"), Hint(B, "Back"))
        is SubScreen.ImportSaveFolder, is SubScreen.ChooseSaveFolder ->
            if (controllers.saves.chooserDir == null) {
                listOf(Hint(A, "Open"), Hint(B, "Close"))
            } else {
                listOf(Hint(A, "Open"), Hint(X, "Use this folder"), Hint(B, "Up"))
            }
        is SubScreen.SaveGame -> {
            val save = controllers.saves.byKey(subScreen.saveKey)
            // An empty or unreadable card can't be backed up: A does nothing there.
            val backUp = Hint(A, "Back up").takeIf { save?.canBackUp != false }
            val restore = Hint(X, "Restore selected").takeIf { save != null && save.emulator.canRestore && save.backups.isNotEmpty() }
            listOfNotNull(backUp, restore, Hint(B, "Back"))
        }
        is SubScreen.ScanInfo -> listOf(Hint(A, "Scan"), Hint(B, "Cancel"), Hint(SELECT, "Don't show this again"))
        SubScreen.Help -> listOf(Hint(B, "Back"))
        SubScreen.FirstRun -> listOf(Hint(A, "Select"), Hint(B, "Close"))
        else -> listOf(Hint(A, "Select"), Hint(B, "Back"))
    }
}

// ---------------------------------------------------------------------------------------------
// Header
// ---------------------------------------------------------------------------------------------

@Composable
private fun Header(
    selectedTab: AppTab,
    tabsEnabled: Boolean,
    pcConnected: Boolean?,
    onActivateTab: (AppTab) -> Unit,
    onOpenMenu: () -> Unit,
    contentEntry: FocusRequester,
    motion: Boolean,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.du)) {
            Box(Modifier.width(66.du)) {
                listOf(R.drawable.thorbro_bro_sage, R.drawable.thorbro_bro_orange, R.drawable.thorbro_bro_coral).forEachIndexed { i, id ->
                    Image(painterResource(id), contentDescription = null, modifier = Modifier.offset(x = (i * 18).du).size(30.du))
                }
            }
            Text("ThorBro", style = ThorType.brand(), maxLines = 1, softWrap = false)
        }
        // With motion on, the orange plate of the active tab is drawn by the row and slides from tab
        // to tab; with motion off, the active tab draws its own plate as before.
        val plate = remember { TabPlate() }
        Row(
            Modifier.then(if (motion) Modifier.tabPlate(plate, selectedTab) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.du),
        ) {
            KeyChip("L1", ThorShapes.ChipLeft, ThorColors.InkSoft, ThorColors.Mute, FontWeight.SemiBold)
            AppTab.entries.forEach { tab ->
                TabButton(
                    tab,
                    selected = tab == selectedTab,
                    enabled = tabsEnabled,
                    onActivate = { onActivateTab(tab) },
                    contentEntry = contentEntry,
                    ownPlate = !motion,
                    modifier = if (motion) Modifier.onPlaced { plate.bounds[tab] = it.boundsInParent() } else Modifier,
                )
            }
            KeyChip("R1", ThorShapes.ChipRight, ThorColors.InkSoft, ThorColors.Mute, FontWeight.SemiBold)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.du)) {
            StatusPill(pcConnected)
            Image(
                painterResource(if (pcConnected == false) R.drawable.thorbro_mood_wait_off else R.drawable.thorbro_mood_done),
                contentDescription = if (pcConnected == false) "ThorBro is asleep" else "ThorBro is awake",
                modifier = Modifier.size(44.du),
            )
            MenuButton(onOpenMenu, enabled = tabsEnabled)
        }
    }
}

@Composable
private fun StatusPill(pcConnected: Boolean?) {
    val shape = ThorShapes.StatusChip.shape()
    val (text, dot) = when (pcConnected) {
        true -> "PC" to ThorColors.Sage
        false -> "No PC" to ThorColors.Mute
        null -> "PC unknown" to ThorColors.Mute
    }
    Row(
        Modifier.border(ThorDimens.Outline, ThorColors.InkLine, shape).padding(horizontal = 12.du, vertical = 6.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.du),
    ) {
        Box(Modifier.size(10.du).background(dot, ThorShapes.Circle))
        Text(text, style = ThorType.style(15, FontWeight.Medium))
    }
}

@Composable
private fun MenuButton(onOpen: () -> Unit, enabled: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val shape = ThorShapes.ButtonSmall.shape()
    Row(
        Modifier
            .focusRing(shape)
            .border(ThorDimens.Outline, ThorColors.InkLine, shape)
            .focusProperties { canFocus = enabled }
            .controllerClickable(interaction, onOpen)
            .padding(horizontal = 14.du, vertical = 6.du),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.du),
    ) {
        Text("···", style = ThorType.style(18, FontWeight.Bold))
        Text("Y", style = ThorType.style(14, FontWeight.Bold, ThorColors.Mute))
    }
}

@Composable
private fun TabButton(
    tab: AppTab,
    selected: Boolean,
    enabled: Boolean,
    onActivate: () -> Unit,
    contentEntry: FocusRequester,
    ownPlate: Boolean,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = (if (selected) ThorShapes.TabActive else ThorShapes.TabIdle).shape()
    val plated = selected && ownPlate
    // With the sliding plate the label fades between cream and dark while the plate arrives.
    val label = if (selected) ThorColors.OnAccent else ThorColors.Ink
    val labelColor = if (ownPlate) label else animateColorAsState(label, tween(ThorMotion.TAB_PLATE_MILLIS), label = "tabLabel").value
    Box(
        modifier
            .then(if (selected) Modifier.rotate(ThorShapes.ACTIVE_TAB_ROTATION) else Modifier)
            .focusRing(shape)
            .then(if (plated) Modifier.hardShadow(ThorShapes.ActiveTabShadow, shape) else Modifier)
            .background(if (plated) ThorColors.Orange else Color.Transparent, shape)
            .border(ThorDimens.Outline, if (plated) ThorColors.Ink else Color.Transparent, shape)
            // D-pad Down from any tab goes to the current screen's first element.
            .focusProperties {
                down = contentEntry
                canFocus = enabled
            }
            .controllerClickable(interaction, onActivate)
            .heightIn(min = ThorDimens.MinTarget)
            .padding(horizontal = (if (selected) 18 else 14).du, vertical = 9.du),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            tab.title,
            style = ThorType.style(18, if (selected) FontWeight.Bold else FontWeight.Medium, labelColor), maxLines = 1, softWrap = false,
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Menu (Y)
// ---------------------------------------------------------------------------------------------

@Composable
private fun MenuOverlay(entry: FocusRequester, actions: AppActions, modifier: Modifier) {
    OnControllerKeys { false }
    Column(
        modifier
            .width(300.du)
            .panel(ThorShapes.PcCard, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
            .padding(16.du),
        verticalArrangement = Arrangement.spacedBy(6.du),
    ) {
        Text("menu", style = ThorType.label(), modifier = Modifier.padding(start = 8.du, bottom = 4.du))
        ListRow("Setup", onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.Setup) }, modifier = Modifier.focusRequester(entry))
        ListRow("Setup assistant", onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.FirstRun) })
        ListRow("Game folders", onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.GameFolders) })
        ListRow("About", onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.About) })
        ListRow("How it works", onActivate = { actions.onCloseSubScreen(); actions.onOpenSubScreen(SubScreen.Help) })
    }
}

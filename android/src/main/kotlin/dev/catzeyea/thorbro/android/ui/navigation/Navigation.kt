package dev.catzeyea.thorbro.android.ui.navigation

import android.view.KeyEvent
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R

// Controller navigation as plain logic, so it can be unit-tested without a device.
// MainActivity feeds key codes in and applies the returned NavCommand.

/** The main tabs, in screen order. */
enum class AppTab(private val titleId: Int) {
    /** The link to ThorBro on the PC: connection, last moves with Undo, saves, version (issue #30). Sits first: the header draws it as the logo at the far left. */
    ThorBro(R.string.nav_thorbro),

    Start(R.string.nav_start),
    Files(R.string.nav_files),
    Saves(R.string.nav_saves),
    Stream(R.string.nav_stream),

    /** Settings for ThorBro as a file picker: per console the folders for Update, DLC, Mods, Gamesave and the game directory (issue #46). */
    Settings(R.string.nav_settings);

    val title: String get() = L10n.s(titleId)

    /** The tab to the left; the first tab stays where it is (no wrap-around). */
    fun previous(): AppTab = entries[(ordinal - 1).coerceAtLeast(0)]

    /** The tab to the right; the last tab stays where it is (no wrap-around). */
    fun next(): AppTab = entries[(ordinal + 1).coerceAtMost(entries.lastIndex)]

    companion object {
        val START = Start

        /** For restoring the tab after Android re-creates the activity. Unknown or null names give [START]. */
        fun fromName(name: String?): AppTab = entries.firstOrNull { it.name == name } ?: START
    }
}

/** A screen shown on top of the tabs. B (or the system back gesture) closes it. */
sealed interface SubScreen {
    data class LaunchError(val message: String) : SubScreen

    data class FontLicense(val text: String) : SubScreen

    /** The small menu behind Y (top right): Setup, About. Drawn over the current tab. */
    data object Menu : SubScreen

    data object Setup : SubScreen

    data object About : SubScreen

    /** First-run setup assistant (issue #49): files access, game library, Moonlight, pairing. Reachable again from the ThorBro tab and the menu. */
    data object FirstRun : SubScreen

    /** "How it works": one card per tab. */
    data object Help : SubScreen

    /** "Game folders" (menu): ES-DE info files and new console folders (issue #34). */
    data object GameFolders : SubScreen

    /** "Controller buttons" (menu): remap buttons of the connected controllers to Back, Home, screenshot ... in every app. */
    data object ControllerRemap : SubScreen

    /** "What does Scan do?" before a scan of [folderPath] (until "Don't show this again"). */
    data class ScanInfo(val folderPath: String) : SubScreen

    /** Scan preview, moving progress and result of "Scan this folder". */
    data object Scan : SubScreen

    /** One game's save: cover, backups, Back up now, Restore selected. */
    data class SaveGame(val saveKey: String) : SubScreen

    /** "Restore selected" asks first. [backupPath]: the backup folder to put back. */
    data class ConfirmRestore(val saveKey: String, val backupPath: String) : SubScreen

    /** Asks before one backup of a save goes to the Trash. */
    data class ConfirmTrashBackup(val saveKey: String, val backupPath: String) : SubScreen

    /** "Import save": pick an archive or folder (Downloads) that holds a save for the game [saveKey]. */
    data class ImportSave(val saveKey: String) : SubScreen

    /** "Import save", other folder: pick a folder that holds the save for the game [saveKey]. Only reads. */
    data class ImportSaveFolder(val saveKey: String) : SubScreen

    /** "Back up setup" (ES-DE data and emulator settings), issue #54. */
    data object SetupBackup : SubScreen

    /** Asks before a setup backup is restored; [backupPath] is the zip. */
    data class ConfirmSetupRestore(val backupPath: String) : SubScreen

    /** "Choose folder" in the Saves tab: pick the save folder of the emulator [packageName]. Only reads. */
    data class ChooseSaveFolder(val packageName: String) : SubScreen

    /** Full-screen preview of the picture at [path] with Left / Right through the folder (issue #90). */
    data class PicturePreview(val path: String) : SubScreen

    /** "Choose folder" in the Settings tab: pick the folder of [slotId] (a PickSlot id) for the picker console [consoleId]. Only reads. */
    data class ChoosePickFolder(val consoleId: String, val slotId: String) : SubScreen
}

/** Game controller buttons the app reacts to (D-pad and stick: Compose focus). Start switches List / Grid in Files. */
enum class ControllerButton { L1, R1, A, B, X, Y, Select, Start }

object ControllerKeys {

    fun buttonFor(keyCode: Int): ControllerButton? = when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_L1 -> ControllerButton.L1
        KeyEvent.KEYCODE_BUTTON_R1 -> ControllerButton.R1
        KeyEvent.KEYCODE_BUTTON_A -> ControllerButton.A
        KeyEvent.KEYCODE_BUTTON_B -> ControllerButton.B
        KeyEvent.KEYCODE_BUTTON_X -> ControllerButton.X
        KeyEvent.KEYCODE_BUTTON_Y -> ControllerButton.Y
        KeyEvent.KEYCODE_BUTTON_SELECT -> ControllerButton.Select
        KeyEvent.KEYCODE_BUTTON_START -> ControllerButton.Start
        else -> null
    }

    /**
     * Keys that activate the focused element: the controller's A button, plus D-pad center and Enter
     * (keyboards, TV remotes, and controllers that report A as D-pad center).
     */
    fun isConfirm(keyCode: Int): Boolean = when (keyCode) {
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        -> true
        else -> false
    }
}

/** What a navigation key should do. */
sealed interface NavCommand {
    data class ShowTab(val tab: AppTab) : NavCommand

    /** B while a sub-screen is open: the sub-screen may handle it itself (e.g. stop moving), else it closes. */
    data object Back : NavCommand

    data object OpenMenu : NavCommand

    data object CloseMenu : NavCommand

    /** A button for the current screen (X, Select, or B on a tab). The screen decides what it does. */
    data class ScreenKey(val button: ControllerButton) : NavCommand

    /** The key belongs to navigation but there is nothing to do (L1 on the first tab, ...). */
    data object Consume : NavCommand
}

object ControllerNavigation {

    /**
     * Maps a key to a navigation command. [openSubScreen] is the top sub-screen, or null on a tab.
     *
     * Returns null for A, D-pad and every other key, so the caller passes them on (D-pad moves
     * focus, A is handled by the focused element). B is always consumed, so it never falls back to
     * Android's Back key and closes the app by accident.
     */
    fun commandFor(keyCode: Int, currentTab: AppTab, openSubScreen: SubScreen?, visibleTabs: List<AppTab> = AppTab.entries): NavCommand? {
        val button = ControllerKeys.buttonFor(keyCode) ?: return null
        val open = openSubScreen != null
        return when (button) {
            ControllerButton.L1 -> if (open) NavCommand.Consume else switchTo(currentTab, neighbour(visibleTabs, currentTab, -1))
            ControllerButton.R1 -> if (open) NavCommand.Consume else switchTo(currentTab, neighbour(visibleTabs, currentTab, 1))
            ControllerButton.B -> if (open) NavCommand.Back else NavCommand.ScreenKey(ControllerButton.B)
            ControllerButton.Y -> when (openSubScreen) {
                null -> NavCommand.OpenMenu
                SubScreen.Menu -> NavCommand.CloseMenu
                else -> NavCommand.Consume
            }
            ControllerButton.X, ControllerButton.Select, ControllerButton.Start -> NavCommand.ScreenKey(button)
            ControllerButton.A -> null
        }
    }

    /** The visible tab next to [current] ([step] -1 or 1), no wrap-around. A current tab that is hidden goes to the first visible one. */
    fun neighbour(visible: List<AppTab>, current: AppTab, step: Int): AppTab {
        val index = visible.indexOf(current)
        if (index < 0) return visible.firstOrNull() ?: current
        return visible[(index + step).coerceIn(0, visible.lastIndex)]
    }

    private fun switchTo(current: AppTab, target: AppTab): NavCommand =
        if (target == current) NavCommand.Consume else NavCommand.ShowTab(target)
}

package dev.catzeyea.thorbro.android.pick

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import dev.catzeyea.thorbro.android.ui.AppSettings
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.Hint
import dev.catzeyea.thorbro.android.ui.components.HintBar
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.tryFocus
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import java.io.File

/** Where the picker is in its popups (issue #46). */
private sealed interface Step {
    /** "What should be opened?" */
    data object Purpose : Step

    /** "Which console?" */
    data class Console(val purpose: PickPurpose) : Step

    /** No folder set for [purpose]: offer the game directory (or only Settings when [gameDir] is null). */
    data class NotSet(val console: PickConsole, val purpose: PickPurpose, val gameDir: File?) : Step

    /** The normal picker, in [folder] (null = ThorBro guesses as before). */
    data class Browse(val folder: File?, val note: String?) : Step
}

/**
 * The picker's front door. Every time another app asks for a file, two popups come first: "What
 * should be opened?" (Update, DLC, Mods, Gamesave, or just browse) and "Which console?". Then
 * [PickFileScreen] opens in the folder set for that console and purpose in the Settings tab. Without
 * one, the game directory is offered, and "Open Settings" takes the user to the Settings tab.
 * Nothing here blocks: "Just browse" and B always lead on.
 */
@Composable
fun PickFlowScreen(
    request: PickRequest,
    remembered: File?,
    download: File,
    settings: AppSettings,
    onPick: (List<File>) -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var step by remember { mutableStateOf<Step>(Step.Purpose) }
    val entry = remember { FocusRequester() }

    fun lookup(console: PickConsole): (PickSlot) -> File? = { slot -> settings.pickFolder(PickFolders.key(console.id, slot))?.let(::File) }

    fun chooseConsole(purpose: PickPurpose, console: PickConsole) {
        step = when (val start = PickFolders.start(console, purpose, lookup(console))) {
            is PickFolders.Start.Folder -> Step.Browse(start.folder, "${console.label} · ${PickSlot.of(purpose).label} from Settings.")
            is PickFolders.Start.AskGameDir -> Step.NotSet(console, purpose, start.gameDir)
            PickFolders.Start.NothingSet -> Step.NotSet(console, purpose, null)
        }
    }

    /** One step back; false when there is none (the caller cancels). */
    fun back(): Boolean {
        step = when (val current = step) {
            Step.Purpose -> return false
            is Step.Console -> Step.Purpose
            is Step.NotSet -> Step.Console(current.purpose)
            is Step.Browse -> return false // the browser has its own B
        }
        return true
    }

    val current = step
    if (current is Step.Browse) {
        PickFileScreen(request, remembered, download, onPick, onCancel, startFolder = current.folder, startNote = current.note)
        return
    }

    OnControllerKeys { button ->
        if (button == ControllerButton.B) {
            if (!back()) onCancel()
            true
        } else {
            false
        }
    }
    BackHandler { if (!back()) onCancel() }
    LaunchedEffect(current) {
        withFrameNanos { }
        entry.tryFocus()
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 28.du, vertical = 18.du),
        verticalArrangement = Arrangement.spacedBy(18.du),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .panel(ThorShapes.StepCardMain, background = ThorColors.PanelSelected, border = ThorColors.Ink, shadow = ThorShapes.MainCardShadow)
                .padding(horizontal = 28.du, vertical = 20.du),
            verticalArrangement = Arrangement.spacedBy(10.du),
        ) {
            Text("ThorBro · pick a file", style = ThorType.label())
            val app = request.callerLabel
            when (current) {
                Step.Purpose -> {
                    Text("What should be opened?", style = ThorType.cardTitle())
                    if (app != null) Text("$app asked for a file.", style = ThorType.body())
                    PickPurpose.entries.forEachIndexed { index, purpose ->
                        ListRow(purpose.label, onActivate = { step = Step.Console(purpose) }, titleSize = 20, modifier = if (index == 0) Modifier.focusRequester(entry) else Modifier)
                    }
                    ListRow("Just browse", onActivate = { step = Step.Browse(null, null) }, subtitle = "Open ThorBro's file picker without a target", titleSize = 20)
                }
                is Step.Console -> {
                    Text("Which console?", style = ThorType.cardTitle())
                    Text(current.purpose.label, style = ThorType.body())
                    PickConsoles.ALL.forEachIndexed { index, console ->
                        ListRow(console.label, onActivate = { chooseConsole(current.purpose, console) }, titleSize = 20, modifier = if (index == 0) Modifier.focusRequester(entry) else Modifier)
                    }
                }
                is Step.NotSet -> {
                    Text("No ${PickSlot.of(current.purpose).label} set", style = ThorType.cardTitle())
                    Text(
                        if (current.gameDir != null) {
                            "Nothing is set for ${current.console.label} · ${current.purpose.label} yet. The folder is often near the game directory: open that?"
                        } else {
                            "Nothing is set for ${current.console.label} · ${current.purpose.label} yet. Set it in the Settings tab, or browse for it now."
                        },
                        style = ThorType.body(),
                    )
                    var first = true
                    fun entryFor() = if (first) Modifier.focusRequester(entry).also { first = false } else Modifier
                    if (current.gameDir != null) {
                        ThorButton("Open game directory", { step = Step.Browse(current.gameDir, "${current.console.label} · game directory.") }, entryFor())
                    }
                    ThorButton("Open Settings", onOpenSettings, entryFor(), kind = ButtonKind.Secondary)
                    ThorButton("Browse anyway", { step = Step.Browse(null, null) }, entryFor(), kind = ButtonKind.Secondary)
                }
                is Step.Browse -> Unit
            }
        }
        HintBar(listOf(Hint(listOf("A"), "Select"), Hint(listOf("B"), if (current == Step.Purpose) "Cancel" else "Back")), notice = null)
    }
}

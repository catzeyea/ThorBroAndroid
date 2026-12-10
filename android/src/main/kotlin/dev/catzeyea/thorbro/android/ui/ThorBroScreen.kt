package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.device.AdbState
import dev.catzeyea.thorbro.android.files.MoveHistory
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.InfoRow
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.entrance
import dev.catzeyea.thorbro.android.ui.components.focusableCard
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.theme.Corners
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import java.text.DateFormat
import java.util.Date

/**
 * ThorBro tab (issue #30): the Thor's side of the link to ThorBro on the PC. Left: ThorBro's mood
 * and the connection (USB, USB debugging, stream profile). Right: the last scans and pastes with
 * Undo, the save backups, and the version with how updates work. Text-only cards are focusable so
 * the D-pad can scroll; B cancels a pending Undo question.
 */
/** The user guide with troubleshooting on GitHub (the link opens the browser). */
private const val GUIDE_URL = "https://github.com/catzeyea/ThorBroAndroid/blob/main/docs/GUIDE.md"

@Composable
fun ThorBroScreen(state: AppUiState, controller: ThorBroController, entry: FocusRequester, actions: AppActions) {
    LaunchedEffect(Unit) { controller.refresh() }
    OnControllerKeys { button ->
        if (button == ControllerButton.B && controller.confirmUndo) {
            controller.confirmUndo = false
            true
        } else {
            false
        }
    }
    Row(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = ThorDimens.ScrollBleed),
        horizontalArrangement = Arrangement.spacedBy(28.du),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(22.du)) {
            MoodRow(state.pcConnected, Modifier.entrance(0))
            Card("Connection", ThorShapes.SetupCards[0], focusable = true, modifier = Modifier.entrance(1).focusRequester(entry)) {
                ConnectionDetails(state, controller.adb)
            }
            if (controller.adb.usbDebugging == false) {
                Card("Turn on USB debugging", ThorShapes.SetupCards[3], modifier = Modifier.entrance(2)) {
                    Text(
                        "ThorBro on the PC talks to the Thor over USB debugging. Open Developer options and switch on " +
                            "USB debugging. No Developer options? Tap Build number in Settings → About seven times.",
                        style = ThorType.body(),
                    )
                    ThorButton("Open Developer options", actions.onOpenDeveloperOptions, kind = ButtonKind.Small, fontSize = 14)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(22.du)) {
            Card("Last moves", ThorShapes.SetupCards[1], focusable = controller.undoTarget == null, modifier = Modifier.entrance(1)) {
                LastMoves(controller)
            }
            Card("Save backups", ThorShapes.SetupCards[2], focusable = true, modifier = Modifier.entrance(2)) {
                BackupDetails(controller.backups)
            }
            Card("Setup backup", ThorShapes.SetupCards[3], modifier = Modifier.entrance(3)) {
                Text("Back up ES-DE gamelists, favorites and collections, and the settings of your emulators. Restores with the PC app too.", style = ThorType.body())
                ThorButton("Back up or restore setup", { actions.onOpenSubScreen(dev.catzeyea.thorbro.android.ui.navigation.SubScreen.SetupBackup) }, kind = ButtonKind.Small, fontSize = 14)
            }
            Card("Updates", ThorShapes.SetupCards[0], modifier = Modifier.entrance(3)) {
                UpdateInfo(state.appVersion, actions.onOpenUrl)
            }
            Card("Receive from PC", ThorShapes.SetupCards[2], modifier = Modifier.entrance(4)) {
                ReceiveCard(controller.receive)
            }
            Card("Setup assistant", ThorShapes.SetupCards[1], modifier = Modifier.entrance(4)) {
                Text("Files access, game library, Moonlight and pairing in one pass. You can run it again any time.", style = ThorType.body())
                ThorButton("Open setup assistant", { actions.onOpenSubScreen(dev.catzeyea.thorbro.android.ui.navigation.SubScreen.FirstRun) }, kind = ButtonKind.Small, fontSize = 14)
            }
            Card("Debug info", ThorShapes.SetupCards[3], modifier = Modifier.entrance(4)) {
                Text(
                    "Something not working? Copy a short technical summary (versions, permissions, found console folders, " +
                        "last errors) for a bug report. No file names or personal data.",
                    style = ThorType.body(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.du)) {
                    ThorButton("Copy debug info", controller::copyDebugInfo, kind = ButtonKind.Small, fontSize = 14)
                    ThorButton("User guide", { actions.onOpenUrl(GUIDE_URL) }, kind = ButtonKind.Small, fontSize = 14)
                }
            }
        }
    }
}

/**
 * "Receive from PC" (issue #52). Off by default. While on: the pairing code, the address to type into
 * ThorBro on the PC if it does not find the Thor itself, and the last files. Same Wi-Fi only.
 */
@Composable
private fun ReceiveCard(receive: dev.catzeyea.thorbro.android.receive.ReceiveController) {
    val state = receive.state
    if (state == null) {
        Text(
            "Let ThorBro on the PC send files to the Thor over Wi-Fi, without adb. Off until you start it, only on your own network, " +
                "and it stops when you close the app.",
            style = ThorType.body(),
        )
        ThorButton("Start receiving", receive::start, kind = ButtonKind.Small, fontSize = 14)
    } else {
        Column {
            InfoRow("Code", state.code)
            InfoRow("Address", state.addresses.firstOrNull()?.let { "$it:${state.port}" } ?: "port ${state.port}")
            InfoRow("Saves to", state.folder, divider = false)
        }
        Text("Enter the code in ThorBro on the PC. Files never replace existing ones.", style = ThorType.small())
        state.received.forEach { Text("✓ $it", style = ThorType.small()) }
        ThorButton("Stop receiving", receive::stop, kind = ButtonKind.Small, fontSize = 14)
    }
}

@Composable
private fun MoodRow(pcConnected: Boolean?, modifier: Modifier) {
    val (image, head, line) = when (pcConnected) {
        true -> Triple(R.drawable.thorbro_mood_done, "Hanging out with your PC", "The Thor is connected by USB.")
        false -> Triple(R.drawable.thorbro_mood_wait_off, "Waiting for the PC", "Plug the Thor into your PC to use ThorBro there.")
        null -> Triple(R.drawable.thorbro_mood_wait_off, "On my own", "This Thor does not say whether a PC is connected.")
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.du)) {
        Image(painterResource(image), contentDescription = null, modifier = Modifier.size(120.du))
        Column(verticalArrangement = Arrangement.spacedBy(6.du)) {
            Text(head, style = ThorType.style(28, FontWeight.Bold, lineHeight = 1.15f))
            Text(line, style = ThorType.style(16, color = ThorColors.Body, lineHeight = 1.4f))
        }
    }
}

@Composable
private fun ConnectionDetails(state: AppUiState, adb: AdbState) {
    fun yesNo(value: Boolean?, yes: String, no: String) = when (value) {
        true -> yes
        false -> no
        null -> "unknown"
    }
    Column {
        InfoRow("PC by USB", yesNo(state.pcConnected, "connected", "not connected"))
        InfoRow("USB debugging", yesNo(adb.usbDebugging, "on", "off"))
        InfoRow("Wireless debugging", yesNo(adb.wirelessDebugging, "on", "off"))
        val profile = state.storedProfile
        InfoRow(
            "Stream profile",
            profile?.let { "${it.profile.pc.displayName}, ${formatTime(it.receivedAtMillis)}" } ?: "not received yet",
            divider = false,
        )
    }
}

@Composable
private fun LastMoves(controller: ThorBroController) {
    val history = controller.history
    if (history.isEmpty()) {
        Text("No scans or pastes yet. They are listed here, and the newest one can be undone.", style = ThorType.body())
        return
    }
    history.forEach { batch ->
        Column(verticalArrangement = Arrangement.spacedBy(2.du)) {
            Text(MoveHistory.title(batch), style = ThorType.style(16, FontWeight.SemiBold))
            val note = listOfNotNull(batch.time?.let(::formatTime), "${formatGB(batch.bytes)} GB", "undone".takeIf { batch.undone })
            Text(note.joinToString(" · "), style = ThorType.small())
        }
    }
    val target = controller.undoTarget ?: return
    val files = if (target.count == 1) "1 file" else "${target.count} files"
    when {
        controller.undoing -> Text("Putting files back …", style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange))
        controller.confirmUndo -> {
            Text("Put $files of \"${MoveHistory.title(target)}\" back? Nothing is overwritten.", style = ThorType.body())
            Row(horizontalArrangement = Arrangement.spacedBy(14.du)) {
                ThorButton("Undo now", controller::undo, kind = ButtonKind.Small, fontSize = 14)
                ThorButton("Cancel", { controller.confirmUndo = false }, kind = ButtonKind.Small, fontSize = 14)
            }
        }
        else -> ThorButton("Undo newest ($files)", { controller.confirmUndo = true }, kind = ButtonKind.Small, fontSize = 14)
    }
}

@Composable
private fun BackupDetails(summary: BackupSummary?) {
    when {
        summary == null -> Text("Reading …", style = ThorType.small())
        summary.backups == 0 -> Text("No save backups yet. Back up saves in the Saves tab.", style = ThorType.body())
        else -> Column {
            InfoRow("Games with backups", "${summary.games}")
            InfoRow("Backups", "${summary.backups}")
            InfoRow("Newest", summary.newest?.let(::formatTime) ?: "unknown", divider = false)
        }
    }
    Text("Kept in ThorBro/SaveBackups on internal storage.", style = ThorType.small())
}

private fun formatTime(millis: Long): String = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))

/** A panel with a title; [focusable] cards (text only) get a focus ring, cards with buttons do not. Same as About's cards. */
@Composable
private fun Card(
    title: String,
    corners: Corners,
    modifier: Modifier = Modifier,
    focusable: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier
            .fillMaxWidth()
            .then(if (focusable) Modifier.focusableCard(corners.shape(), interaction) else Modifier)
            .panel(corners, shadow = ThorShapes.PcCardShadow)
            .padding(horizontal = 24.du, vertical = 20.du),
        verticalArrangement = Arrangement.spacedBy(10.du),
    ) {
        Text(title, style = ThorType.style(22, FontWeight.Bold, lineHeight = 1.2f))
        content()
    }
}

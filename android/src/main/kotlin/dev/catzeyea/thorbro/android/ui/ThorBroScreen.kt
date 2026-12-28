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
import dev.catzeyea.thorbro.android.L10n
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
fun ThorBroScreen(state: AppUiState, controller: ThorBroController, update: UpdateController, entry: FocusRequester, actions: AppActions) {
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
            Card(L10n.s(R.string.tb_connection), ThorShapes.SetupCards[0], focusable = true, modifier = Modifier.entrance(1).focusRequester(entry)) {
                ConnectionDetails(state, controller.adb)
            }
            if (controller.adb.usbDebugging == false) {
                Card(L10n.s(R.string.tb_turn_on_usb_debugging), ThorShapes.SetupCards[3], modifier = Modifier.entrance(2)) {
                    Text(
                        L10n.s(R.string.tb_usb_debugging_body),
                        style = ThorType.body(),
                    )
                    ThorButton(L10n.s(R.string.tb_open_dev_options), actions.onOpenDeveloperOptions, kind = ButtonKind.Small, fontSize = 14)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(22.du)) {
            Card(L10n.s(R.string.tb_last_moves), ThorShapes.SetupCards[1], focusable = controller.undoTarget == null, modifier = Modifier.entrance(1)) {
                LastMoves(controller)
            }
            Card(L10n.s(R.string.tb_save_backups), ThorShapes.SetupCards[2], focusable = true, modifier = Modifier.entrance(2)) {
                BackupDetails(controller.backups)
            }
            Card(L10n.s(R.string.tb_setup_backup), ThorShapes.SetupCards[3], modifier = Modifier.entrance(3)) {
                Text(L10n.s(R.string.tb_setup_backup_body), style = ThorType.body())
                ThorButton(L10n.s(R.string.tb_setup_backup_button), { actions.onOpenSubScreen(dev.catzeyea.thorbro.android.ui.navigation.SubScreen.SetupBackup) }, kind = ButtonKind.Small, fontSize = 14)
            }
            Card(L10n.s(R.string.tb_updates), ThorShapes.SetupCards[0], modifier = Modifier.entrance(3)) {
                UpdateInfo(state.appVersion, update, actions.onOpenUrl)
            }
            Card(L10n.s(R.string.tb_receive), ThorShapes.SetupCards[2], modifier = Modifier.entrance(4)) {
                ReceiveCard(controller.receive)
            }
            Card(L10n.s(R.string.tb_assistant), ThorShapes.SetupCards[1], modifier = Modifier.entrance(4)) {
                Text(L10n.s(R.string.tb_assistant_body), style = ThorType.body())
                ThorButton(L10n.s(R.string.tb_open_assistant), { actions.onOpenSubScreen(dev.catzeyea.thorbro.android.ui.navigation.SubScreen.FirstRun) }, kind = ButtonKind.Small, fontSize = 14)
            }
            Card(L10n.s(R.string.tb_debug_info), ThorShapes.SetupCards[3], modifier = Modifier.entrance(4)) {
                Text(
                    L10n.s(R.string.tb_debug_body),
                    style = ThorType.body(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.du)) {
                    ThorButton(L10n.s(R.string.tb_copy_debug), controller::copyDebugInfo, kind = ButtonKind.Small, fontSize = 14)
                    ThorButton(L10n.s(R.string.tb_user_guide), { actions.onOpenUrl(GUIDE_URL) }, kind = ButtonKind.Small, fontSize = 14)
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
            L10n.s(R.string.tb_receive_body),
            style = ThorType.body(),
        )
        ThorButton(L10n.s(R.string.tb_start_receiving), receive::start, kind = ButtonKind.Small, fontSize = 14)
    } else {
        Column {
            InfoRow(L10n.s(R.string.tb_code), state.code)
            InfoRow(L10n.s(R.string.tb_address), state.addresses.firstOrNull()?.let { "$it:${state.port}" } ?: L10n.s(R.string.tb_port, state.port))
            InfoRow(L10n.s(R.string.tb_saves_to), state.folder, divider = false)
        }
        Text(L10n.s(R.string.tb_enter_code), style = ThorType.small())
        state.received.forEach { Text("✓ $it", style = ThorType.small()) }
        ThorButton(L10n.s(R.string.tb_stop_receiving), receive::stop, kind = ButtonKind.Small, fontSize = 14)
    }
}

@Composable
private fun MoodRow(pcConnected: Boolean?, modifier: Modifier) {
    val (image, head, line) = when (pcConnected) {
        true -> Triple(R.drawable.thorbro_mood_done, L10n.s(R.string.tb_mood_connected), L10n.s(R.string.tb_mood_connected_sub))
        false -> Triple(R.drawable.thorbro_mood_wait_off, L10n.s(R.string.tb_mood_waiting), L10n.s(R.string.tb_mood_waiting_sub))
        null -> Triple(R.drawable.thorbro_mood_wait_off, L10n.s(R.string.tb_mood_alone), L10n.s(R.string.tb_mood_alone_sub))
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
        null -> L10n.s(R.string.tb_unknown)
    }
    Column {
        InfoRow(L10n.s(R.string.tb_pc_by_usb), yesNo(state.pcConnected, L10n.s(R.string.tb_connected), L10n.s(R.string.tb_not_connected)))
        InfoRow(L10n.s(R.string.tb_usb_debugging), yesNo(adb.usbDebugging, L10n.s(R.string.settings_on), L10n.s(R.string.settings_off)))
        InfoRow(L10n.s(R.string.tb_wireless_debugging), yesNo(adb.wirelessDebugging, L10n.s(R.string.settings_on), L10n.s(R.string.settings_off)))
        val profile = state.storedProfile
        InfoRow(
            L10n.s(R.string.tb_stream_profile),
            profile?.let { "${it.profile.pc.displayName}, ${formatTime(it.receivedAtMillis)}" } ?: L10n.s(R.string.tb_not_received),
            divider = false,
        )
    }
}

@Composable
private fun LastMoves(controller: ThorBroController) {
    val history = controller.history
    if (history.isEmpty()) {
        Text(L10n.s(R.string.tb_no_moves), style = ThorType.body())
        return
    }
    history.forEach { batch ->
        Column(verticalArrangement = Arrangement.spacedBy(2.du)) {
            Text(MoveHistory.title(batch), style = ThorType.style(16, FontWeight.SemiBold))
            val note = listOfNotNull(batch.time?.let(::formatTime), L10n.s(R.string.tb_gb, formatGB(batch.bytes)), L10n.s(R.string.tb_undone).takeIf { batch.undone })
            Text(note.joinToString(" · "), style = ThorType.small())
        }
    }
    val target = controller.undoTarget ?: return
    val files = L10n.p(R.plurals.files_count, target.count, target.count)
    when {
        controller.undoing -> Text(L10n.s(R.string.tb_putting_back), style = ThorType.style(15, FontWeight.SemiBold, ThorColors.Orange))
        controller.confirmUndo -> {
            Text(L10n.s(R.string.tb_put_back_q, files, MoveHistory.title(target)), style = ThorType.body())
            Row(horizontalArrangement = Arrangement.spacedBy(14.du)) {
                ThorButton(L10n.s(R.string.tb_undo_now), controller::undo, kind = ButtonKind.Small, fontSize = 14)
                ThorButton(L10n.s(R.string.hint_cancel), { controller.confirmUndo = false }, kind = ButtonKind.Small, fontSize = 14)
            }
        }
        else -> ThorButton(L10n.s(R.string.tb_undo_newest, files), { controller.confirmUndo = true }, kind = ButtonKind.Small, fontSize = 14)
    }
}

@Composable
private fun BackupDetails(summary: BackupSummary?) {
    when {
        summary == null -> Text(L10n.s(R.string.tb_reading), style = ThorType.small())
        summary.backups == 0 -> Text(L10n.s(R.string.tb_no_backups), style = ThorType.body())
        else -> Column {
            InfoRow(L10n.s(R.string.tb_games_with_backups), "${summary.games}")
            InfoRow(L10n.s(R.string.tb_backups), "${summary.backups}")
            InfoRow(L10n.s(R.string.tb_newest), summary.newest?.let(::formatTime) ?: L10n.s(R.string.tb_unknown), divider = false)
        }
    }
    Text(L10n.s(R.string.tb_kept_in), style = ThorType.small())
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

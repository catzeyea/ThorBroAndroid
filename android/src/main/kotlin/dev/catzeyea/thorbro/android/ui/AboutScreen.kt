package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.MainActivity
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.apps.InstalledApp
import dev.catzeyea.thorbro.android.apps.KnownApps
import dev.catzeyea.thorbro.android.profile.StreamPc
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.focusableCard
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.theme.Corners
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import java.text.DateFormat
import java.util.Date

/**
 * About tab: version, installed apps with official download links, profile details and background info.
 * Text-only cards are focusable so the D-pad can scroll through the whole tab.
 */
@Composable
fun AboutScreen(state: AppUiState, update: UpdateController, entry: FocusRequester, actions: AppActions) {
    Row(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = ThorDimens.ScrollBleed),
        horizontalArrangement = Arrangement.spacedBy(28.du),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(22.du)) {
            AboutCard(L10n.s(R.string.about_title), ThorShapes.SetupCards[0], focusable = true, modifier = Modifier.focusRequester(entry)) {
                Text(L10n.s(R.string.about_version, state.appVersion), style = ThorType.style(16, FontWeight.SemiBold))
                BodyText(
                    L10n.s(R.string.about_intro),
                )
            }
            AboutCard(L10n.s(R.string.about_updates), ThorShapes.SetupCards[2]) {
                UpdateInfo(state.appVersion, update, actions.onOpenUrl)
            }
            AboutCard(L10n.s(R.string.about_apps), ThorShapes.SetupCards[1]) {
                AppStatus(
                    name = "Moonlight",
                    app = state.moonlight,
                    missingHint = L10n.s(R.string.about_moonlight_missing),
                    installedHint = L10n.s(R.string.about_moonlight_ok),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.du)) {
                    ThorButton("moonlight-stream.org", { actions.onOpenUrl(KnownApps.MOONLIGHT_WEBSITE) }, kind = ButtonKind.Small, fontSize = 14)
                    ThorButton("Google Play", { actions.onOpenUrl(KnownApps.MOONLIGHT_PLAY_STORE) }, kind = ButtonKind.Small, fontSize = 14)
                }
                AppStatus(
                    name = "Tailscale",
                    app = state.tailscale,
                    missingHint = L10n.s(R.string.about_tailscale_missing),
                    installedHint = L10n.s(R.string.about_tailscale_ok),
                )
                ThorButton("tailscale.com/download/android", { actions.onOpenUrl(KnownApps.TAILSCALE_DOWNLOAD) }, kind = ButtonKind.Small, fontSize = 14)
            }
            AboutCard(L10n.s(R.string.about_font), ThorShapes.SetupCards[2]) {
                BodyText("JetBrains Mono, Copyright 2020 The JetBrains Mono Project Authors. SIL Open Font License 1.1.")
                ThorButton(L10n.s(R.string.about_font_license), actions.onShowFontLicense, kind = ButtonKind.Small, fontSize = 14)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(22.du)) {
            AboutCard(L10n.s(R.string.about_profile), ThorShapes.SetupCards[3], focusable = true) {
                ProfileDetails(state)
            }
            AboutCard(L10n.s(R.string.about_how_list), ThorShapes.SetupCards[1], focusable = true) {
                BodyText(L10n.s(R.string.about_usb_adb))
                Text(
                    "adb shell am start -n ${MainActivity.COMPONENT_FOR_ADB} --es ${MainActivity.EXTRA_PROFILE_B64} <base64 JSON>",
                    style = ThorType.style(13, color = ThorColors.Ink, lineHeight = 1.4f),
                )
                SmallText(L10n.s(R.string.about_no_passwords))
            }
            AboutCard(L10n.s(R.string.about_good_to_know), ThorShapes.SetupCards[0], focusable = true) {
                BodyText(L10n.s(R.string.about_stream_stops))
                BodyText(L10n.s(R.string.about_moonlight_msgs))
            }
        }
    }
}

/** A panel with a title. [focusable] cards (text only) get a focus ring; cards with buttons do not. */
@Composable
private fun AboutCard(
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

@Composable
private fun AppStatus(name: String, app: InstalledApp, missingHint: String, installedHint: String) {
    if (app.installed) {
        Text(
            (app.versionName?.let { L10n.s(R.string.about_installed_version, name, it) } ?: L10n.s(R.string.about_installed, name)),
            style = ThorType.style(16, FontWeight.SemiBold, ThorColors.Sage),
        )
        SmallText(installedHint)
    } else {
        Text(L10n.s(R.string.about_not_installed, name), style = ThorType.style(16, FontWeight.SemiBold, ThorColors.Danger))
        SmallText(missingHint)
    }
}

@Composable
private fun ProfileDetails(state: AppUiState) {
    state.importMessage?.let { message ->
        Text(
            message.text,
            style = ThorType.style(15, FontWeight.SemiBold, if (message.isError) ThorColors.Danger else ThorColors.Sage, lineHeight = 1.4f),
        )
    }
    val stored = state.storedProfile
    if (stored == null) {
        BodyText(L10n.s(R.string.about_no_profile))
        return
    }
    val profile = stored.profile
    val pc = profile.pc
    BodyText(L10n.s(R.string.about_last_received, DateFormat.getDateTimeInstance().format(Date(stored.receivedAtMillis))))
    BodyText(L10n.s(R.string.about_pc, pc.name.ifBlank { L10n.s(R.string.about_no_name) }))
    SmallText("Host UUID: ${pc.uniqueid}")
    BodyText(L10n.s(R.string.about_games, profile.games.size))
    PcAddresses(pc)
}

/**
 * The PC's addresses from the profile. They are only hints for adding the PC in Moonlight by hand
 * (Moonlight usually finds the PC on the LAN by itself); the PC is identified by its UUID.
 */
@Composable
private fun PcAddresses(pc: StreamPc) {
    val addresses = listOfNotNull(
        pc.lanAddress?.let { "LAN" to it },
        pc.tailscaleName?.let { L10n.s(R.string.about_tailscale_name) to it },
        pc.tailscaleAddress?.let { "Tailscale IP" to it },
    )
    if (addresses.isEmpty()) return
    SmallText(L10n.s(R.string.about_add_in_moonlight))
    addresses.forEach { (label, address) ->
        Text("$label: ${pc.addressForMoonlight(address)}", style = ThorType.style(14, color = ThorColors.Ink))
    }
}

@Composable
private fun BodyText(text: String) = Text(text, style = ThorType.body())

@Composable
private fun SmallText(text: String) = Text(text, style = ThorType.small())

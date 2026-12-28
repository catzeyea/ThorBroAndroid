package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import dev.catzeyea.thorbro.android.update.UpdateChannel
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.apps.KnownApps
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

/**
 * The installed version and the update button (issue #31, nightly channel). Nothing runs by itself:
 * "Check for update" asks GitHub, "Update now" downloads the APK and opens Android's installer, which
 * asks once more. Channel "Release" (default) follows published releases, "Nightly" every build of main
 * (update/AppUpdate.kt). Settings, profile and save backups stay, because it is an update over the
 * installed app (same signing key). "Latest release" still opens the release page.
 */
@Composable
fun UpdateInfo(appVersion: String, controller: UpdateController, onOpenUrl: (String) -> Unit) {
    val channel = controller.channel
    Column(verticalArrangement = Arrangement.spacedBy(10.du)) {
        Text(L10n.s(R.string.upd_installed, appVersion.ifBlank { L10n.s(R.string.upd_unknown) }), style = ThorType.style(16, FontWeight.SemiBold))
        Text(UPDATE_TEXT, style = ThorType.body())
        Row(horizontalArrangement = Arrangement.spacedBy(8.du)) {
            ThorButton(L10n.s(if (channel == UpdateChannel.RELEASE) R.string.upd_channel_release_on else R.string.upd_channel_release), { controller.pick(UpdateChannel.RELEASE) }, kind = ButtonKind.Small, fontSize = 14, enabled = !controller.downloading)
            ThorButton(L10n.s(if (channel == UpdateChannel.NIGHTLY) R.string.upd_channel_nightly_on else R.string.upd_channel_nightly), { controller.pick(UpdateChannel.NIGHTLY) }, kind = ButtonKind.Small, fontSize = 14, enabled = !controller.downloading)
        }
        if (channel == UpdateChannel.NIGHTLY) Text(L10n.s(R.string.upd_nightly_hint), style = ThorType.body())
        val update = controller.found
        if (update == null) {
            ThorButton(
                L10n.s(if (controller.checking) R.string.upd_checking else R.string.upd_check),
                { controller.check(appVersion) },
                kind = ButtonKind.Small,
                fontSize = 14,
                enabled = !controller.checking,
            )
        } else {
            Text(L10n.s(R.string.upd_available, update.latest), style = ThorType.style(16, FontWeight.SemiBold))
            ThorButton(
                L10n.s(if (controller.downloading) R.string.upd_downloading else R.string.upd_now),
                controller::download,
                kind = ButtonKind.Small,
                fontSize = 14,
                enabled = !controller.downloading,
            )
        }
        controller.message?.let { Text(it, style = ThorType.body()) }
        ThorButton(L10n.s(R.string.upd_latest), { onOpenUrl(KnownApps.THORBRO_RELEASES) }, kind = ButtonKind.Small, fontSize = 14)
    }
}

/** Shown under the version. Kept in one place so About and the ThorBro tab say the same. */
val UPDATE_TEXT: String get() = L10n.s(R.string.upd_body)

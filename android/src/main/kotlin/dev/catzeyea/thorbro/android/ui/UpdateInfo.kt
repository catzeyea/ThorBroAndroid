package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.catzeyea.thorbro.android.update.AppUpdateInfo
import dev.catzeyea.thorbro.android.update.UpdateCheck
import dev.catzeyea.thorbro.android.update.UpdateChannel
import dev.catzeyea.thorbro.android.update.UpdateInstaller
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
fun UpdateInfo(appVersion: String, onOpenUrl: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var channel by remember { mutableStateOf(UpdateInstaller.channel(context)) }
    var found by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun pick(next: UpdateChannel) {
        channel = next
        UpdateInstaller.setChannel(context, next)
        found = null
        message = null
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.du)) {
        Text(L10n.s(R.string.upd_installed, appVersion.ifBlank { L10n.s(R.string.upd_unknown) }), style = ThorType.style(16, FontWeight.SemiBold))
        Text(UPDATE_TEXT, style = ThorType.body())
        Row(horizontalArrangement = Arrangement.spacedBy(8.du)) {
            ThorButton(L10n.s(if (channel == UpdateChannel.RELEASE) R.string.upd_channel_release_on else R.string.upd_channel_release), { pick(UpdateChannel.RELEASE) }, kind = ButtonKind.Small, fontSize = 14)
            ThorButton(L10n.s(if (channel == UpdateChannel.NIGHTLY) R.string.upd_channel_nightly_on else R.string.upd_channel_nightly), { pick(UpdateChannel.NIGHTLY) }, kind = ButtonKind.Small, fontSize = 14)
        }
        if (channel == UpdateChannel.NIGHTLY) Text(L10n.s(R.string.upd_nightly_hint), style = ThorType.body())
        val update = found
        if (update == null) {
            ThorButton(
                L10n.s(if (busy) R.string.upd_checking else R.string.upd_check),
                {
                    busy = true
                    message = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { UpdateInstaller.check(appVersion, channel) }
                        busy = false
                        when (result) {
                            is UpdateCheck.Available -> found = result.update
                            UpdateCheck.UpToDate -> message = L10n.s(R.string.upd_up_to_date)
                            is UpdateCheck.Failed -> message = L10n.s(R.string.upd_failed, result.reason)
                        }
                    }
                },
                kind = ButtonKind.Small,
                fontSize = 14,
                enabled = !busy,
            )
        } else {
            Text(L10n.s(R.string.upd_available, update.latest), style = ThorType.style(16, FontWeight.SemiBold))
            ThorButton(
                L10n.s(if (busy) R.string.upd_downloading else R.string.upd_now),
                {
                    busy = true
                    message = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) { runCatching { UpdateInstaller.download(context, update) } }
                        busy = false
                        val apk = result.getOrNull()
                        message = when {
                            apk == null -> L10n.s(R.string.upd_failed, result.exceptionOrNull()?.message ?: "?")
                            UpdateInstaller.install(context, apk) -> L10n.s(R.string.upd_confirm)
                            else -> L10n.s(R.string.upd_allow)
                        }
                    }
                },
                kind = ButtonKind.Small,
                fontSize = 14,
                enabled = !busy,
            )
        }
        message?.let { Text(it, style = ThorType.body()) }
        ThorButton(L10n.s(R.string.upd_latest), { onOpenUrl(KnownApps.THORBRO_RELEASES) }, kind = ButtonKind.Small, fontSize = 14)
    }
}

/** Shown under the version. Kept in one place so About and the ThorBro tab say the same. */
val UPDATE_TEXT: String get() = L10n.s(R.string.upd_body)

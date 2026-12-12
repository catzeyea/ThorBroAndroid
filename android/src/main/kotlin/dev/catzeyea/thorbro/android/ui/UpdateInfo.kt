package dev.catzeyea.thorbro.android.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.apps.KnownApps
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

/**
 * The installed version and how updating works (issue #31). The app never checks for updates itself: ThorBro on the PC compares the installed version with the
 * latest GitHub release and shows a hint. The button only opens the release page in the browser
 * (an ACTION_VIEW link needs no permission). Nothing is downloaded or installed here.
 */
@Composable
fun UpdateInfo(appVersion: String, onOpenUrl: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.du)) {
        Text(L10n.s(R.string.upd_installed, appVersion.ifBlank { L10n.s(R.string.upd_unknown) }), style = ThorType.style(16, FontWeight.SemiBold))
        Text(UPDATE_TEXT, style = ThorType.body())
        ThorButton(L10n.s(R.string.upd_latest), { onOpenUrl(KnownApps.THORBRO_RELEASES) }, kind = ButtonKind.Small, fontSize = 14)
    }
}

/** Shown under the version. Kept in one place so About and the ThorBro tab say the same. */
val UPDATE_TEXT: String get() = L10n.s(R.string.upd_body)

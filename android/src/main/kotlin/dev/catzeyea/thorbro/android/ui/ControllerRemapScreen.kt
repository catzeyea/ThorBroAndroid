package dev.catzeyea.thorbro.android.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.remap.ControllerRemapService
import dev.catzeyea.thorbro.android.remap.RemapAction
import dev.catzeyea.thorbro.android.remap.RemapBinding
import dev.catzeyea.thorbro.android.remap.RemapLearn
import dev.catzeyea.thorbro.android.remap.RemapRules
import dev.catzeyea.thorbro.android.remap.RemapSource
import dev.catzeyea.thorbro.android.remap.RemapStore
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ListRow
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.entrance
import dev.catzeyea.thorbro.android.ui.components.panel
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.theme.Corners
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

/** The label of an action in the chooser and in the list. */
private fun RemapAction.label(): String = L10n.s(
    when (this) {
        RemapAction.Nothing -> R.string.remap_a_nothing
        RemapAction.Back -> R.string.remap_a_back
        RemapAction.Home -> R.string.remap_a_home
        RemapAction.Recents -> R.string.remap_a_recents
        RemapAction.Notifications -> R.string.remap_a_notifications
        RemapAction.QuickSettings -> R.string.remap_a_quick_settings
        RemapAction.Screenshot -> R.string.remap_a_screenshot
        RemapAction.PowerMenu -> R.string.remap_a_power_menu
        RemapAction.LockScreen -> R.string.remap_a_lock_screen
    },
)

/**
 * "Controller buttons" (menu). Left: whether the remap service is on, and which controller the
 * mappings are for (every connected controller, or one). Right: the mappings, "Add mapping" (press the
 * button, then choose what it does) and, per mapping, a change / remove list. Everything is saved at once.
 */
@Composable
fun ControllerRemapScreen(entry: FocusRequester) {
    OnControllerKeys { false }
    val context = LocalContext.current
    val store = remember { RemapStore.get(context) }
    var serviceOn by remember { mutableStateOf(ControllerRemapService.isEnabled(context)) }
    var controllers by remember { mutableStateOf(RemapLearn.connected()) }
    // "" = every controller; otherwise a descriptor.
    var scope by remember { mutableStateOf(RemapBinding.ALL) }
    // The pressed button that still needs an action (or a mapping being changed), and the device it belongs to.
    var pending by remember { mutableStateOf<Pair<String, RemapSource>?>(null) }
    var bindings by remember { mutableStateOf(store.bindings) }

    fun refresh() {
        serviceOn = ControllerRemapService.isEnabled(context)
        controllers = RemapLearn.connected()
    }
    fun save(change: (List<RemapBinding>) -> List<RemapBinding>) {
        store.update(change)
        bindings = store.bindings
    }

    // A press captured by "Add mapping" belongs to the controller chosen on the left (or to every controller).
    val learned = RemapLearn.captured
    LaunchedEffect(learned) {
        val taken = RemapLearn.take() ?: return@LaunchedEffect
        pending = scope to taken.second
    }
    // Leaving the screen ends "press a button".
    DisposableEffect(Unit) { onDispose { RemapLearn.cancel() } }

    Row(Modifier.fillMaxSize().padding(bottom = 6.du), horizontalArrangement = Arrangement.spacedBy(24.du)) {
        Panel(L10n.s(R.string.remap_title), ThorShapes.SetupCards[0], Modifier.weight(1f).entrance(0)) {
            Text(L10n.s(R.string.remap_body), style = ThorType.body())
            Text(
                L10n.s(if (serviceOn) R.string.remap_service_on else R.string.remap_service_off),
                style = ThorType.style(17, FontWeight.Bold),
            )
            if (!serviceOn) Text(L10n.s(R.string.remap_service_how), style = ThorType.small())
            ThorButton(
                L10n.s(R.string.remap_open_settings),
                { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                Modifier.focusRequester(entry),
                kind = ButtonKind.Small,
                fontSize = 15,
            )
            ThorButton(L10n.s(R.string.remap_refresh), ::refresh, kind = ButtonKind.Small, fontSize = 15)
            Text(L10n.s(R.string.remap_for), style = ThorType.label())
            ListRow(
                L10n.s(R.string.remap_all_controllers),
                onActivate = { scope = RemapBinding.ALL; pending = null },
                selected = scope == RemapBinding.ALL,
                titleSize = 17,
            )
            controllers.forEach { controller ->
                ListRow(
                    controller.name,
                    onActivate = { scope = controller.descriptor; pending = null },
                    selected = scope == controller.descriptor,
                    titleSize = 17,
                )
            }
            if (controllers.isEmpty()) Text(L10n.s(R.string.remap_none_connected), style = ThorType.small())
            Text(L10n.s(R.string.remap_limits), style = ThorType.small())
        }
        Panel(L10n.s(R.string.remap_mappings), ThorShapes.SetupCards[1], Modifier.weight(1f).entrance(1)) {
            val choosing = pending
            if (RemapLearn.waiting) {
                Text(L10n.s(R.string.remap_press_now), style = ThorType.style(20, FontWeight.Bold))
                ThorButton(L10n.s(R.string.hint_cancel), { RemapLearn.cancel() }, kind = ButtonKind.Small, fontSize = 15)
            } else if (choosing != null) {
                Text(L10n.s(R.string.remap_choose_for, choosing.second.label()), style = ThorType.style(20, FontWeight.Bold))
                RemapAction.entries.forEach { action ->
                    ListRow(
                        action.label(),
                        onActivate = {
                            save { RemapRules.with(it, RemapBinding(choosing.first, choosing.second, action)) }
                            pending = null
                        },
                        titleSize = 17,
                    )
                }
                ThorButton(L10n.s(R.string.hint_cancel), { pending = null }, kind = ButtonKind.Small, fontSize = 15)
            } else {
                ThorButton(L10n.s(R.string.remap_add), { RemapLearn.start() }, kind = ButtonKind.Small, fontSize = 15)
                val shown = bindings.filter { it.device == scope }
                if (shown.isEmpty()) Text(L10n.s(R.string.remap_empty), style = ThorType.small())
                shown.forEach { binding ->
                    ListRow(
                        binding.source.label(),
                        onActivate = { pending = binding.device to binding.source },
                        subtitle = binding.action.label(),
                        trailing = L10n.s(R.string.remap_change),
                        titleSize = 17,
                    )
                    ThorButton(
                        L10n.s(R.string.remap_remove, binding.source.label()),
                        { save { RemapRules.without(it, binding.device, binding.source) } },
                        kind = ButtonKind.Small,
                        fontSize = 14,
                    )
                }
            }
        }
    }
}

@Composable
private fun Panel(title: String, corners: Corners, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxHeight()
            .panel(corners, shadow = ThorShapes.PcCardShadow)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.du, vertical = 20.du),
        verticalArrangement = Arrangement.spacedBy(10.du),
    ) {
        Text(title, style = ThorType.style(22, FontWeight.Bold, lineHeight = 1.2f))
        content()
    }
}

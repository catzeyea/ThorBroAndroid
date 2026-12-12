package dev.catzeyea.thorbro.android.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.ui.components.KeyChip
import dev.catzeyea.thorbro.android.ui.components.TabPlate
import dev.catzeyea.thorbro.android.ui.components.controllerClickable
import dev.catzeyea.thorbro.android.ui.components.focusRing
import dev.catzeyea.thorbro.android.ui.components.hardShadow
import dev.catzeyea.thorbro.android.ui.components.tabPlate
import dev.catzeyea.thorbro.android.ui.navigation.AppTab
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du

@Composable
internal fun Header(
    selectedTab: AppTab,
    tabs: List<AppTab>,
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
        // The ThorBro tab is the logo at the far left; when the tab is hidden it is a plain logo.
        LogoTab(
            selected = selectedTab == AppTab.ThorBro,
            isTab = AppTab.ThorBro in tabs,
            enabled = tabsEnabled,
            onActivate = { onActivateTab(AppTab.ThorBro) },
            contentEntry = contentEntry,
        )
        // With motion on, the orange plate of the active tab is drawn by the row and slides from tab
        // to tab; with motion off, the active tab draws its own plate as before.
        val plate = remember { TabPlate() }
        Row(
            Modifier.then(if (motion) Modifier.tabPlate(plate, selectedTab) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.du),
        ) {
            // L1/R1 do nothing on the first/last tab (the logo counts as the first), so the chip fades there (issue #109).
            Box(Modifier.alpha(if (selectedTab == tabs.firstOrNull()) 0.35f else 1f)) {
                KeyChip("L1", ThorShapes.ChipLeft, ThorColors.InkSoft, ThorColors.Mute, FontWeight.SemiBold)
            }
            tabs.filter { it != AppTab.ThorBro }.forEach { tab ->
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
            Box(Modifier.alpha(if (selectedTab == tabs.lastOrNull()) 0.35f else 1f)) {
                KeyChip("R1", ThorShapes.ChipRight, ThorColors.InkSoft, ThorColors.Mute, FontWeight.SemiBold)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.du)) {
            StatusPill(pcConnected)
            Image(
                painterResource(if (pcConnected == false) R.drawable.thorbro_mood_wait_off else R.drawable.thorbro_mood_done),
                contentDescription = if (pcConnected == false) L10n.s(R.string.hdr_asleep) else L10n.s(R.string.hdr_awake),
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
        false -> L10n.s(R.string.hdr_no_pc) to ThorColors.Mute
        null -> L10n.s(R.string.hdr_pc_unknown) to ThorColors.Mute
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

/** The ThorBro tab drawn as the logo: the three bros and the wordmark, with the orange plate when selected. */
@Composable
private fun LogoTab(
    selected: Boolean,
    isTab: Boolean,
    enabled: Boolean,
    onActivate: () -> Unit,
    contentEntry: FocusRequester,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = (if (selected) ThorShapes.TabActive else ThorShapes.TabIdle).shape()
    val base = Modifier
        .then(if (selected) Modifier.rotate(ThorShapes.ACTIVE_TAB_ROTATION) else Modifier)
        .then(
            if (isTab) {
                Modifier
                    .focusRing(shape)
                    .then(if (selected) Modifier.hardShadow(ThorShapes.ActiveTabShadow, shape) else Modifier)
                    .background(if (selected) ThorColors.Orange else Color.Transparent, shape)
                    .border(ThorDimens.Outline, if (selected) ThorColors.Ink else Color.Transparent, shape)
                    .focusProperties {
                        down = contentEntry
                        canFocus = enabled
                    }
                    .controllerClickable(interaction, onActivate)
            } else {
                Modifier
            },
        )
        .heightIn(min = ThorDimens.MinTarget)
        .padding(horizontal = 10.du, vertical = 4.du)
    Row(base, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.du)) {
        Box(Modifier.width(66.du)) {
            listOf(R.drawable.thorbro_bro_sage, R.drawable.thorbro_bro_orange, R.drawable.thorbro_bro_coral).forEachIndexed { i, id ->
                Image(painterResource(id), contentDescription = null, modifier = Modifier.offset(x = (i * 18).du).size(30.du))
            }
        }
        Text(
            "ThorBro",
            style = ThorType.brand().let { if (selected) it.copy(color = ThorColors.OnAccent) else it },
            maxLines = 1,
            softWrap = false,
        )
    }
}

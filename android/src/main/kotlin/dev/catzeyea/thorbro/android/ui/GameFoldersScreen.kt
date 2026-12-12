package dev.catzeyea.thorbro.android.ui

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.files.EsdeInfo
import dev.catzeyea.thorbro.android.files.KnownSystems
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

/**
 * "Game folders" (menu, issue #34). Left: ES-DE info files for the folders of the games folder, as a
 * preview with one button. Right: create system folders (ticked consoles) in the games folder, or in
 * `<storage>/ROMs` when there is none yet. Nothing is written before a button is pressed; existing
 * info files and folders are kept.
 */
@Composable
fun GameFoldersScreen(controller: GameFoldersController, entry: FocusRequester) {
    OnControllerKeys { false }
    LaunchedEffect(Unit) { controller.refresh() }
    Row(Modifier.fillMaxSize().padding(bottom = 6.du), horizontalArrangement = Arrangement.spacedBy(24.du)) {
        Panel(L10n.s(R.string.gf_esde_info), ThorShapes.SetupCards[0], Modifier.weight(1f).entrance(0)) {
            EsdeInfoPart(controller, entry)
        }
        Panel(L10n.s(R.string.gf_create_title), ThorShapes.SetupCards[1], Modifier.weight(1f).entrance(1)) {
            CreatePart(controller, if (controller.library == null) entry else null)
        }
    }
}

@Composable
private fun EsdeInfoPart(controller: GameFoldersController, entry: FocusRequester) {
    val library = controller.library
    if (library == null) {
        Text(L10n.s(R.string.gf_no_games_folder), style = ThorType.body())
        return
    }
    Text(
        L10n.s(R.string.gf_info_body),
        style = ThorType.body(),
    )
    Text(library.path.path, style = ThorType.small())
    val count = controller.toWrite
    ThorButton(
        if (count == 0) L10n.s(R.string.gf_nothing_write) else L10n.p(R.plurals.gf_write_n, count, count),
        controller::writeInfo,
        Modifier.focusRequester(entry),
        kind = ButtonKind.Small,
        fontSize = 15,
        enabled = count > 0 && !controller.busy,
    )
    controller.plan.forEach { item ->
        val (subtitle, trailing) = when (item.action) {
            EsdeInfo.Action.Create -> (item.system?.full ?: "") to L10n.s(R.string.gf_new)
            EsdeInfo.Action.Exists -> (item.system?.full ?: "") to L10n.s(R.string.gf_has_one)
            EsdeInfo.Action.Unknown -> L10n.s(R.string.gf_unknown) to "–"
        }
        ListRow(item.folder.name, onActivate = {}, subtitle = subtitle, trailing = trailing, titleSize = 17)
    }
}

@Composable
private fun CreatePart(controller: GameFoldersController, entry: FocusRequester?) {
    val library = controller.library
    if (library != null) {
        Text(L10n.s(R.string.gf_new_folders_go), style = ThorType.body())
    } else {
        Text(L10n.s(R.string.gf_pick_where), style = ThorType.body())
        controller.storages.forEachIndexed { index, storage ->
            ListRow(
                "${storage.label}/ROMs",
                onActivate = { controller.storageIndex = index },
                modifier = if (index == 0 && entry != null) Modifier.focusRequester(entry) else Modifier,
                selected = index == controller.storageIndex,
                titleSize = 17,
            )
        }
    }
    val missing = controller.toCreate
    ThorButton(
        if (missing.isEmpty()) L10n.s(R.string.gf_nothing_create) else L10n.p(R.plurals.gf_create_n, missing.size, missing.size),
        controller::createFolders,
        kind = ButtonKind.Small,
        fontSize = 15,
        enabled = missing.isNotEmpty() && !controller.busy && controller.romsDir != null,
    )
    Text(L10n.s(R.string.gf_ticks), style = ThorType.small())
    EsdeInfo.COMMON_SYSTEMS.forEach { id ->
        val exists = controller.exists(id)
        ListRow(
            KnownSystems.byId(id)?.full ?: id,
            onActivate = { if (!exists) controller.toggle(id) },
            subtitle = id,
            trailing = when {
                exists -> L10n.s(R.string.gf_exists)
                id in controller.chosen -> "✓"
                else -> ""
            },
            selected = !exists && id in controller.chosen,
            titleSize = 17,
        )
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

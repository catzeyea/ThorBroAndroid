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
        Panel("ES-DE info", ThorShapes.SetupCards[0], Modifier.weight(1f).entrance(0)) {
            EsdeInfoPart(controller, entry)
        }
        Panel("Create game folders", ThorShapes.SetupCards[1], Modifier.weight(1f).entrance(1)) {
            CreatePart(controller, if (controller.library == null) entry else null)
        }
    }
}

@Composable
private fun EsdeInfoPart(controller: GameFoldersController, entry: FocusRequester) {
    val library = controller.library
    if (library == null) {
        Text("No games folder yet. Create one on the right.", style = ThorType.body())
        return
    }
    Text(
        "ES-DE writes a systeminfo.txt into each console folder. Folders made by hand have none. ThorBro can add " +
            "them for the consoles it knows; other folders and your games stay as they are.",
        style = ThorType.body(),
    )
    Text(library.path.path, style = ThorType.small())
    val count = controller.toWrite
    ThorButton(
        if (count == 0) "Nothing to write" else "Write $count info file${if (count == 1) "" else "s"}",
        controller::writeInfo,
        Modifier.focusRequester(entry),
        kind = ButtonKind.Small,
        fontSize = 15,
        enabled = count > 0 && !controller.busy,
    )
    controller.plan.forEach { item ->
        val (subtitle, trailing) = when (item.action) {
            EsdeInfo.Action.Create -> (item.system?.full ?: "") to "new"
            EsdeInfo.Action.Exists -> (item.system?.full ?: "") to "has one"
            EsdeInfo.Action.Unknown -> "unknown console, left alone" to "–"
        }
        ListRow(item.folder.name, onActivate = {}, subtitle = subtitle, trailing = trailing, titleSize = 17)
    }
}

@Composable
private fun CreatePart(controller: GameFoldersController, entry: FocusRequester?) {
    val library = controller.library
    if (library != null) {
        Text("New console folders go into your games folder, each with its systeminfo.txt.", style = ThorType.body())
    } else {
        Text("No games folder yet. Pick where the ROMs folder goes; Scan then sorts into it.", style = ThorType.body())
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
        if (missing.isEmpty()) "Nothing to create" else "Create ${missing.size} folder${if (missing.size == 1) "" else "s"}",
        controller::createFolders,
        kind = ButtonKind.Small,
        fontSize = 15,
        enabled = missing.isNotEmpty() && !controller.busy && controller.romsDir != null,
    )
    Text("A ticks or unticks a console.", style = ThorType.small())
    EsdeInfo.COMMON_SYSTEMS.forEach { id ->
        val exists = controller.exists(id)
        ListRow(
            KnownSystems.byId(id)?.full ?: id,
            onActivate = { if (!exists) controller.toggle(id) },
            subtitle = id,
            trailing = when {
                exists -> "exists"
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

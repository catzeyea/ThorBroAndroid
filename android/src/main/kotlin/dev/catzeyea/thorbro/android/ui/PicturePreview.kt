package dev.catzeyea.thorbro.android.ui

import android.graphics.ImageDecoder
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.art.Thumbs
import dev.catzeyea.thorbro.android.files.FileEntry
import dev.catzeyea.thorbro.android.ui.navigation.ControllerButton
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Which picture comes next in a folder: plain logic for the preview (unit-tested). */
object PictureStrip {
    /** The pictures of a folder listing, in list order (folders and other files are skipped). */
    fun pictures(entries: List<FileEntry>): List<File> = entries.filter { !it.isDir && Thumbs.canThumb(it.name) }.map { it.file }

    /** The index after stepping [delta] from [index]; it stops at both ends (no wrap-around). */
    fun step(count: Int, index: Int, delta: Int): Int = if (count <= 0) 0 else (index + delta).coerceIn(0, count - 1)

    /** "1.5 MB", "320 KB", "12 B". */
    fun sizeText(bytes: Long): String = when {
        bytes >= 1L shl 20 -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1L shl 10 -> String.format(Locale.ROOT, "%d KB", bytes shr 10)
        else -> "$bytes B"
    }

    /** The picture to start on: the index of [path] in [pictures], or 0. */
    fun startIndex(pictures: List<File>, path: String): Int = pictures.indexOfFirst { it.path == path }.coerceAtLeast(0)
}

/** Longest side of a decoded preview in px; the Thor screens are smaller than this. */
private const val PREVIEW_PX = 1920

/**
 * Full-screen preview of a picture (Files, issue #90). Left / Right step to the previous / next
 * picture of the folder, A shows or hides the name and size, X opens the file in another app, B closes.
 * The picture is decoded off the main thread, scaled down to at most [PREVIEW_PX].
 */
@Composable
fun PicturePreviewScreen(path: String, files: FilesController, entry: FocusRequester, actions: AppActions) {
    val pictures = remember(path) { PictureStrip.pictures(files.shown).ifEmpty { listOf(File(path)) } }
    var index by remember(path) { mutableIntStateOf(PictureStrip.startIndex(pictures, path)) }
    var details by remember(path) { mutableStateOf(false) }
    val file = pictures[index.coerceIn(0, pictures.lastIndex)]
    OnControllerKeys { button ->
        if (button == ControllerButton.X) {
            actions.onOpenFile(file)
            true
        } else {
            false
        }
    }
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, file) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    val scale = PREVIEW_PX.toFloat() / maxOf(info.size.width, info.size.height)
                    if (scale < 1f) decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1), (info.size.height * scale).toInt().coerceAtLeast(1))
                }.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(ThorColors.Shadow)
            .focusRequester(entry)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionLeft -> index = PictureStrip.step(pictures.size, index, -1)
                    Key.DirectionRight -> index = PictureStrip.step(pictures.size, index, 1)
                    Key.ButtonA, Key.Enter, Key.NumPadEnter, Key.DirectionCenter -> details = !details
                    else -> return@onPreviewKeyEvent false
                }
                true
            }
            .focusable(),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Image(image, contentDescription = file.name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        } else {
            Text(L10n.s(R.string.pic_loading), style = ThorType.body())
        }
        if (details) {
            Column(
                Modifier.align(Alignment.BottomStart).background(ThorColors.Panel).padding(horizontal = 16.du, vertical = 10.du),
            ) {
                Text(file.name, style = ThorType.style(18, color = ThorColors.Ink))
                Text(
                    "${PictureStrip.sizeText(file.length())} · ${index + 1} / ${pictures.size}",
                    style = ThorType.style(14, color = ThorColors.Body),
                )
            }
        }
    }
}

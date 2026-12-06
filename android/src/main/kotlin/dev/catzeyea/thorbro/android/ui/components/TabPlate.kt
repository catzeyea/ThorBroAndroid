package dev.catzeyea.thorbro.android.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorDimens
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.ThorShapes
import dev.catzeyea.thorbro.android.ui.theme.du
import kotlinx.coroutines.launch

/**
 * The orange plate behind the active tab, drawn by the tab row so it can slide from tab to tab
 * (L1/R1). Each tab reports where it sits in the row ([bounds]); the plate moves to the active one.
 */
@Stable
class TabPlate {
    /** Bounds of each tab in the row's coordinates, by tab. */
    val bounds = mutableStateMapOf<Any, Rect>()
    internal val left = Animatable(0f)
    internal val width = Animatable(0f)
    internal var placed = false
}

/**
 * Draws [plate] behind the row's content at the tab [selected]: the active tab's look (orange fill,
 * cream outline, hard orange shadow, tilted by [ThorShapes.ACTIVE_TAB_ROTATION]). The first time it
 * appears where it belongs; after that it slides there. Only the drawing changes, nothing is measured.
 */
@Composable
fun Modifier.tabPlate(plate: TabPlate, selected: Any): Modifier {
    val target = plate.bounds[selected]
    LaunchedEffect(selected, target) {
        val to = target ?: return@LaunchedEffect
        if (!plate.placed) {
            plate.left.snapTo(to.left)
            plate.width.snapTo(to.width)
            plate.placed = true
            return@LaunchedEffect
        }
        val spec = tween<Float>(ThorMotion.TAB_PLATE_MILLIS, easing = ThorMotion.PlateEasing)
        launch { plate.left.animateTo(to.left, spec) }
        plate.width.animateTo(to.width, spec)
    }
    val shape = ThorShapes.TabActive.shape()
    val shadow = ThorShapes.ActiveTabShadow
    val shadowOffset = with(LocalDensity.current) { Offset(shadow.x.du.toPx(), shadow.y.du.toPx()) }
    return drawBehind {
        // Read the animated values first: reading them is what redraws the plate while it slides.
        val left = plate.left.value
        val width = plate.width.value
        val box = plate.bounds[selected] ?: return@drawBehind
        if (width <= 0f) return@drawBehind
        val size = Size(width, box.height)
        val outline = shape.createOutline(size, layoutDirection, this)
        val topLeft = Offset(left, box.top)
        rotate(ThorShapes.ACTIVE_TAB_ROTATION, pivot = topLeft + Offset(size.width / 2, size.height / 2)) {
            translate(topLeft.x + shadowOffset.x, topLeft.y + shadowOffset.y) { drawOutline(outline, shadow.color) }
            translate(topLeft.x, topLeft.y) {
                drawOutline(outline, ThorColors.Orange)
                // Stroke centered on the outline, like Modifier.border's look closely enough at 2 dp.
                drawOutline(outline, ThorColors.Ink, style = Stroke(ThorDimens.Outline.toPx()))
            }
        }
    }
}

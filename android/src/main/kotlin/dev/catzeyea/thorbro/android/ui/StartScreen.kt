package dev.catzeyea.thorbro.android.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.catzeyea.thorbro.android.L10n
import dev.catzeyea.thorbro.android.R
import dev.catzeyea.thorbro.android.health.Gauge
import dev.catzeyea.thorbro.android.health.HealthReading
import dev.catzeyea.thorbro.android.health.MoodKey
import dev.catzeyea.thorbro.android.health.MoodLimits
import dev.catzeyea.thorbro.android.health.Moods
import dev.catzeyea.thorbro.android.ui.components.ButtonKind
import dev.catzeyea.thorbro.android.ui.components.ThorButton
import dev.catzeyea.thorbro.android.ui.components.entrance
import dev.catzeyea.thorbro.android.ui.navigation.OnControllerKeys
import dev.catzeyea.thorbro.android.ui.navigation.focusEntry
import dev.catzeyea.thorbro.android.ui.theme.LocalMotion
import dev.catzeyea.thorbro.android.ui.theme.ThorColors
import dev.catzeyea.thorbro.android.ui.theme.ThorMotion
import dev.catzeyea.thorbro.android.ui.theme.ThorType
import dev.catzeyea.thorbro.android.ui.theme.du
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Start tab: ThorBro's mood and the device health, like the PC Start page. The only focusable
 * element is "Clean up" ([entry]), shown while a storage is full.
 */
@Composable
fun StartScreen(state: AppUiState, health: HealthController, settings: AppSettings, entry: FocusRequester, onCleanUp: (sdCard: Boolean) -> Unit) {
    OnControllerKeys { false }
    // Stops while the activity is not visible (a game in front), starts again when it is.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(health, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { health.pollWhileVisible() }
    }
    val reading = health.reading ?: return
    val cpuPct = health.cpuPct
    val mood = Moods.moodFor(state.pcConnected, reading, cpuPct)

    Column(Modifier.fillMaxSize().padding(top = 4.du), verticalArrangement = Arrangement.spacedBy(44.du)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(32.du)) {
            Image(painterResource(moodImage(mood.key)), contentDescription = null, modifier = Modifier.size(170.du).breathe())
            Column(verticalArrangement = Arrangement.spacedBy(6.du)) {
                Text(mood.head, style = ThorType.style(46, FontWeight.Bold))
                Text(mood.line, style = ThorType.style(17, color = ThorColors.Body))
                if (mood.key == MoodKey.Stuffed) {
                    ThorButton(
                        L10n.s(R.string.start_clean_up),
                        { onCleanUp(mood.full == Gauge.Sd) },
                        Modifier.padding(top = 8.du).focusEntry(entry),
                        kind = ButtonKind.Main,
                        fontSize = 18,
                        minHeight = 48.dp,
                    )
                }
            }
        }
        val columns = Moods.columns(reading, cpuPct).filter { it.name !in settings.hiddenStartCards }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.du)) {
            columns.forEachIndexed { index, gauge ->
                Box(
                    Modifier
                        .weight(1f)
                        .entrance(index)
                        .then(if (index > 0) Modifier.dashedLeftLine() else Modifier)
                        .padding(start = if (index > 0) 24.du else 0.du),
                ) { GaugeFor(gauge, reading, cpuPct, health.cpuHistory) }
            }
        }
    }
}

private fun moodImage(key: MoodKey) = when (key) {
    MoodKey.Asleep -> R.drawable.thorbro_mood_wait_off
    MoodKey.Busy -> R.drawable.thorbro_mood_busy
    MoodKey.Tired -> R.drawable.thorbro_mood_tired
    MoodKey.Stuffed -> R.drawable.thorbro_mood_stuffed
    MoodKey.Fit -> R.drawable.thorbro_mood_done
}

private fun Modifier.dashedLeftLine() = drawBehind {
    drawLine(
        ThorColors.InkHairline,
        Offset(0f, 0f),
        Offset(0f, size.height),
        strokeWidth = 2f,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
    )
}

/** Gigabytes as Android's storage screen counts them (1 GB = 10^9 bytes), one decimal below 10 GB. */
fun formatGB(bytes: Long): String {
    val tenths = (bytes / 1e8).roundToInt() / 10.0
    return if (tenths >= 10) "${tenths.roundToInt()}" else String.format(Locale.ROOT, "%.1f", tenths)
}

@Composable
private fun GaugeFor(gauge: Gauge, reading: HealthReading, cpuPct: Int?, history: List<Int>) {
    when (gauge) {
        Gauge.Battery -> {
            val battery = reading.battery ?: return
            GaugeColumn(L10n.s(R.string.start_battery), "${battery.percent}", if (battery.charging) L10n.s(R.string.start_unit_charging) else " %", "") {
                BatteryDrawing(battery.percent, battery.charging)
            }
        }
        Gauge.Internal, Gauge.Sd -> {
            val space = (if (gauge == Gauge.Sd) reading.sd else reading.internal) ?: return
            GaugeColumn(
                if (gauge == Gauge.Sd) L10n.s(R.string.start_sd_card) else L10n.s(R.string.start_internal),
                L10n.s(R.string.start_gb, formatGB(space.free)),
                L10n.s(R.string.start_free),
                L10n.s(R.string.start_block, formatGB(space.total / 50)),
            ) { BlocksDrawing(space.total, space.free) }
        }
        Gauge.Cpu -> {
            val pct = cpuPct ?: return
            val ram = reading.ram
            val sub = when {
                reading.sd != null && ram != null -> L10n.s(R.string.start_ram_pct, ram.percent)
                pct >= MoodLimits.CPU_BUSY_PCT -> L10n.s(R.string.start_cpu_busy)
                pct >= MoodLimits.CPU_SOME_PCT -> L10n.s(R.string.start_cpu_some)
                else -> L10n.s(R.string.start_cpu_idle)
            }
            GaugeColumn(L10n.s(R.string.start_cpu), "$pct", " %", sub) { CpuDrawing(history, pct) }
        }
        Gauge.Ram -> {
            val ram = reading.ram ?: return
            GaugeColumn(L10n.s(R.string.start_ram), "${ram.percent}", " %", L10n.s(R.string.start_ram_used, formatGB(ram.used), formatGB(ram.total))) { RamDrawing(ram.percent) }
        }
        Gauge.Temp -> {
            val c = reading.cpuTempC ?: return
            val sub = when {
                c >= MoodLimits.TEMP_HOT_C -> L10n.s(R.string.start_temp_hot)
                c >= MoodLimits.TEMP_WARM_C -> L10n.s(R.string.start_temp_warm)
                else -> L10n.s(R.string.start_temp_cool)
            }
            GaugeColumn(L10n.s(R.string.start_temperature), "${c.roundToInt()}", " °C", sub) { TempDrawing(c) }
        }
    }
}

/** ThorBro breathes quietly (animations on): grows a little from its feet and back, slowly. */
@Composable
private fun Modifier.breathe(): Modifier {
    if (!LocalMotion.current) return this
    val breath by rememberInfiniteTransition(label = "breath").animateFloat(
        initialValue = 1f,
        targetValue = ThorMotion.BREATH_SCALE,
        animationSpec = infiniteRepeatable(tween(ThorMotion.BREATH_MILLIS), RepeatMode.Reverse),
        label = "breathScale",
    )
    // Read in the graphics layer only: the breath redraws ThorBro, it doesn't recompose the screen.
    return graphicsLayer {
        transformOrigin = TransformOrigin(0.5f, 1f)
        scaleX = breath
        scaleY = breath
    }
}

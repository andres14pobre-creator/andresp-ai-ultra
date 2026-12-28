package com.andresp.aiultra.ui.touch

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.andresp.aiultra.domain.AimAttempt
import com.andresp.aiultra.domain.Format
import com.andresp.aiultra.domain.TouchMath
import com.andresp.aiultra.ui.components.MetricTile
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.random.Random

const val HIT_RADIUS_DP = 16f

/**
 * Zona de puntería: arrastra para llevar la mira al objetivo y suelta.
 * Los valores X e Y multiplican el movimiento del dedo solo dentro de este recuadro.
 */
@Composable
fun AimZone(x: Int, y: Int, onAttempt: (AimAttempt) -> Unit) {
    val f = fx
    val density = LocalDensity.current.density
    val gainX by rememberUpdatedState(TouchMath.gain(x))
    val gainY by rememberUpdatedState(TouchMath.gain(y))
    val report by rememberUpdatedState(onAttempt)

    BoxWithConstraints(
        Modifier.fillMaxWidth().height(300.dp).clip(Cuts.Panel).background(Palette.Void).border(1.dp, f.accent, Cuts.Panel),
    ) {
        val limitX = maxWidth.value / 2 - 28f
        val limitY = maxHeight.value / 2 - 28f
        fun nextTarget(): Offset {
            while (true) {
                val p = Offset((Random.nextFloat() * 2 - 1) * limitX, (Random.nextFloat() * 2 - 1) * limitY)
                if (hypot(p.x, p.y) > 55f) return p
            }
        }
        var target by remember(limitX, limitY) { mutableStateOf(nextTarget()) }
        // Posición de la mira en dp respecto al centro.
        var aim by remember { mutableStateOf(Offset.Zero) }

        Canvas(
            Modifier.fillMaxSize().pointerInput(limitX, limitY) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    aim = Offset.Zero
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val d = change.positionChange()
                        if (d != Offset.Zero) {
                            moved = true
                            aim += Offset(d.x / density * gainX, d.y / density * gainY)
                        }
                        change.consume()
                        if (!change.pressed) {
                            if (moved) {
                                report(AimAttempt(target.x, target.y, aim.x, aim.y, change.uptimeMillis - down.uptimeMillis))
                                target = nextTarget()
                            }
                            break
                        }
                    }
                    aim = Offset.Zero
                }
            },
        ) {
            val c = Offset(size.width / 2, size.height / 2)
            val line = Palette.Metal.copy(alpha = 0.5f)
            drawLine(line, Offset(c.x, 0f), Offset(c.x, size.height), 1.dp.toPx())
            drawLine(line, Offset(0f, c.y), Offset(size.width, c.y), 1.dp.toPx())
            val t = c + target * density
            drawCircle(f.accent.copy(alpha = 0.25f), HIT_RADIUS_DP.dp.toPx(), t)
            drawCircle(f.accent, HIT_RADIUS_DP.dp.toPx(), t, style = Stroke(2.dp.toPx()))
            drawCircle(f.accent, 3.dp.toPx(), t)
            val a = c + aim * density
            val gap = 5.dp.toPx()
            val arm = 14.dp.toPx()
            val w = 2.dp.toPx()
            drawLine(Palette.White, a + Offset(gap, 0f), a + Offset(arm, 0f), w)
            drawLine(Palette.White, a - Offset(gap, 0f), a - Offset(arm, 0f), w)
            drawLine(Palette.White, a + Offset(0f, gap), a + Offset(0f, arm), w)
            drawLine(Palette.White, a - Offset(0f, gap), a - Offset(0f, arm), w)
        }
    }
}

/** Frecuencia de muestreo, recorrido y multitoque medidos con los eventos reales de la pantalla. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TouchDiagnostics() {
    val f = fx
    val times = remember { ArrayDeque<Long>() }
    val trail = remember { mutableStateListOf<Offset>() }
    val fingers = remember { mutableStateMapOf<Long, Offset>() }
    var rate by remember { mutableStateOf<Float?>(null) }
    var maxFingers by remember { mutableIntStateOf(0) }
    var travelX by remember { mutableFloatStateOf(0f) }
    var travelY by remember { mutableFloatStateOf(0f) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(260.dp).clip(Cuts.Panel).background(Palette.Void).border(1.dp, Palette.Metal, Cuts.Panel)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val first = awaitFirstDown()
                        first.consume()
                        times.clear()
                        trail.clear()
                        travelX = 0f
                        travelY = 0f
                        fingers[first.id.value] = first.position
                        maxFingers = maxOf(maxFingers, 1)
                        while (true) {
                            val event = awaitPointerEvent()
                            event.changes.forEach { ch ->
                                if (ch.pressed) fingers[ch.id.value] = ch.position else fingers.remove(ch.id.value)
                                if (ch.id == first.id && ch.pressed && !ch.changedToDown()) {
                                    val d = ch.positionChange()
                                    if (d != Offset.Zero) {
                                        // historical trae las muestras que Android agrupó en este evento.
                                        ch.historical.forEach { times.addLast(it.uptimeMillis) }
                                        times.addLast(ch.uptimeMillis)
                                        while (times.size > 400) times.removeFirst()
                                        travelX += kotlin.math.abs(d.x)
                                        travelY += kotlin.math.abs(d.y)
                                        trail.add(ch.position)
                                        if (trail.size > 300) trail.removeAt(0)
                                    }
                                }
                                ch.consume()
                            }
                            maxFingers = maxOf(maxFingers, fingers.size)
                            if (event.changes.none { it.pressed }) break
                        }
                        fingers.clear()
                        rate = TouchMath.sampleRate(times.toList()) ?: rate
                    }
                },
        ) {
            for (i in 1 until trail.size) drawLine(f.accent, trail[i - 1], trail[i], 3.dp.toPx())
            fingers.values.forEach {
                drawCircle(f.accent.copy(alpha = 0.3f), 34.dp.toPx(), it)
                drawCircle(Palette.White, 34.dp.toPx(), it, style = Stroke(2.dp.toPx()))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("Muestreo", rate?.let { "${it.toInt()} Hz" } ?: "—", Modifier.weight(1f))
            MetricTile("Dedos a la vez", "$maxFingers", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("Recorrido X", "${Format.one(travelX / 1000)}k px", Modifier.weight(1f))
            MetricTile("Recorrido Y", "${Format.one(travelY / 1000)}k px", Modifier.weight(1f))
        }
        Note("Dibuja círculos rápidos durante un segundo o más. El muestreo es el que Android entrega a esta app y puede ser menor que el del panel.")
    }
}

private enum class Stage { IDLE, WAIT, GO, EARLY, DONE }

@Composable
fun ReactionTest() {
    val f = fx
    var stage by remember { mutableStateOf(Stage.IDLE) }
    var shownAt by remember { mutableStateOf(0L) }
    val results = remember { mutableStateListOf<Long>() }
    LaunchedEffect(stage) {
        if (stage == Stage.WAIT) {
            delay(Random.nextLong(1200, 3800))
            shownAt = SystemClock.uptimeMillis()
            stage = Stage.GO
        }
    }
    val color = if (stage == Stage.GO) f.accent else Palette.Void
    Box(
        Modifier.fillMaxWidth().height(150.dp).clip(Cuts.Panel).background(color).border(1.dp, f.accent, Cuts.Panel)
            .pointerInput(Unit) {
                awaitEachGesture {
                    // Se mide al apoyar el dedo, no al levantarlo.
                    val down = awaitFirstDown()
                    when (stage) {
                        Stage.WAIT -> stage = Stage.EARLY
                        Stage.GO -> {
                            results.add(0, (down.uptimeMillis - shownAt).coerceAtLeast(0))
                            stage = Stage.DONE
                        }
                        else -> stage = Stage.WAIT
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            when (stage) {
                Stage.IDLE -> "Toca para empezar"
                Stage.WAIT -> "Espera al rojo…"
                Stage.GO -> "¡YA!"
                Stage.EARLY -> "Muy pronto. Toca para repetir"
                Stage.DONE -> "${results.first()} ms. Toca para repetir"
            },
            style = MaterialTheme.typography.titleLarge,
            color = Palette.White,
        )
    }
    if (results.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile("Mejor", "${results.min()} ms", Modifier.weight(1f))
            MetricTile("Media", "${results.average().toInt()} ms", Modifier.weight(1f), "${results.size} intentos")
        }
        Note("Incluye tu reacción más el retardo de la pantalla y del panel táctil.")
    }
}

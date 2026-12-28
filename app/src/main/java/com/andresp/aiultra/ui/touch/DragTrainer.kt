package com.andresp.aiultra.ui.touch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.andresp.aiultra.data.DragScore
import com.andresp.aiultra.data.TouchProfile
import com.andresp.aiultra.domain.DragHit
import com.andresp.aiultra.domain.DragTraining
import com.andresp.aiultra.domain.TouchMath
import com.andresp.aiultra.ui.components.DataRow
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.MetricTile
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

@Composable
fun DragTrainer(profile: TouchProfile, scores: List<DragScore>, onRound: (Int, Int) -> Unit) {
    val shots = remember(profile.id, profile.x, profile.y) { mutableStateListOf<Pair<DragHit, Int>>() }
    val done = shots.size >= DragTraining.ROUND
    val total = shots.sumOf { it.second }
    val heads = shots.count { it.first == DragHit.HEAD }

    HudPanel(title = "Arrastre a la cabeza", highlighted = true) {
        if (done) {
            Note("Ronda terminada: $total puntos y $heads a la cabeza.", NoteKind.GOOD)
            NeonButton("Otra ronda", { shots.clear() }, Modifier.fillMaxWidth(), Glyph.Refresh)
        } else {
            Note("La mira empieza en el pecho. Arrastra hacia arriba y suelta en la cabeza. Usa el perfil ${profile.name}.")
            DragZone(profile.x, profile.y) { hit, millis ->
                shots.add(hit to DragTraining.points(hit, millis))
                if (shots.size == DragTraining.ROUND) {
                    onRound(shots.sumOf { it.second }, shots.count { it.first == DragHit.HEAD })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile("Tiro", "${shots.size}/${DragTraining.ROUND}", Modifier.weight(1f))
                MetricTile("Puntos", "$total", Modifier.weight(1f))
                MetricTile("Cabeza", "$heads", Modifier.weight(1f))
            }
            shots.lastOrNull()?.let { (hit, points) ->
                when (hit) {
                    DragHit.HEAD -> Note("¡A la cabeza! +$points", NoteKind.GOOD)
                    DragHit.BODY -> Note("Al cuerpo. +$points")
                    DragHit.MISS -> Note("Fallaste. Suelta más cerca de la cabeza.", NoteKind.WARN)
                }
            }
        }
    }

    HudPanel(title = "Tu progreso") {
        if (scores.isEmpty()) {
            Note("Termina una ronda de ${DragTraining.ROUND} tiros para ver tu progreso.")
        } else {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            DataRow("Récord", "${scores.maxOf { it.points }} de ${DragTraining.ROUND * 100}")
            scores.groupBy { Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate() }
                .toSortedMap(reverseOrder())
                .entries.take(7)
                .forEach { (day, list) ->
                    val label = when (day) {
                        today -> "Hoy"
                        today.minusDays(1) -> "Ayer"
                        else -> "${day.dayOfMonth}/${day.monthValue}"
                    }
                    DataRow(label, "Mejor ${list.maxOf { it.points }}, media ${list.map { it.points }.average().toInt()} (${list.size} rondas)")
                }
        }
        Note("Entrena tu pulso dentro de esta app. No actúa sobre el juego.")
    }
}

@Composable
private fun DragZone(x: Int, y: Int, onShot: (DragHit, Long) -> Unit) {
    val f = fx
    val density = LocalDensity.current.density
    val gainX by rememberUpdatedState(TouchMath.gain(x))
    val gainY by rememberUpdatedState(TouchMath.gain(y))
    val report by rememberUpdatedState(onShot)

    BoxWithConstraints(
        Modifier.fillMaxWidth().height(320.dp).clip(Cuts.Panel).background(Palette.Void).border(1.dp, f.accent, Cuts.Panel),
    ) {
        val limitX = maxWidth.value / 2 - 40f
        // Cabeza en dp respecto al centro. El muñeco cambia de sitio en cada tiro.
        fun place() = Offset((Random.nextFloat() * 2 - 1) * limitX, -110f + Random.nextFloat() * 70f)
        // La mira empieza en el pecho, algo desviada, para obligar a corregir también en X.
        fun start(head: Offset) = head + Offset((Random.nextFloat() * 2 - 1) * 26f, 70f + Random.nextFloat() * 35f)
        var head by remember(limitX) { mutableStateOf(place()) }
        var origin by remember(limitX) { mutableStateOf(start(head)) }
        var aim by remember(limitX) { mutableStateOf(origin) }

        Canvas(
            Modifier.fillMaxSize().pointerInput(limitX) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    aim = origin
                    var moved = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        val d = change.positionChange()
                        if (d != Offset.Zero) {
                            moved = true
                            aim += Offset(d.x / density * gainX, d.y / density * gainY)
                        }
                        change.consume()
                        if (!change.pressed) {
                            if (moved) {
                                val hit = DragTraining.judge(aim.x - head.x, aim.y - head.y)
                                head = place()
                                origin = start(head)
                                report(hit, change.uptimeMillis - down.uptimeMillis)
                            }
                            break
                        }
                    }
                    aim = origin
                }
            },
        ) {
            val c = Offset(size.width / 2, size.height / 2)
            val h = c + head * density
            val r = DragTraining.HEAD_RADIUS.dp.toPx()
            val w = DragTraining.BODY_HALF_WIDTH.dp.toPx()
            val tall = DragTraining.BODY_HEIGHT.dp.toPx()
            // Diana de entrenamiento: placa angular con cabeza circular.
            val body = Path().apply {
                moveTo(h.x - w, h.y + r + 6.dp.toPx())
                lineTo(h.x + w, h.y + r + 6.dp.toPx())
                lineTo(h.x + w * 0.6f, h.y + r + tall)
                lineTo(h.x - w * 0.6f, h.y + r + tall)
                close()
            }
            drawPath(body, Palette.PanelHigh)
            drawPath(body, Palette.MetalLight, style = Stroke(1.5.dp.toPx()))
            drawCircle(f.accent.copy(alpha = 0.3f), r, h)
            drawCircle(f.accent, r, h, style = Stroke(2.dp.toPx()))
            val a = c + aim * density
            val gap = 4.dp.toPx()
            val arm = 13.dp.toPx()
            val line = 2.dp.toPx()
            drawLine(Palette.White, a + Offset(gap, 0f), a + Offset(arm, 0f), line)
            drawLine(Palette.White, a - Offset(gap, 0f), a - Offset(arm, 0f), line)
            drawLine(Palette.White, a + Offset(0f, gap), a + Offset(0f, arm), line)
            drawLine(Palette.White, a - Offset(0f, gap), a - Offset(0f, arm), line)
        }
    }
}

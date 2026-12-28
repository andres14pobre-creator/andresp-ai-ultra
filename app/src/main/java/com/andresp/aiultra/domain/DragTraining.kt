package com.andresp.aiultra.domain

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Valores que el jugador copia A MANO en los ajustes de su juego (escala 0 a 200). */
data class GameValues(val general: Int, val redDot: Int, val scope2: Int, val scope4: Int, val sniper: Int) {
    companion object {
        const val MAX = 200

        /** Punto de partida proporcional a X/Y. No son valores oficiales ni garantizan nada. */
        fun startingFrom(x: Int, y: Int): GameValues {
            val base = TouchMath.toGameScale((x + y) / 2, MAX)
            fun part(f: Float) = (base * f).roundToInt().coerceIn(0, MAX)
            return GameValues(part(1f), part(0.95f), part(0.9f), part(0.85f), part(0.6f))
        }
    }
}

data class WeaponTemplate(val name: String, val x: Int, val y: Int, val hint: String)

enum class DragHit { HEAD, BODY, MISS }

object DragTraining {
    const val ROUND = 10
    const val HEAD_RADIUS = 15f
    const val BODY_HALF_WIDTH = 22f
    const val BODY_HEIGHT = 76f

    val weapons = listOf(
        WeaponTemplate("ESCOPETA", 620, 760, "Arrastre corto y rápido, de cerca."),
        WeaponTemplate("SUBFUSIL", 600, 640, "Seguimiento a corta distancia."),
        WeaponTemplate("FUSIL", 520, 540, "Control a media distancia."),
        WeaponTemplate("FRANCOTIRADOR", 380, 360, "Movimiento lento y preciso."),
    )

    /** [dx] y [dy]: dónde quedó la mira respecto al centro de la cabeza, en dp. dy positivo es hacia abajo. */
    fun judge(dx: Float, dy: Float): DragHit = when {
        hypot(dx, dy) <= HEAD_RADIUS -> DragHit.HEAD
        abs(dx) <= BODY_HALF_WIDTH && dy in 0f..(HEAD_RADIUS + BODY_HEIGHT) -> DragHit.BODY
        else -> DragHit.MISS
    }

    /** Cabeza: 60 a 100 según la velocidad. Cuerpo: 25. Fallo: 0. */
    fun points(hit: DragHit, millis: Long): Int = when (hit) {
        DragHit.HEAD -> 60 + ((900 - millis).coerceIn(0, 600) / 15).toInt()
        DragHit.BODY -> 25
        DragHit.MISS -> 0
    }
}

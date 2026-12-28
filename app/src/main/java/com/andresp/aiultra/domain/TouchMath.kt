package com.andresp.aiultra.domain

import kotlin.math.hypot
import kotlin.math.roundToInt

/** Valores de fábrica de un perfil táctil. Son valores de PRUEBA de esta app. */
data class ProfileDefaults(val id: Long, val name: String, val x: Int, val y: Int, val hint: String)

/** Un arrastre de la prueba de puntería: a dónde había que llegar y a dónde se llegó. */
data class AimAttempt(
    val targetX: Float,
    val targetY: Float,
    val landedX: Float,
    val landedY: Float,
    val millis: Long,
) {
    val error: Float get() = hypot(landedX - targetX, landedY - targetY)
}

data class AimSummary(val hits: Int, val total: Int, val avgError: Float, val avgMillis: Long)

data class Recommendation(val x: Int, val y: Int, val reason: String)

/** Cálculos puros de TOUCH FLOW, sin dependencias de Android. */
object TouchMath {
    const val MIN = 0
    const val MAX = 1000
    const val MIN_ATTEMPTS = 5

    val defaults = listOf(
        ProfileDefaults(1, "NORMAL", 500, 500, "Respuesta 1:1. Úsalo como referencia."),
        ProfileDefaults(2, "HS", 560, 700, "Eje Y más ágil, para practicar el arrastre vertical."),
        ProfileDefaults(3, "ASTRO", 760, 720, "Giros amplios y rápidos."),
        ProfileDefaults(4, "PERSONALIZADO", 500, 500, "Tu ajuste propio."),
        ProfileDefaults(5, "GAMING PRO", 640, 600, "Equilibrio entre giro y control."),
    )

    fun clamp(value: Int): Int = value.coerceIn(MIN, MAX)

    /** 0 → 0.25x, 500 → 1x, 1000 → 1.75x. Solo se aplica en la zona de prueba de esta app. */
    fun gain(value: Int): Float = 0.25f + clamp(value) / 1000f * 1.5f

    fun valueForGain(gain: Float): Int = clamp(((gain - 0.25f) / 1.5f * 1000f).roundToInt())

    /** Proporción directa a la escala que use el juego, para escribirla A MANO en sus ajustes. */
    fun toGameScale(value: Int, gameMax: Int): Int = (clamp(value) / 1000f * gameMax).roundToInt()

    fun summarize(attempts: List<AimAttempt>, hitRadius: Float): AimSummary = AimSummary(
        hits = attempts.count { it.error <= hitRadius },
        total = attempts.size,
        avgError = if (attempts.isEmpty()) 0f else attempts.map { it.error }.average().toFloat(),
        avgMillis = if (attempts.isEmpty()) 0L else attempts.map { it.millis }.average().toLong(),
    )

    /**
     * Compara por eje cuánto se recorrió con cuánto hacía falta. Más de 1 es pasarse del objetivo.
     * Corrige solo la mitad de la diferencia para no saltar de un extremo a otro.
     */
    fun recommend(x: Int, y: Int, attempts: List<AimAttempt>): Recommendation? {
        if (attempts.size < MIN_ATTEMPTS) return null
        val rx = ratio(attempts.map { it.targetX to it.landedX })
        val ry = ratio(attempts.map { it.targetY to it.landedY })
        val nx = correct(x, rx)
        val ny = correct(y, ry)
        return Recommendation(nx, ny, "Eje X: ${describe(rx)}. Eje Y: ${describe(ry)}.")
    }

    private fun ratio(pairs: List<Pair<Float, Float>>): Float {
        val den = pairs.sumOf { (t, _) -> (t * t).toDouble() }
        if (den < 1.0) return 1f
        return (pairs.sumOf { (t, l) -> (t * l).toDouble() } / den).toFloat().coerceIn(0.4f, 2.5f)
    }

    private fun correct(value: Int, ratio: Float): Int {
        val factor = 1f + (1f / ratio - 1f) * 0.5f
        return valueForGain(gain(value) * factor)
    }

    private fun describe(ratio: Float): String {
        val pct = ((ratio - 1f) * 100).roundToInt()
        return when {
            pct > 5 -> "te pasas un $pct %, conviene bajar"
            pct < -5 -> "te quedas corto un ${-pct} %, conviene subir"
            else -> "preciso, no hace falta cambiar"
        }
    }

    /** Muestras por segundo a partir de marcas de tiempo en milisegundos. */
    fun sampleRate(times: List<Long>): Float? {
        if (times.size < 10) return null
        val span = times.last() - times.first()
        return if (span < 200) null else (times.size - 1) * 1000f / span
    }
}

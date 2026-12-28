package com.andresp.aiultra.domain

import kotlin.math.roundToInt

data class DensityReading(val physical: Int, val override: Int?) {
    val current: Int get() = override ?: physical
}

/** Conversión entre los dpi de Android y el "Ancho mínimo" de Opciones de desarrollador. */
object Density {
    const val MIN_WIDTH = 320

    /** Desde 600 Android usa el diseño de tableta, así que no se llega. */
    const val MAX_WIDTH = 580

    /** Interpreta la salida de "wm density". */
    fun parse(output: String): DensityReading? {
        fun find(label: String) = Regex("$label density:\\s*(\\d+)").find(output)?.groupValues?.get(1)?.toIntOrNull()
        val physical = find("Physical") ?: return null
        return DensityReading(physical, find("Override"))
    }

    fun toWidth(dpi: Int, shortSidePx: Int): Int = (shortSidePx * 160f / dpi).roundToInt()

    fun toDpi(width: Int, shortSidePx: Int): Int = (shortSidePx * 160f / width.coerceIn(MIN_WIDTH, MAX_WIDTH)).roundToInt()
}

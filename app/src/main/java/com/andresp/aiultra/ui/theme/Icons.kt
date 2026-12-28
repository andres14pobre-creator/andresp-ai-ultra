package com.andresp.aiultra.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Iconos propios de trazo, dibujados sobre una retícula de 24. */
object Glyph {
    val Ai = icon("M7 7H17V17H7Z M10 3V7 M14 3V7 M10 17V21 M14 17V21 M3 10H7 M3 14H7 M17 10H21 M17 14H21 M10.5 12H13.5")
    val Gaming = icon("M6 7H18L21 17L18 19L14.5 15H9.5L6 19L3 17Z M8.5 9.5V12.5 M7 11H10 M15.5 10H15.6 M17 12.2H17.1")
    val Touch = icon("M12 3V21 M3 12H21 M9.5 5.5L12 3L14.5 5.5 M9.5 18.5L12 21L14.5 18.5 M5.5 9.5L3 12L5.5 14.5 M18.5 9.5L21 12L18.5 14.5")
    val Profiles = icon("M12 3L21 8L12 13L3 8Z M3 12L12 17L21 12 M3 16L12 21L21 16")
    val Performance = icon("M2.5 12H7L10 4L14 20L17 12H21.5")
    val AndroidPro = icon("M7 2.5H17V21.5H7Z M10.5 18.5H13.5 M9.5 9.5L12 7L14.5 9.5 M12 7V14")
    val HackLab = icon("M3 4H21V20H3Z M7 9L10 12L7 15 M12.5 15H17")
    val Cleaner = icon("M4 7H20 M9 7V4H15V7 M6 7L7 20H17L18 7 M10 11V16 M14 11V16")
    val Studio = icon("M3 4H21V20H3Z M3 16.5L8 11.5L12 15.5L15 12.5L21 17.5 M15.5 8.2H15.6")
    val Settings = icon("M12 2.5L20 7.2V16.8L12 21.5L4 16.8V7.2Z M12 8.5L15 10.3V13.7L12 15.5L9 13.7V10.3Z")
    val Back = icon("M15 4L7 12L15 20")
    val Next = icon("M9 5L16 12L9 19")
    val Play = icon("M7 4L20 12L7 20Z")
    val Plus = icon("M12 5V19 M5 12H19")
    val Minus = icon("M5 12H19")
    val Close = icon("M6 6L18 18 M18 6L6 18")
    val Panel = icon("M3 5H21V19H3Z M13 10H18V16H13Z")
    val Bolt = icon("M13 2.5L5 13.5H11L10 21.5L18.5 10H12.5Z")
    val Save = icon("M12 4V15 M7 10L12 15L17 10 M4 20H20")
    val Share = icon("M12 15V3.5 M7.5 8L12 3.5L16.5 8 M5 12V20.5H19V12")
    val Send = icon("M4 4L21 12L4 20L7 12Z M7 12H13")
    val Check = icon("M4 12.5L9.5 18L20 6.5")
    val Warn = icon("M12 3L22 20.5H2Z M12 10V14.5 M12 17.4V17.5")
    val Copy = icon("M8 8H20V20H8Z M16 8V4H4V16H8")
    val Refresh = icon("M20 4.5V9.5H15 M19.6 9.5A8 8 0 1 0 20 13")
    val Reset = icon("M4 4.5V9.5H9 M4.4 9.5A8 8 0 1 1 4 13")

    private fun icon(path: String): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Miter,
            )
            .build()
}

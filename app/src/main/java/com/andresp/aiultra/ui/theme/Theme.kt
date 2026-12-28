package com.andresp.aiultra.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andresp.aiultra.data.AppSettings
import com.andresp.aiultra.data.ThemeVariant

object Palette {
    val Void = Color(0xFF050506)
    val Panel = Color(0xFF111216)
    val PanelHigh = Color(0xFF1C1E24)
    val Metal = Color(0xFF3A3E47)
    val MetalLight = Color(0xFF9BA1AD)
    val White = Color(0xFFF6F6F8)
    val Good = Color(0xFF5BE49B)
    val Warn = Color(0xFFFFC14D)
}

/** Efectos que el usuario controla desde SETTINGS. */
data class Fx(val accent: Color, val accentDeep: Color, val glow: Float, val animations: Boolean)

val LocalFx = staticCompositionLocalOf { Fx(Color(0xFFFF1730), Color(0xFF5E0612), 0.7f, true) }

val fx: Fx
    @Composable get() = LocalFx.current

/** Familia de recortes: una esquina superior y la inferior opuesta, como placas mecanizadas. */
object Cuts {
    val Panel = CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp)
    val Button = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)
    val Chip = CutCornerShape(topStart = 7.dp, bottomEnd = 7.dp)
}

private val type = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Black, fontSize = 26.sp, lineHeight = 30.sp, letterSpacing = (-0.5).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Black, fontSize = 19.sp, lineHeight = 23.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp),
)

val Mono = FontFamily.Monospace

@Composable
fun AndresTheme(settings: AppSettings, content: @Composable () -> Unit) {
    val (accent, deep) = when (settings.theme) {
        ThemeVariant.ELECTRIC -> Color(0xFFFF1730) to Color(0xFF5E0612)
        ThemeVariant.CRIMSON -> Color(0xFFD3122B) to Color(0xFF3D040C)
        ThemeVariant.CONTRAST -> Color(0xFFFF5A68) to Color(0xFF7A0A18)
    }
    val colors = darkColorScheme(
        primary = accent,
        onPrimary = Palette.White,
        primaryContainer = deep,
        onPrimaryContainer = Palette.White,
        secondary = Palette.MetalLight,
        background = Palette.Void,
        onBackground = Palette.White,
        surface = Palette.Panel,
        onSurface = Palette.White,
        surfaceVariant = Palette.PanelHigh,
        onSurfaceVariant = Palette.MetalLight,
        surfaceContainerHigh = Palette.PanelHigh,
        outline = Palette.Metal,
        error = Palette.Warn,
    )
    CompositionLocalProvider(LocalFx provides Fx(accent, deep, settings.glow, settings.animations)) {
        MaterialTheme(
            colorScheme = colors,
            typography = type,
            shapes = Shapes(small = Cuts.Chip, medium = Cuts.Button, large = Cuts.Panel, extraLarge = Cuts.Panel),
            content = content,
        )
    }
}

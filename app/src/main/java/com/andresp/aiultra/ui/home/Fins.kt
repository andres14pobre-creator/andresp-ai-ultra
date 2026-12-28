package com.andresp.aiultra.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.andresp.aiultra.ui.components.neon
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx

/** Puntos del borde interior de la aleta, como fracción de (ancho, alto), de arriba abajo. */
private val finEdge = listOf(
    0.40f to 0f,
    1.00f to 0.10f,
    1.00f to 0.27f,
    0.84f to 0.34f,
    0.84f to 0.66f,
    1.00f to 0.73f,
    1.00f to 0.90f,
    0.40f to 1f,
)

private fun edgePath(size: Size, mirrored: Boolean) = Path().apply {
    finEdge.forEachIndexed { i, (fx, fy) ->
        val x = if (mirrored) size.width * (1 - fx) else size.width * fx
        if (i == 0) moveTo(x, size.height * fy) else lineTo(x, size.height * fy)
    }
}

/** Aleta lateral: pegada al borde de la pantalla y con el canto interior inclinado. */
class FinShape(private val mirrored: Boolean) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val outer = if (mirrored) size.width else 0f
        val path = edgePath(size, mirrored).apply {
            lineTo(outer, size.height)
            lineTo(outer, 0f)
            close()
        }
        return Outline.Generic(path)
    }
}

data class FinItem(val label: String, val icon: ImageVector, val active: Boolean = false, val onClick: () -> Unit)

@Composable
fun Fin(items: List<FinItem>, mirrored: Boolean, width: Dp, showLabels: Boolean, modifier: Modifier = Modifier) {
    val f = fx
    val shape = FinShape(mirrored)
    // Destello que recorre el canto. Con las animaciones apagadas no se crea ningún bucle.
    val sweep = if (f.animations && f.glow > 0.05f) {
        val loop = rememberInfiniteTransition(label = "aleta")
        val value by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart), label = "destello")
        value
    } else {
        null
    }
    BoxWithConstraints(
        modifier
            .width(width)
            .fillMaxHeight()
            .neon(shape, f.accent, f.glow)
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    if (mirrored) listOf(Palette.PanelHigh, f.accentDeep.copy(alpha = 0.55f), Palette.Panel)
                    else listOf(Palette.Panel, f.accentDeep.copy(alpha = 0.55f), Palette.PanelHigh),
                ),
            )
            .drawWithContent {
                drawContent()
                val edge = edgePath(size, mirrored)
                drawPath(edge, f.accent, style = Stroke(2.5.dp.toPx()))
                // Nervaduras inclinadas junto al borde exterior, arriba y abajo.
                val dir = if (mirrored) -1 else 1
                val origin = if (mirrored) size.width else 0f
                for (i in 0..3) {
                    val y = size.height * 0.012f + i * 7.dp.toPx()
                    val len = (22 - i * 5).dp.toPx()
                    val drop = 4.dp.toPx()
                    drawLine(f.accent.copy(alpha = 0.7f), Offset(origin, y), Offset(origin + dir * len, y + drop), 1.5.dp.toPx())
                    drawLine(f.accent.copy(alpha = 0.7f), Offset(origin, size.height - y), Offset(origin + dir * len, size.height - y - drop), 1.5.dp.toPx())
                }
                if (sweep != null) {
                    val measure = PathMeasure().apply { setPath(edge, false) }
                    val head = measure.length * sweep
                    val segment = Path()
                    measure.getSegment((head - 70.dp.toPx()).coerceAtLeast(0f), head, segment, true)
                    drawPath(segment, Palette.White.copy(alpha = 0.85f * f.glow), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                }
            },
    ) {
        val height = maxHeight
        Column(
            Modifier
                .align(if (mirrored) Alignment.CenterEnd else Alignment.CenterStart)
                .width(width * 0.84f)
                .padding(vertical = height * 0.075f)
                .verticalScroll(rememberScrollState())
                .heightIn(min = height * 0.85f),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items.forEach { FinButton(it, showLabels) }
        }
    }
}

@Composable
private fun FinButton(item: FinItem, showLabel: Boolean) {
    val f = fx
    val base = Modifier
        .clip(Cuts.Button)
        .background(if (item.active) f.accent.copy(alpha = 0.85f) else Palette.Void.copy(alpha = 0.35f))
        .clickable(role = Role.Button, onClickLabel = item.label, onClick = item.onClick)
    if (showLabel) {
        Row(
            base.fillMaxWidth().heightIn(min = 46.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(item.icon, null, Modifier.size(20.dp), tint = Palette.White)
            Text(item.label, style = MaterialTheme.typography.bodySmall, color = Palette.White, maxLines = 2)
        }
    } else {
        Box(base.size(46.dp), contentAlignment = Alignment.Center) {
            Icon(item.icon, item.label, Modifier.size(22.dp), tint = Palette.White)
        }
    }
}

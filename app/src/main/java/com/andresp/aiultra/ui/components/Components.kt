package com.andresp.aiultra.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Mono
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx

/** Halo de neón: varios trazos translúcidos detrás del borde. La intensidad viene de SETTINGS. */
fun Modifier.neon(shape: Shape, color: Color, strength: Float): Modifier = drawBehind {
    if (strength <= 0.01f) return@drawBehind
    val outline = shape.createOutline(size, layoutDirection, this)
    for (i in 5 downTo 1) {
        drawOutline(outline, color.copy(alpha = 0.09f * strength), style = Stroke(width = (i * 3).dp.toPx()))
    }
}

/** Placa de cristal oscuro: degradado metálico, brillo superior y borde fino. */
fun Modifier.glass(shape: Shape, border: Color, top: Color = Palette.PanelHigh): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(top, Palette.Panel, Color(0xFF0B0C0F))))
    .border(BorderStroke(1.dp, Brush.verticalGradient(listOf(border, border.copy(alpha = 0.25f)))), shape)

@Composable
fun HudPanel(
    modifier: Modifier = Modifier,
    title: String? = null,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val f = fx
    Column(
        modifier
            .fillMaxWidth()
            .neon(Cuts.Panel, f.accent, if (highlighted) f.glow else 0f)
            .glass(Cuts.Panel, if (highlighted) f.accent else Palette.Metal)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.White)
        content()
    }
}

@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    primary: Boolean = true,
) {
    val f = fx
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val lit by animateFloatAsState(
        targetValue = if (!enabled) 0f else if (pressed) 1f else if (primary) 0.6f else 0f,
        animationSpec = if (f.animations) tween(140) else snap(),
        label = "brillo",
    )
    val fill = when {
        !enabled -> Brush.verticalGradient(listOf(Palette.PanelHigh, Palette.Panel))
        primary -> Brush.verticalGradient(listOf(f.accent, f.accentDeep))
        else -> Brush.verticalGradient(listOf(Palette.PanelHigh, Palette.Panel))
    }
    val color = if (enabled) Palette.White else Palette.MetalLight
    Row(
        modifier
            .neon(Cuts.Button, f.accent, lit * f.glow * 1.4f)
            .clip(Cuts.Button)
            .background(fill)
            .border(1.dp, if (enabled) f.accent else Palette.Metal, Cuts.Button)
            .clickable(source, null, enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = color)
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

/** Fila de botones que salta de línea cuando no caben. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ButtonFlow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val f = fx
    Box(
        modifier
            .neon(Cuts.Chip, f.accent, if (selected) f.glow * 0.8f else 0f)
            .clip(Cuts.Chip)
            .background(if (selected) f.accentDeep else Palette.PanelHigh)
            .border(1.dp, if (selected) f.accent else Palette.Metal, Cuts.Chip)
            .clickable(role = Role.Tab, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) Palette.White else Palette.MetalLight)
    }
}

@Composable
fun <T> Choices(options: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) {
    ButtonFlow {
        options.forEach { option -> Choice(label(option), option == selected, { onSelect(option) }) }
    }
}

enum class NoteKind { INFO, WARN, GOOD }

@Composable
fun Note(text: String, kind: NoteKind = NoteKind.INFO) {
    val color = when (kind) {
        NoteKind.INFO -> Palette.MetalLight
        NoteKind.WARN -> Palette.Warn
        NoteKind.GOOD -> Palette.Good
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (kind != NoteKind.INFO) {
            Icon(if (kind == NoteKind.WARN) Glyph.Warn else Glyph.Check, null, Modifier.size(18.dp), tint = color)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color, modifier = Modifier.weight(1f))
    }
}

@Composable
fun DataRow(label: String, value: String, valueColor: Color = Palette.White) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(0.42f), style = MaterialTheme.typography.bodyMedium, color = Palette.MetalLight)
        Text(value, Modifier.weight(0.58f), style = MaterialTheme.typography.bodyMedium, color = valueColor)
    }
}

/** Barra de progreso segmentada. [fraction] siempre es un dato medido. */
@Composable
fun SegmentBar(fraction: Float, modifier: Modifier = Modifier, warnAt: Float = 0.88f) {
    val f = fx
    val value by animateFloatAsState(
        fraction.coerceIn(0f, 1f),
        if (f.animations) tween(500) else snap(),
        label = "barra",
    )
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(20) { i ->
            val on = (i + 0.5f) / 20f <= value
            val color = if (!on) Palette.PanelHigh else if (fraction >= warnAt) Palette.Warn else f.accent
            Box(Modifier.weight(1f).heightIn(min = 8.dp).background(color, Cuts.Chip))
        }
    }
}

@Composable
fun MetricTile(label: String, value: String, modifier: Modifier = Modifier, detail: String? = null, alert: Boolean = false) {
    Column(
        modifier
            .glass(Cuts.Button, if (alert) Palette.Warn else Palette.Metal)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            value,
            style = MaterialTheme.typography.titleLarge.copy(fontFamily = Mono),
            color = if (alert) Palette.Warn else Palette.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Reparte elementos en columnas iguales según el ancho disponible. */
@Composable
fun <T> AdaptiveGrid(items: List<T>, minCell: Dp, modifier: Modifier = Modifier, cell: @Composable (T, Modifier) -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = (maxWidth / minCell).toInt().coerceIn(1, 4)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { cell(it, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, detail: String? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = Palette.White)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = fx.accent, checkedThumbColor = Palette.White),
        )
    }
}

@Composable
fun HudField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 6,
    transformation: VisualTransformation = VisualTransformation.None,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        visualTransformation = transformation,
        shape = Cuts.Button,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = fx.accent,
            unfocusedBorderColor = Palette.Metal,
            focusedLabelColor = Palette.White,
            unfocusedLabelColor = Palette.MetalLight,
            cursorColor = fx.accent,
            focusedContainerColor = Palette.Panel,
            unfocusedContainerColor = Palette.Panel,
        ),
    )
}

@Composable
fun ConfirmDialog(title: String, body: String, action: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onConfirm()
            }) { Text(action, color = fx.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", color = Palette.White) } },
        containerColor = Palette.PanelHigh,
        shape = Cuts.Panel,
    )
}

@Composable
fun ScreenHeader(title: String, icon: ImageVector, onBack: () -> Unit) {
    val f = fx
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                // Línea inferior con un quiebre inclinado.
                val y = size.height
                val k = 22.dp.toPx()
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(0f, y)
                    lineTo(size.width * 0.55f, y)
                    lineTo(size.width * 0.55f + k, y - k * 0.5f)
                    lineTo(size.width, y - k * 0.5f)
                }
                drawPath(path, f.accent.copy(alpha = 0.25f * f.glow), style = Stroke(7.dp.toPx()))
                drawPath(path, f.accent, style = Stroke(1.5.dp.toPx()))
            }
            .padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IconButton(onClick = onBack) { Icon(Glyph.Back, "Volver", tint = Palette.White) }
        Icon(icon, null, Modifier.size(22.dp), tint = f.accent)
        Text(title, style = MaterialTheme.typography.titleLarge, color = Palette.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Estructura común de los módulos. Con [scroll] en false, el contenido gestiona su propio espacio. */
@Composable
fun ModuleScreen(
    title: String,
    icon: ImageVector,
    onBack: () -> Unit,
    scroll: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier.fillMaxSize().background(Palette.Void).windowInsetsPadding(WindowInsets.safeDrawing),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ScreenHeader(title, icon, onBack)
        val base = Modifier.weight(1f).widthIn(max = 760.dp).fillMaxWidth()
        Column(
            (if (scroll) base.verticalScroll(rememberScrollState()) else base.fillMaxHeight()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

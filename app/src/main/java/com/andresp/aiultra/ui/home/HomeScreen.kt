package com.andresp.aiultra.ui.home

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.AppSettings
import com.andresp.aiultra.data.KnownGames
import com.andresp.aiultra.data.Metrics
import com.andresp.aiultra.domain.Format
import com.andresp.aiultra.overlay.OverlayService
import com.andresp.aiultra.ui.components.AdaptiveGrid
import com.andresp.aiultra.ui.components.MetricTile
import com.andresp.aiultra.ui.components.glass
import com.andresp.aiultra.ui.nav.LocalContainer
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Mono
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class HomeViewModel(c: AppContainer) : ViewModel() {
    val metrics = c.system.metrics(2000).stateIn(viewModelScope, SharingStarted.WhileSubscribed(3000), null)
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
}

@Composable
fun HomeScreen(open: (Module) -> Unit) {
    val vm = appViewModel { HomeViewModel(it) }
    val container = LocalContainer.current
    val context = LocalContext.current
    val metrics by vm.metrics.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val panelOn by OverlayService.isRunning.collectAsStateWithLifecycle()

    val left = Module.entries.map { m -> FinItem(m.title, m.icon) { open(m) } }
    val right = listOf(
        FinItem("Abrir Free Fire", Glyph.Play) {
            val game = container.apps.firstInstalled(KnownGames.freeFire)
            if (game == null || !container.apps.launch(game)) {
                Toast.makeText(context, "Free Fire no está instalado", Toast.LENGTH_SHORT).show()
            }
        },
        FinItem("Panel flotante", Glyph.Panel, active = panelOn) {
            when {
                panelOn -> OverlayService.stop(context)
                !OverlayService.start(context) -> open(Module.GAMING)
            }
        },
        FinItem("Prueba táctil", Glyph.Touch) { open(Module.TOUCH) },
        FinItem("Rendimiento", Glyph.Performance) { open(Module.PERFORMANCE) },
        FinItem("Preguntar a la IA", Glyph.Ai) { open(Module.AI) },
    )

    Column(Modifier.fillMaxSize().background(Palette.Void).windowInsetsPadding(WindowInsets.safeDrawing)) {
        TopBar(settings.aiConfigured, panelOn) { open(Module.SETTINGS) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth >= 700.dp
            val finWidth = if (wide) 190.dp else 62.dp
            Row(Modifier.fillMaxSize()) {
                Fin(left, mirrored = false, width = finWidth, showLabels = wide)
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Reactor(metrics, Modifier.widthIn(max = 260.dp))
                    metrics?.let { HomeMetrics(it) { open(Module.PERFORMANCE) } }
                    AdaptiveGrid(Module.entries, minCell = 210.dp) { module, cell -> ModuleCard(module, cell) { open(module) } }
                }
                Fin(right, mirrored = true, width = finWidth, showLabels = wide)
            }
        }
    }
}

@Composable
private fun TopBar(aiConfigured: Boolean, panelOn: Boolean, onSettings: () -> Unit) {
    val f = fx
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row {
                Text("ANDRES.P ", style = MaterialTheme.typography.titleLarge, color = Palette.White, maxLines = 1)
                Text("AI ULTRA", style = MaterialTheme.typography.titleLarge, color = f.accent, maxLines = 1)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Status(if (aiConfigured) "Backend configurado" else "IA sin configurar", aiConfigured)
                Status(if (panelOn) "Panel activo" else "Panel cerrado", panelOn)
            }
        }
        IconButton(onClick = onSettings) { Icon(Glyph.Settings, "Abrir SETTINGS", tint = Palette.White) }
    }
}

@Composable
private fun Status(text: String, on: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).background(if (on) Palette.Good else Palette.Metal, Cuts.Chip))
        Text(text, style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight, maxLines = 1)
    }
}

/** Núcleo central: el anillo hexagonal representa la RAM en uso, medida por Android. */
@Composable
private fun Reactor(metrics: Metrics?, modifier: Modifier) {
    val f = fx
    val target = metrics?.let { it.memUsed.toFloat() / it.memTotal.coerceAtLeast(1) } ?: 0f
    val used by animateFloatAsState(target, if (f.animations) tween(700) else snap(), label = "ram")
    Box(modifier.fillMaxWidth().aspectRatio(1.05f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val r = size.minDimension / 2 - 12.dp.toPx()
            fun hex(radius: Float) = Path().apply {
                for (i in 0..5) {
                    val a = -PI / 2 + i * PI / 3
                    val p = Offset(c.x + radius * cos(a).toFloat(), c.y + radius * sin(a).toFloat())
                    if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                }
                close()
            }
            drawPath(hex(r * 0.80f), Brush.radialGradient(listOf(f.accentDeep, Color(0xFF0A0A0D)), c, r))
            drawPath(hex(r * 0.80f), Palette.Metal, style = Stroke(1.dp.toPx()))
            val ring = hex(r)
            drawPath(ring, Palette.PanelHigh, style = Stroke(9.dp.toPx()))
            val measure = PathMeasure().apply { setPath(ring, false) }
            val arc = Path()
            measure.getSegment(0f, measure.length * used, arc, true)
            drawPath(arc, f.accent.copy(alpha = 0.28f * f.glow), style = Stroke(20.dp.toPx(), cap = StrokeCap.Round))
            drawPath(arc, f.accent, style = Stroke(7.dp.toPx(), cap = StrokeCap.Butt))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("RAM en uso", style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight)
            Text(
                if (metrics == null) "…" else "${(target * 100).toInt()}%",
                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = Mono),
                color = Palette.White,
            )
            if (metrics != null) {
                Text("${Format.bytes(metrics.memAvailable)} libres", style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight)
            }
        }
    }
}

@Composable
private fun HomeMetrics(m: Metrics, onClick: () -> Unit) {
    val tiles = listOf(
        Triple("Batería", m.batteryPercent?.let { "$it%" } ?: "—", false),
        Triple("Temperatura", m.batteryTemp?.let { Format.one(it) + "°" } ?: "—", (m.batteryTemp ?: 0f) >= 42f),
        Triple("Pantalla", "${m.refreshHz.toInt()} Hz", false),
        Triple("Red", m.network, !m.networkValidated),
    )
    AdaptiveGrid(tiles, minCell = 96.dp, modifier = Modifier.clickable(onClickLabel = "Ver rendimiento", onClick = onClick)) { t, cell ->
        MetricTile(t.first, t.second, cell, alert = t.third)
    }
}

@Composable
private fun ModuleCard(module: Module, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .fillMaxWidth()
            .glass(Cuts.Panel, Palette.Metal)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(module.icon, null, Modifier.size(26.dp), tint = fx.accent)
        Column(Modifier.weight(1f)) {
            Text(module.title, style = MaterialTheme.typography.titleMedium, color = Palette.White, maxLines = 2)
            Text(module.subtitle, style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

package com.andresp.aiultra.overlay

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.AppSettings
import com.andresp.aiultra.data.KnownGames
import com.andresp.aiultra.data.SystemRepository
import com.andresp.aiultra.domain.Format
import com.andresp.aiultra.domain.GameValues
import com.andresp.aiultra.ui.components.glass
import com.andresp.aiultra.ui.components.neon
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Mono
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import kotlinx.coroutines.launch

@Composable
fun OverlayPanel(container: AppContainer, onOpenApp: () -> Unit, onClose: () -> Unit) {
    var expanded by remember { mutableStateOf(true) }
    val f = fx
    Box(
        Modifier
            .padding(6.dp)
            .animateContentSize(if (f.animations) tween(180) else snap()),
    ) {
        if (expanded) {
            Expanded(container, onOpenApp, { expanded = false }, onClose)
        } else {
            Box(
                Modifier
                    .size(52.dp)
                    .neon(CutCornerShape(14.dp), f.accent, f.glow)
                    .glass(CutCornerShape(14.dp), f.accent, f.accentDeep)
                    .clickable(role = Role.Button) { expanded = true }
                    .semantics { contentDescription = "Ampliar panel" },
                contentAlignment = Alignment.Center,
            ) { Text("AP", style = MaterialTheme.typography.titleLarge, color = Palette.White) }
        }
    }
}

@Composable
private fun Expanded(container: AppContainer, onOpenApp: () -> Unit, onMinimize: () -> Unit, onClose: () -> Unit) {
    val f = fx
    val scope = rememberCoroutineScope()
    val metricsFlow = remember { container.system.metrics(2000) }
    val metrics by metricsFlow.collectAsState(null)
    val settings by container.settings.settings.collectAsState(AppSettings())
    val profilesFlow = remember { container.db.touch().profiles() }
    val profiles by profilesFlow.collectAsState(emptyList())
    val active = profiles.firstOrNull { it.id == settings.activeProfileId } ?: profiles.firstOrNull()
    val sensFlow = remember { container.db.touch().gameSens() }
    val sens by sensFlow.collectAsState(emptyList())
    var showValues by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .width(212.dp)
            .neon(Cuts.Panel, f.accent, f.glow)
            .glass(Cuts.Panel, f.accent)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("  ANDRES.P", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = Palette.White)
            PanelIcon(Glyph.Minus, "Minimizar", onMinimize)
            PanelIcon(Glyph.Close, "Cerrar panel", onClose)
        }
        val m = metrics
        if (m != null && !showValues) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Reading("RAM", "${Format.percent(m.memUsed, m.memTotal)}%", Modifier.weight(1f))
                Reading("BAT", m.batteryPercent?.let { "$it%" } ?: "—", Modifier.weight(1f))
                Reading("TEMP", m.batteryTemp?.let { Format.one(it) + "°" } ?: "—", Modifier.weight(1f))
            }
            Text(
                "${m.refreshHz.toInt()} Hz · ${m.network} · Calor: ${SystemRepository.thermalLabel(m.thermalStatus)}",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.MetalLight,
            )
        }
        if (active != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(Cuts.Chip)
                    .background(Palette.PanelHigh)
                    .border(1.dp, Palette.Metal, Cuts.Chip)
                    .clickable(onClickLabel = "Cambiar de perfil") {
                        val next = profiles[(profiles.indexOf(active) + 1) % profiles.size]
                        scope.launch { container.settings.setActiveProfile(next.id) }
                    }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(active.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = Palette.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("X${active.x} Y${active.y}", style = MaterialTheme.typography.bodySmall.copy(fontFamily = Mono), color = f.accent)
            }
        }
        if (active != null && showValues) {
            val v = sens.firstOrNull { it.profileId == active.id }?.values ?: GameValues.startingFrom(active.x, active.y)
            Value("General", v.general)
            Value("Punto rojo", v.redDot)
            Value("Mira 2x", v.scope2)
            Value("Mira 4x", v.scope4)
            Value("Mira AWM", v.sniper)
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.Warn) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PanelAction(Glyph.Play, "Jugar", Modifier.weight(1f)) {
                val game = container.apps.firstInstalled(listOf(settings.lastGame) + KnownGames.freeFire + KnownGames.codm)
                message = if (game != null && container.apps.launch(game)) null else "Elige un juego en GAMING CONTROL"
            }
            PanelAction(Glyph.Bolt, "Ultra", Modifier.weight(1f), onOpenApp)
        }
        PanelAction(Glyph.Touch, if (showValues) "Ver rendimiento" else "Sensi", Modifier.fillMaxWidth()) { showValues = !showValues }
    }
}

@Composable
private fun Value(label: String, value: Int) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = Palette.White)
        Text("$value", style = MaterialTheme.typography.titleMedium.copy(fontFamily = Mono), color = Palette.White)
    }
}

@Composable
private fun PanelIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(18.dp), tint = Palette.White)
    }
}

@Composable
private fun PanelAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val f = fx
    Row(
        modifier
            .clip(Cuts.Chip)
            .background(f.accentDeep)
            .border(1.dp, f.accent, Cuts.Chip)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(16.dp), tint = Palette.White)
        Text(label, style = MaterialTheme.typography.labelLarge, color = Palette.White)
    }
}

@Composable
private fun Reading(label: String, value: String, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = Mono), color = Palette.White, maxLines = 1)
    }
}

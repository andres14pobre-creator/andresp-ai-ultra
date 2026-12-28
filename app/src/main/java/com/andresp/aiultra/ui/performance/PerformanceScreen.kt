package com.andresp.aiultra.ui.performance

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.Metrics
import com.andresp.aiultra.data.SystemRepository
import com.andresp.aiultra.domain.Format
import com.andresp.aiultra.ui.components.AdaptiveGrid
import com.andresp.aiultra.ui.components.DataRow
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.MetricTile
import com.andresp.aiultra.ui.components.ModuleScreen
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.components.SegmentBar
import com.andresp.aiultra.ui.components.ToggleRow
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Palette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PerformanceViewModel(private val c: AppContainer) : ViewModel() {
    val metrics = c.system.metrics(1000).stateIn(viewModelScope, SharingStarted.WhileSubscribed(2000), null)
    private val _latency = MutableStateFlow<Result<List<Long>>?>(null)
    val latency = _latency.asStateFlow()
    private val _testing = MutableStateFlow(false)
    val testing = _testing.asStateFlow()

    fun testLatency() {
        if (_testing.value) return
        _testing.value = true
        viewModelScope.launch {
            _latency.value = c.system.tcpLatency("1.1.1.1")
            _testing.value = false
        }
    }
}

@Composable
fun PerformanceScreen(onBack: () -> Unit, askAi: (String) -> Unit) {
    val vm = appViewModel { PerformanceViewModel(it) }
    val metrics by vm.metrics.collectAsStateWithLifecycle()
    val latency by vm.latency.collectAsStateWithLifecycle()
    val testing by vm.testing.collectAsStateWithLifecycle()

    ModuleScreen(Module.PERFORMANCE.title, Module.PERFORMANCE.icon, onBack) {
        val m = metrics
        if (m == null) {
            Note("Leyendo sensores…")
        } else {
            Memory(m)
            Cpu(m)
            Battery(m)
            HudPanel(title = "Almacenamiento") {
                SegmentBar(Format.percent(m.storageTotal - m.storageFree, m.storageTotal) / 100f)
                DataRow("Libre", "${Format.bytes(m.storageFree)} de ${Format.bytes(m.storageTotal)}")
            }
            HudPanel(title = "Conexión") {
                DataRow("Red", m.network)
                DataRow("Acceso a internet", if (m.networkValidated) "Verificado por Android" else "Sin verificar", if (m.networkValidated) Palette.Good else Palette.Warn)
                latency?.onSuccess { l ->
                    DataRow("Latencia mínima", "${l.min()} ms")
                    DataRow("Latencia media", "${l.average().toInt()} ms")
                    DataRow("Variación", "${l.max() - l.min()} ms")
                }?.onFailure { Note("No hubo respuesta. Revisa tu conexión.", NoteKind.WARN) }
                NeonButton(if (testing) "Midiendo…" else "Medir latencia", { vm.testLatency() }, icon = Glyph.Refresh, enabled = !testing)
                Note("Mide el tiempo de conexión con 1.1.1.1. El ping del juego depende de su servidor y puede ser mayor.")
            }
            Frames(m)
            NeonButton("Pedir análisis a la IA", {
                askAi(
                    "Analiza el rendimiento de mi teléfono: RAM en uso ${Format.percent(m.memUsed, m.memTotal)} % de ${Format.bytes(m.memTotal)}, " +
                        "batería a ${m.batteryTemp ?: "?"} °C, estado térmico ${SystemRepository.thermalLabel(m.thermalStatus)}, " +
                        "${Format.bytes(m.storageFree)} libres, pantalla a ${m.refreshHz.toInt()} Hz. ¿Qué puedo mejorar para jugar?",
                )
            }, Modifier.fillMaxWidth(), Glyph.Ai)
        }
    }
}

@Composable
private fun Memory(m: Metrics) = HudPanel(title = "Memoria RAM") {
    SegmentBar(m.memUsed.toFloat() / m.memTotal.coerceAtLeast(1))
    DataRow("En uso", "${Format.bytes(m.memUsed)} de ${Format.bytes(m.memTotal)}")
    DataRow("Disponible", Format.bytes(m.memAvailable))
    if (m.memLow) Note("Android indica que queda poca memoria.", NoteKind.WARN)
}

@Composable
private fun Cpu(m: Metrics) = HudPanel(title = "Procesador") {
    DataRow("Núcleos", "${m.coreCount}")
    if (m.coreMhz.all { it == null }) {
        Note("Este teléfono no permite leer la frecuencia de los núcleos.")
    } else {
        AdaptiveGrid(m.coreMhz.withIndex().toList(), minCell = 84.dp) { (i, mhz), cell ->
            MetricTile("Núcleo $i", mhz?.let { "$it" } ?: "—", cell, "MHz")
        }
    }
    Note("Android reserva al sistema el porcentaje total de uso de CPU desde la versión 8, por eso no aparece.")
}

@Composable
private fun Battery(m: Metrics) = HudPanel(title = "Batería y temperatura") {
    val hot = (m.batteryTemp ?: 0f) >= 42f
    DataRow("Carga", (m.batteryPercent?.let { "$it %" } ?: "No disponible") + if (m.charging) ", cargando" else "")
    DataRow("Temperatura de batería", m.batteryTemp?.let { Format.one(it) + " °C" } ?: "No disponible", if (hot) Palette.Warn else Palette.White)
    DataRow("Voltaje", m.batteryVolts?.let { "%.2f V".format(it) } ?: "No disponible")
    DataRow("Estado térmico", SystemRepository.thermalLabel(m.thermalStatus))
    if (hot) Note("Está caliente. Haz una pausa y retira la funda.", NoteKind.WARN)
}

@Composable
private fun Frames(m: Metrics) = HudPanel(title = "Pantalla y FPS") {
    var measuring by remember { mutableStateOf(false) }
    var fps by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(measuring) {
        fps = null
        if (!measuring) return@LaunchedEffect
        var start = withFrameNanos { it }
        var frames = 0
        while (true) {
            val now = withFrameNanos { it }
            frames++
            if (now - start >= 1_000_000_000L) {
                fps = (frames * 1_000_000_000.0 / (now - start)).toInt()
                start = now
                frames = 0
            }
        }
    }
    DataRow("Frecuencia actual", "${Format.one(m.refreshHz)} Hz")
    ToggleRow("Medir FPS de esta interfaz", measuring, { measuring = it })
    if (measuring) DataRow("FPS de ANDRES.P AI ULTRA", fps?.toString() ?: "Midiendo…")
    Note("Android no deja que una app normal lea los FPS de un juego. Usa el contador del propio juego o el comando de fotogramas de ANDROID PRO.")
}

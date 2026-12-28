package com.andresp.aiultra.ui.touch

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andresp.aiultra.data.DisplayTuner
import com.andresp.aiultra.data.TouchProfile
import com.andresp.aiultra.data.TunerState
import com.andresp.aiultra.domain.Density
import com.andresp.aiultra.overlay.PairingService
import com.andresp.aiultra.ui.components.ButtonFlow
import com.andresp.aiultra.ui.components.DataRow
import com.andresp.aiultra.ui.components.HudField
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.nav.LocalContainer
import com.andresp.aiultra.ui.nav.rememberResumeTick
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import kotlinx.coroutines.launch

@Composable
fun DpiPanel(profile: TouchProfile, savedWidth: Int?, onSave: (Int) -> Unit) {
    val container = LocalContainer.current
    val tuner = container.tuner
    val state by tuner.state.collectAsStateWithLifecycle()

    if (!tuner.supported) {
        Note("La depuración inalámbrica existe desde Android 11. En este teléfono cambia Ancho mínimo a mano en Opciones de desarrollador.", NoteKind.WARN)
        return
    }
    state.message?.let { Note(it, if (state.ok) NoteKind.GOOD else NoteKind.WARN) }
    val reading = state.reading
    if (state.connected && reading != null) {
        Controls(tuner, state, reading.current, profile, savedWidth, onSave)
    } else {
        Connect(tuner, state.busy)
    }
    Note("Cambia el DPI de todo el teléfono, no el juego. Muchos jugadores notan la mira distinta, pero no está garantizado: compruébalo en el entrenamiento de Free Fire.")
}

@Composable
private fun Connect(tuner: DisplayTuner, busy: Boolean) {
    val context = LocalContext.current
    val container = LocalContainer.current
    val tick = rememberResumeTick()
    val developer = remember(tick) { container.system.debugState().developerOptions }
    var manual by rememberSaveable { mutableStateOf(false) }
    var pairAddress by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var connectAddress by rememberSaveable { mutableStateOf("") }
    val begin = {
        if (PairingService.start(context)) {
            val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
                // En su propia tarea, para que al volver a la app no siga Ajustes delante.
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isFailure) {
                tuner.report("Activa primero las Opciones de desarrollador: toca 7 veces Número de compilación.", false)
            }
        } else {
            tuner.report("Android no permitió iniciar la vinculación. Inténtalo de nuevo.", false)
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) begin() else tuner.report("Sin notificaciones no puedes escribir el código allí. Usa la opción manual.", false)
    }

    if (!developer) {
        HudPanel(title = "Primero activa las Opciones de desarrollador", highlighted = true) {
            Note("Toca el botón y busca Número de compilación. En Xiaomi puede llamarse Versión del SO o Versión de MIUI. Tócalo 7 veces y vuelve aquí.")
            NeonButton("Abrir información del teléfono", {
                runCatching { context.startActivity(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, Modifier.fillMaxWidth(), Glyph.AndroidPro)
        }
        return
    }
    HudPanel(title = "1. Vincular (solo la primera vez)", highlighted = true) {
        Note("Con el Wi-Fi encendido, toca el botón. En la pantalla que se abre activa Depuración inalámbrica, entra en ella y elige Vincular dispositivo con código.")
        Note("Sin cerrar esa ventana, baja la barra de notificaciones, toca Escribir código y pon las 6 cifras.")
        NeonButton("Vincular", {
            if (Build.VERSION.SDK_INT >= 33 && !container.system.canNotify()) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else begin()
        }, Modifier.fillMaxWidth(), Glyph.AndroidPro, enabled = !busy)
    }
    HudPanel(title = "2. Conectar") {
        Note("Si ya la vinculaste antes, activa Depuración inalámbrica y toca aquí.")
        NeonButton(if (busy) "Conectando…" else "Conectar", { tuner.connect() }, icon = Glyph.Bolt, enabled = !busy)
    }
    NeonButton(if (manual) "Ocultar opción manual" else "No funciona: hacerlo a mano", { manual = !manual }, primary = false)
    if (manual) {
        HudPanel(title = "Opción manual") {
            Note("Pon Ajustes y esta app en pantalla dividida para que el código no se cierre.")
            HudField(pairAddress, { pairAddress = it }, "IP y puerto de la ventana del código")
            HudField(code, { v -> code = v.filter { it.isDigit() }.take(6) }, "Código de 6 cifras")
            NeonButton("Vincular", {
                val a = parseAddress(pairAddress)
                if (a != null) container.scope.launch { tuner.pair(a.first, a.second, code) }
            }, enabled = !busy && code.length == 6 && parseAddress(pairAddress) != null)
            HudField(connectAddress, { connectAddress = it }, "IP y puerto de Depuración inalámbrica")
            NeonButton("Conectar", { tuner.connect(parseAddress(connectAddress)) }, enabled = !busy && parseAddress(connectAddress) != null, primary = false)
        }
    }
}

@Composable
private fun Controls(tuner: DisplayTuner, state: TunerState, dpi: Int, profile: TouchProfile, savedWidth: Int?, onSave: (Int) -> Unit) {
    val metrics = LocalContext.current.resources.displayMetrics
    val shortSide = minOf(metrics.widthPixels, metrics.heightPixels).let { visible ->
        // En horizontal las barras del sistema pueden recortar; el modo de pantalla da el lado real.
        val mode = LocalContainer.current.system.display()?.mode
        if (mode != null) minOf(mode.physicalWidth, mode.physicalHeight) else visible
    }
    val currentWidth = Density.toWidth(dpi, shortSide)
    var width by remember(dpi) { mutableIntStateOf(currentWidth.coerceIn(Density.MIN_WIDTH, Density.MAX_WIDTH)) }
    val idle = !state.busy && state.confirmIn == null

    if (state.confirmIn != null) {
        HudPanel(title = "¿Conservar este cambio?", highlighted = true) {
            Note("Si no confirmas, vuelve al valor anterior en ${state.confirmIn} s.", NoteKind.WARN)
            NeonButton("Conservar", { tuner.confirm() }, Modifier.fillMaxWidth(), Glyph.Check)
        }
    }
    HudPanel(title = "DPI de pantalla", highlighted = state.confirmIn == null) {
        DataRow("Ancho mínimo actual", "$currentWidth dp ($dpi dpi)")
        state.original?.let { DataRow("Tu valor original", "${Density.toWidth(it, shortSide)} dp ($it dpi)") }
        DataRow("Nuevo ancho mínimo", "$width dp", fx.accent)
        Slider(
            value = width.toFloat(),
            onValueChange = { width = it.toInt() },
            valueRange = Density.MIN_WIDTH.toFloat()..Density.MAX_WIDTH.toFloat(),
            enabled = idle,
            modifier = Modifier.semantics { contentDescription = "Nuevo ancho mínimo" },
            colors = SliderDefaults.colors(thumbColor = Palette.White, activeTrackColor = fx.accent, inactiveTrackColor = Palette.Metal),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(-20, -5, 5, 20).forEach { step ->
                NeonButton(if (step > 0) "+$step" else "$step", {
                    width = (width + step).coerceIn(Density.MIN_WIDTH, Density.MAX_WIDTH)
                }, Modifier.weight(1f), primary = false, enabled = idle)
            }
        }
        NeonButton("Aplicar", { tuner.apply(Density.toDpi(width, shortSide)) }, Modifier.fillMaxWidth(), Glyph.Bolt, enabled = idle && width != currentWidth)
        NeonButton("Volver a mi valor original", { tuner.restoreOriginal() }, Modifier.fillMaxWidth(), Glyph.Reset, enabled = !state.busy && dpi != state.original, primary = false)
        Note("Cierra Free Fire antes de aplicarlo. Con un número más alto, letras e iconos se ven más pequeños.")
    }
    HudPanel(title = "Perfil ${profile.name}") {
        DataRow("Guardado", savedWidth?.let { "$it dp" } ?: "Sin valor")
        ButtonFlow {
            NeonButton("Guardar $currentWidth dp", { onSave(currentWidth) }, icon = Glyph.Save, enabled = idle && savedWidth != currentWidth)
            if (savedWidth != null && savedWidth != currentWidth) {
                NeonButton("Aplicar $savedWidth dp", { tuner.apply(Density.toDpi(savedWidth, shortSide)) }, enabled = idle, primary = false)
            }
        }
    }
    HudPanel(title = "Al terminar") {
        Note("Apaga Depuración inalámbrica en Opciones de desarrollador. El DPI elegido se mantiene, y también puedes cambiarlo allí en Ancho mínimo.")
        NeonButton("Desconectar", { tuner.disconnect() }, primary = false, enabled = idle)
    }
}

private fun parseAddress(text: String): Pair<String, Int>? {
    val match = Regex("^(\\d{1,3}(?:\\.\\d{1,3}){3}):(\\d{2,5})$").find(text.trim()) ?: return null
    return match.groupValues[1] to (match.groupValues[2].toIntOrNull()?.takeIf { it in 1..65535 } ?: return null)
}

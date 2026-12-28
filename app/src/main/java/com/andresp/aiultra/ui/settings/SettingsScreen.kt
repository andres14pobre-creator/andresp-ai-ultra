package com.andresp.aiultra.ui.settings

import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.BuildConfig
import com.andresp.aiultra.data.AppSettings
import com.andresp.aiultra.data.Capabilities
import com.andresp.aiultra.data.ThemeVariant
import com.andresp.aiultra.ui.androidpro.PermissionsPanel
import com.andresp.aiultra.ui.components.ButtonFlow
import com.andresp.aiultra.ui.components.Choices
import com.andresp.aiultra.ui.components.ConfirmDialog
import com.andresp.aiultra.ui.components.DataRow
import com.andresp.aiultra.ui.components.HudField
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.ModuleScreen
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.components.ToggleRow
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(private val c: AppContainer) : ViewModel() {
    /** null mientras se lee el disco, para no enseñar valores que no son los guardados. */
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val _test = MutableStateFlow<Result<Capabilities>?>(null)
    val test = _test.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()

    fun theme(v: ThemeVariant) = viewModelScope.launch { c.settings.setTheme(v) }
    fun glow(v: Float) = viewModelScope.launch { c.settings.setGlow(v) }
    fun animations(v: Boolean) = viewModelScope.launch { c.settings.setAnimations(v) }
    fun panel(right: Boolean, y: Float) = viewModelScope.launch { c.settings.setPanelPosition(right, y) }

    fun saveAndTest(url: String, token: String) = viewModelScope.launch {
        _busy.value = true
        _test.value = null
        c.settings.setBackend(url, token)
        _test.value = if (url.isBlank()) null else c.ai.capabilities()
        _busy.value = false
    }

    fun reset() = viewModelScope.launch {
        c.settings.reset()
        _test.value = null
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val vm = appViewModel { SettingsViewModel(it) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    var confirmReset by remember { mutableStateOf(false) }

    ModuleScreen(Module.SETTINGS.title, Module.SETTINGS.icon, onBack) {
        settings?.let { s ->
            Appearance(s, vm)
            HudPanel(title = "Panel flotante") {
                Choices(listOf(false, true), s.panelOnRight, { if (it) "Lado derecho" else "Lado izquierdo" }) { vm.panel(it, s.panelY) }
                Choices(listOf(0.1f, 0.4f, 0.7f), listOf(0.1f, 0.4f, 0.7f).minByOrNull { kotlin.math.abs(it - s.panelY) }, { if (it < 0.2f) "Arriba" else if (it < 0.5f) "Centro" else "Abajo" }) { vm.panel(s.panelOnRight, it) }
                Note("Se aplica la próxima vez que abras el panel. También se recuerda dónde lo dejas al arrastrarlo.")
            }
            Backend(s, vm)
        }
        PermissionsPanel()
        HudPanel(title = "Preferencias") {
            NeonButton("Restaurar valores iniciales", { confirmReset = true }, icon = Glyph.Reset, primary = false)
            Note("No borra perfiles, chat ni imágenes. Sí borra la conexión con tu backend.")
        }
        HudPanel(title = "ANDRES.P AI ULTRA") {
            DataRow("Versión", BuildConfig.VERSION_NAME)
            DataRow("Privacidad", "Todo se guarda en el teléfono. Solo salen los mensajes y descripciones que envías a tu backend, y las pruebas de red que pulses.")
            DataRow("Juego limpio", "Sin autoapuntado, macros, cambios de memoria ni evasión de sistemas antitrampas.")
        }
    }
    if (confirmReset) {
        ConfirmDialog("¿Restaurar las preferencias?", "Volverán el tema, la iluminación, el panel y la conexión de IA a sus valores iniciales.", "Restaurar", { vm.reset() }) { confirmReset = false }
    }
}

@Composable
private fun Appearance(s: AppSettings, vm: SettingsViewModel) = HudPanel(title = "Tema visual", highlighted = true) {
    var glow by remember(s.glow) { mutableFloatStateOf(s.glow) }
    Choices(ThemeVariant.entries, s.theme, { it.label }) { vm.theme(it) }
    DataRow("Iluminación", "${(glow * 100).toInt()} %")
    Slider(
        value = glow,
        onValueChange = { glow = it },
        onValueChangeFinished = { vm.glow(glow) },
        modifier = Modifier.semantics { contentDescription = "Intensidad de iluminación" },
        colors = SliderDefaults.colors(thumbColor = Palette.White, activeTrackColor = fx.accent, inactiveTrackColor = Palette.Metal),
    )
    ToggleRow("Animaciones", s.animations, { vm.animations(it) }, "Apágalas para ahorrar batería")
}

@Composable
private fun Backend(s: AppSettings, vm: SettingsViewModel) = HudPanel(title = "Conexión de IA") {
    val test by vm.test.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    var url by rememberSaveable(s.backendUrl) { mutableStateOf(s.backendUrl) }
    var token by remember(s.backendToken) { mutableStateOf(s.backendToken) }
    Note("Usa la dirección de tu backend y el APP_TOKEN que definiste en él. No pongas aquí la clave del proveedor de IA.")
    HudField(url, { url = it }, "Dirección, por ejemplo https://mi-backend.com")
    HudField(token, { token = it }, "APP_TOKEN", transformation = PasswordVisualTransformation())
    ButtonFlow {
        NeonButton(if (busy) "Probando…" else "Guardar y probar", { vm.saveAndTest(url, token) }, enabled = !busy)
    }
    test?.onSuccess { caps ->
        Note("Conectado. Chat: ${if (caps.chat) "listo" else "sin clave en el servidor"}. Imágenes: ${if (caps.images) "listas" else "sin clave en el servidor"}.", NoteKind.GOOD)
    }?.onFailure { Note(it.message ?: "No se pudo conectar.", NoteKind.WARN) }
}

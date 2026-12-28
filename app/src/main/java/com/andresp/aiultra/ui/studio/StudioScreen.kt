package com.andresp.aiultra.ui.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.AppSettings
import com.andresp.aiultra.data.Capabilities
import com.andresp.aiultra.data.Creation
import com.andresp.aiultra.ui.components.ButtonFlow
import com.andresp.aiultra.ui.components.Choices
import com.andresp.aiultra.ui.components.ConfirmDialog
import com.andresp.aiultra.ui.components.HudField
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.ModuleScreen
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.nav.LocalContainer
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val styles = listOf("Cyber neón", "Realista", "Anime", "Render 3D", "Emblema gamer", "Pixel art")

class StudioViewModel(private val c: AppContainer) : ViewModel() {
    val creations = c.images.creations.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    private val _caps = MutableStateFlow<Result<Capabilities>?>(null)
    val caps = _caps.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _message = MutableStateFlow<Pair<String, Boolean>?>(null)
    val message = _message.asStateFlow()

    fun loadCapabilities() = viewModelScope.launch { _caps.value = c.ai.capabilities() }

    fun generate(prompt: String, style: String, size: String) {
        if (_busy.value) return
        _busy.value = true
        _message.value = null
        viewModelScope.launch {
            try {
                c.ai.image(prompt.trim(), style, size)
                    .onSuccess { c.images.store(it, prompt.trim(), style, size) }
                    .onFailure { _message.value = (it.message ?: "No se pudo crear la imagen.") to false }
            } finally {
                _busy.value = false
            }
        }
    }

    fun saveToGallery(item: Creation) = viewModelScope.launch {
        _message.value = if (c.images.saveToGallery(item).isSuccess) {
            "Guardada en Imágenes/ANDRESP AI ULTRA." to true
        } else {
            "No se pudo guardar en la galería." to false
        }
    }

    fun delete(item: Creation) = viewModelScope.launch { c.images.delete(item) }
}

@Composable
fun StudioScreen(onBack: () -> Unit, onSettings: () -> Unit) {
    val vm = appViewModel { StudioViewModel(it) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val caps by vm.caps.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val creations by vm.creations.collectAsStateWithLifecycle()
    var prompt by rememberSaveable { mutableStateOf("") }
    var style by rememberSaveable { mutableStateOf(styles.first()) }
    var size by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf<Creation?>(null) }
    LaunchedEffect(settings.backendUrl, settings.backendToken) { if (settings.aiConfigured) vm.loadCapabilities() }

    ModuleScreen(Module.STUDIO.title, Module.STUDIO.icon, onBack) {
        val available = caps?.getOrNull()
        when {
            !settings.aiConfigured -> HudPanel {
                Note("Para crear imágenes necesitas conectar tu backend con un proveedor de imágenes.", NoteKind.WARN)
                NeonButton("Conectar IA", onSettings, icon = Glyph.Settings)
            }
            caps == null -> Note("Consultando qué admite tu backend…")
            available == null -> HudPanel {
                Note(caps?.exceptionOrNull()?.message ?: "El backend no responde.", NoteKind.WARN)
                NeonButton("Reintentar", { vm.loadCapabilities() }, icon = Glyph.Refresh, primary = false)
            }
            !available.images -> Note("Tu backend funciona, pero no tiene configurado un proveedor de imágenes. Añade IMAGE_API_KEY en el servidor.", NoteKind.WARN)
            else -> HudPanel(title = "Nueva imagen", highlighted = true) {
                val chosen = size.takeIf { it in available.sizes } ?: available.sizes.firstOrNull().orEmpty()
                HudField(prompt, { prompt = it.take(1500) }, "Describe la imagen", singleLine = false, minLines = 3)
                Note("Estilo")
                Choices(styles, style, { it }) { style = it }
                Note("Tamaño admitido por el proveedor")
                Choices(available.sizes, chosen, { it.replace("x", " × ") }) { size = it }
                NeonButton(if (busy) "Creando…" else "Crear imagen", { vm.generate(prompt, style, chosen) }, Modifier.fillMaxWidth(), Glyph.Studio, enabled = !busy && prompt.isNotBlank() && chosen.isNotEmpty())
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = fx.accent, trackColor = Palette.PanelHigh)
                    Note("Puede tardar un par de minutos. No salgas de IMAGE STUDIO.")
                }
            }
        }
        message?.let { (text, ok) -> Note(text, if (ok) NoteKind.GOOD else NoteKind.WARN) }

        Text("Tus creaciones", style = MaterialTheme.typography.titleLarge, color = Palette.White)
        if (creations.isEmpty()) Note("Las imágenes que crees quedarán guardadas aquí.")
        creations.forEach { item -> key(item.id) { CreationCard(item, { vm.saveToGallery(item) }) { deleting = item } } }
    }
    deleting?.let { d ->
        ConfirmDialog("¿Eliminar esta imagen?", "Se borra de la app. Las copias en tu galería se quedan.", "Eliminar", { vm.delete(d) }) { deleting = null }
    }
}

@Composable
private fun CreationCard(item: Creation, onSave: () -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    val images = LocalContainer.current.images
    val bitmap by produceState<Bitmap?>(null, item.id) { value = images.load(item, 1024) }
    val ratio = item.size.split("x").mapNotNull { it.toFloatOrNull() }.let { if (it.size == 2 && it[1] > 0) it[0] / it[1] else 1f }
    HudPanel {
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).clip(Cuts.Panel).background(Palette.PanelHigh), contentAlignment = Alignment.Center) {
            bitmap?.let { Image(it.asImageBitmap(), item.prompt, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Text(item.prompt, style = MaterialTheme.typography.bodyMedium, color = Palette.White, maxLines = 3)
        Text("${item.style}, ${item.size.replace("x", " × ")}", style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight)
        ButtonFlow {
            NeonButton("Guardar", onSave, icon = Glyph.Save)
            NeonButton("Compartir", { context.startActivity(images.shareIntent(item)) }, icon = Glyph.Share, primary = false)
            NeonButton("Eliminar", onDelete, primary = false)
        }
    }
}

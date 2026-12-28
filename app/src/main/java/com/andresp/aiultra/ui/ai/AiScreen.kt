package com.andresp.aiultra.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.AppSettings
import com.andresp.aiultra.data.ChatMessage
import com.andresp.aiultra.data.SystemRepository
import com.andresp.aiultra.domain.Format
import com.andresp.aiultra.domain.LocalGuide
import com.andresp.aiultra.ui.components.ButtonFlow
import com.andresp.aiultra.ui.components.Choice
import com.andresp.aiultra.ui.components.ConfirmDialog
import com.andresp.aiultra.ui.components.HudField
import com.andresp.aiultra.ui.components.ModuleScreen
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.components.glass
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.theme.fx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AiViewModel(private val c: AppContainer) : ViewModel() {
    val messages = c.db.chat().all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val settings = c.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    fun send(text: String, shareDevice: Boolean) {
        val question = text.trim()
        if (question.isEmpty() || _busy.value) return
        _busy.value = true
        _error.value = null
        viewModelScope.launch {
            try {
                add("user", question)
                if (!c.settings.settings.first().aiConfigured) {
                    add("local", localAnswer(question))
                } else {
                    val history = c.db.chat().recent(16).reversed().dropWhile { it.role != "user" }
                    val device = if (shareDevice) withContext(Dispatchers.IO) { describeDevice() } else null
                    c.ai.chat(history, device)
                        .onSuccess { add("assistant", it) }
                        .onFailure { _error.value = it.message }
                }
            } finally {
                _busy.value = false
            }
        }
    }

    fun clear() = viewModelScope.launch {
        c.db.chat().clear()
        _error.value = null
    }

    private suspend fun add(role: String, text: String) {
        c.db.chat().insert(ChatMessage(role = role, text = text, createdAt = System.currentTimeMillis()))
    }

    private fun localAnswer(question: String): String {
        val topic = LocalGuide.find(question)
            ?: return "No tengo una guía guardada sobre eso. Conecta tu backend en SETTINGS para que responda la IA. " +
                "Sin conexión puedo ayudarte con: " + LocalGuide.topics.joinToString(", ") { it.title } + "."
        return topic.title + "\n\n" + topic.body
    }

    private fun describeDevice(): String {
        val m = c.system.read()
        return "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, Android ${android.os.Build.VERSION.RELEASE}. " +
            "RAM en uso ${Format.percent(m.memUsed, m.memTotal)} % de ${Format.bytes(m.memTotal)}. " +
            "Batería ${m.batteryPercent ?: "?"} %, ${m.batteryTemp ?: "?"} °C. " +
            "Estado térmico: ${SystemRepository.thermalLabel(m.thermalStatus)}. " +
            "Libre ${Format.bytes(m.storageFree)}. Pantalla ${m.refreshHz.toInt()} Hz. Red: ${m.network}."
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiScreen(initialQuestion: String, onBack: () -> Unit, onSettings: () -> Unit) {
    val vm = appViewModel { AiViewModel(it) }
    val messages by vm.messages.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var draft by rememberSaveable { mutableStateOf(initialQuestion) }
    var shareDevice by rememberSaveable { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    val rows = messages.size + (if (busy) 1 else 0) + (if (error != null) 1 else 0)
    LaunchedEffect(rows) { if (rows > 0) list.animateScrollToItem(rows - 1) }

    ModuleScreen(Module.AI.title, Module.AI.icon, onBack, scroll = false) {
        if (!settings.aiConfigured) {
            Note("Modo sin conexión: respondo con guías guardadas, no con IA. Conecta tu backend para activar la IA.", NoteKind.WARN)
            NeonButton("Conectar IA", onSettings, icon = Glyph.Settings, primary = false)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (messages.isEmpty() && !busy) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("¿Qué quieres mejorar hoy?", style = MaterialTheme.typography.headlineMedium, color = Palette.White)
                        ButtonFlow {
                            listOf(
                                "Mi mira se pasa del objetivo en Free Fire",
                                "Tengo bajones de FPS",
                                "Controles para Call of Duty Mobile",
                                "¿Para qué sirve ADB?",
                            ).forEach { q -> Choice(q, false, { vm.send(q, shareDevice) }) }
                        }
                    }
                }
            }
            items(messages, key = { it.id }) { Bubble(it) }
            if (busy) item { Text("Pensando…", color = Palette.MetalLight, style = MaterialTheme.typography.bodyMedium) }
            error?.let { item { Note(it, NoteKind.WARN) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (settings.aiConfigured) Choice("Incluir datos del teléfono", shareDevice, { shareDevice = !shareDevice })
            if (messages.isNotEmpty()) Choice("Borrar chat", false, { confirmClear = true })
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudField(draft, { draft = it.take(2000) }, "Escribe tu pregunta", Modifier.weight(1f), singleLine = false, maxLines = 4)
            NeonButton("Enviar", {
                vm.send(draft, shareDevice)
                draft = ""
            }, enabled = draft.isNotBlank() && !busy)
        }
    }
    if (confirmClear) {
        ConfirmDialog("¿Borrar el chat?", "Se eliminarán todos los mensajes de este teléfono.", "Borrar", { vm.clear() }) { confirmClear = false }
    }
}

@Composable
private fun Bubble(message: ChatMessage) {
    val mine = message.role == "user"
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .padding(start = if (mine) 40.dp else 0.dp, end = if (mine) 0.dp else 24.dp)
                .glass(Cuts.Panel, if (mine) fx.accent else Palette.Metal, if (mine) fx.accentDeep else Palette.PanelHigh)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!mine) {
                Text(
                    if (message.role == "local") "Guía guardada (sin IA)" else "ANDRES AI",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (message.role == "local") Palette.Warn else fx.accent,
                )
            }
            SelectionContainer { Text(message.text, style = MaterialTheme.typography.bodyLarge, color = Palette.White) }
        }
    }
}

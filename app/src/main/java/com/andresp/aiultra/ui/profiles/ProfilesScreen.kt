package com.andresp.aiultra.ui.profiles

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.GameProfile
import com.andresp.aiultra.data.InstalledApp
import com.andresp.aiultra.data.TouchProfile
import com.andresp.aiultra.overlay.OverlayService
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
import com.andresp.aiultra.ui.gaming.AppRow
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.theme.Glyph
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProfilesViewModel(private val c: AppContainer) : ViewModel() {
    val games = c.db.games().all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val touch = c.db.touch().profiles().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)
    val apps = _apps.asStateFlow()

    init {
        viewModelScope.launch { _apps.value = c.apps.installed() }
    }

    fun save(p: GameProfile) = viewModelScope.launch { c.db.games().save(p) }
    fun delete(p: GameProfile) = viewModelScope.launch { c.db.games().delete(p) }

    fun launchGame(p: GameProfile): Boolean {
        val ok = c.apps.launch(p.packageName)
        if (ok) {
            c.scope.launch {
                c.settings.setLastGame(p.packageName)
                c.settings.setActiveProfile(p.touchProfileId)
            }
        }
        return ok
    }
}

@Composable
fun ProfilesScreen(onBack: () -> Unit) {
    val vm = appViewModel { ProfilesViewModel(it) }
    val context = LocalContext.current
    val games by vm.games.collectAsStateWithLifecycle()
    val touch by vm.touch.collectAsStateWithLifecycle()
    val apps by vm.apps.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<GameProfile?>(null) }
    var deleting by remember { mutableStateOf<GameProfile?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var allApps by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModuleScreen(Module.PROFILES.title, Module.PROFILES.icon, onBack) {
        error?.let { Note(it, NoteKind.WARN) }
        val edit = editing
        val list = games
        when {
            edit != null -> Editor(edit, touch, onSave = {
                vm.save(it)
                editing = null
            }, onCancel = { editing = null })

            picking -> HudPanel(title = "Elige un juego") {
                val shown = apps?.filter { allApps || it.isGame }
                if (shown == null) Note("Buscando apps…")
                if (shown != null && shown.isEmpty()) Note("No hay apps marcadas como juego.")
                shown?.forEach { app ->
                    AppRow(app) {
                        val existing = list?.firstOrNull { it.packageName == app.packageName }
                        editing = existing ?: GameProfile(app.packageName, app.label, touch.firstOrNull()?.id ?: 1L, openPanel = true, notes = "")
                        picking = false
                    }
                }
                ButtonFlow {
                    NeonButton(if (allApps) "Ver solo juegos" else "Ver todas las apps", { allApps = !allApps }, primary = false)
                    NeonButton("Cancelar", { picking = false }, primary = false)
                }
            }

            else -> {
                Note("Al jugar desde aquí se activa el perfil táctil que elegiste y, si quieres, se abre el panel flotante.")
                NeonButton("Nuevo perfil de juego", { picking = true }, icon = Glyph.Plus)
                if (list != null && list.isEmpty()) Note("Todavía no tienes perfiles.")
                list?.forEach { p ->
                    HudPanel(title = p.label) {
                        DataRow("Perfil táctil", touch.firstOrNull { it.id == p.touchProfileId }?.let { "${it.name} (X${it.x} Y${it.y})" } ?: "NORMAL")
                        DataRow("Panel flotante", if (p.openPanel) "Se abre al jugar" else "No se abre")
                        if (p.notes.isNotBlank()) DataRow("Notas", p.notes)
                        ButtonFlow {
                            NeonButton("Jugar", {
                                // El panel se inicia antes: Android no deja iniciarlo desde segundo plano.
                                error = when {
                                    p.openPanel && !OverlayService.start(context) -> "Falta el permiso de superposición. Actívalo en GAMING CONTROL."
                                    !vm.launchGame(p) -> "${p.label} no se pudo abrir. ¿Sigue instalado?"
                                    else -> null
                                }
                            }, icon = Glyph.Play)
                            NeonButton("Editar", { editing = p }, primary = false)
                            NeonButton("Eliminar", { deleting = p }, primary = false)
                        }
                    }
                }
            }
        }
    }
    deleting?.let { p ->
        ConfirmDialog("¿Eliminar el perfil de ${p.label}?", "El juego no se desinstala.", "Eliminar", { vm.delete(p) }) { deleting = null }
    }
}

@Composable
private fun Editor(profile: GameProfile, touch: List<TouchProfile>, onSave: (GameProfile) -> Unit, onCancel: () -> Unit) {
    var draft by remember(profile.packageName) { mutableStateOf(profile) }
    HudPanel(title = profile.label, highlighted = true) {
        Note("Perfil táctil")
        Choices(touch, touch.firstOrNull { it.id == draft.touchProfileId }, { it.name }) { draft = draft.copy(touchProfileId = it.id) }
        ToggleRow("Abrir el panel flotante al jugar", draft.openPanel, { draft = draft.copy(openPanel = it) })
        HudField(draft.notes, { draft = draft.copy(notes = it.take(500)) }, "Notas: sensibilidad, HUD, rol…", singleLine = false)
        ButtonFlow {
            NeonButton("Guardar", { onSave(draft) }, icon = Glyph.Save)
            NeonButton("Cancelar", onCancel, primary = false)
        }
    }
}

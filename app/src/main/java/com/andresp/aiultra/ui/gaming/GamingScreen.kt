package com.andresp.aiultra.ui.gaming

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.InstalledApp
import com.andresp.aiultra.data.KnownGames
import com.andresp.aiultra.domain.Format
import com.andresp.aiultra.overlay.OverlayService
import com.andresp.aiultra.ui.components.AdaptiveGrid
import com.andresp.aiultra.ui.components.ButtonFlow
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.MetricTile
import com.andresp.aiultra.ui.components.ModuleScreen
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.components.ToggleRow
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.nav.rememberResumeTick
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.touch.ReactionTest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class GamingViewModel(private val c: AppContainer) : ViewModel() {
    private val _apps = MutableStateFlow<List<InstalledApp>?>(null)
    val apps = _apps.asStateFlow()
    val metrics = c.system.metrics().stateIn(viewModelScope, SharingStarted.WhileSubscribed(3000), null)

    init {
        viewModelScope.launch { _apps.value = c.apps.installed() }
    }

    fun canDraw() = c.system.canDrawOverlays()
    fun canNotify() = c.system.canNotify()
    fun freeFire(): String? = c.apps.firstInstalled(KnownGames.freeFire)

    fun play(packageName: String): Boolean {
        val opened = c.apps.launch(packageName)
        if (opened) c.scope.launch { c.settings.setLastGame(packageName) }
        return opened
    }
}

@Composable
fun GamingScreen(onBack: () -> Unit, open: (Module) -> Unit) {
    val vm = appViewModel { GamingViewModel(it) }
    val context = LocalContext.current
    val apps by vm.apps.collectAsStateWithLifecycle()
    val metrics by vm.metrics.collectAsStateWithLifecycle()
    val panelOn by OverlayService.isRunning.collectAsStateWithLifecycle()
    val tick = rememberResumeTick()
    val canDraw = remember(tick) { vm.canDraw() }
    val freeFire = remember(tick) { vm.freeFire() }
    var showAll by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val startPanel = { if (!OverlayService.start(context)) error = "Android no permitió abrir el panel." }
    // El panel se abre aunque se rechace la notificación: solo cambia si se ve el aviso.
    val askNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { startPanel() }

    ModuleScreen(Module.GAMING.title, Module.GAMING.icon, onBack) {
        HudPanel(title = "Free Fire", highlighted = freeFire != null) {
            if (freeFire != null) {
                NeonButton("Abrir Free Fire", { if (!vm.play(freeFire)) error = "No se pudo abrir el juego." }, Modifier.fillMaxWidth(), Glyph.Play)
            } else {
                Note("Free Fire no está instalado en este teléfono.")
            }
        }
        error?.let { Note(it, NoteKind.WARN) }

        HudPanel(title = "Panel flotante") {
            if (canDraw) {
                ToggleRow(
                    "Mostrar sobre el juego",
                    panelOn,
                    { on ->
                        when {
                            !on -> OverlayService.stop(context)
                            Build.VERSION.SDK_INT >= 33 && !vm.canNotify() -> askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
                            else -> startPanel()
                        }
                    },
                    "Arrástralo a cualquier borde. El signo menos lo minimiza.",
                )
            } else {
                Note("Android exige que permitas a esta app mostrarse sobre otras. En la pantalla que se abre, busca ANDRES.P AI ULTRA y actívala.")
                NeonButton("Dar permiso", {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)))
                }, icon = Glyph.Panel)
            }
            Note("El panel solo muestra datos y accesos. No toca la pantalla por ti ni modifica el juego.")
        }

        metrics?.let { m ->
            AdaptiveGrid(
                listOf(
                    "RAM libre" to Format.bytes(m.memAvailable),
                    "Batería" to (m.batteryPercent?.let { "$it%" } ?: "—"),
                    "Temperatura" to (m.batteryTemp?.let { Format.one(it) + " °C" } ?: "—"),
                    "Pantalla" to "${m.refreshHz.toInt()} Hz",
                ),
                minCell = 140.dp,
            ) { (label, value), cell -> MetricTile(label, value, cell) }
        }

        ButtonFlow {
            NeonButton("Perfiles por juego", { open(Module.PROFILES) }, icon = Glyph.Profiles, primary = false)
            NeonButton("TOUCH FLOW", { open(Module.TOUCH) }, icon = Glyph.Touch, primary = false)
        }

        HudPanel(title = "Prueba de reacción") { ReactionTest() }

        HudPanel(title = if (showAll) "Todas las apps" else "Juegos instalados") {
            val list = apps
            val shown = list?.filter { showAll || it.isGame }.orEmpty()
            when {
                list == null -> Note("Buscando apps…")
                shown.isEmpty() -> Note("Android no marcó ninguna app como juego. Mira la lista completa.")
                else -> shown.forEach { app ->
                    AppRow(app) { if (!vm.play(app.packageName)) error = "No se pudo abrir ${app.label}." }
                }
            }
            NeonButton(if (showAll) "Ver solo juegos" else "Ver todas las apps", { showAll = !showAll }, primary = false)
        }
    }
}

@Composable
fun AppRow(app: InstalledApp, detail: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val icon = remember(app.packageName) { app.icon.asImageBitmap() }
        Image(icon, null, Modifier.size(40.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = MaterialTheme.typography.bodyLarge, color = Palette.White, maxLines = 1)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight)
        }
        Icon(Glyph.Next, null, Modifier.size(18.dp), tint = Palette.MetalLight)
    }
}

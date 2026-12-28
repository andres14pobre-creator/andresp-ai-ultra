package com.andresp.aiultra.ui.cleaner

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.andresp.aiultra.AppContainer
import com.andresp.aiultra.data.AppSize
import com.andresp.aiultra.data.FoundFile
import com.andresp.aiultra.data.InstalledApp
import com.andresp.aiultra.domain.Format
import com.andresp.aiultra.ui.components.ConfirmDialog
import com.andresp.aiultra.ui.components.DataRow
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.ModuleScreen
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.components.SegmentBar
import com.andresp.aiultra.ui.gaming.AppRow
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.appViewModel
import com.andresp.aiultra.ui.nav.rememberResumeTick
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CleanerState(
    val total: Long = 0,
    val free: Long = 0,
    val ownCache: Long = 0,
    val usageAccess: Boolean = false,
    val apps: List<InstalledApp>? = null,
    val sizes: Map<String, AppSize> = emptyMap(),
    val files: List<FoundFile>? = null,
    val scanning: Boolean = false,
    val message: String? = null,
)

class CleanerViewModel(private val c: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow(CleanerState())
    val state = _state.asStateFlow()

    fun refresh() = viewModelScope.launch {
        val (total, free) = withContext(Dispatchers.IO) { c.system.storage() }
        val cache = c.storage.ownCacheSize()
        val access = c.system.hasUsageAccess()
        _state.update { it.copy(total = total, free = free, ownCache = cache, usageAccess = access) }
        val apps = _state.value.apps ?: c.apps.installed()
        val sizes = if (access) c.apps.sizes(apps.map { it.packageName }) else emptyMap()
        _state.update { s -> s.copy(apps = apps.sortedByDescending { sizes[it.packageName]?.total ?: 0L }, sizes = sizes) }
    }

    fun clearOwnCache() = viewModelScope.launch {
        val freed = c.storage.clearOwnCache()
        _state.update { it.copy(message = "Se liberaron ${Format.bytes(freed)} de temporales de esta app.") }
        refresh()
    }

    fun scan(tree: Uri) = viewModelScope.launch {
        _state.update { it.copy(scanning = true, files = null, message = null) }
        val files = runCatching { c.storage.largestFiles(tree) }.getOrNull()
        _state.update { it.copy(scanning = false, files = files, message = if (files == null) "No se pudo leer esa carpeta." else null) }
    }

    fun delete(file: FoundFile) = viewModelScope.launch {
        val ok = c.storage.delete(file)
        _state.update { s ->
            s.copy(
                files = if (ok) s.files?.filter { it.uri != file.uri } else s.files,
                message = if (ok) "Se eliminó ${file.name}." else "Android no permitió eliminar ${file.name}.",
            )
        }
        refresh()
    }

    fun openApp(packageName: String) = c.apps.openAppSettings(packageName)
}

@Composable
fun CleanerScreen(onBack: () -> Unit) {
    val vm = appViewModel { CleanerViewModel(it) }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val tick = rememberResumeTick()
    LaunchedEffect(tick) { vm.refresh() }
    var deleting by remember { mutableStateOf<FoundFile?>(null) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> if (uri != null) vm.scan(uri) }

    ModuleScreen(Module.CLEANER.title, Module.CLEANER.icon, onBack) {
        HudPanel(title = "Espacio del teléfono", highlighted = true) {
            val used = Format.percent(s.total - s.free, s.total)
            SegmentBar(used / 100f)
            DataRow("Libre", "${Format.bytes(s.free)} de ${Format.bytes(s.total)}")
            advice(s).forEach { Note(it) }
        }
        s.message?.let { Note(it, NoteKind.GOOD) }

        HudPanel(title = "Temporales de esta app") {
            DataRow("Ocupan", Format.bytes(s.ownCache))
            NeonButton("Limpiar temporales", { vm.clearOwnCache() }, icon = Glyph.Cleaner, enabled = s.ownCache > 0)
            Note("Android solo deja que cada app borre sus propios temporales. Para otras, tócalas en la lista y usa Borrar caché en sus ajustes.")
        }

        HudPanel(title = "Archivos grandes de una carpeta") {
            Note("Elige una carpeta, por ejemplo una de Documentos o Películas. La app solo verá esa carpeta.")
            NeonButton(if (s.scanning) "Buscando…" else "Elegir carpeta", { picker.launch(null) }, enabled = !s.scanning)
            s.files?.let { files ->
                if (files.isEmpty()) Note("Esa carpeta no tiene archivos.")
                files.forEach { file ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(file.name, style = MaterialTheme.typography.bodyMedium, color = Palette.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(Format.bytes(file.size), style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight)
                        }
                        IconButton(onClick = { deleting = file }) { Icon(Glyph.Cleaner, "Eliminar ${file.name}", tint = Palette.White) }
                    }
                }
            }
        }

        HudPanel(title = "Aplicaciones instaladas") {
            if (!s.usageAccess) {
                Note("Para ver cuánto ocupa cada app, activa el acceso a datos de uso de ANDRES.P AI ULTRA.")
                NeonButton("Activar acceso", { runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) } }, primary = false)
            }
            val apps = s.apps
            if (apps == null) Note("Buscando apps…")
            (if (showAll) apps else apps?.take(12))?.forEach { app ->
                val size = s.sizes[app.packageName]
                AppRow(app, size?.let { "${Format.bytes(it.total)}, caché ${Format.bytes(it.cacheBytes)}" }) { vm.openApp(app.packageName) }
            }
            if (apps != null && apps.size > 12) {
                NeonButton(if (showAll) "Ver menos" else "Ver las ${apps.size} apps", { showAll = !showAll }, primary = false)
            }
        }
    }
    deleting?.let { f ->
        ConfirmDialog("¿Eliminar ${f.name}?", "Se borrarán ${Format.bytes(f.size)} de tu teléfono. No se puede deshacer.", "Eliminar", { vm.delete(f) }) { deleting = null }
    }
}

/** Consejos basados solo en datos medidos. */
private fun advice(s: CleanerState): List<String> {
    if (s.total == 0L) return emptyList()
    val tips = mutableListOf<String>()
    val freePct = Format.percent(s.free, s.total)
    tips += if (freePct < 10) "Queda un $freePct % libre. Por debajo del 10 % el teléfono puede ir más lento." else "Tienes un $freePct % libre: no hace falta limpiar con urgencia."
    val topCache = s.sizes.entries.maxByOrNull { it.value.cacheBytes }
    if (topCache != null && topCache.value.cacheBytes > 200L * 1024 * 1024) {
        val label = s.apps?.firstOrNull { it.packageName == topCache.key }?.label ?: topCache.key
        tips += "$label es la app con más caché: ${Format.bytes(topCache.value.cacheBytes)}."
    }
    return tips
}

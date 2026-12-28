package com.andresp.aiultra.ui.androidpro

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.andresp.aiultra.data.KnownGames
import com.andresp.aiultra.data.SystemRepository
import com.andresp.aiultra.ui.components.ButtonFlow
import com.andresp.aiultra.ui.components.Choices
import com.andresp.aiultra.ui.components.DataRow
import com.andresp.aiultra.ui.components.HudPanel
import com.andresp.aiultra.ui.components.ModuleScreen
import com.andresp.aiultra.ui.components.NeonButton
import com.andresp.aiultra.ui.components.Note
import com.andresp.aiultra.ui.components.NoteKind
import com.andresp.aiultra.ui.components.glass
import com.andresp.aiultra.ui.nav.LocalContainer
import com.andresp.aiultra.ui.nav.Module
import com.andresp.aiultra.ui.nav.rememberResumeTick
import com.andresp.aiultra.ui.theme.Cuts
import com.andresp.aiultra.ui.theme.Glyph
import com.andresp.aiultra.ui.theme.Mono
import com.andresp.aiultra.ui.theme.Palette
import com.andresp.aiultra.ui.touch.TouchDiagnostics

private enum class ProTab(val label: String) { INFO("Dispositivo"), SCREEN("Pantalla"), TOUCH("Táctil"), PERMISSIONS("Permisos"), ADB("ADB") }

@Composable
fun AndroidProScreen(onBack: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(ProTab.INFO) }
    ModuleScreen(Module.ANDROID_PRO.title, Module.ANDROID_PRO.icon, onBack) {
        Choices(ProTab.entries, tab, { it.label }) { tab = it }
        when (tab) {
            ProTab.INFO -> DeviceInfo()
            ProTab.SCREEN -> ScreenInfo()
            ProTab.TOUCH -> TouchDiagnostics()
            ProTab.PERMISSIONS -> PermissionsPanel()
            ProTab.ADB -> AdbPanel()
        }
    }
}

@Composable
private fun DeviceInfo() {
    HudPanel(title = "Teléfono") {
        DataRow("Fabricante", Build.MANUFACTURER)
        DataRow("Modelo", Build.MODEL)
        DataRow("Nombre interno", Build.DEVICE)
        if (Build.VERSION.SDK_INT >= 31) DataRow("Chip", "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}")
        DataRow("Placa", Build.HARDWARE)
        DataRow("Arquitecturas", Build.SUPPORTED_ABIS.joinToString())
    }
    HudPanel(title = "Android") {
        DataRow("Versión", Build.VERSION.RELEASE)
        DataRow("Nivel de API", "${Build.VERSION.SDK_INT}")
        DataRow("Parche de seguridad", Build.VERSION.SECURITY_PATCH)
        DataRow("Compilación", Build.DISPLAY)
        DataRow("Núcleo Linux", System.getProperty("os.version") ?: "No disponible")
    }
}

@Composable
private fun ScreenInfo() {
    val context = LocalContext.current
    val display = LocalContainer.current.system.display()
    val metrics = context.resources.displayMetrics
    var pixelTest by remember { mutableStateOf(false) }
    HudPanel(title = "Pantalla") {
        val mode = display?.mode
        DataRow("Resolución", mode?.let { "${it.physicalWidth} × ${it.physicalHeight}" } ?: "No disponible")
        DataRow("Densidad", "${metrics.densityDpi} dpi")
        DataRow("Frecuencia actual", display?.let { "%.1f Hz".format(it.refreshRate) } ?: "No disponible")
        DataRow(
            "Frecuencias admitidas",
            display?.supportedModes?.map { it.refreshRate.toInt() }?.distinct()?.sorted()?.joinToString { "$it Hz" } ?: "No disponible",
        )
        DataRow("HDR", if (display?.isHdr == true) "Compatible" else "No indicado por Android")
        DataRow("Color amplio", if (display?.isWideColorGamut == true) "Sí" else "No")
        NeonButton("Buscar píxeles muertos", { pixelTest = true }, icon = Glyph.AndroidPro)
    }
    if (pixelTest) PixelTest { pixelTest = false }
}

@Composable
private fun PixelTest(onClose: () -> Unit) {
    val colors = listOf(Color.Red, Color.Green, Color.Blue, Color.White, Color.Black)
    var index by remember { mutableIntStateOf(0) }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(
            Modifier.fillMaxSize().background(colors[index]).clickable(onClickLabel = "Siguiente color") {
                if (index == colors.lastIndex) onClose() else index++
            },
            contentAlignment = Alignment.Center,
        ) {
            if (index == 0) Text("Toca para cambiar de color y busca puntos raros", color = Palette.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Compartido con SETTINGS. */
@Composable
fun PermissionsPanel() {
    val context = LocalContext.current
    val system = LocalContainer.current.system
    val tick = rememberResumeTick()
    val app = Uri.parse("package:" + context.packageName)
    HudPanel(title = "Permisos") {
        PermissionRow("Mostrar sobre otras apps", "Para el panel flotante", remember(tick) { system.canDrawOverlays() }) {
            context.open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, app))
        }
        PermissionRow("Notificaciones", "Para ver y cerrar el panel desde el aviso", remember(tick) { system.canNotify() }) {
            context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
        }
        PermissionRow("Acceso a datos de uso", "Para ver cuánto ocupa cada app", remember(tick) { system.hasUsageAccess() }) {
            context.open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }
        PermissionRow("Ajustes protegidos", "Opcional. Solo se concede por ADB, desde la pestaña ADB de ANDROID PRO", remember(tick) { system.hasSecureSettings() }, null)
    }
}

@Composable
private fun PermissionRow(name: String, why: String, granted: Boolean, onOpen: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = Palette.White)
            Text(why, style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight)
        }
        if (granted || onOpen == null) {
            Text(if (granted) "Concedido" else "Sin conceder", style = MaterialTheme.typography.labelLarge, color = if (granted) Palette.Good else Palette.MetalLight)
        } else {
            NeonButton("Activar", onOpen, primary = false)
        }
    }
}

@Composable
private fun AdbPanel() {
    val context = LocalContext.current
    val container = LocalContainer.current
    val system = container.system
    val tick = rememberResumeTick()
    val state = remember(tick) { system.debugState() }

    HudPanel(title = "Estado de depuración") {
        DataRow("Opciones de desarrollador", onOff(state.developerOptions))
        DataRow("Depuración USB", onOff(state.usb))
        DataRow("Depuración inalámbrica", state.wireless?.let { onOff(it) } ?: "Este teléfono no lo informa")
        if (state.usb || state.wireless == true) Note("Desactívala cuando no la uses.", NoteKind.WARN)
    }

    HudPanel(title = "Activar depuración inalámbrica (Android 11 o superior)") {
        listOf(
            "En Acerca del teléfono, toca 7 veces Número de compilación.",
            "Abre Opciones de desarrollador y activa Depuración inalámbrica. Tu ordenador debe estar en la misma red Wi-Fi.",
            "Entra en Depuración inalámbrica y elige Vincular dispositivo con código. Verás una IP con puerto y un código.",
            "En el ordenador ejecuta adb pair con esa IP y ese puerto, y escribe el código.",
            "Vuelve atrás: la pantalla muestra otra IP con puerto. Úsala con adb connect.",
        ).forEachIndexed { i, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${i + 1}", style = MaterialTheme.typography.titleMedium.copy(fontFamily = Mono), color = MaterialTheme.colorScheme.primary)
                Text(step, style = MaterialTheme.typography.bodyMedium, color = Palette.White)
            }
        }
        Command("Vincular", "adb pair IP:PUERTO")
        Command("Conectar", "adb connect IP:PUERTO")
        ButtonFlow {
            NeonButton("Acerca del teléfono", { context.open(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }, primary = false)
            NeonButton("Opciones de desarrollador", { context.open(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }, primary = false)
        }
    }

    val game = remember(tick) { container.apps.firstInstalled(KnownGames.freeFire + KnownGames.codm) ?: KnownGames.FREE_FIRE }
    HudPanel(title = "Comandos desde tu ordenador") {
        Note("Son de lectura, salvo el permiso opcional. Esta app no los ejecuta por ti.")
        Command("Fotogramas del juego", "adb shell dumpsys gfxinfo $game")
        Command("Memoria del juego", "adb shell dumpsys meminfo $game")
        Command("Temperaturas", "adb shell dumpsys thermalservice")
        Command("Procesos con más CPU", "adb shell top -n 1 -m 10")
        Command("Dar permiso de ajustes protegidos", "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS")
        Command("Quitar ese permiso", "adb shell pm revoke ${context.packageName} android.permission.WRITE_SECURE_SETTINGS")
        Note("Los juegos hechos con Unity dibujan por su cuenta, así que gfxinfo puede salir vacío.")
    }

    AnimationScale(system, remember(tick) { system.hasSecureSettings() })
}

@Composable
private fun AnimationScale(system: SystemRepository, granted: Boolean) = HudPanel(title = "Velocidad de animaciones de Android") {
    var scale by remember { mutableFloatStateOf(system.animationScale()) }
    var error by remember { mutableStateOf(false) }
    DataRow("Escala actual", "${scale}x")
    if (granted) {
        Choices(listOf(0f, 0.5f, 1f), scale, { if (it == 0f) "Sin animaciones" else "${it}x" }) {
            error = system.setAnimationScale(it).isFailure
            scale = system.animationScale()
        }
        if (error) Note("Android rechazó el cambio.", NoteKind.WARN)
        Note("Cambia un ajuste real del sistema. Hace que los menús se sientan más rápidos; no aumenta los FPS del juego.")
    } else {
        Note("Para cambiarla desde aquí, concede el permiso de ajustes protegidos con el comando de arriba. También puedes hacerlo a mano en Opciones de desarrollador.")
    }
}

@Composable
private fun Command(label: String, command: String) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().glass(Cuts.Button, Palette.Metal).padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Palette.MetalLight)
            Text(command, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = Mono), color = Palette.White)
        }
        IconButton(onClick = { context.copy(command) }) { Icon(Glyph.Copy, "Copiar: $label", tint = Palette.White) }
    }
}

private fun onOff(value: Boolean) = if (value) "Activada" else "Desactivada"

private fun Context.copy(text: String) {
    getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("comando", text))
    // Desde Android 13 el sistema ya muestra su propio aviso.
    if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, "Copiado", Toast.LENGTH_SHORT).show()
}

private fun Context.open(intent: Intent) {
    if (this !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { startActivity(intent) }.isFailure) {
        Toast.makeText(this, "Este teléfono no tiene esa pantalla", Toast.LENGTH_SHORT).show()
    }
}

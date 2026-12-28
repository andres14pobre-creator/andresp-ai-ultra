package com.andresp.aiultra.data

import android.Manifest
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.os.storage.StorageManager
import android.provider.Settings
import android.view.Display
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

/** Los campos nulos significan "Android no lo permite leer aquí". Nunca se rellenan con estimaciones. */
data class Metrics(
    val memTotal: Long,
    val memAvailable: Long,
    val memLow: Boolean,
    val coreCount: Int,
    /** Frecuencia actual por núcleo en MHz. */
    val coreMhz: List<Int?>,
    val batteryPercent: Int?,
    val batteryTemp: Float?,
    val batteryVolts: Float?,
    val charging: Boolean,
    val thermalStatus: Int,
    val storageTotal: Long,
    val storageFree: Long,
    val refreshHz: Float,
    val network: String,
    val networkValidated: Boolean,
) {
    val memUsed: Long get() = memTotal - memAvailable
}

data class DebugState(val developerOptions: Boolean, val usb: Boolean, val wireless: Boolean?)

class SystemRepository(private val context: Context) {

    fun metrics(periodMs: Long = 1500): Flow<Metrics> = flow {
        while (true) {
            emit(read())
            delay(periodMs)
        }
    }.flowOn(Dispatchers.IO)

    fun read(): Metrics {
        val mem = ActivityManager.MemoryInfo()
        context.service<ActivityManager>().getMemoryInfo(mem)

        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val temp = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val volts = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0

        val (total, free) = storage()
        val cores = Runtime.getRuntime().availableProcessors()
        val net = network()
        return Metrics(
            memTotal = mem.totalMem,
            memAvailable = mem.availMem,
            memLow = mem.lowMemory,
            coreCount = cores,
            coreMhz = (0 until cores).map { coreFrequency(it) },
            batteryPercent = if (level >= 0 && scale > 0) level * 100 / scale else null,
            batteryTemp = if (temp > 0) temp / 10f else null,
            batteryVolts = if (volts > 0) volts / 1000f else null,
            charging = plugged != 0,
            thermalStatus = context.service<PowerManager>().currentThermalStatus,
            storageTotal = total,
            storageFree = free,
            refreshHz = display()?.refreshRate ?: 0f,
            network = net.first,
            networkValidated = net.second,
        )
    }

    fun display(): Display? =
        context.service<DisplayManager>().getDisplay(Display.DEFAULT_DISPLAY)

    fun storage(): Pair<Long, Long> = runCatching {
        val stats = context.service<StorageStatsManager>()
        stats.getTotalBytes(StorageManager.UUID_DEFAULT) to stats.getFreeBytes(StorageManager.UUID_DEFAULT)
    }.getOrDefault(0L to 0L)

    /** Muchos fabricantes dejan leer este archivo; otros lo bloquean y entonces devuelve null. */
    private fun coreFrequency(core: Int): Int? = runCatching {
        File("/sys/devices/system/cpu/cpu$core/cpufreq/scaling_cur_freq").readText().trim().toInt() / 1000
    }.getOrNull()

    private fun network(): Pair<String, Boolean> {
        val cm = context.service<ConnectivityManager>()
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "Sin conexión" to false
        val name = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Datos móviles"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Otra red"
        }
        return name to caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** Tiempo real de apertura TCP, en ms. No es el ping de tu servidor de juego. */
    suspend fun tcpLatency(host: String, port: Int = 443): Result<List<Long>> = withContext(Dispatchers.IO) {
        runCatching {
            (1..5).map {
                val start = SystemClock.elapsedRealtimeNanos()
                Socket().use { s -> s.connect(InetSocketAddress(host, port), 3000) }
                (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000
            }
        }
    }

    // --- Permisos ---

    fun canDrawOverlays(): Boolean = Settings.canDrawOverlays(context)

    fun canNotify(): Boolean = Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun hasUsageAccess(): Boolean {
        val ops = context.service<AppOpsManager>()
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun hasSecureSettings(): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    // --- Depuración y ajustes protegidos ---

    fun debugState(): DebugState {
        val cr = context.contentResolver
        return DebugState(
            developerOptions = Settings.Global.getInt(cr, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1,
            usb = Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, 0) == 1,
            wireless = runCatching { Settings.Global.getInt(cr, "adb_wifi_enabled") == 1 }.getOrNull(),
        )
    }

    fun animationScale(): Float =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)

    /** Requiere WRITE_SECURE_SETTINGS, que solo se puede conceder por ADB. */
    fun setAnimationScale(scale: Float): Result<Unit> = runCatching {
        val cr = context.contentResolver
        listOf(
            Settings.Global.WINDOW_ANIMATION_SCALE,
            Settings.Global.TRANSITION_ANIMATION_SCALE,
            Settings.Global.ANIMATOR_DURATION_SCALE,
        ).forEach { Settings.Global.putFloat(cr, it, scale) }
    }

    companion object {
        fun thermalLabel(status: Int): String = when (status) {
            PowerManager.THERMAL_STATUS_NONE -> "Normal"
            PowerManager.THERMAL_STATUS_LIGHT -> "Leve"
            PowerManager.THERMAL_STATUS_MODERATE -> "Moderado"
            PowerManager.THERMAL_STATUS_SEVERE -> "Alto: rendimiento limitado"
            PowerManager.THERMAL_STATUS_CRITICAL -> "Crítico"
            PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergencia"
            PowerManager.THERMAL_STATUS_SHUTDOWN -> "Apagado inminente"
            else -> "Desconocido"
        }
    }
}

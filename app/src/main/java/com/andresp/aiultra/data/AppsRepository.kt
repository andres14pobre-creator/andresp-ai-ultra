package com.andresp.aiultra.data

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Process
import android.os.storage.StorageManager
import android.provider.Settings
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledApp(
    val packageName: String,
    val label: String,
    val isGame: Boolean,
    val isSystem: Boolean,
    val icon: Bitmap,
)

data class AppSize(val appBytes: Long, val dataBytes: Long, val cacheBytes: Long) {
    /** Android ya incluye la caché dentro de los datos. */
    val total: Long get() = appBytes + dataBytes
}

object KnownGames {
    const val FREE_FIRE = "com.dts.freefireth"
    const val FREE_FIRE_MAX = "com.dts.freefiremax"
    val freeFire = listOf(FREE_FIRE, FREE_FIRE_MAX)
    val codm = listOf("com.activision.callofduty.shooter", "com.garena.game.codm")
    val all = (freeFire + codm).toSet()
}

class AppsRepository(private val context: Context) {
    private val pm = context.packageManager

    suspend fun installed(): List<InstalledApp> = withContext(Dispatchers.IO) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(intent, 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { info ->
                InstalledApp(
                    packageName = info.packageName,
                    label = pm.getApplicationLabel(info).toString(),
                    isGame = info.category == ApplicationInfo.CATEGORY_GAME || info.packageName in KnownGames.all,
                    isSystem = info.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                    icon = pm.getApplicationIcon(info).toBitmap(96, 96),
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    fun firstInstalled(candidates: List<String>): String? =
        candidates.firstOrNull { it.isNotBlank() && pm.getLaunchIntentForPackage(it) != null }

    /** Devuelve false si la app no está instalada o no se puede abrir. */
    fun launch(packageName: String): Boolean {
        val intent = pm.getLaunchIntentForPackage(packageName) ?: return false
        return runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }

    /** Pantalla de Android donde el usuario puede borrar la caché de esa app. */
    fun openAppSettings(packageName: String) {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Necesita el acceso especial a datos de uso. */
    suspend fun sizes(packages: List<String>): Map<String, AppSize> = withContext(Dispatchers.IO) {
        val stats = context.service<StorageStatsManager>()
        val user = Process.myUserHandle()
        packages.mapNotNull { pkg ->
            runCatching {
                val s = stats.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, user)
                pkg to AppSize(s.appBytes, s.dataBytes, s.cacheBytes)
            }.getOrNull()
        }.toMap()
    }
}

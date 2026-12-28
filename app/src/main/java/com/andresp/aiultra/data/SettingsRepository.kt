package com.andresp.aiultra.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("ajustes")

enum class ThemeVariant(val label: String) {
    ELECTRIC("Rojo eléctrico"),
    CRIMSON("Carmesí oscuro"),
    CONTRAST("Alto contraste"),
}

data class AppSettings(
    val theme: ThemeVariant = ThemeVariant.ELECTRIC,
    val glow: Float = 0.7f,
    val animations: Boolean = true,
    val panelOnRight: Boolean = true,
    /** Altura del panel: 0 arriba, 1 abajo. */
    val panelY: Float = 0.3f,
    val backendUrl: String = "",
    val backendToken: String = "",
    val activeProfileId: Long = 1L,
    val lastGame: String = "",
) {
    val aiConfigured: Boolean get() = backendUrl.isNotBlank()
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val theme = stringPreferencesKey("theme")
        val glow = floatPreferencesKey("glow")
        val animations = booleanPreferencesKey("animations")
        val panelRight = booleanPreferencesKey("panel_right")
        val panelY = floatPreferencesKey("panel_y")
        val url = stringPreferencesKey("backend_url")
        val token = stringPreferencesKey("backend_token")
        val profile = longPreferencesKey("active_profile")
        val originalDensity = intPreferencesKey("original_density")
        val lastGame = stringPreferencesKey("last_game")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { p ->
        val d = AppSettings()
        AppSettings(
            theme = ThemeVariant.entries.firstOrNull { it.name == p[Keys.theme] } ?: d.theme,
            glow = p[Keys.glow] ?: d.glow,
            animations = p[Keys.animations] ?: d.animations,
            panelOnRight = p[Keys.panelRight] ?: d.panelOnRight,
            panelY = p[Keys.panelY] ?: d.panelY,
            backendUrl = p[Keys.url] ?: d.backendUrl,
            backendToken = p[Keys.token] ?: d.backendToken,
            activeProfileId = p[Keys.profile] ?: d.activeProfileId,
            lastGame = p[Keys.lastGame] ?: d.lastGame,
        )
    }

    /** Densidad previa a cualquier cambio de esta app. Sobrevive a "Restaurar preferencias". */
    val originalDensity: Flow<Int?> = context.dataStore.data.map { it[Keys.originalDensity] }
    suspend fun setOriginalDensity(dpi: Int) = context.dataStore.edit { it[Keys.originalDensity] = dpi }

    suspend fun setTheme(value: ThemeVariant) = context.dataStore.edit { it[Keys.theme] = value.name }
    suspend fun setGlow(value: Float) = context.dataStore.edit { it[Keys.glow] = value.coerceIn(0f, 1f) }
    suspend fun setAnimations(value: Boolean) = context.dataStore.edit { it[Keys.animations] = value }
    suspend fun setPanelPosition(right: Boolean, y: Float) = context.dataStore.edit {
        it[Keys.panelRight] = right
        it[Keys.panelY] = y.coerceIn(0f, 1f)
    }
    suspend fun setBackend(url: String, token: String) = context.dataStore.edit {
        it[Keys.url] = url.trim().trimEnd('/')
        it[Keys.token] = token.trim()
    }
    suspend fun setActiveProfile(id: Long) = context.dataStore.edit { it[Keys.profile] = id }
    suspend fun setLastGame(packageName: String) = context.dataStore.edit { it[Keys.lastGame] = packageName }
    suspend fun reset() = context.dataStore.edit {
        val density = it[Keys.originalDensity]
        it.clear()
        if (density != null) it[Keys.originalDensity] = density
    }
}

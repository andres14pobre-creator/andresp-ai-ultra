package com.andresp.aiultra

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andresp.aiultra.data.AppSettings
import com.andresp.aiultra.ui.nav.AppNav
import com.andresp.aiultra.ui.nav.LocalContainer
import com.andresp.aiultra.ui.theme.AndresTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        val container = (application as AndresApp).container
        setContent {
            val settings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
            CompositionLocalProvider(LocalContainer provides container) {
                AndresTheme(settings) { AppNav() }
            }
        }
    }
}

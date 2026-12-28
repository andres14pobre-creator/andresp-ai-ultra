package com.andresp.aiultra.overlay

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.andresp.aiultra.AndresApp
import com.andresp.aiultra.MainActivity
import com.andresp.aiultra.R
import com.andresp.aiultra.data.AppSettings
import com.andresp.aiultra.data.service
import com.andresp.aiultra.ui.theme.AndresTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.hypot

/**
 * Panel flotante sobre otras apps. Solo muestra información y accesos: no lee la pantalla,
 * no toca el juego y no usa accesibilidad.
 */
class OverlayService : LifecycleService(), SavedStateRegistryOwner {

    private val stateController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = stateController.savedStateRegistry

    private lateinit var windows: WindowManager
    private var root: DragLayout? = null
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply { gravity = Gravity.TOP or Gravity.START }

    private val container get() = (application as AndresApp).container

    override fun onCreate() {
        stateController.performRestore(null)
        super.onCreate()
        windows = service()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        startAsForeground()
        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (root == null) showPanel()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        service<NotificationManager>().createNotificationChannel(
            NotificationChannel(CHANNEL, "Panel flotante", NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, stopIntent(this), PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Panel flotante activo")
            .setContentText("Toca para abrir ANDRES.P AI ULTRA")
            .setContentIntent(open)
            .addAction(0, "Cerrar panel", stop)
            .setOngoing(true)
            .build()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, NOTIFICATION, notification, type)
    }

    private fun showPanel() {
        val layout = DragLayout(this)
        root = layout
        layout.setViewTreeLifecycleOwner(this)
        layout.setViewTreeSavedStateRegistryOwner(this)
        val compose = ComposeView(this)
        compose.setContent {
            val settings by container.settings.settings.collectAsState(AppSettings())
            AndresTheme(settings) {
                OverlayPanel(
                    container = container,
                    onOpenApp = {
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    },
                    onClose = { stopSelf() },
                )
            }
        }
        layout.addView(compose)
        // Al minimizar o ampliar cambia el tamaño: se vuelve a pegar a su borde.
        layout.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) layout.post { snapToEdge(save = false) }
        }
        lifecycleScope.launch {
            val s = container.settings.settings.first()
            val screen = screenSize()
            params.x = if (s.panelOnRight) screen.x else 0
            params.y = (s.panelY * screen.y).toInt()
            if (root === layout) {
                windows.addView(layout, params)
                running.value = true
            }
        }
    }

    private fun screenSize(): Point {
        if (Build.VERSION.SDK_INT >= 30) {
            val b = windows.currentWindowMetrics.bounds
            return Point(b.width(), b.height())
        }
        @Suppress("DEPRECATION")
        return Point().also { windows.defaultDisplay.getRealSize(it) }
    }

    private fun moveBy(dx: Int, dy: Int) {
        val view = root ?: return
        val screen = screenSize()
        params.x = (params.x + dx).coerceIn(0, (screen.x - view.width).coerceAtLeast(0))
        params.y = (params.y + dy).coerceIn(0, (screen.y - view.height).coerceAtLeast(0))
        if (view.parent != null) windows.updateViewLayout(view, params)
    }

    private fun snapToEdge(save: Boolean) {
        val view = root ?: return
        val screen = screenSize()
        val right = params.x + view.width / 2 > screen.x / 2
        params.x = if (right) (screen.x - view.width).coerceAtLeast(0) else 0
        moveBy(0, 0)
        if (save) {
            val y = params.y / screen.y.coerceAtLeast(1).toFloat()
            container.scope.launch { container.settings.setPanelPosition(right, y) }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        root?.post { snapToEdge(save = false) }
    }

    override fun onDestroy() {
        root?.let { if (it.parent != null) windows.removeView(it) }
        root = null
        running.value = false
        super.onDestroy()
    }

    /**
     * Distingue tocar de arrastrar usando coordenadas de pantalla. Con coordenadas locales
     * el panel temblaría, porque la ventana se mueve bajo el dedo.
     */
    private inner class DragLayout(context: Context) : FrameLayout(context) {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var startX = 0f
        private var startY = 0f
        private var lastX = 0f
        private var lastY = 0f

        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.rawX
                startY = ev.rawY
                lastX = startX
                lastY = startY
                false
            }
            MotionEvent.ACTION_MOVE -> {
                val drag = hypot(ev.rawX - startX, ev.rawY - startY) > slop
                if (drag) {
                    lastX = ev.rawX
                    lastY = ev.rawY
                }
                drag
            }
            else -> false
        }

        // Compose pide no interceptar en algunos gestos; aquí mover el panel tiene prioridad.
        override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) = Unit

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    moveBy((ev.rawX - lastX).toInt(), (ev.rawY - lastY).toInt())
                    lastX = ev.rawX
                    lastY = ev.rawY
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> snapToEdge(save = true)
            }
            return true
        }
    }

    companion object {
        private const val CHANNEL = "panel"
        private const val NOTIFICATION = 10
        private const val ACTION_STOP = "com.andresp.aiultra.CERRAR_PANEL"
        private val running = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = running.asStateFlow()

        private fun stopIntent(context: Context) = Intent(context, OverlayService::class.java).setAction(ACTION_STOP)

        /** Devuelve false si falta el permiso de superposición. */
        fun start(context: Context): Boolean {
            if (!Settings.canDrawOverlays(context)) return false
            return runCatching { context.startForegroundService(Intent(context, OverlayService::class.java)) }.isSuccess
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OverlayService::class.java))
        }
    }
}

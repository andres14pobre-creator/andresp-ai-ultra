package com.andresp.aiultra.overlay

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.andresp.aiultra.AndresApp
import com.andresp.aiultra.MainActivity
import com.andresp.aiultra.R
import com.andresp.aiultra.data.service
import io.github.muntashirakon.adb.android.AdbMdns
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pide el código de vinculación en una notificación. La ventana de Android que muestra el código
 * se cierra al cambiar de app, así que hay que poder escribirlo sin salir de ella.
 */
class PairingService : LifecycleService() {
    private var mdns: AdbMdns? = null
    private var timeout: Job? = null
    private var working = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        service<NotificationManager>().createNotificationChannel(
            NotificationChannel(CHANNEL, "Vincular depuración inalámbrica", NotificationManager.IMPORTANCE_HIGH),
        )
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        val code = intent?.let { RemoteInput.getResultsFromIntent(it) }?.getCharSequence(KEY_CODE)?.filter { it.isDigit() }?.toString()
        val host = intent?.getStringExtra(EXTRA_HOST)
        val port = intent?.getIntExtra(EXTRA_PORT, 0) ?: 0
        if (code != null && host != null && port > 0) {
            ServiceCompat.startForeground(this, ID, build("Vinculando…", "Un momento").build(), type)
            pair(host, port, code)
        } else {
            ServiceCompat.startForeground(
                this, ID,
                build("Esperando el código", "Abre Depuración inalámbrica > Vincular dispositivo con código").build(), type,
            )
            search()
        }
        return START_NOT_STICKY
    }

    private fun search() {
        mdns?.stop()
        mdns = AdbMdns(applicationContext, AdbMdns.SERVICE_TYPE_TLS_PAIRING) { host, port ->
            val address = host?.hostAddress
            if (address != null && port > 0 && !working) askCode(address, port)
        }.also { it.start() }
        timeout?.cancel()
        timeout = lifecycleScope.launch {
            delay(5 * 60_000L)
            stopSelf()
        }
    }

    private fun askCode(host: String, port: Int) {
        val reply = Intent(this, PairingService::class.java).putExtra(EXTRA_HOST, host).putExtra(EXTRA_PORT, port)
        // MUTABLE es obligatorio: Android escribe la respuesta dentro de este intent explícito.
        val pending = PendingIntent.getForegroundService(this, 2, reply, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        val action = NotificationCompat.Action.Builder(0, "Escribir código", pending)
            .addRemoteInput(RemoteInput.Builder(KEY_CODE).setLabel("Código de 6 cifras").build())
            .build()
        notify(build("Código encontrado en pantalla", "Toca Escribir código y pon las 6 cifras que ves").addAction(action).setOnlyAlertOnce(false))
    }

    private fun pair(host: String, port: Int, code: String) {
        working = true
        mdns?.stop()
        mdns = null
        lifecycleScope.launch {
            val tuner = (application as AndresApp).container.tuner
            val ok = tuner.pair(host, port, code)
            working = false
            if (ok) {
                ServiceCompat.stopForeground(this@PairingService, ServiceCompat.STOP_FOREGROUND_DETACH)
                notify(build("Conectado", "Vuelve a ANDRES.P AI ULTRA para ajustar el DPI").setAutoCancel(true))
                stopSelf()
            } else {
                notify(build("No se pudo vincular", tuner.state.value.message ?: "Inténtalo otra vez"))
                search()
            }
        }
    }

    private fun build(title: String, text: String): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(this, 3, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
    }

    private fun notify(builder: NotificationCompat.Builder) = service<NotificationManager>().notify(ID, builder.build())

    override fun onDestroy() {
        mdns?.stop()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "vincular"
        private const val ID = 11
        private const val KEY_CODE = "codigo"
        private const val EXTRA_HOST = "host"
        private const val EXTRA_PORT = "puerto"

        fun start(context: Context): Boolean =
            runCatching { context.startForegroundService(Intent(context, PairingService::class.java)) }.isSuccess
    }
}

package com.andresp.aiultra.data

import android.content.Context
import android.os.Build
import com.andresp.aiultra.domain.Density
import com.andresp.aiultra.domain.DensityReading
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbPairingRequiredException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.TimeUnit

/** Identidad ADB de esta app. Se guarda en su carpeta privada, fuera de las copias de seguridad. */
private class AdbIdentity(dir: File) : AbsAdbConnectionManager() {
    private val key: PrivateKey
    private val cert: Certificate

    init {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(12, TimeUnit.SECONDS)
        // Si falta la autorización, falla en vez de quedarse esperando.
        setThrowOnUnauthorised(true)
        val keyFile = File(dir, "adb.key")
        val certFile = File(dir, "adb.crt")
        if (!keyFile.exists() || !certFile.exists()) {
            val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
            val name = X500Name("CN=ANDRESP AI ULTRA")
            val now = System.currentTimeMillis()
            val holder = JcaX509v3CertificateBuilder(
                name, BigInteger.valueOf(now), Date(now - 86_400_000L), Date(now + 3650L * 86_400_000L), name, pair.public,
            ).build(JcaContentSignerBuilder("SHA256withRSA").build(pair.private))
            keyFile.writeBytes(pair.private.encoded)
            certFile.writeBytes(holder.encoded)
        }
        key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(keyFile.readBytes()))
        cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(certFile.readBytes()))
    }

    override fun getPrivateKey(): PrivateKey = key
    override fun getCertificate(): Certificate = cert
    override fun getDeviceName(): String = "ANDRESP AI ULTRA"
}

data class TunerState(
    val connected: Boolean = false,
    val busy: Boolean = false,
    val reading: DensityReading? = null,
    /** Valor que tenía el teléfono la primera vez que se conectó. */
    val original: Int? = null,
    /** Segundos para confirmar. Al llegar a cero se deshace el cambio. */
    val confirmIn: Int? = null,
    val message: String? = null,
    val ok: Boolean = true,
)

/**
 * Cambia la densidad de pantalla por depuración inalámbrica.
 * Solo ejecuta tres órdenes: "wm density", "wm density NÚMERO" y "wm density reset".
 */
class DisplayTuner(private val context: Context, private val settings: SettingsRepository, private val scope: CoroutineScope) {
    private val lock = Mutex()
    private var identity: AdbIdentity? = null
    private var countdown: Job? = null
    private val _state = MutableStateFlow(TunerState())
    val state = _state.asStateFlow()

    val supported: Boolean get() = Build.VERSION.SDK_INT >= 30

    private fun adb(): AdbIdentity = identity ?: AdbIdentity(context.noBackupFilesDir).also { identity = it }

    fun report(message: String, ok: Boolean) = _state.update { it.copy(message = message, ok = ok) }

    /** Empareja con el código de seis cifras que muestra Android y se conecta. */
    suspend fun pair(host: String, port: Int, code: String): Boolean = task {
        try {
            adb().pair(host, port, code)
        } catch (e: Exception) {
            throw IOException("No se pudo vincular. El código cambia cada vez que abres esa ventana: usa el que se ve ahora.")
        }
        delay(500)
        open(null)
        load()
        report("Vinculado y conectado.", true)
    }

    /** [address] nulo: Android anuncia el puerto en la red local y se encuentra solo. */
    fun connect(address: Pair<String, Int>? = null) = scope.launch {
        task {
            open(address)
            load()
            report("Conectado.", true)
        }
    }

    fun apply(dpi: Int) = scope.launch {
        task {
            val before = load().current
            if (dpi == before) return@task
            shell("wm density $dpi")
            check(load().current == dpi)
            report("Densidad cambiada.", true)
            startCountdown(before)
        }
    }

    fun confirm() {
        countdown?.cancel()
        _state.update { it.copy(confirmIn = null, message = "Cambio guardado.", ok = true) }
    }

    fun undo(to: Int) {
        countdown?.cancel()
        scope.launch { revert(to) }
    }

    fun restoreOriginal() {
        countdown?.cancel()
        scope.launch { revert(_state.value.original ?: return@launch) }
    }

    fun disconnect() = scope.launch(Dispatchers.IO) {
        lock.withLock { runCatching { identity?.disconnect() } }
        _state.update { it.copy(connected = false, message = "Desconectado.", ok = true) }
    }

    private suspend fun revert(to: Int) {
        _state.update { it.copy(confirmIn = null) }
        task {
            shell(if (to == load().physical) "wm density reset" else "wm density $to")
            load()
            report("Se volvió al valor anterior.", true)
        }
    }

    private fun startCountdown(previous: Int) {
        countdown?.cancel()
        countdown = scope.launch {
            for (s in 15 downTo 1) {
                _state.update { it.copy(confirmIn = s) }
                delay(1000)
            }
            // En otra corrutina: revert no debe morir si se cancela esta cuenta.
            scope.launch { revert(previous) }
        }
    }

    private suspend fun task(block: suspend () -> Unit): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            _state.update { it.copy(busy = true, message = null) }
            try {
                block()
                true
            } catch (e: AdbPairingRequiredException) {
                _state.update { it.copy(connected = false) }
                report("Primero hay que vincular la app con el código.", false)
                false
            } catch (e: IllegalStateException) {
                report("Tu teléfono no aceptó ese valor. Algunas marcas lo bloquean.", false)
                false
            } catch (e: Exception) {
                val up = runCatching { identity?.isConnected == true }.getOrDefault(false)
                _state.update { it.copy(connected = up) }
                report(e.message?.takeIf { e is IOException && it.startsWith("No se") } ?: "Se perdió la conexión. Comprueba que Depuración inalámbrica siga activa.", false)
                false
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private fun open(address: Pair<String, Int>?) {
        val adb = adb()
        if (adb.isConnected) return
        val ok = try {
            if (address != null) adb.connect(address.first, address.second) else adb.connectTls(context, 12_000)
        } catch (e: AdbPairingRequiredException) {
            throw e
        } catch (e: Exception) {
            false
        }
        if (!ok && !adb.isConnected) {
            throw IOException("No se encontró la depuración inalámbrica. Actívala y comprueba que el Wi-Fi esté encendido.")
        }
    }

    private suspend fun load(): DensityReading {
        open(null)
        val reading = Density.parse(shell("wm density")) ?: throw IOException("No se pudo leer la densidad de la pantalla.")
        val original = settings.originalDensity.first() ?: reading.current.also { settings.setOriginalDensity(it) }
        _state.update { it.copy(connected = true, reading = reading, original = original) }
        return reading
    }

    private fun shell(command: String): String {
        val out = ByteArrayOutputStream()
        adb().openStream("shell:$command").use { stream ->
            val buffer = ByteArray(1024)
            try {
                while (true) {
                    val n = stream.read(buffer, 0, buffer.size)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
            } catch (e: IOException) {
                // La librería avisa así de que la orden terminó y se cerró el canal.
            }
        }
        return out.toString("UTF-8")
    }
}

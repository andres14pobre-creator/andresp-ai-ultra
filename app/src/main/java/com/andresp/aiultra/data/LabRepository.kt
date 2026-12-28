package com.andresp.aiultra.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo
import android.net.Uri
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.text.DateFormat
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class RunResult(val output: String, val failed: Boolean)

data class ApkReport(
    val label: String,
    val packageName: String,
    val version: String,
    val minSdk: Int,
    val targetSdk: Int,
    val signature: String?,
    val findings: List<Finding>,
    val permissions: List<Pair<String, Boolean>>,
)

data class Finding(val ok: Boolean, val text: String)

class LabRepository(private val context: Context) {
    private val snippets: File get() = File(context.filesDir, "snippets").apply { mkdirs() }

    // --- Editor ---

    suspend fun listSnippets(): List<String> = withContext(Dispatchers.IO) {
        snippets.listFiles()?.map { it.nameWithoutExtension }?.sorted().orEmpty()
    }

    /** Devuelve el nombre final, sin caracteres que puedan salir de la carpeta. */
    suspend fun saveSnippet(name: String, code: String): String = withContext(Dispatchers.IO) {
        val safe = name.trim().replace(Regex("[^\\p{L}\\p{N} _-]"), "").take(40).ifBlank { "sin nombre" }
        File(snippets, "$safe.js").writeText(code)
        safe
    }

    suspend fun readSnippet(name: String): String = withContext(Dispatchers.IO) { File(snippets, "$name.js").readText() }

    suspend fun deleteSnippet(name: String) {
        withContext(Dispatchers.IO) { File(snippets, "$name.js").delete() }
    }

    /**
     * Ejecuta JavaScript en un WebView aislado: sin red, sin archivos y con límite de tiempo.
     * Un bucle infinito termina el proceso de render, no la app.
     */
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun runJavaScript(code: String): RunResult = withContext(Dispatchers.Main) {
        val done = CompletableDeferred<String?>()
        val web = WebView(context)
        try {
            web.settings.javaScriptEnabled = true
            web.settings.blockNetworkLoads = true
            web.settings.allowFileAccess = false
            web.settings.allowContentAccess = false
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    view.evaluateJavascript(wrap(code)) { done.complete(it) }
                }

                // Devolver true evita que Android cierre la app cuando se corta un bucle infinito.
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    done.complete(null)
                    return true
                }
            }
            web.loadDataWithBaseURL(null, "<html><body></body></html>", "text/html", "utf-8", null)
            val raw = withTimeoutOrNull(5000) { done.await() }
            if (raw == null) {
                web.webViewRenderProcess?.terminate()
                RunResult("Se detuvo: el código tardó más de 5 segundos. Busca un bucle que no termina.", true)
            } else {
                val json = JSONObject(JSONTokener(raw).nextValue() as String)
                val error = json.optString("error")
                val out = json.optString("out")
                RunResult(
                    listOf(out, error).filter { it.isNotEmpty() }.joinToString("\n").ifEmpty { "(sin salida)" },
                    error.isNotEmpty(),
                )
            }
        } catch (e: org.json.JSONException) {
            RunResult("No se pudo leer el resultado.", true)
        } finally {
            web.destroy()
        }
    }

    private fun wrap(code: String): String = """
        (function () {
          var lines = [];
          var show = function (v) {
            if (typeof v === 'string') return v;
            try { var s = JSON.stringify(v); return s === undefined ? String(v) : s; } catch (e) { return String(v); }
          };
          var log = function () { if (lines.length < 500) lines.push(Array.prototype.map.call(arguments, show).join(' ')); };
          var error = '';
          try { new Function('console', ${JSONObject.quote(code)})({ log: log, error: log, warn: log, info: log }); }
          catch (e) { error = String(e); }
          return JSON.stringify({ out: lines.join('\n').slice(0, 20000), error: error });
        })()
    """.trimIndent()

    // --- Análisis de APK ---

    private val flags = PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or
        PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or
        PackageManager.GET_SIGNING_CERTIFICATES

    suspend fun analyzeSelf(): Result<ApkReport> = withContext(Dispatchers.IO) {
        runCatching { report(context.packageManager.getPackageInfo(context.packageName, flags)) }
    }

    /** Lee un APK elegido por el usuario. No lo instala ni lo ejecuta. */
    suspend fun analyzeApk(uri: Uri): Result<ApkReport> = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "analisis.apk")
        try {
            runCatching {
                val input = context.contentResolver.openInputStream(uri) ?: throw IOException("No se pudo abrir")
                input.use { i -> temp.outputStream().use { i.copyTo(it) } }
                val info = context.packageManager.getPackageArchiveInfo(temp.path, flags)
                    ?: throw IOException("El archivo no es un APK válido")
                info.applicationInfo?.let {
                    it.sourceDir = temp.path
                    it.publicSourceDir = temp.path
                }
                report(info)
            }
        } finally {
            temp.delete()
        }
    }

    private fun report(info: PackageInfo): ApkReport {
        val pm = context.packageManager
        val app = info.applicationInfo ?: throw IOException("El APK no declara una aplicación")
        val permissions = info.requestedPermissions?.toList().orEmpty().sorted().map { name ->
            val dangerous = runCatching {
                pm.getPermissionInfo(name, 0).protection == PermissionInfo.PROTECTION_DANGEROUS
            }.getOrDefault(false)
            name to dangerous
        }
        val exposed = listOfNotNull(info.activities, info.receivers).flatMap { it.toList() }
            .count { it.exported && it.permission == null } +
            info.services.orEmpty().count { it.exported && it.permission == null } +
            info.providers.orEmpty().count { it.exported && it.readPermission == null && it.writePermission == null }
        val debuggable = app.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        val backup = app.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0
        val dangerous = permissions.count { it.second }
        val sha = info.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()?.let { bytes ->
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { "%02X".format(it) }
        }
        return ApkReport(
            label = pm.getApplicationLabel(app).toString(),
            packageName = info.packageName,
            version = "${info.versionName ?: "?"} (${info.longVersionCode})",
            minSdk = app.minSdkVersion,
            targetSdk = app.targetSdkVersion,
            signature = sha,
            findings = listOf(
                Finding(!debuggable, if (debuggable) "Es depurable: no publiques esta versión" else "No es depurable"),
                Finding(!backup, if (backup) "Permite copia de seguridad de sus datos" else "No permite copia de seguridad"),
                Finding(app.targetSdkVersion >= 33, "Apunta a Android API ${app.targetSdkVersion}"),
                Finding(exposed <= 1, "$exposed componentes abiertos a otras apps sin permiso (la pantalla de inicio cuenta como 1)"),
                Finding(dangerous <= 4, "$dangerous permisos sensibles declarados"),
                Finding(sha != null, if (sha != null) "Tiene firma legible" else "No se pudo leer la firma"),
            ),
            permissions = permissions,
        )
    }

    // --- Redes ---

    suspend fun resolveDns(host: String): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching { InetAddress.getAllByName(host).map { it.hostAddress.orEmpty() } }
    }

    suspend fun inspectTls(host: String): Result<List<Pair<String, String>>> = withContext(Dispatchers.IO) {
        runCatching {
            Socket().use { raw ->
                raw.connect(InetSocketAddress(host, 443), 6000)
                raw.soTimeout = 6000
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                (factory.createSocket(raw, host, 443, true) as SSLSocket).use { ssl ->
                    ssl.startHandshake()
                    val cert = ssl.session.peerCertificates.first() as X509Certificate
                    val date = DateFormat.getDateInstance()
                    listOf(
                        "Protocolo" to ssl.session.protocol,
                        "Cifrado" to ssl.session.cipherSuite,
                        "Emitido para" to cert.subjectX500Principal.name,
                        "Emitido por" to cert.issuerX500Principal.name,
                        "Válido desde" to date.format(cert.notBefore),
                        "Válido hasta" to date.format(cert.notAfter),
                    )
                }
            }
        }
    }
}

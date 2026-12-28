package com.andresp.aiultra.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class Capabilities(val chat: Boolean, val images: Boolean, val sizes: List<String>)

class AiException(message: String) : Exception(message)

/**
 * Habla únicamente con TU backend. La clave del proveedor de IA vive en el servidor
 * y nunca pasa por el teléfono; aquí solo se usa el token de acceso a tu backend.
 */
class AiClient(private val settings: SettingsRepository) {

    suspend fun capabilities(): Result<Capabilities> = call("GET", "/v1/capabilities", null, 15_000) { json ->
        val sizes = json.optJSONArray("sizes") ?: JSONArray()
        Capabilities(
            chat = json.optBoolean("chat"),
            images = json.optBoolean("images"),
            sizes = (0 until sizes.length()).map { sizes.getString(it) },
        )
    }

    suspend fun chat(history: List<ChatMessage>, device: String?): Result<String> {
        val messages = JSONArray()
        history.forEach { messages.put(JSONObject().put("role", it.role).put("content", it.text)) }
        val body = JSONObject().put("messages", messages)
        if (device != null) body.put("device", device)
        return call("POST", "/v1/chat", body, 90_000) { it.getString("text") }
    }

    suspend fun image(prompt: String, style: String, size: String): Result<ByteArray> {
        val body = JSONObject().put("prompt", prompt).put("style", style).put("size", size)
        return call("POST", "/v1/images", body, 240_000) { Base64.decode(it.getString("b64"), Base64.DEFAULT) }
    }

    private suspend fun <T> call(
        method: String,
        path: String,
        body: JSONObject?,
        timeoutMs: Int,
        parse: (JSONObject) -> T,
    ): Result<T> = withContext(Dispatchers.IO) {
        val config = settings.settings.first()
        if (!config.aiConfigured) return@withContext Result.failure(AiException("Configura la dirección de tu backend en SETTINGS."))
        try {
            val conn = URL(config.backendUrl + path).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = method
                conn.connectTimeout = 10_000
                conn.readTimeout = timeoutMs
                conn.setRequestProperty("Authorization", "Bearer ${config.backendToken}")
                if (body != null) {
                    conn.doOutput = true
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    conn.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 200..299) {
                    Result.success(parse(JSONObject(text)))
                } else {
                    val detail = runCatching { JSONObject(text).getString("error") }.getOrNull()
                    Result.failure(AiException(detail ?: "El backend respondió con el error $code."))
                }
            } finally {
                conn.disconnect()
            }
        } catch (e: IOException) {
            val reason = if (e.message.orEmpty().contains("CLEARTEXT", ignoreCase = true)) {
                "Usa una dirección https://. Solo se permite http:// en 127.0.0.1."
            } else {
                "No se pudo conectar con el backend. Revisa la dirección y tu conexión."
            }
            Result.failure(AiException(reason))
        } catch (e: Exception) {
            Result.failure(AiException("Respuesta o dirección no válida del backend."))
        }
    }
}

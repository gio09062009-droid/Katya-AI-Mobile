package com.gio.katya.mobile

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class MemoryRecord(
    val id: String,
    val content: String,
    val category: String
)

/**
 * Client for Katya's existing memory Worker.
 *
 * The session token is encrypted with a key held by Android Keystore.
 * This creates an Android-specific memory profile until account pairing
 * is implemented on the server; it does not yet share the Web profile.
 */
class MemoryRepository(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("katya_secure", Context.MODE_PRIVATE)

    fun loadMemories(): List<MemoryRecord> {
        val data = authorizedRequest("/v1/memories", "GET")
        val array = data.optJSONArray("memories") ?: JSONArray()
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("memory_id")
            val content = item.optString("content")
            if (!id.startsWith("mem_") || content.isBlank()) return@mapNotNull null
            MemoryRecord(id, content, item.optString("category", "general"))
        }
    }

    fun saveMemory(content: String): List<MemoryRecord> {
        val clean = content.trim()
        require(clean.isNotEmpty()) { "Escribí un recuerdo antes de guardarlo." }
        require(clean.length <= 4000) { "El recuerdo no puede superar los 4.000 caracteres." }
        authorizedRequest(
            "/v1/memories",
            "POST",
            JSONObject()
                .put("content", clean)
                .put("category", "mobile_user_saved")
        )
        return loadMemories()
    }

    fun deleteMemory(memoryId: String): List<MemoryRecord> {
        require(Regex("^mem_[a-f0-9]{32}$").matches(memoryId)) {
            "El identificador del recuerdo no es válido."
        }
        authorizedRequest("/v1/memories/$memoryId", "DELETE")
        return loadMemories()
    }

    private fun authorizedRequest(
        path: String,
        method: String,
        body: JSONObject? = null
    ): JSONObject {
        var token = readToken() ?: createSession()
        var response = request(path, method, body, token)
        if (response.first == HttpURLConnection.HTTP_UNAUTHORIZED) {
            clearToken()
            token = createSession()
            response = request(path, method, body, token)
        }
        if (response.first !in 200..299) {
            val message = response.second.optString("error")
                .ifBlank { "El servicio de memoria respondió con código ${response.first}." }
            throw IllegalStateException(message)
        }
        return response.second
    }

    private fun createSession(): String {
        val response = request("/v1/session", "POST", JSONObject(), null)
        if (response.first !in 200..299) {
            val message = response.second.optString("error")
                .ifBlank { "No se pudo crear la sesión de memoria." }
            throw IllegalStateException(message)
        }
        val token = response.second.optString("token")
        if (!Regex("^[a-fA-F0-9]{64}$").matches(token)) {
            throw IllegalStateException("El servicio de memoria devolvió una sesión inválida.")
        }
        writeToken(token)
        return token
    }

    private fun request(
        path: String,
        method: String,
        body: JSONObject?,
        token: String?
    ): Pair<Int, JSONObject> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL("$BASE_URL$path").openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 12_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                if (!token.isNullOrBlank()) {
                    setRequestProperty("Authorization", "Bearer $token")
                }
            }
            if (body != null) {
                connection.outputStream.use { output ->
                    output.write(body.toString().toByteArray(Charsets.UTF_8))
                }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            status to JSONObject(text.ifBlank { "{}" })
        } catch (error: Exception) {
            throw IllegalStateException(
                when (error) {
                    is java.net.SocketTimeoutException -> "La memoria tardó demasiado en responder."
                    is java.net.UnknownHostException -> "No se encontró el servidor de memoria. Revisá internet."
                    else -> "No se pudo conectar con la memoria de Katya."
                },
                error
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun readToken(): String? {
        val encrypted = preferences.getString(TOKEN_KEY, null) ?: return null
        return try {
            val packed = Base64.decode(encrypted, Base64.NO_WRAP)
            if (packed.size <= GCM_IV_BYTES) return null
            val iv = packed.copyOfRange(0, GCM_IV_BYTES)
            val ciphertext = packed.copyOfRange(GCM_IV_BYTES, packed.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            clearToken()
            null
        }
    }

    private fun writeToken(token: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.iv + cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        preferences.edit()
            .putString(TOKEN_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .apply()
    }

    private fun clearToken() {
        preferences.edit().remove(TOKEN_KEY).apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val BASE_URL = "https://katia-memory.gio09062009.workers.dev"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "katya_memory_session_v1"
        const val TOKEN_KEY = "memory_session_ciphertext"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_BYTES = 12
    }
}

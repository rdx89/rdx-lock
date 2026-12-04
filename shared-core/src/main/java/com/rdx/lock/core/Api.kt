package com.rdx.lock.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

fun json(vararg entries: Pair<String, Any?>) = JSONObject(mapOf(*entries))
fun JSONArray.objects() = List(length()) { getJSONObject(it) }
fun money(paise: Long) = java.text.NumberFormat.getCurrencyInstance(java.util.Locale("en", "IN"))
    .format(java.math.BigDecimal.valueOf(paise, 2))
fun paise(value: String) = value.trim().toBigDecimal().movePointRight(2).intValueExact()

class Vault(context: Context) {
    private val prefs = context.getSharedPreferences("rdx_private", Context.MODE_PRIVATE)
    private val alias = "rdx-lock-vault"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        return (store.getKey(alias, null) as? SecretKey) ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
                generateKey()
            }
    }

    fun get(name: String): String? {
        val encoded = prefs.getString(name, null) ?: return null
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
            updateAAD(name.toByteArray())
            doFinal(bytes, 12, bytes.size - 12).decodeToString()
        }
    }

    fun set(name: String, value: String?) {
        val edit = prefs.edit()
        if (value == null) edit.remove(name) else {
            val encoded = Cipher.getInstance("AES/GCM/NoPadding").run {
                init(Cipher.ENCRYPT_MODE, key())
                updateAAD(name.toByteArray())
                Base64.encodeToString(iv + doFinal(value.toByteArray()), Base64.NO_WRAP)
            }
            edit.putString(name, encoded)
        }
        check(edit.commit()) { "Unable to save session" }
    }
}

class Api(
    context: Context,
    private val firebaseKey: String,
    private val endpoint: String,
    val localPreview: Boolean = false
) {
    init {
        require(!localPreview || (context.packageName.endsWith(".local") && endpoint == "http://localhost:8081/rdx"))
    }
    private val identityOrigin = if (localPreview) "http://localhost:9099/identitytoolkit.googleapis.com"
        else "https://identitytoolkit.googleapis.com"
    private val refreshOrigin = if (localPreview) "http://localhost:9099/securetoken.googleapis.com"
        else "https://securetoken.googleapis.com"
    val vault = Vault(context.applicationContext)
    private var idToken: String? = null
    private var expires = 0L

    suspend fun call(op: String, data: JSONObject = JSONObject()): JSONObject = withContext(Dispatchers.IO) {
        require(firebaseKey.isNotBlank() && (localPreview || endpoint.startsWith("https://"))) {
            "Firebase configuration is required. Build with RDX_FIREBASE_API_KEY and RDX_ENDPOINT."
        }
        if (idToken == null || System.currentTimeMillis() >= expires) {
            val refresh = vault.get("refresh")
            val auth = if (refresh == null) {
                post("$identityOrigin/v1/accounts:signUp?key=$firebaseKey",
                    json("returnSecureToken" to true))
            } else {
                post("$refreshOrigin/v1/token?key=$firebaseKey",
                    json("grant_type" to "refresh_token", "refresh_token" to refresh))
            }
            vault.set("refresh", auth.optString("refreshToken").ifBlank { auth.getString("refresh_token") })
            idToken = auth.optString("idToken").ifBlank { auth.getString("id_token") }
            expires = System.currentTimeMillis() + 50 * 60 * 1000
        }
        data.put("op", op)
        post(endpoint, data, idToken)
    }

    private fun post(url: String, payload: JSONObject, token: String? = null): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = if (url == endpoint && !localPreview) 85000 else 15000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            connection.outputStream.use { it.write(payload.toString().toByteArray()) }
            val status = connection.responseCode
            val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val error = runCatching { JSONObject(body).optString("error") }.getOrNull()
                throw ApiException(status, error?.takeIf { !it.startsWith("{") && it.isNotBlank() } ?: "Request failed ($status)")
            }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }
}

class ApiException(val status: Int, message: String) : Exception(message)

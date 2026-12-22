package io.github.idarkdeveloper.mizan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * The Mizan account (the same Supabase project the web app syncs with).
 * This app signs in with a code sent by email and READS the account's sync document. It never writes to it,
 * so nothing here can damage the data the web app keeps there.
 */
class Cloud(private val url: String, private val key: String) {
    class Failed(message: String) : Exception(message)
    data class Session(val access: String, val refresh: String)

    val available get() = url.isNotBlank() && key.isNotBlank()

    private fun call(method: String, path: String, body: JSONObject? = null, token: String? = null): String {
        val c = URL(url + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method; c.connectTimeout = 15000; c.readTimeout = 20000
            c.setRequestProperty("apikey", key); c.setRequestProperty("Authorization", "Bearer ${token ?: key}")
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toString().toByteArray()) } }
            val ok = c.responseCode in 200..299
            val text = (if (ok) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (!ok) {
                val o = runCatching { JSONObject(text) }.getOrNull()
                throw Failed(o?.let { it.optString("msg").ifEmpty { it.optString("error_description").ifEmpty { it.optString("message") } } }?.ifEmpty { null } ?: "The server answered ${c.responseCode}")
            }
            return text
        } finally { c.disconnect() }
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) {
        try { block() } catch (e: Failed) { throw e } catch (e: Exception) { throw Failed("No connection. Check the internet and try again.") }
    }

    private fun session(text: String) = JSONObject(text).let { Session(it.getString("access_token"), it.getString("refresh_token")) }

    /** Email a sign-in code to an address that already has an account. */
    suspend fun requestCode(email: String) { io { call("POST", "/auth/v1/otp", obj("email" to email, "create_user" to false)) } }

    suspend fun verify(email: String, code: String): Session = io { session(call("POST", "/auth/v1/verify", obj("type" to "email", "email" to email, "token" to code))) }

    suspend fun refresh(refresh: String): Session = io { session(call("POST", "/auth/v1/token?grant_type=refresh_token", obj("refresh_token" to refresh))) }

    /** The data part of the account's sync document, or null when the account has none yet. */
    suspend fun data(access: String): JSONObject? = io {
        JSONArray(call("GET", "/rest/v1/sync_doc?select=doc", token = access)).takeIf { it.length() > 0 }?.getJSONObject(0)?.optJSONObject("doc")?.optJSONObject("data")
    }
}

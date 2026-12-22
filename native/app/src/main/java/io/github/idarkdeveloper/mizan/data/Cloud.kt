package io.github.idarkdeveloper.mizan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** One request to the account's server, and its answer. Separate so that tests never touch the network. */
data class HttpRequest(val method: String, val url: String, val headers: Map<String, String>, val body: String?)
data class HttpReply(val code: Int, val text: String)

private fun overNetwork(r: HttpRequest): HttpReply {
    val c = URL(r.url).openConnection() as HttpURLConnection
    try {
        c.requestMethod = r.method; c.connectTimeout = 15000; c.readTimeout = 20000
        r.headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
        if (r.body != null) { c.doOutput = true; c.outputStream.use { it.write(r.body.toByteArray()) } }
        val code = c.responseCode
        return HttpReply(code, (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty())
    } finally { c.disconnect() }
}

/**
 * The Mizan account (the same Supabase project the web app syncs with). This app signs in with a code sent by email.
 * It reads the account's sync document; it writes it only when you have switched on syncing changes back (see Sync.kt).
 */
class Cloud(private val url: String, private val key: String, private val http: (HttpRequest) -> HttpReply = ::overNetwork) {
    class Failed(message: String) : Exception(message)
    data class Session(val access: String, val refresh: String)

    val available get() = url.isNotBlank() && key.isNotBlank()

    private fun send(method: String, path: String, body: JSONObject? = null, token: String? = null, prefer: String? = null): HttpReply {
        val headers = linkedMapOf("apikey" to key, "Authorization" to "Bearer ${token ?: key}")
        if (body != null) headers["Content-Type"] = "application/json"
        if (prefer != null) headers["Prefer"] = prefer
        return http(HttpRequest(method, url + path, headers, body?.toString()))
    }

    private fun checked(r: HttpReply): String {
        if (r.code in 200..299) return r.text
        val o = runCatching { JSONObject(r.text) }.getOrNull()
        throw Failed(o?.let { it.optString("msg").ifEmpty { it.optString("error_description").ifEmpty { it.optString("message") } } }?.ifEmpty { null } ?: "The server answered ${r.code}")
    }

    private fun call(method: String, path: String, body: JSONObject? = null, token: String? = null): String = checked(send(method, path, body, token))

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) {
        try { block() } catch (e: Failed) { throw e } catch (e: Exception) { throw Failed("No connection. Check the internet and try again.") }
    }

    private fun session(text: String) = JSONObject(text).let { Session(it.getString("access_token"), it.getString("refresh_token")) }

    /** Email a sign-in code to an address that already has an account. */
    suspend fun requestCode(email: String) { io { call("POST", "/auth/v1/otp", obj("email" to email, "create_user" to false)) } }

    suspend fun verify(email: String, code: String): Session = io { session(call("POST", "/auth/v1/verify", obj("type" to "email", "email" to email, "token" to code))) }

    suspend fun refresh(refresh: String): Session = io { session(call("POST", "/auth/v1/token?grant_type=refresh_token", obj("refresh_token" to refresh))) }

    private fun saveFailed(r: HttpReply): Nothing = throw Failed(when (r.code) {
        401 -> "Your sign-in ran out. Sign out and sign in again. Nothing was changed."
        403 -> "This account is not allowed to save. Nothing was changed."
        else -> "The server could not save (${r.code}). Nothing was changed."
    })

    /** The account's sync document and its version, or null when the account has none yet (getDoc in sync.js). */
    suspend fun getDoc(access: String): Remote? = io {
        val rows = JSONArray(call("GET", "/rest/v1/sync_doc?select=doc,version", token = access))
        if (rows.length() == 0) null else rows.getJSONObject(0).let { row ->
            Remote(row.opt("doc") as? JSONObject ?: throw Failed("Your account's data could not be read. Nothing was changed."), row.getLong("version"))
        }
    }

    /**
     * Save the document (putDoc in sync.js). With no [version] the account's first row is created; otherwise the row is
     * changed only if it still has that version, so another device's save is never overwritten. The server owns
     * the version number and fills in user_id from the sign-in.
     */
    suspend fun putDoc(access: String, doc: JSONObject, version: Long?): PutResult = io {
        val body = JSONObject().put("doc", doc)
        val reply = if (version == null) send("POST", "/rest/v1/sync_doc?select=version", body, access, "return=representation")
        else send("PATCH", "/rest/v1/sync_doc?version=eq.$version&select=version", body, access, "return=representation")
        if (version == null && reply.code == 409 && runCatching { JSONObject(reply.text).optString("code") }.getOrNull() == "23505") return@io PutResult.Conflict
        if (reply.code !in 200..299) saveFailed(reply)
        val rows = JSONArray(reply.text)
        if (rows.length() == 0) PutResult.Conflict else PutResult.Ok(rows.getJSONObject(0).getLong("version"))
    }
}

/** The real transport of the sync engine. */
class CloudTransport(private val cloud: Cloud, private val access: String) : SyncTransport {
    override suspend fun get(): Remote? = cloud.getDoc(access)
    override suspend fun put(doc: JSONObject, version: Long?): PutResult = cloud.putDoc(access, doc, version)
}

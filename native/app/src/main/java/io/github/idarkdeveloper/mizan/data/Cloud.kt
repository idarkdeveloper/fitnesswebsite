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
    suspend fun requestCode(email: String) { io { call("POST", "/auth/v1/otp?redirect_to=" + java.net.URLEncoder.encode(LOGIN_LINK, "UTF-8"), obj("email" to email, "create_user" to false)) } }

    /**
     * Sign in with the link from the email, pasted here unopened (the account's email carries a link, not a code).
     * The link's "token" is what the server calls a token hash; it works once.
     */
    suspend fun verifyLink(link: String): Session = io {
        val (token, type) = linkToken(link) ?: throw Failed("That is not the sign-in link. Press and hold the button in the email, choose \"Copy link\", and paste it here.")
        session(call("POST", "/auth/v1/verify", obj("type" to type, "token_hash" to token)))
    }

    suspend fun verify(email: String, code: String): Session = io { session(call("POST", "/auth/v1/verify", obj("type" to "email", "email" to email, "token" to code))) }

    suspend fun refresh(refresh: String): Session = io { session(call("POST", "/auth/v1/token?grant_type=refresh_token", obj("refresh_token" to refresh))) }

    /** Delete the account itself with everything stored under it (supabase/0004_delete_account.sql). It cannot be undone. */
    suspend fun deleteAccount(access: String) { io { call("POST", "/rest/v1/rpc/delete_my_account", JSONObject(), access) } }

    /** Delete the account's cloud copy and its older copies (deleteDoc in sync.js). The filter is only there because the server wants one: its row rules let you reach nobody else's row. */
    suspend fun deleteDoc(access: String) { io { call("DELETE", "/rest/v1/sync_doc?user_id=not.is.null", token = access) } }

    /**
     * End one sign-in on the server; the account's other devices stay signed in. Returns null when it is over (also when
     * the server no longer knew it), or the token to try again with when the server could not be reached.
     */
    suspend fun endSession(refresh: String): String? = withContext(Dispatchers.IO) {
        fun busy(r: HttpReply) = r.code >= 500 || r.code == 429
        var token = refresh
        try {
            val r = send("POST", "/auth/v1/token?grant_type=refresh_token", obj("refresh_token" to token))
            if (r.code !in 200..299) return@withContext if (busy(r)) token else null
            val s = session(r.text); token = s.refresh
            if (busy(send("POST", "/auth/v1/logout?scope=local", JSONObject(), s.access))) token else null
        } catch (e: Exception) { token }
    }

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

/** Where the sign-in email's link comes back to (the address the account already allows for the phone app). */
const val LOGIN_LINK = "pulsefit://login"

/** The one-time token and its kind from a sign-in link, or null when the text is not one. */
fun linkToken(link: String): Pair<String, String>? {
    val query = link.trim().substringAfter('?', "").substringBefore('#')
    val q = query.split('&').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to java.net.URLDecoder.decode(it[1], "UTF-8") } }.toMap()
    val token = q["token"] ?: q["token_hash"] ?: return null
    if (!link.contains("/auth/v1/verify") || token.isBlank()) return null
    return token to (q["type"]?.takeIf { it.isNotBlank() } ?: "magiclink")
}

/** The refresh token from an opened sign-in link ("pulsefit://login#access_token=…&refresh_token=…"), or null. */
fun linkRefresh(uri: String): String? {
    if (!uri.startsWith(LOGIN_LINK)) return null
    return uri.substringAfter('#', "").split('&').firstOrNull { it.startsWith("refresh_token=") }?.substringAfter('=')?.let { java.net.URLDecoder.decode(it, "UTF-8") }?.takeIf { it.isNotBlank() }
}

/** The real transport of the sync engine. */
class CloudTransport(private val cloud: Cloud, private val access: String) : SyncTransport {
    override suspend fun get(): Remote? = cloud.getDoc(access)
    override suspend fun put(doc: JSONObject, version: Long?): PutResult = cloud.putDoc(access, doc, version)
}

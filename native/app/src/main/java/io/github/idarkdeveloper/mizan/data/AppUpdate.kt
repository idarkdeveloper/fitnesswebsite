package io.github.idarkdeveloper.mizan.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Is there a newer build? The same check the web app's Android shell does: the newest build number is in the title of the
 * project's GitHub release (here the "native" one, published by .github/workflows/native.yml), asked at most every 6 hours
 * and quiet on any failure. Nothing about you is sent.
 */
object AppUpdate {
    private const val RELEASE_API = "https://api.github.com/repos/idarkdeveloper/fitnesswebsite/releases/tags/native"
    const val APK_URL = "https://github.com/idarkdeveloper/fitnesswebsite/releases/download/native/mizan-native.apk"
    private const val EVERY = 6 * 3600_000L

    /** The newest build seen, 0 when not known. Screens redraw when it changes. */
    var latest by mutableLongStateOf(0L)
        private set

    /** "Mizan Native (Kotlin, in progress) · build 57" -> 57; null for a draft or a title without a number. */
    fun buildOf(release: String): Long? = runCatching {
        val o = JSONObject(release)
        if (o.optBoolean("draft")) null else Regex("build (\\d+)", RegexOption.IGNORE_CASE).find(o.optString("name"))?.groupValues?.get(1)?.toLong()
    }.getOrNull()

    fun installed(context: Context): Long = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        @Suppress("DEPRECATION")
        if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
    }.getOrDefault(0L)

    /** True when a newer build than this one is published. A build made on a computer (number 1) never asks. */
    fun newer(context: Context): Boolean = installed(context).let { it > 1 && latest > it }

    /** Blocking: call off the main thread. [force] asks now ("Check for updates"). False when the answer could not be fetched. */
    fun check(context: Context, now: Long = System.currentTimeMillis(), force: Boolean = false): Boolean {
        if (installed(context) <= 1) return false
        val prefs = context.getSharedPreferences("mizan-update", Context.MODE_PRIVATE)
        if (latest == 0L) latest = prefs.getLong("latest", 0L)
        if (!force && now - prefs.getLong("at", 0L) < EVERY) return true
        return runCatching {
            val build = buildOf(fetch()) ?: return false
            latest = build
            prefs.edit().putLong("latest", build).putLong("at", now).apply()
            true
        }.getOrDefault(false)
    }

    internal var fetch: () -> String = {
        val c = URL(RELEASE_API).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 10_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    internal fun forget() { latest = 0L }
}

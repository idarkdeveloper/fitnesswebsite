package io.github.idarkdeveloper.mizan.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-app update: downloads the newest APK from this project's GitHub release, checks it, and opens Android's installer on
 * it. Android always asks before installing; nothing is installed silently. The download only starts when you tap Update.
 */
object UpdateInstall {
    sealed interface State {
        data object Idle : State
        /** [percent] is -1 while the size is not known. */
        data class Loading(val percent: Int) : State
        data object Ready : State
        data class Failed(val message: String) : State
    }

    var state by mutableStateOf<State>(State.Idle); internal set
    /** Set when a download just finished: the screen opens the installer once by itself. */
    var openNow by mutableStateOf(false); internal set

    // Not tied to a screen: the download goes on while you use other tabs.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    class Source(val stream: InputStream, val length: Long)
    internal var open: () -> Source = {
        val c = URL(AppUpdate.APK_URL).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000; c.readTimeout = 30_000
        if (c.responseCode != 200) { c.disconnect(); throw IOException("HTTP ${c.responseCode}") }
        Source(c.inputStream, c.contentLengthLong)
    }
    internal var inspect: (Context, File) -> String? = ::problemWith

    internal fun file(context: Context) = File(File(context.cacheDir, "update"), "mizan.apk")

    fun start(context: Context) {
        if (state is State.Loading) return
        state = State.Loading(-1)
        val app = context.applicationContext
        scope.launch { download(app) }
    }

    /** Blocking. Leaves a checked file and [State.Ready], or no file and [State.Failed]. */
    internal fun download(context: Context) {
        val out = file(context); val part = File(out.parentFile, "mizan.part")
        state = State.Loading(-1)
        try {
            out.parentFile!!.mkdirs(); out.delete()
            val source = open(); var done = 0L
            source.stream.use { input ->
                part.outputStream().use { o ->
                    val buffer = ByteArray(64 * 1024); var last = -1
                    while (true) {
                        val n = input.read(buffer); if (n < 0) break
                        o.write(buffer, 0, n); done += n
                        val percent = if (source.length > 0) (done * 100 / source.length).toInt().coerceAtMost(100) else -1
                        if (percent != last) { last = percent; state = State.Loading(percent) }
                    }
                }
            }
            if (done == 0L || (source.length > 0 && done != source.length)) throw IOException("incomplete")
            val problem = inspect(context, part)
            if (problem != null) { part.delete(); state = State.Failed(problem); return }
            if (!part.renameTo(out)) throw IOException("rename")
            openNow = true; state = State.Ready
        } catch (e: Exception) {
            part.delete()
            state = State.Failed("The update didn't download. Check your connection and try again.")
        }
    }

    /** Is this really a newer Mizan from the same maker? Null when it is; Android checks the signature again itself. */
    private fun problemWith(context: Context, apk: File): String? {
        val pm = context.packageManager
        @Suppress("DEPRECATION") val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val new = pm.getPackageArchiveInfo(apk.path, flags)
        val own = pm.getPackageInfo(context.packageName, flags)
        return compare(new?.packageName, new?.let(::build) ?: 0L, new?.let(::signers).orEmpty(), own.packageName, build(own), signers(own))
    }

    internal fun compare(newName: String?, newBuild: Long, newSigners: Set<String>, ownName: String, ownBuild: Long, ownSigners: Set<String>): String? = when {
        newName != ownName -> "The download is not a Mizan update, so it was deleted. Try again later."
        // Some Android versions do not report a file's signature. The installer refuses a wrong one in any case.
        newSigners.isNotEmpty() && ownSigners.isNotEmpty() && newSigners.none { it in ownSigners } -> "The update is signed with a different key, so your phone would refuse it. It was deleted."
        newBuild <= ownBuild -> "The new version is still being published. Try again in a few minutes."
        else -> null
    }

    @Suppress("DEPRECATION")
    private fun build(p: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()

    @Suppress("DEPRECATION")
    private fun signers(p: PackageInfo): Set<String> =
        ((if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory } else p.signatures) ?: emptyArray())
            .mapNotNull { it?.toCharsString() }.toSet()

    internal fun installer(context: Context): Intent =
        Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.files", file(context)), "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Opens Android's installer. The first time, Android asks to allow installs from Mizan. */
    fun install(context: Context): Boolean {
        openNow = false
        if (!file(context).exists()) { state = State.Idle; return false }     // Android cleared the cache meanwhile
        return runCatching { context.startActivity(installer(context)) }.isSuccess
            .also { if (!it) state = State.Failed("Your phone could not open the installer.") }
    }

    /** After an update the file has done its job. */
    fun tidy(context: Context) { if (state is State.Idle && !AppUpdate.newer(context)) File(context.cacheDir, "update").deleteRecursively() }
}

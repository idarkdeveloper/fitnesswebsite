package io.github.idarkdeveloper.mizan.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.CompField
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.MlKitReportReader
import io.github.idarkdeveloper.mizan.data.ReportReader
import io.github.idarkdeveloper.mizan.data.ScaleLine
import io.github.idarkdeveloper.mizan.data.ScaleRead
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.readScaleReport
import org.json.JSONArray
import java.util.Locale

/*
 * "Share to Mizan": a scale app's report image shared to this app opens the body composition editor filled in, for
 * you to check and save (the web app's app.js shareCheck and compSheet). Nothing is stored until you press Save.
 */

/** A report that was read: [id] tells one share from the next. */
data class Shared(val id: Int, val read: ScaleRead, val lines: List<ScaleLine>)

object SharedReport {
    const val NOTE = "Read from the report you shared. Check the numbers against it, fix any that are off, then save."
    private const val SEEN = "mizanShareSeen"

    var reader: ReportReader = MlKitReportReader
    /** The report whose editor is on screen, or null. */
    var active by mutableStateOf<Shared?>(null); private set
    /** The numbers the editor fills in; cleared once you move on to another date from the history. */
    var prefill by mutableStateOf<Shared?>(null); private set
    private var count = 0

    /** An image shared from another app. */
    fun accept(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) return
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 || intent.getBooleanExtra(SEEN, false)) return
        intent.putExtra(SEEN, true)                    // the same intent comes back if the activity is recreated
        @Suppress("DEPRECATION")
        val uri = (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)) ?: return
        if (uri.scheme != "content") return            // only what the other app hands over, never a path on the phone
        reader.read(context.applicationContext, uri, ::take)
    }

    /** What was read: open the editor, or say why not. */
    fun take(lines: List<ScaleLine>?) {
        if (lines == null) return Toasts.show("Couldn't open that image. Try sharing it again.")
        val read = readScaleReport(lines)
        if (!read.usable) return Toasts.show("Couldn't find weight, body fat or muscle in that image")
        val next = Shared(++count, read, lines)
        prefill = next; active = next
    }

    fun movedOn() { prefill = null }
    fun close() { prefill = null; active = null }

    /** The numbers as the editor's text boxes hold them. */
    fun texts(fields: List<CompField>): Map<String, String> {
        val vals = prefill?.read?.vals ?: return emptyMap()
        return fields.mapNotNull { f -> vals[f.key]?.let { v -> f.key to if (f.whole) Math.round(v).toString() else "%.1f".format(Locale.UK, v) } }.toMap()
    }

    /** What the app read, as the web app copies it: [[text, x, y, w, h], …]. */
    fun rawText(): String = JSONArray().also { a -> prefill?.lines?.forEach { l -> a.put(JSONArray().put(l.t).put(l.x).put(l.y).put(l.w).put(l.h)) } }.toString()
}

/** The shared report's editor, over whichever tab was showing. */
@Composable
internal fun SharedReportHost(store: Store, content: Content) {
    val shared = SharedReport.active ?: return
    key(shared.id) { TrackScreen(store, content, "comp:${shared.read.day}") { SharedReport.close() } }
}

/** Under Save, when the numbers came from a shared report. */
@Composable
internal fun SharedReportCopy() {
    if (SharedReport.prefill == null) return
    val context = LocalContext.current
    TextButton(modifier = Modifier.heightIn(min = 48.dp), onClick = {
        runCatching { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Scale report", SharedReport.rawText())) }
            .fold({ Toasts.show("Copied. Paste it to whoever looks after the app.") }, { Toasts.show("Couldn't copy on this phone") })
    }) { Text("Numbers wrong or missing? Copy what the app read") }
}

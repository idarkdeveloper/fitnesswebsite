package io.github.idarkdeveloper.mizan.ui

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Health
import io.github.idarkdeveloper.mizan.data.HealthKind
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.healthDenied
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.watchText
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "just now", "5 min ago", "3 h ago", or the date (the web app's ago()). */
internal fun healthAgo(iso: String, now: Instant = Instant.now()): String {
    val at = runCatching { Instant.parse(iso) }.getOrNull() ?: return "not yet"
    val s = maxOf(0L, now.epochSecond - at.epochSecond)
    return when {
        s < 60 -> "just now"
        s < 3600 -> "${Math.round(s / 60.0)} min ago"
        s < 86400 -> "${Math.round(s / 3600.0)} h ago"
        else -> shortDate(at.atZone(ZoneId.systemDefault()).toLocalDate().toString())
    }
}

/** The line under the Health Connect row in Profile. */
internal fun healthLine(store: Store, available: Boolean): String = when {
    !available -> "Health Connect is not available on this phone"
    !store.healthConnected -> "Not connected"
    store.healthDenied().size == HealthKind.entries.size -> "Health Connect · connected, but nothing is allowed"
    store.healthState.optString("error").isNotEmpty() -> "Health Connect · could not read"
    else -> "Health Connect · synced ${healthAgo(store.healthState.optString("last"))}"
}

/** The Health Connect screen (the web app's "Galaxy Watch & Samsung Health" sheet). */
@Composable
internal fun HealthPage(store: Store, content: Content, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var privacy by rememberSaveable { mutableStateOf(false) }
    val available = Health.available(context)
    fun read(say: Boolean) {
        scope.launch {
            busy = true
            val result = Health.refresh(context, store, force = true)
            if (say && result != null) note = result
            busy = false
        }
    }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.isEmpty()) note = "No access given. You can allow it in Health Connect settings."
        else {
            store.changeHealth(true)
            note = "Connected: ${HealthKind.entries.filter { it.permission in granted }.joinToString(", ") { it.label.lowercase() }}"
            read(say = true)
        }
    }
    // Read when the screen opens and when you come back to it from the permission settings or Samsung Health.
    val lifecycle = (context as? ComponentActivity)?.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) read(say = false) }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    if (privacy) {
        BackHandler { privacy = false }
        PrivacyPage(content) { privacy = false }
        return
    }
    HealthView(
        store, available, note, busy, back,
        onConnect = { runCatching { ask.launch(Health.permissions) }.onFailure { note = "Health Connect: ${it.message ?: "something went wrong"}" } },
        onSync = { note = ""; read(say = true) },
        onSettings = { if (!openHealthSettings(context)) note = "Open Health Connect from your phone settings" },
        onStop = { Health.stop(store); note = "Stopped. To remove access fully, open Health Connect permissions." },
        onPrivacy = { privacy = true },
    )
}

private fun openHealthSettings(context: Context): Boolean =
    runCatching { context.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }.isSuccess

private const val MISSING = "Missing steps or sleep? In Samsung Health open Settings → Health Connect and allow Samsung Health to share them. Keep the Galaxy Wearable app connected so the watch syncs to your phone."

/** The screen itself, apart from the phone's permission screens, so tests can show every state. */
@Composable
internal fun HealthView(
    store: Store, available: Boolean, note: String, busy: Boolean, back: () -> Unit,
    onConnect: () -> Unit, onSync: () -> Unit, onSettings: () -> Unit, onStop: () -> Unit, onPrivacy: () -> Unit,
) {
    ScreenHeader("Galaxy Watch & Samsung Health", "", back)
    if (note.isNotEmpty()) Panel(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) { Text(note, color = Garden.Text) }
    if (!available) {
        EmptyNote("Health Connect is not available on this phone. Install or update \"Health Connect\" from the Play Store first.")
        return
    }
    if (!store.healthConnected) {
        Text("Read what Samsung Health and your Galaxy Watch recorded: steps, sleep, weight, workouts and active calories. Mizan only reads; it never writes to Health Connect.", color = Garden.Text)
        BigButton("Connect Health Connect", onConnect)
        Text(
            "1. Tap Connect and allow the data types in the Health Connect screen.\n" +
                "2. In Samsung Health: Settings → Health Connect, and allow Samsung Health to share Steps, Sleep, Weight and Exercise.\n" +
                "3. Values you type in yourself are never overwritten.",
            color = Garden.Muted, fontSize = TextSize.Label,
        )
        TextButton(onClick = onPrivacy, modifier = Modifier.heightIn(min = 48.dp)) { Text("How Mizan uses this data") }
        return
    }

    val state = store.healthState
    val denied = store.healthDenied()
    val last = state.optString("last")
    val kinds = state.optJSONObject("kinds")
    val error = state.optString("error")
    val nothingAllowed = denied.size == HealthKind.entries.size
    val attention = nothingAllowed || error.isNotEmpty() || HealthKind.entries.any { kinds?.optJSONObject(it.type)?.optString("state") == "error" }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (nothingAllowed) "Not allowed" else "Connected", color = Garden.Text, fontWeight = FontWeight.Bold)
                Text("Health Connect · synced ${healthAgo(last)}", color = Garden.Muted, fontSize = TextSize.Label)
            }
            Text(if (attention) "Needs attention" else "✓ On", color = if (attention) Garden.Warn else Garden.Leaf, fontWeight = FontWeight.Bold)
        }
        if (nothingAllowed) Text("Mizan has no permission in Health Connect, so nothing fills in. Tap Allow missing data, or Health Connect permissions.", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 8.dp))
        if (error.isNotEmpty()) Text("Could not read: $error", color = Garden.Warn, fontSize = TextSize.Label, modifier = Modifier.padding(top = 8.dp))
    }
    Text("Steps, sleep, weight and body fat for the last 14 days fill in automatically when you open Mizan. Anything you type in yourself stays as you wrote it.", color = Garden.Muted, fontSize = TextSize.Label)

    if (kinds != null) {
        GroupLabel("Today, from the last read")
        RowGroup(HealthKind.entries.map { kind -> { KindRow(kind, kinds.optJSONObject(kind.type)) } })
    }
    SleepStatus(state, denied, onConnect)
    FatStatus(state, denied, onConnect)
    store.watchText(todayKey()).takeIf { it.isNotEmpty() }?.let { Text("Today from your watch: $it.", color = Garden.Text, fontSize = TextSize.Label) }

    BigButton(if (busy) "Reading Health Connect…" else "Sync now") { if (!busy) onSync() }
    if (denied.isNotEmpty()) {
        OutlinedButton(onClick = onConnect, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Allow missing data") }
        Text("Not allowed yet: ${HealthKind.entries.filter { it.type in denied }.joinToString(", ") { it.label.lowercase() }}. If nothing opens, allow them under Health Connect permissions.", color = Garden.Muted, fontSize = TextSize.Small)
    }
    OutlinedButton(onClick = onSettings, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Health Connect permissions") }
    Text(MISSING, color = Garden.Muted, fontSize = TextSize.Small)
    TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop using Health Connect") }
}

@Composable
private fun KindRow(kind: HealthKind, answer: JSONObject?) {
    val line = when (answer?.optString("state")) {
        "denied" -> "Not allowed"
        "error" -> "Could not read: ${answer.optString("error")}"
        "ok" -> answer.optString("today").ifEmpty { "Nothing in Health Connect for today" }
        else -> "Not read yet"
    }
    val kept = answer?.optString("kept").orEmpty()
    ListRow(
        kind.label,
        line + if (kept.isEmpty()) "" else "\nThe log keeps $kept (typed by you, or from your account). To use Health Connect's, remove that entry in the Daily log, then tap Sync now.",
    )
}

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
private fun clock(iso: String) = runCatching { CLOCK.format(Instant.parse(iso).atZone(ZoneId.systemDefault())) }.getOrDefault("")

@Composable
private fun Notice(title: String, text: String, button: String? = null, onClick: () -> Unit = {}) = Panel {
    Text(title, color = Garden.Text, fontWeight = FontWeight.Bold)
    Text(text, color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
    if (button != null) OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp)) { Text(button) }
}

/** Sleep from Health Connect: what was last read, or why nothing arrives (the web app's hcSleepStatus). */
@Composable
private fun SleepStatus(state: JSONObject, denied: Set<String>, allow: () -> Unit) {
    val last = state.optJSONObject("sleepLast")
    when {
        "sleep" in denied -> Notice("Sleep: not allowed", "Mizan has no permission to read sleep in Health Connect, so the Sleep tile stays empty.", "Allow sleep", allow)
        state.optString("sleepErr").isNotEmpty() -> Notice("Sleep: could not read", state.optString("sleepErr"))
        last != null -> {
            val end = last.optString("end"); val mins = last.optInt("mins")
            val day = runCatching { shortDate(LocalDate.ofInstant(Instant.parse(end), ZoneId.systemDefault()).toString()) }.getOrDefault("")
            Text("Last sleep read: $day, ${clock(last.optString("start"))}–${clock(end)}, ${mins / 60}h ${"%02d".format(mins % 60)}m asleep. It counts on the day you wake up.", color = Garden.Text, fontSize = TextSize.Label)
        }
        state.optString("last").isNotEmpty() -> Notice(
            "Sleep: nothing in Health Connect",
            "Mizan may read sleep, but Health Connect has no sleep from the last 14 days. Samsung Health isn't sharing it yet:\n" +
                "1. Samsung Health → ⋮ → Settings → Health Connect.\n2. Turn on Sleep under the data Samsung Health shares.\n" +
                "3. Wear the watch overnight, open Samsung Health in the morning so it syncs, then tap Sync now here.",
        )
    }
}

/** Body fat from Health Connect: your permission, and a scale app that shares it (the web app's hcFatStatus). */
@Composable
private fun FatStatus(state: JSONObject, denied: Set<String>, allow: () -> Unit) {
    val last = state.optString("fatLast")
    when {
        "bodyFat" in denied -> Notice("Body fat: not allowed", "Allow it and the body fat % your smart scale's app saves to Health Connect fills in by itself. Muscle and visceral fat are not in Health Connect, so those stay typed in.", "Allow body fat", allow)
        last.isNotEmpty() -> Text("Last body fat read: ${shortDate(last)}.", color = Garden.Text, fontSize = TextSize.Label)
        state.optString("last").isNotEmpty() -> Text("Body fat: nothing in Health Connect from the last 14 days. It only arrives if your scale's app shares body fat with Health Connect.", color = Garden.Text, fontSize = TextSize.Label, style = MaterialTheme.typography.bodyMedium)
    }
}

package io.github.idarkdeveloper.mizan.ui

import androidx.compose.ui.semantics.heading
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.DayWidget
import io.github.idarkdeveloper.mizan.data.Reminders
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.Training
import io.github.idarkdeveloper.mizan.data.mergeBackup
import io.github.idarkdeveloper.mizan.data.readBackup
import io.github.idarkdeveloper.mizan.data.replaceWithBackup
import io.github.idarkdeveloper.mizan.data.seedFoods
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.webBackup
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** Name, the email only you see, and where sign-in and sync live (the web app's account sheet). */
@Composable
internal fun YouPage(store: Store, back: () -> Unit, onAccount: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(store.name) }
    var email by rememberSaveable { mutableStateOf(store.profileEmail) }
    ScreenHeader("Account", "", back)
    Input(name, "Name") { name = it.take(40); store.rename(name) }
    Input(email, "Email") { email = it.take(80); store.changeProfileEmail(email) }
    Text("Your email here is only for you; it is never uploaded.", color = Garden.Muted)
    GroupLabel("Back up & sync")
    RowGroup(listOf({ ListRow(if (store.email.isEmpty()) "Sign in" else store.email, syncSubline(store), onAccount) { Chevron() } }))
}

/** Which days you train; the last one cannot be switched off. */
@Composable
internal fun DaysPage(t: Training, back: () -> Unit) {
    ScreenHeader("Training days", "Choose the days you want to train. Your routine's sessions rotate across them; the other days are rest days.", back)
    RowGroup((1..7).map { d ->
        {
            val on = d in t.days
            val name = DayOfWeek.of(d).getDisplayName(TextStyle.FULL, Locale.UK)
            Row48(name, on) { if (on && t.days.size <= 1) Toasts.show("Keep at least one training day") else t.toggleDay(d) }
        }
    })
    Text("${t.days.size} ${if (t.days.size == 1) "day" else "days"} per week. Most people do well with 3–4.", color = Garden.Muted)
}

@Composable
private fun Row48(title: String, on: Boolean, onClick: () -> Unit) =
    ListRow(title, if (on) "Training day" else "Rest day", onClick, leading = { Tick(on) })

/** What the home screen widget shows, and a button that asks Android to place it. */
@Composable
internal fun WidgetPage(back: () -> Unit) {
    val context = LocalContext.current
    val manager = remember { AppWidgetManager.getInstance(context) }
    val provider = remember { ComponentName(context, DayWidget::class.java) }
    val count = remember { runCatching { manager.getAppWidgetIds(provider).size }.getOrDefault(0) }
    ScreenHeader("Home screen widget", "", back)
    Text("How much of your day is done, and your water, on your home screen. Tap it to open Mizan.", color = Garden.Text)
    if (runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false)) BigButton("Add widget") {
        val asked = runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
        Toasts.show(if (asked) "Confirm on the next screen to place the widget" else "Touch and hold your home screen → Widgets → Mizan")
    }
    if (count > 0) Text(if (count == 1) "One Mizan widget is on your home screen." else "$count Mizan widgets are on your home screen.", color = Garden.Muted)
    Text("Or: touch and hold an empty spot on your home screen → Widgets → Mizan.", color = Garden.Muted)
}

/** A backup file of everything, and loading one back in. The file is picked with Android's own file screen: no permission needed. */
@Composable
internal fun DataPage(store: Store, back: () -> Unit) {
    val context = LocalContext.current
    var note by rememberSaveable { mutableStateOf("") }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }     // the file waiting for "Replace" or "Merge"
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) note = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(store.webBackup().toString(2).toByteArray()) }
            "Backup saved."
        }.getOrDefault("Couldn't save the file.")
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }.getOrNull()
            if (text != null && readBackup(text) != null) { pending = text; note = "" } else { pending = null; note = "That file doesn't look like a Mizan backup" }
        }
    }
    val signedIn = store.email.isNotEmpty()
    ScreenHeader("Your data", "Download a backup file of everything in Mizan, or load one back in." + if (signedIn) " While signed in, importing merges the file into your synced data." else "", back)
    BigButton("Export data") { save.launch("pulsefit-backup-${todayKey()}.json") }
    OutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Import data") }
    pending?.let { text ->
        Panel {
            Text(if (signedIn) "Merge this backup?" else "Replace what is on this phone?", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
            Text(if (signedIn) "Workouts are combined and the highest levels are kept. Your settings stay as they are."
                else "Everything saved in this app is replaced by what is in the file.", color = Garden.Muted, modifier = Modifier.padding(vertical = 8.dp))
            BigButton(if (signedIn) "Merge backup" else "Import this backup") {
                val file = readBackup(text)
                if (file != null) {
                    if (signedIn) { store.mergeBackup(file); note = "Backup merged" }
                    else { store.replaceWithBackup(file); Garden.use(store.theme); note = "Data imported" }
                    Reminders.schedule(context, store); DayWidget.refresh(context)
                }
                pending = null
            }
            TextButton(onClick = { pending = null }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        }
    }
    if (note.isNotEmpty()) Text(note, color = Garden.Text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    Text("The file is the same kind the Mizan website exports, so either app can read it.", color = Garden.Muted)
}

@Composable
internal fun HelpPage(back: () -> Unit, open: (String) -> Unit) {
    ScreenHeader("Help & privacy", "", back)
    RowGroup(listOf(
        { ListRow("Help & FAQ", onClick = { open("faq") }) { Chevron() } },
        { ListRow("Privacy & terms", onClick = { open("privacy") }) { Chevron() } },
    ))
}

/** Tap a question to show its answer. */
@Composable
internal fun FaqPage(content: Content, back: () -> Unit) {
    var shown by rememberSaveable { mutableStateOf(-1) }
    ScreenHeader("Help & FAQ", "", back)
    content.faq.forEachIndexed { i, (q, a) ->
        val on = shown == i
        Panel(Modifier.semantics { stateDescription = if (on) "Answer shown" else "Answer hidden" }, onClick = { shown = if (on) -1 else i }) {
            Text(q, color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            if (on) Text(a, color = Garden.Muted, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
internal fun PrivacyPage(content: Content, back: () -> Unit) {
    ScreenHeader("Privacy & Terms", "", back)
    content.privacy.forEach { (title, text) -> Panel { Text(title, color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() }); Text(text, color = Garden.Muted, modifier = Modifier.padding(top = 4.dp)) } }
}

@Composable
internal fun ResetPage(store: Store, content: Content, back: () -> Unit, export: () -> Unit) {
    val context = LocalContext.current
    ScreenHeader("Reset everything?", "All progress, workouts, health logs, progress photos and settings are deleted. This cannot be undone." +
        if (store.email.isNotEmpty()) " You are signed out. Your account is not touched." else "", back)
    TextButton(onClick = export, modifier = Modifier.heightIn(min = 48.dp)) { Text("Export a backup first") }
    BigButton("Keep my data", back)
    OutlinedButton(onClick = {
        val theme = store.theme
        store.reset()
        // start again the way a first run does, keeping the look
        store.changeTheme(theme); Garden.use(theme)
        store.seedFoods(content.quickFoods)
        Reminders.schedule(context, store); DayWidget.refresh(context)
        back()
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Reset everything") }
}

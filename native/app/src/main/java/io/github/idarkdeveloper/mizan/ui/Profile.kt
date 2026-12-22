package io.github.idarkdeveloper.mizan.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.connect.client.PermissionController
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Health
import io.github.idarkdeveloper.mizan.data.Reminders
import io.github.idarkdeveloper.mizan.data.Store
import kotlinx.coroutines.launch
import java.util.Locale

/** Profile and settings: your name, your daily goals, how the app looks, and your data. */
@Composable
internal fun ProfileScreen(store: Store, back: () -> Unit, onAccount: () -> Unit) {
    var editing by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var healthNote by remember { mutableStateOf("") }
    var restOpen by remember { mutableStateOf(false) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val askHealth = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.isNotEmpty()) { store.changeHealth(true); scope.launch { healthNote = Health.read(context, store)?.let { "Connected. Today: $it" } ?: "Connected. Nothing recorded for today yet." } }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Profile", "Your name, goals, appearance and data.", back)
        GroupLabel("You")
        RowGroup(listOf({ ListRow("Name", store.name.ifEmpty { "Not set" }, { editing = "name" }) { Chevron() } }))
        GroupLabel("Account")
        RowGroup(listOf({ ListRow(if (store.email.isEmpty()) "Sign in" else store.email, "Bring your data from the Mizan app into this one", onAccount) { Chevron() } }))
        GroupLabel("Daily goals")
        RowGroup(listOf(
            { ListRow("Water", "%.1f L a day".format(Locale.UK, store.waterGoal / 1000f), { editing = "water" }) { Chevron() } },
            { ListRow("Steps", "%,d a day".format(Locale.UK, store.stepGoal.toInt()), { editing = "steps" }) { Chevron() } },
            { ListRow("Sleep", "${(store.sleepGoal / 60).toInt()} h ${(store.sleepGoal % 60).toInt()} min a night", { editing = "sleep" }) { Chevron() } },
            { ListRow("Goal weight", store.goalWeight?.let { "%.1f kg".format(Locale.UK, it) } ?: "Not set", { editing = "weight" }) { Chevron() } },
        ))
        GroupLabel("Training")
        RowGroup(listOf(
            { Column {
                ListRow("Rest timer", "${store.restSeconds} seconds", { restOpen = !restOpen }) { Chevron() }
                if (restOpen) Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { RestChips(store.restSeconds) { store.changeRest(it); restOpen = false } }
            } },
            { ListRow("Warm-up", if (store.warmup) "A few minutes of moves for that day, before each workout" else "Off", { store.changeWarmup(!store.warmup) }, leading = { Tick(store.warmup) }) },
            { ListRow("Voice coach", if (store.voice) "Reads out each set and counts down your rest" else "Off", { store.changeVoice(!store.voice) }, leading = { Tick(store.voice) }) },
        ))
        GroupLabel("Phone")
        RowGroup(listOf(
            { ListRow("Water reminder", if (store.waterReminder) "On: every 2 hours, 09:00 to 21:00, until you reach your goal" else "Off", {
                val on = !store.waterReminder
                store.changeWaterReminder(on); Reminders.schedule(context, on)
                if (on && Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }, leading = { Tick(store.waterReminder) }) },
            { ListRow("Health Connect", when { !Health.available(context) -> "Not available on this phone"; store.healthConnected -> healthNote.ifEmpty { "Connected: steps, sleep and weight are read when you open the app" }; else -> "Read steps, sleep and weight from Samsung Health or your watch" }, {
                if (Health.available(context)) { if (store.healthConnected) { store.changeHealth(false); healthNote = "" } else askHealth.launch(Health.permissions) }
            }, leading = { Tick(store.healthConnected) }) },
        ))
        GroupLabel("Appearance")
        PALETTES.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { p ->
                    val on = store.theme == p.id
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Garden.Apricot else Garden.Surface)
                            .clickable(role = Role.RadioButton) { store.changeTheme(p.id); Garden.use(p.id) }.semantics { selected = on }.heightIn(min = 52.dp).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(p.primary).border(1.5.dp, p.border, CircleShape))
                        Text(p.name, color = if (on) Garden.Ink else Garden.Text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
        GroupLabel("Data")
        RowGroup(listOf(
            { ListRow("Export my data", "A backup file you can save or send to yourself", {
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_SUBJECT, "Mizan backup").putExtra(Intent.EXTRA_TEXT, store.export()), "Export my data"))
            }) { Chevron() } },
            { ListRow("Reset all progress", "Deletes everything saved in this app", { editing = "reset" }) { Chevron() } },
        ))
        Text("Mizan Native, the Kotlin version. What you enter here stays on this phone.", color = Garden.Muted)
    }
    val close = { editing = "" }
    when (editing) {
        "name" -> TextDialog("Your first name", store.name, close) { store.rename(it); close() }
        "water" -> NumberDialog("Water goal", "litres a day", store.waterGoal / 1000f, 0.5f, 6f, true, close) { v -> v?.let { store.changeGoals(water = it * 1000f) }; close() }
        "steps" -> NumberDialog("Step goal", "steps a day", store.stepGoal, 1000f, 50000f, false, close) { v -> v?.let { store.changeGoals(steps = it) }; close() }
        "sleep" -> NumberDialog("Sleep goal", "hours a night", store.sleepGoal / 60f, 4f, 12f, true, close) { v -> v?.let { store.changeGoals(sleep = it * 60f) }; close() }
        "weight" -> NumberDialog("Goal weight", "kg (empty for none)", store.goalWeight, 30f, 300f, true, close) { v -> store.changeGoalWeight(v); close() }
        "reset" -> AlertDialog(
            onDismissRequest = close, containerColor = Garden.Surface,
            title = { Text("Reset all progress?") },
            text = { Text("This deletes everything saved in this app: your log, journal, goals, notes and settings. It cannot be undone.") },
            confirmButton = { Button(onClick = { store.reset(); Reminders.schedule(context, false); Garden.use("garden"); close() }) { Text("Delete everything") } },
            dismissButton = { TextButton(onClick = close) { Text("Keep my data") } },
        )
    }
}

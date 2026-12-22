package io.github.idarkdeveloper.mizan.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Health
import io.github.idarkdeveloper.mizan.data.ReminderSettings
import io.github.idarkdeveloper.mizan.data.Reminders
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.todayKey
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import java.util.Locale

/** Profile and settings: your name, your daily goals, how the app looks, and your data. */
@Composable
internal fun ProfileScreen(store: Store, content: Content, back: () -> Unit, onAccount: () -> Unit) {
    var editing by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var healthNote by remember { mutableStateOf("") }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var restOpen by remember { mutableStateOf(false) }
    val r = store.reminders
    fun set(value: ReminderSettings) {
        val turnedOn = (value.daily.enabled && !r.daily.enabled) || (value.plan.enabled && !r.plan.enabled) || (value.water.enabled && !r.water.enabled)
        store.changeReminders(value); Reminders.schedule(context, store)
        if (turnedOn && Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val askHealth = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.isNotEmpty()) { store.changeHealth(true); scope.launch { healthNote = Health.read(context, store)?.let { "Connected. Today: $it" } ?: "Connected. Nothing recorded for today yet." } }
    }
    var targets by rememberSaveable { mutableStateOf(false) }
    if (targets) {
        BackHandler { targets = false }
        MealPage { TargetsView(store, content) { targets = false } }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Profile", "Your name, goals, appearance and data.", back)
        GroupLabel("You")
        RowGroup(listOf({ ListRow("Name", store.name.ifEmpty { "Not set" }, { editing = "name" }) { Chevron() } }))
        GroupLabel("Account")
        RowGroup(listOf({ ListRow(if (store.email.isEmpty()) "Sign in" else store.email, "Bring your data from the Mizan app into this one", onAccount) { Chevron() } }))
        GroupLabel("Food")
        RowGroup(listOf({ ListRow("Targets & body profile", store.targets(todayKey())?.let { "${thousands(it.kcal)} kcal a day · ${it.protein} g protein" } ?: "Not set up yet", { targets = true }) { Chevron() } }))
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
            { ReminderRow("Reminder", if (r.daily.enabled) "Daily at ${r.daily.time}" else "Off", r.daily.enabled, "Daily reminder", { editing = "remDaily" }) { set(r.copy(daily = r.daily.copy(enabled = it))) } },
            { ReminderRow("Meal plan reminder", if (r.plan.enabled) "${WEEKDAYS[r.plan.day.mod(7)]}s at ${r.plan.time} · plan & groceries" else "Off", r.plan.enabled, "Weekly meal plan reminder", { editing = "remPlan" }) { set(r.copy(plan = r.plan.copy(enabled = it))) } },
            { ReminderRow("Water reminder", if (r.water.enabled) "Every ${hours(r.water.every)} h, ${r.water.from}–${r.water.to}" else "Off", r.water.enabled, "Water reminder", { editing = "remWater" }) { set(r.copy(water = r.water.copy(enabled = it))) } },
            { ListRow("Send a test notification", "Phone notifications arrive even when Mizan is closed. Android may deliver them a few minutes late to save battery.", {
                if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                else Reminders.test(context)
            }) { Chevron() } },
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
        "remDaily" -> FormDialog("Daily reminder", listOf(Field("time", "Time", Kind.TIME, r.daily.time)), "Save", close) { v -> set(r.copy(daily = r.daily.copy(time = v.getValue("time")))); close() }
        "remPlan" -> FormDialog("Meal plan reminder", listOf(
            Field("day", "Day", Kind.CHOICE, r.plan.day.toString(), listOf(1, 2, 3, 4, 5, 6, 0).map { it.toString() to WEEKDAYS[it] }),
            Field("time", "Time", Kind.TIME, r.plan.time),
        ), "Save", close) { v -> set(r.copy(plan = r.plan.copy(day = v.getValue("day").toInt(), time = v.getValue("time")))); close() }
        "remWater" -> FormDialog("Water reminder", listOf(
            Field("every", "Every", Kind.CHOICE, hours(r.water.every), listOf("1", "1.5", "2", "3", "4").map { it to "$it hours" }),
            Field("from", "From", Kind.TIME, r.water.from), Field("to", "Until", Kind.TIME, r.water.to),
        ), "Save", close) { v -> set(r.copy(water = r.water.copy(every = v.getValue("every").toDouble(), from = v.getValue("from"), to = v.getValue("to")))); close() }
        "name" -> TextDialog("Your first name", store.name, close) { store.rename(it); close() }
        "water" -> NumberDialog("Water goal", "litres a day", store.waterGoal / 1000f, 0.5f, 6f, true, close) { v -> v?.let { store.changeGoals(water = it * 1000f) }; close() }
        "steps" -> NumberDialog("Step goal", "steps a day", store.stepGoal, 1000f, 50000f, false, close) { v -> v?.let { store.changeGoals(steps = it) }; close() }
        "sleep" -> NumberDialog("Sleep goal", "hours a night", store.sleepGoal / 60f, 4f, 12f, true, close) { v -> v?.let { store.changeGoals(sleep = it * 60f) }; close() }
        "weight" -> NumberDialog("Goal weight", "kg (empty for none)", store.goalWeight, 30f, 300f, true, close) { v -> store.changeGoalWeight(v); close() }
        "reset" -> AlertDialog(
            onDismissRequest = close, containerColor = Garden.Surface,
            title = { Text("Reset all progress?") },
            text = { Text("This deletes everything saved in this app: your log, journal, goals, notes and settings. It cannot be undone.") },
            confirmButton = { Button(onClick = { store.reset(); Reminders.schedule(context, store); Garden.use("garden"); close() }) { Text("Delete everything") } },
            dismissButton = { TextButton(onClick = close) { Text("Keep my data") } },
        )
    }
}

private val WEEKDAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
private fun hours(h: Double) = if (h % 1.0 == 0.0) h.toInt().toString() else h.toString()

/** A reminder: tap the text to change its time, the switch to turn it on or off. */
@Composable
private fun ReminderRow(title: String, sub: String, on: Boolean, label: String, edit: () -> Unit, toggle: (Boolean) -> Unit) {
    ListRow(title, sub, edit) { Switch(checked = on, onCheckedChange = toggle, modifier = Modifier.semantics { contentDescription = label }) }
}

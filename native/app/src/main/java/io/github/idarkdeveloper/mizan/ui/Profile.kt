package io.github.idarkdeveloper.mizan.ui

import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.activity.ComponentActivity
import android.app.NotificationManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Health
import io.github.idarkdeveloper.mizan.data.ReminderSettings
import io.github.idarkdeveloper.mizan.data.Reminders
import io.github.idarkdeveloper.mizan.data.hpSet
import io.github.idarkdeveloper.mizan.data.Shops
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.latestOn
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.todayKey
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

/** A Profile screen to open from outside (Health Connect asks why the app reads health data: "privacy"). */
var profileLink by mutableStateOf<String?>(null)

/** Profile and settings, in the web app's order. Inner screens: you, routine, days, targets, health, widget, data, help, faq, privacy, reset. */
@Composable
internal fun ProfileScreen(store: Store, content: Content, back: () -> Unit, onAccount: () -> Unit) {
    var page by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(profileLink) { profileLink?.let { page = it; profileLink = null } }
    val scroll = rememberScrollState()
    val up = { page = if (page == "faq" || page == "privacy") "help" else "" }
    if (page.isNotEmpty()) {
        BackHandler { up() }
        MealPage {
            when (page) {
                "room" -> RoomMeterScreen(store, up)
                "you" -> YouPage(store, up, onAccount)
                "routine" -> RoutinePicker(content.training(store), up)
                "days" -> DaysPage(content.training(store), up)
                "targets" -> TargetsView(store, content, up)
                "widget" -> WidgetPage(up)
                "health" -> HealthPage(store, content, up)
                "data" -> DataPage(store, up)
                "lock" -> LockPage(up)
                "prayers" -> PrayersScreen(store, content, up)
                "holidays" -> HolidaysPage(store, up)
                "help" -> HelpPage(up) { page = it }
                "faq" -> FaqPage(content, up)
                "privacy" -> PrivacyPage(content, up)
                "reset" -> ResetPage(store, content, up) { page = "data" }
                else -> up()
            }
        }
        return
    }

    var editing by remember { mutableStateOf("") }
    val context = LocalContext.current
    // whether Android lets Mizan notify: looked at again after the permission question and on coming back from Settings
    var asked by remember { mutableIntStateOf(0) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { asked++ }
    val lifecycle = (context as? ComponentActivity)?.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) asked++ }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    var restOpen by remember { mutableStateOf(false) }
    val r = store.reminders
    fun set(value: ReminderSettings) {
        val turnedOn = (value.daily.enabled && !r.daily.enabled) || (value.plan.enabled && !r.plan.enabled) || (value.water.enabled && !r.water.enabled)
        store.changeReminders(value); Reminders.schedule(context, store)
        if (turnedOn && Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val training = content.training(store)

    Column(Modifier.fillMaxSize().verticalScroll(scroll).pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Profile", "", back)
        val name = store.name.trim()
        RowGroup(listOf({
            ListRow(name.ifEmpty { "Add your name" }, syncSubline(store), { page = "you" }, leading = {
                Box(Modifier.size(44.dp).clip(CircleShape).background(Garden.Apricot), contentAlignment = Alignment.Center) {
                    Text((name.firstOrNull() ?: '?').uppercase(), color = Garden.Ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }) { Chevron() }
        }))

        GroupLabel("Training")
        RowGroup(listOf(
            { ListRow("Routine", training.plan.name, { page = "routine" }) { Chevron() } },
            { ListRow("Training days", dayNames(training.days), { page = "days" }) { Chevron() } },
            { Column {
                ListRow("Rest timer", "${store.restSeconds} seconds", { restOpen = !restOpen }) { Chevron() }
                if (restOpen) Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { RestChips(store.restSeconds) { store.changeRest(it); restOpen = false } }
            } },
            { ListRow("Warm-up", if (store.warmup) "A few minutes of moves for that day, before each workout" else "Off", { store.changeWarmup(!store.warmup) }) { Switch(checked = store.warmup, onCheckedChange = { store.changeWarmup(it) }, modifier = Modifier.semantics { contentDescription = "Warm-up" }) } },
            { ListRow("Voice coach", if (store.voice) "Reads out each set and counts down your rest" else "Off", { store.changeVoice(!store.voice) }) { Switch(checked = store.voice, onCheckedChange = { store.changeVoice(it) }, modifier = Modifier.semantics { contentDescription = "Voice coach" }) } },
            { ReminderRow("Reminder", if (r.daily.enabled) "Daily at ${r.daily.time}" else "Off", r.daily.enabled, "Daily reminder", { editing = "remDaily" }) { set(r.copy(daily = r.daily.copy(enabled = it))) } },
        ))

        GroupLabel("Body & targets")
        val today = todayKey()
        val t = store.targets(today)
        val goal = store.goalWeight
        // losing: the same test the target uses
        val losing = goal != null && (store.latestOn("weight", today)?.second ?: 0f) - 0.2f > goal
        RowGroup(listOf(
            { ListRow("Calorie target", t?.let { "${thousands(it.kcal)} kcal" + if (losing) " · losing ${trim(store.rate)} kg a week" else "" } ?: "Not set up yet", { page = "targets" }) { Chevron() } },
            { ListRow("Goals", listOfNotNull(goal?.let { "%.1f kg".format(Locale.UK, it) }, "${thousands(store.stepGoal)} steps",
                "${(store.sleepGoal / 60).toInt()}h ${"%02d".format((store.sleepGoal % 60).toInt())}m", "${trim(store.waterGoal / 1000f)} L").joinToString(" · "), { page = "targets" }) { Chevron() } },
            { ReminderRow("Meal plan reminder", if (r.plan.enabled) "${WEEKDAYS[r.plan.day.mod(7)]}s at ${r.plan.time} · plan & groceries" else "Off", r.plan.enabled, "Weekly meal plan reminder", { editing = "remPlan" }) { set(r.copy(plan = r.plan.copy(enabled = it))) } },
            { ListRow("Public holidays", Shops.LANDS[store.hp().str("land")] ?: "Choose your state", { page = "holidays" }) { Chevron() } },
            { ReminderRow("Water reminder", if (r.water.enabled) "Every ${hours(r.water.every)} h, ${r.water.from}–${r.water.to}" else "Off", r.water.enabled, "Water reminder", { editing = "remWater" }) { set(r.copy(water = r.water.copy(enabled = it))) } },
            { ListRow("Prayer time notifications", if (store.prayerAlerts) "On" else "Off", { page = "prayers" }) { Chevron() } },
            { ListRow("Send a test notification", notificationLine(remember(asked) { context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() }, remember(asked) { Reminders.exactAllowed(context) }, r, store.prayerAlerts), {
                if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                else Reminders.test(context)
            }) { Chevron() } },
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

        GroupLabel("Watch & health")
        RowGroup(listOf(
            { ListRow("Galaxy Watch & Samsung Health", healthLine(store, Health.available(context)), { page = "health" }) { Chevron() } },
            { RoomMeterRow(store) { page = "room" } },
            { ListRow("Home screen widget", "My day and your water at a glance", { page = "widget" }) { Chevron() } },
        ))

        GroupLabel("Data")
        LaunchedEffect(Unit) { io.github.idarkdeveloper.mizan.data.AppLock.load(context) }
        RowGroup(listOf(
            { ListRow("App lock", lockLine(), { page = "lock" }) { Chevron() } },
            { ListRow("Export or import data", "", { page = "data" }) { Chevron() } },
            { ListRow("Help & privacy", "", { page = "help" }) { Chevron() } },
            { ListRow("Reset all progress", "", { page = "reset" }) { Chevron() } },
            { VersionRow() },
        ))
        if (io.github.idarkdeveloper.mizan.data.AppUpdate.newer(context)) UpdateBanner()
        Text("What you enter here stays on this phone unless you sign in and switch syncing on.", color = Garden.Muted)
    }
    val close = { editing = "" }
    when (editing) {
        "remDaily" -> FormSheet("Daily reminder", listOf(Field("time", "Time", Kind.TIME, r.daily.time)), "Save", close) { v -> set(r.copy(daily = r.daily.copy(time = v.getValue("time")))); close() }
        "remPlan" -> FormSheet("Meal plan reminder", listOf(
            Field("day", "Day", Kind.CHOICE, r.plan.day.toString(), listOf(1, 2, 3, 4, 5, 6, 0).map { it.toString() to WEEKDAYS[it] }),
            Field("time", "Time", Kind.TIME, r.plan.time),
        ), "Save", close) { v -> set(r.copy(plan = r.plan.copy(day = v.getValue("day").toInt(), time = v.getValue("time")))); close() }
        "remWater" -> FormSheet("Water reminder", listOf(
            Field("every", "Every", Kind.CHOICE, hours(r.water.every), listOf("1", "1.5", "2", "3", "4").map { it to "$it hours" }),
            Field("from", "From", Kind.TIME, r.water.from), Field("to", "Until", Kind.TIME, r.water.to),
        ), "Save", close) { v -> set(r.copy(water = r.water.copy(every = v.getValue("every").toDouble(), from = v.getValue("from"), to = v.getValue("to")))); close() }
    }
}

/** Whether phone notifications can arrive (the web app's nativeNotifLine). */
internal fun notificationLine(allowed: Boolean, exact: Boolean, r: ReminderSettings, prayers: Boolean = false): String = when {
    allowed -> "Phone notifications are on. They arrive even when Mizan is closed." + if (exact) " They arrive on time." else " Android may deliver them a few minutes late to save battery."
    r.daily.enabled || r.plan.enabled || r.water.enabled || prayers -> "Notifications are turned off for Mizan. Turn them on in Android Settings → Apps → Mizan → Notifications → Allow notifications."
    else -> "Turning a reminder on asks Android to allow notifications."
}

private val WEEKDAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
private fun hours(h: Double) = if (h % 1.0 == 0.0) h.toInt().toString() else h.toString()
private fun trim(v: Float) = "%.2f".format(Locale.UK, v).trimEnd('0').trimEnd('.')
private fun dayNames(days: List<Int>) = days.sorted().joinToString(", ") { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, Locale.UK) }.ifEmpty { "None" }

/** A reminder: tap the text to change its time, the switch to turn it on or off. */
@Composable
private fun ReminderRow(title: String, sub: String, on: Boolean, label: String, edit: () -> Unit, toggle: (Boolean) -> Unit) {
    ListRow(title, sub, edit) { Switch(checked = on, onCheckedChange = toggle, modifier = Modifier.semantics { contentDescription = label }) }
}

/** Which state's public holidays the shopping advice knows (data/Shops.kt). */
@Composable
private fun HolidaysPage(store: Store, back: () -> Unit) {
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Public holidays", "", back)
        Text("Shops are closed on these days, so the meal plan, its reminder and the grocery list tell you to shop before them. Holidays of single towns are not included.", color = Garden.Muted)
        Choices(listOf("" to "Only the holidays all states share") + Shops.LANDS.toList(), store.hp().str("land").takeIf { it in Shops.LANDS }.orEmpty()) {
            store.hpSet("land" to it); Reminders.schedule(context, store)
        }
    }
}

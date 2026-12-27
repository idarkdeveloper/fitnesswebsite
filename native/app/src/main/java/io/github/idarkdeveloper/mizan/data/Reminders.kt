package io.github.idarkdeveloper.mizan.data

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import io.github.idarkdeveloper.mizan.MainActivity
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * The reminder settings, in the shape of the web app's synced `reminders` object:
 * { daily: { enabled, time }, plan: { enabled, day (0 = Sunday .. 6), time }, water: { enabled, every (hours), from, to } }.
 */
data class ReminderSettings(
    val daily: Daily = Daily(), val plan: Plan = Plan(), val water: Water = Water(),
) {
    data class Daily(val enabled: Boolean = false, val time: String = "18:00")
    data class Plan(val enabled: Boolean = true, val day: Int = 5, val time: String = "18:00")
    data class Water(val enabled: Boolean = false, val every: Double = 2.0, val from: String = "09:00", val to: String = "21:00")

    fun json(): JSONObject = obj(
        "daily" to obj("enabled" to daily.enabled, "time" to daily.time),
        "plan" to obj("enabled" to plan.enabled, "day" to plan.day, "time" to plan.time),
        "water" to obj("enabled" to water.enabled, "every" to water.every, "from" to water.from, "to" to water.to),
    )

    companion object {
        fun from(o: JSONObject?): ReminderSettings {
            val d = o?.optJSONObject("daily"); val p = o?.optJSONObject("plan"); val w = o?.optJSONObject("water")
            return ReminderSettings(
                Daily(d?.optBoolean("enabled") ?: false, d?.optString("time", "18:00") ?: "18:00"),
                Plan(p?.optBoolean("enabled", true) ?: true, p?.optInt("day", 5) ?: 5, p?.optString("time", "18:00") ?: "18:00"),
                Water(w?.optBoolean("enabled") ?: false, w?.optDouble("every", 2.0) ?: 2.0, w?.optString("from", "09:00") ?: "09:00", w?.optString("to", "21:00") ?: "21:00"),
            )
        }
    }
}

/* ---------- When each reminder is next due, as plain functions so they can be tested ---------- */

private fun timeOf(text: String, fallback: LocalTime = LocalTime.of(18, 0)): LocalTime = runCatching { LocalTime.parse(text) }.getOrDefault(fallback)

/** The first of [times] after [now], not skipped by [skip], on a day that [wanted] accepts, looking [days] ahead. */
fun nextFire(now: LocalDateTime, times: List<LocalTime>, skip: (LocalDateTime) -> Boolean = { false }, days: Long = 28, wanted: (LocalDate) -> Boolean): LocalDateTime? {
    for (i in 0L..days) {
        val day = now.toLocalDate().plusDays(i)
        if (!wanted(day)) continue
        times.sorted().map { day.atTime(it) }.firstOrNull { it.isAfter(now) && !skip(it) }?.let { return it }
    }
    return null
}

/** The web app's waterSlots(): every N hours from `from` until `to`, at most 24 a day. */
fun waterTimes(w: ReminderSettings.Water): List<LocalTime> {
    val step = maxOf(30, Math.round(w.every * 60).toInt())
    val to = timeOf(w.to, LocalTime.of(21, 0)).toSecondOfDay() / 60
    var t = timeOf(w.from, LocalTime.of(9, 0)).toSecondOfDay() / 60
    val out = mutableListOf<LocalTime>()
    while (t <= to && out.size < 24) { out += LocalTime.of(t / 60, t % 60); t += step }
    return out
}

/** Is [now] between the first and (up to an hour after) the last reminder of the day? */
fun inWaterHours(w: ReminderSettings.Water, now: LocalTime): Boolean {
    val times = waterTimes(w); if (times.isEmpty()) return false
    fun minutes(t: LocalTime) = t.toSecondOfDay() / 60
    return minutes(now) in minutes(times.first())..minutes(times.last()) + 59
}

/** Training days only, and not on a day you have already trained. [trainingDays]: 1 = Monday .. 7 = Sunday. */
fun nextWorkout(now: LocalDateTime, s: ReminderSettings.Daily, trainingDays: List<Int>, trained: (LocalDate) -> Boolean): LocalDateTime? =
    if (!s.enabled) null else nextFire(now, listOf(timeOf(s.time))) { it.dayOfWeek.value in trainingDays && !trained(it) }

fun nextPlan(now: LocalDateTime, s: ReminderSettings.Plan, shops: Shops = Shops()): LocalDateTime? =
    if (!s.enabled) null else nextFire(now, listOf(timeOf(s.time))) { it.dayOfWeek.value - 1 == shops.remindIdx(it, s.day) }

/**
 * [reachedToday]: the water goal is already met, so nothing more today. [dry]: inside a fast, so not then. It looks
 * 60 days ahead, because in winter every reminder of a whole Ramadan can fall inside the fast.
 */
fun nextWater(now: LocalDateTime, s: ReminderSettings.Water, reachedToday: Boolean, dry: (LocalDateTime) -> Boolean = { false }): LocalDateTime? =
    if (!s.enabled) null else nextFire(now, waterTimes(s), dry, days = 60) { !(reachedToday && it == now.toLocalDate()) }

/** Is [at] inside a fast? */
fun Store.dryAt(content: Content, at: LocalDateTime): Boolean = dryAt(content, at.toLocalDate().toString(), at.hour * 60 + at.minute)

/** One prayer of one day, and when it begins. */
data class PrayerCall(val day: String, val prayer: String, val at: LocalDateTime)

/**
 * The next prayer to announce after [now]: not one you have already prayed. It starts with yesterday, because in
 * summer yesterday's Isha can begin after midnight. Null when switched off or without a city.
 */
fun Store.nextPrayerCall(content: Content, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): PrayerCall? {
    if (!prayerAlerts) return null
    for (i in -1L..3L) {
        val date = now.toLocalDate().plusDays(i); val day = date.toString()
        val times = prayerTimes(content, day, zone) ?: return null
        PRAYERS.map { PrayerCall(day, it, date.atStartOfDay().plusMinutes(times.getValue(it).toLong())) }
            .firstOrNull { it.at.isAfter(now) && !prayerKept(prayerMark(day, it.prayer)) }?.let { return it }
    }
    return null
}

/** Still worth announcing: not prayed yet, and at most an hour late (the phone may have been off or dozing). */
fun Store.prayerCallDue(content: Content, day: String, prayer: String, now: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Boolean {
    if (!prayerAlerts || prayer !in PRAYERS || prayerKept(prayerMark(day, prayer))) return false
    val at = LocalDate.parse(day).atStartOfDay().plusMinutes((prayerTimes(content, day, zone) ?: return false).getValue(prayer).toLong())
    return !now.isBefore(at.minusMinutes(1)) && now.isBefore(at.plusHours(1))
}

/* ---------- Wording, from the web app ---------- */

fun trainText(names: List<String>): String = if (names.isEmpty()) "Today's session is waiting. A few sets is all it takes!"
else "${if (names.size > 1) "${names.dropLast(1).joinToString(", ")} and ${names.last()}" else names[0]} today. A few sets is all it takes!"

/** Once next week's plan is out (Friday, or earlier before a holiday) it is about next week's shopping. */
fun planTitle(day: LocalDate, shops: Shops = Shops()): String = if (shops.week(day) == 1) "Groceries for next week" else "This week's groceries"

fun planText(day: LocalDate, shops: Shops = Shops()): String = "${if (shops.week(day) == 1) "Next week's" else "This week's"} meal plan is ready. ${shops.advice(day).ifEmpty { "Time to get the groceries." }}"

fun litresText(ml: Float): String = "%.2f".format(java.util.Locale.UK, ml / 1000f).trimEnd('0').trimEnd('.')

fun waterText(had: Float, goal: Float): String =
    if (had > 0f) "${litresText(had)} of ${litresText(goal)} L so far today. Have a glass now." else "Nothing logged yet today. Start with a glass, your goal is ${litresText(goal)} L."

/* ---------- The phone side ---------- */

private const val WORKOUT = "io.github.idarkdeveloper.mizan.REMIND_WORKOUT"
private const val PLAN = "io.github.idarkdeveloper.mizan.REMIND_PLAN"
private const val WATER = "io.github.idarkdeveloper.mizan.WATER_TICK"
private const val GLASS = "io.github.idarkdeveloper.mizan.WATER_GLASS"
private const val PRAYER = "io.github.idarkdeveloper.mizan.PRAYER_TIME"
private const val PRAYED_NOW = "io.github.idarkdeveloper.mizan.PRAYER_PRAYED"
private const val DAY = "day"
private const val WHICH = "prayer"

private enum class Channel(val id: String, val title: String, val about: String, val high: Boolean, val note: Int, val opens: String) {
    WORKOUT_C("workout", "Workout reminders", "On your training days, at the time you chose", true, 1000, "today"),
    WATER_C("water", "Water reminders", "Every few hours until you reach your water goal", false, 3000, "today"),
    PLAN_C("mealplan", "Meal plan reminder", "Once a week, to plan meals and groceries", false, 2000, "plan"),
    PRAYER_C("prayer", "Prayer times", "When each of the five prayers begins", true, 4000, "prayers"),
}

/**
 * Workout, meal plan, water and prayer time reminders. Each kind has one alarm set for its next time; when it goes off the
 * notification is shown (if still wanted) and the next one is set. Alarms are exact only when you switched on
 * Android's "Alarms and reminders" for Mizan; otherwise Android may deliver them a few minutes late.
 */
object Reminders {
    /** The extra on the notification's intent that says which tab to open. */
    const val OPEN = "open"      // what a tapped reminder opens: "today", "plan" or "prayers"

    private fun broadcast(context: Context, action: String, code: Int, day: String? = null, prayer: String? = null) = PendingIntent.getBroadcast(
        context, code, Intent(context, ReminderReceiver::class.java).setAction(action).putExtra(DAY, day).putExtra(WHICH, prayer), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** May reminders fire at the exact minute? Before Android 12 there is nothing to allow. */
    fun exactAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    /** Open Android's "Alarms and reminders" switch for this app. */
    fun askExact(context: Context) {
        if (Build.VERSION.SDK_INT < 31) return
        runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    /** Set (or cancel) all the alarms from the settings. Safe to call any time. */
    fun schedule(context: Context, store: Store = Store(context.applicationContext), content: Content = Content(context.applicationContext)) {
        runCatching {
            channels(context)
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val now = LocalDateTime.now()
            val s = store.reminders
            fun set(action: String, code: Int, at: LocalDateTime?, call: PrayerCall? = null) {
                val pending = broadcast(context, action, code, call?.day, call?.prayer)
                if (at == null) alarms.cancel(pending)
                else {
                    val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    if (exactAllowed(context)) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
                    else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending)
                }
            }
            val training = if (s.daily.enabled) content.training(store) else null
            set(WORKOUT, 10, training?.let { t -> nextWorkout(now, s.daily, t.days) { t.didWorkout(it.toString()) } })
            set(PLAN, 11, nextPlan(now, s.plan, store.shops))
            set(WATER, 1, nextWater(now, s.water, (store.get(todayKey(), "water") ?: 0f) >= store.waterGoal) { store.dryAt(content, it) })
            store.nextPrayerCall(content, now).let { set(PRAYER, 12, it?.at, it) }
        }
    }

    private fun channels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        Channel.entries.forEach { c ->
            manager.createNotificationChannel(NotificationChannel(c.id, c.title, if (c.high) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT).apply { description = c.about; enableVibration(true) })
        }
    }

    private fun post(context: Context, c: Channel, title: String, text: String, action: Notification.Action? = null) {
        channels(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val open = PendingIntent.getActivity(context, c.note,
            Intent(context, MainActivity::class.java).putExtra(OPEN, c.opens).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(context, c.id) else Notification.Builder(context)
        builder.setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(title).setContentText(text).setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true)
        action?.let { builder.addAction(it) }
        runCatching { manager.notify(c.note, builder.build()) }      // without the notification permission this does nothing
    }

    /** "Send a test notification" in Profile. */
    fun test(context: Context) = post(context, Channel.WORKOUT_C, "Reminders are on ✅", "Test notification: reminders are working.")

    internal fun workout(context: Context, store: Store, content: Content, day: String = todayKey()) {
        val t = content.training(store)
        if (!store.reminders.daily.enabled || t.session(day).isEmpty() || t.didWorkout(day)) return
        post(context, Channel.WORKOUT_C, "Time to train", trainText(t.session(day).map { it.name }))
    }

    internal fun plan(context: Context, store: Store) {
        if (!store.reminders.plan.enabled) return
        val day = LocalDate.now()
        post(context, Channel.PLAN_C, planTitle(day, store.shops), planText(day, store.shops))
    }

    internal fun water(context: Context, store: Store, content: Content = Content(context), now: LocalDateTime = LocalDateTime.now()) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val had = store.get(todayKey(), "water") ?: 0f
        if (!store.reminders.water.enabled || had >= store.waterGoal || store.dryAt(content, now)) { manager.cancel(Channel.WATER_C.note); return }
        post(context, Channel.WATER_C, "Drink water", waterText(had, store.waterGoal),
            Notification.Action.Builder(null, "+ Glass (250 ml)", broadcast(context, GLASS, 3)).build())
    }

    internal fun prayer(context: Context, store: Store, content: Content, day: String, prayer: String, now: LocalDateTime = LocalDateTime.now(), zone: ZoneId = ZoneId.systemDefault()) {
        if (!store.prayerCallDue(content, day, prayer, now, zone)) return
        val at = store.prayerTimes(content, day, zone)!!.getValue(prayer)
        val place = store.prayerCfg()?.optString("place").orEmpty()
        post(context, Channel.PRAYER_C, "Time for ${prayerName(content, day, prayer)}",
            rtClock(at % 1440) + if (place.isEmpty()) "" else if (place == "My location") " at your location" else " in $place",
            Notification.Action.Builder(null, "Prayed", broadcast(context, PRAYED_NOW, 4, day, prayer)).build())
    }

    /** Take away the prayer notification: it was answered, or the switch was turned off. */
    fun clearPrayer(context: Context) = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(Channel.PRAYER_C.note)

    /** Handle one alarm, button press or system event. */
    internal fun receive(context: Context, action: String?, forDay: String? = null, prayer: String? = null) {
        val store = Store(context); val content = Content(context)
        when (action) {
            WORKOUT -> workout(context, store, content)
            PLAN -> plan(context, store)
            // a very late alarm (the phone was off or dozing) must not nudge in the middle of the night
            WATER -> if (inWaterHours(store.reminders.water, LocalTime.now())) water(context, store, content)
            PRAYER -> if (forDay != null && prayer != null) prayer(context, store, content, forDay, prayer)
            PRAYED_NOW -> { if (forDay != null && prayer in PRAYERS) store.setPrayerMark(forDay, prayer!!, PRAYED); clearPrayer(context); DayWidget.refresh(context) }
            GLASS -> { val day = todayKey(); store.set(day, "water", (store.get(day, "water") ?: 0f) + 250f); water(context, store, content); DayWidget.refresh(context) }
        }
        schedule(context, store, content)
    }
}

/** Alarms, the "+ Glass" and "Prayed" buttons, and setting the alarms again after a restart, an update or a clock change. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Reminders.receive(context.applicationContext, intent.action, intent.getStringExtra(DAY), intent.getStringExtra(WHICH))
}

package io.github.idarkdeveloper.mizan.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import io.github.idarkdeveloper.mizan.MainActivity
import java.time.LocalTime
import java.util.Calendar

private const val CHANNEL = "water"
private const val TICK = "io.github.idarkdeveloper.mizan.WATER_TICK"
private const val GLASS = "io.github.idarkdeveloper.mizan.WATER_GLASS"
private const val NOTE_ID = 3000

/**
 * The water reminder: every two hours between 09:00 and 21:00, if you are still under your goal,
 * a notification with a "+ Glass" button that logs 250 ml without opening the app.
 */
object Reminders {
    private fun pending(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(
        context, code, Intent(context, ReminderReceiver::class.java).setAction(action), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Turn the repeating check on or off to match the setting. Safe to call any time (app start, after a restart of the phone). */
    fun schedule(context: Context, enabled: Boolean) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val tick = pending(context, TICK, 1)
        alarms.cancel(tick)
        if (!enabled) return
        val next = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0) }
        alarms.setInexactRepeating(AlarmManager.RTC_WAKEUP, next.timeInMillis, 2 * AlarmManager.INTERVAL_HOUR, tick)
    }

    internal fun notify(context: Context, store: Store) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val day = todayKey(); val had = store.get(day, "water") ?: 0f
        val hour = LocalTime.now().hour
        if (hour < 9 || hour > 21 || had >= store.waterGoal) { manager.cancel(NOTE_ID); return }
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel(CHANNEL, "Water reminder", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val litres = { ml: Float -> "%.2f".format(java.util.Locale.UK, ml / 1000f).trimEnd('0').trimEnd('.') }
        val text = if (had > 0f) "${litres(had)} of ${litres(store.waterGoal)} L so far today. Have a glass now." else "Nothing logged yet today. Start with a glass."
        @Suppress("DEPRECATION")
        val builder = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(context, CHANNEL) else android.app.Notification.Builder(context)
        val note = builder.setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle("Drink water").setContentText(text)
            .setContentIntent(open).setAutoCancel(true)
            .addAction(android.app.Notification.Action.Builder(null, "+ Glass (250 ml)", pending(context, GLASS, 3)).build()).build()
        runCatching { manager.notify(NOTE_ID, note) }      // without the notification permission this does nothing
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = Store(context.applicationContext)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> Reminders.schedule(context, store.waterReminder)
            TICK -> if (store.waterReminder) Reminders.notify(context, store)
            GLASS -> { val day = todayKey(); store.set(day, "water", (store.get(day, "water") ?: 0f) + 250f); Reminders.notify(context, store); DayWidget.refresh(context) }
        }
    }
}

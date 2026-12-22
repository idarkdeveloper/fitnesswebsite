package io.github.idarkdeveloper.mizan.data

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import io.github.idarkdeveloper.mizan.MainActivity
import io.github.idarkdeveloper.mizan.R
import java.time.LocalDate
import java.util.Locale

/** What the widget shows: the day streak, today's session and a short detail line (the web app's widgetData()). */
data class WidgetData(val streak: Int, val status: String, val detail: String) {
    /** The whole widget as one sentence, for TalkBack. */
    val said get() = "Mizan: $streak ${if (streak == 1) "day" else "days"} streak. $status" + if (detail.isEmpty()) "" else ". $detail"
}

fun widgetData(store: Store, content: Content, day: String = todayKey()): WidgetData {
    val t = content.training(store)
    val streak = t.streak(LocalDate.parse(day)).current
    val session = t.session(day)
    val status = when {
        t.didWorkout(day) -> "Done today ✓"
        session.isNotEmpty() -> "Today: ${session.joinToString(" + ") { it.name }}"
        streak > 0 -> "Rest day · streak safe"
        else -> "Start today"
    }
    fun count(n: Long) = "%,d".format(Locale.UK, n)
    val detail = listOfNotNull(
        store.targets(day)?.let { "${count(Math.round(maxOf(0.0, it.kcal - store.dayTotals(day).kcal)))} kcal left" },
        store.get(day, "steps")?.let { "${count(it.toLong())} steps" },
    ).joinToString(" · ")
    return WidgetData(streak, status, detail)
}

/** The home-screen widget: day streak, today's session, calories left and steps. Tap it to open the app. */
class DayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, manager, ids)

    companion object {
        /** Redraw every placed widget (called when the app comes to the front, and after a glass from the notification). */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            draw(context, manager, manager.getAppWidgetIds(ComponentName(context, DayWidget::class.java)))
        }

        private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            runCatching {
                val w = widgetData(Store(context.applicationContext), Content(context.applicationContext))
                val views = RemoteViews(context.packageName, R.layout.widget).apply {
                    setTextViewText(R.id.widget_streak, w.streak.toString())
                    setTextViewText(R.id.widget_status, w.status)
                    setTextViewText(R.id.widget_detail, w.detail)
                    setContentDescription(R.id.widget_root, w.said)
                    setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                }
                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }
    }
}

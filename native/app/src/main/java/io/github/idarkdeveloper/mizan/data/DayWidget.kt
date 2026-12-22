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
import io.github.idarkdeveloper.mizan.ui.myDay
import java.util.Locale

/** The home-screen widget: how much of today is done, and water against your goal. Tap it to open the app. */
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
                val store = Store(context.applicationContext); val day = todayKey()
                val (done, total) = myDay(store, Content(context.applicationContext), day)
                val water = (store.get(day, "water") ?: 0f) / 1000f
                val views = RemoteViews(context.packageName, R.layout.widget).apply {
                    setTextViewText(R.id.widget_day, "$done of $total done")
                    setProgressBar(R.id.widget_bar, 100, if (total == 0) 0 else done * 100 / total, false)
                    setTextViewText(R.id.widget_water, "Water: %.2f of %.1f L".format(Locale.UK, water, store.waterGoal / 1000f))
                    setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                }
                ids.forEach { manager.updateAppWidget(it, views) }
            }
        }
    }
}

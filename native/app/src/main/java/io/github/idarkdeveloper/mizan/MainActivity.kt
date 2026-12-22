package io.github.idarkdeveloper.mizan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.DayWidget
import io.github.idarkdeveloper.mizan.data.Health
import io.github.idarkdeveloper.mizan.data.Reminders
import kotlinx.coroutines.launch
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.ui.Garden
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme

class MainActivity : ComponentActivity() {
    private lateinit var store: Store

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = Store(applicationContext)
        Reminders.schedule(this, store.waterReminder)
        val content = Content(applicationContext)
        content.plan?.let { g -> store.seedPlan(g.goalKg, (g.phase(g.weekOf(todayKey()).coerceIn(1, g.weeks)) ?: g.phases.first()).steps) }
        setContent { Garden.use(store.theme); MizanTheme { MizanApp(store, content) } }
    }

    /** Coming back to the app: pick up a glass added from the notification, and fresh numbers from Health Connect. */
    override fun onResume() {
        super.onResume()
        store.reload()
        DayWidget.refresh(this)
        if (store.healthConnected) lifecycleScope.launch { Health.read(applicationContext, store) }
    }

    /** Leaving the app: the widget shows what you just ticked. */
    override fun onPause() { super.onPause(); DayWidget.refresh(this) }
}

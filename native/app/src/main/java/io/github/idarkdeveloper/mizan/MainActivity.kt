package io.github.idarkdeveloper.mizan

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
    private lateinit var content: Content
    private var openTab by mutableStateOf<Int?>(null)     // set when a reminder is tapped

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = Store(applicationContext)
        content = Content(applicationContext)
        if (savedInstanceState == null) openTab = tabOf(intent)
        content.plan?.let { g -> store.seedPlan(g.goalKg, (g.phase(g.weekOf(todayKey()).coerceIn(1, g.weeks)) ?: g.phases.first()).steps) }
        Reminders.schedule(this, store, content)
        // The meal plan reminder is on from the start, so ask once (Android 13 and newer need your permission)
        val r = store.reminders
        if (Build.VERSION.SDK_INT >= 33 && (r.daily.enabled || r.plan.enabled || r.water.enabled) && store.firstNotificationAsk())
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        setContent { Garden.use(store.theme); MizanTheme { MizanApp(store, content, openTab) { openTab = null } } }
    }

    /** Coming back to the app: pick up a glass added from the notification, and fresh numbers from Health Connect. */
    override fun onResume() {
        super.onResume()
        store.reload()
        DayWidget.refresh(this)
        if (store.healthConnected) lifecycleScope.launch { Health.read(applicationContext, store) }
    }

    /** Leaving the app: the widget shows what you just ticked, and the reminders follow what you changed. */
    override fun onPause() { super.onPause(); DayWidget.refresh(this); Reminders.schedule(this, store, content) }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tabOf(intent)?.let { openTab = it }
    }

    private fun tabOf(intent: Intent?): Int? = intent?.getIntExtra(Reminders.TAB, -1)?.takeIf { it >= 0 }
}

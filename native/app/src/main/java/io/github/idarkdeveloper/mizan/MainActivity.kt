package io.github.idarkdeveloper.mizan

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import io.github.idarkdeveloper.mizan.data.AppLock
import io.github.idarkdeveloper.mizan.data.Cloud
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Sync
import io.github.idarkdeveloper.mizan.data.DayWidget
import io.github.idarkdeveloper.mizan.data.Health
import io.github.idarkdeveloper.mizan.data.Reminders
import kotlinx.coroutines.launch
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.ui.BootScreen
import io.github.idarkdeveloper.mizan.ui.Garden
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.SharedReport
import io.github.idarkdeveloper.mizan.ui.profileLink

class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private lateinit var content: Content
    private var open by mutableStateOf<String?>(null)     // "today", "plan" or "account": set by a tapped reminder or sign-in link
    internal var booting by mutableStateOf(false); private set    // the launch screen covers the app
    internal var locked by mutableStateOf(false); private set     // it waits with drawing itself until you are let in
    private var firstResume = false                       // the app was just opened

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // One Store for the whole process, so a sync that is still running writes to the same data the screens show.
        store = shared ?: Store(applicationContext).also { shared = it }
        Garden.use(store.theme)      // also for the lock screen, which may be drawn first
        content = Content(applicationContext)
        io.github.idarkdeveloper.mizan.data.RoomMeter.load(applicationContext)
        if (savedInstanceState == null) { open = opens(intent); signInFrom(intent); privacyFrom(intent); SharedReport.accept(this, intent) }
        content.plan?.let { g -> store.seedPlan(g.goalKg, (g.phase(g.weekOf(todayKey()).coerceIn(1, g.weeks)) ?: g.phases.first()).steps) }
        Reminders.schedule(this, store, content)
        // The meal plan reminder is on from the start, so ask once (Android 13 and newer need your permission)
        val r = store.reminders
        if (Build.VERSION.SDK_INT >= 33 && (r.daily.enabled || r.plan.enabled || r.water.enabled) && store.firstNotificationAsk())
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        booting = savedInstanceState == null
        setContent { Garden.use(store.theme); MizanTheme { Box { MizanApp(store, content, open) { open = null }; if (booting) BootScreen(play = !locked) { booting = false } } } }
        guard()
        firstResume = savedInstanceState == null
        if (savedInstanceState == null) sync(2000)     // a little later: the first screen adds the starter foods
    }

    /** App lock: nothing is drawn until you are let in, and the list of recent apps never shows a picture of a locked app's data. */
    private fun guard(): Boolean {
        locked = AppLock.needed(this)
        if (locked) booting = true      // it plays right after the fingerprint, each time you unlock
        window.decorView.visibility = if (locked) android.view.View.INVISIBLE else android.view.View.VISIBLE
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!AppLock.on)
        else if (AppLock.on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        return locked
    }

    override fun onStart() {
        super.onStart()
        if (guard()) startActivity(LockActivity.intent(this, confirm = false)) else AppLock.entered()
    }

    /** Two-way sync, only when you switched it on in Account and are signed in. */
    private fun sync(delayMillis: Long) {
        if (!store.syncOn || store.email.isEmpty()) return
        val cloud = Cloud(content.syncUrl, content.syncKey)
        if (!cloud.available) return
        val context = applicationContext
        Sync.schedule(Sync.forAccount(store, cloud), delayMillis) {
            Garden.use(store.theme); Reminders.schedule(context, store, content); DayWidget.refresh(context)
            health(force = true)    // the account may have brought older steps or sleep: Health Connect's newer ones go back on top
        }
    }

    /** Fresh numbers from Health Connect (when connected). */
    private fun health(force: Boolean = false) {
        if (store.healthConnected) lifecycleScope.launch { if (Health.refresh(applicationContext, store, force) != null) DayWidget.refresh(applicationContext) }
    }

    /** Coming back to the app: pick up a glass added from the notification, and fresh numbers from Health Connect. */
    override fun onResume() {
        super.onResume()
        guard()      // the lock may just have been switched on or off in Profile
        store.reload()
        DayWidget.refresh(this)
        io.github.idarkdeveloper.mizan.data.RoomMeter.refresh(applicationContext, store)
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) { io.github.idarkdeveloper.mizan.data.AppUpdate.check(applicationContext); io.github.idarkdeveloper.mizan.data.UpdateInstall.tidy(applicationContext) }
        health(force = firstResume)     // on opening; coming back, only when the last read is over five minutes old (the web app's rule)
        firstResume = false
    }

    /** Leaving the app: the widget shows what you just ticked, and the reminders follow what you changed. */
    override fun onPause() {
        super.onPause(); DayWidget.refresh(this); Reminders.schedule(this, store, content)
        runCatching { Sync(store, { error("not used") }).note() }     // remember when things changed, even without a connection
    }

    /** Gone to the background: send the changes (when syncing is on). */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) { AppLock.left(); sync(1000) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opens(intent)?.let { open = it }
        signInFrom(intent)
        privacyFrom(intent)
        SharedReport.accept(this, intent)
    }

    /** Health Connect asks why the app reads health data: show the privacy text. */
    private fun privacyFrom(intent: Intent?) {
        if (intent?.action == "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE" || intent?.action == "android.intent.action.VIEW_PERMISSION_USAGE") profileLink = "privacy"
    }

    /** The sign-in email's button was tapped and this app was chosen to open it. */
    private fun signInFrom(intent: Intent?) {
        val refresh = io.github.idarkdeveloper.mizan.data.linkRefresh(intent?.dataString ?: return) ?: return
        val email = store.pendingEmail
        if (email.isEmpty() || store.email.isNotEmpty()) return      // only a link this app asked for, and only when signed out
        store.signedIn(email, refresh); store.pendingEmail = ""
        open = "account"
        android.widget.Toast.makeText(this, "Signed in. Now bring in your data.", android.widget.Toast.LENGTH_LONG).show()
    }

    private companion object { var shared: Store? = null }

    private fun opens(intent: Intent?): String? = intent?.getStringExtra(Reminders.OPEN)
}

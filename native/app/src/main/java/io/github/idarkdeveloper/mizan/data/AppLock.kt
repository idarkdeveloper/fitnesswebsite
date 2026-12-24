package io.github.idarkdeveloper.mizan.data

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * App lock: Mizan opens with the phone's own fingerprint, face or screen lock (LockActivity asks Android; the app never
 * sees a fingerprint or a PIN, and has no password of its own that could be forgotten).
 *
 * The setting is kept apart from the app's data (preferences file "lock"): it is never synced or exported, and "Reset all
 * progress" does not switch the lock off.
 */
object AppLock {
    /** Minutes away from the app before it asks again. */
    val CHOICES = listOf(0 to "Right away", 1 to "After 1 minute", 5 to "After 5 minutes")

    var on by mutableStateOf(false); private set
    var after by mutableIntStateOf(1); private set
    private var loaded = false
    private var open = false             // unlocked in this process
    private var leftAt: Long? = null     // when the app went to the background (time since the phone started)
    internal var clock: () -> Long = SystemClock::elapsedRealtime
    /** Does the phone have a screen lock at all? Without one there is nothing to unlock with. */
    internal var secure: (Context) -> Boolean = { it.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("lock", Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        val p = prefs(context); on = p.getBoolean("on", false); after = p.getInt("after", 1); loaded = true
    }

    /** Must the app ask before showing anything? Never when the phone's screen lock was removed: that would lock you out for good. */
    fun needed(context: Context): Boolean {
        load(context)
        if (!on || !secure(context)) return false
        val left = leftAt
        if (open && left != null && clock() - left >= after * 60_000L) open = false
        return !open
    }

    /** The app came to the front, unlocked. */
    fun entered() { leftAt = null }

    /** The app left the screen. Being covered by the lock screen itself does not count. */
    fun left() { if (open) leftAt = clock() }

    fun unlocked() { open = true; leftAt = null }

    /** Switched on or off, right after you proved it is you. */
    fun change(context: Context, value: Boolean) {
        load(context); on = value; open = true; leftAt = null
        prefs(context).edit().putBoolean("on", value).apply()
    }

    fun changeAfter(context: Context, minutes: Int) { load(context); after = minutes; prefs(context).edit().putInt("after", minutes).apply() }

    /** For tests: as after a fresh start of the process. */
    internal fun restart() { loaded = false; open = false; leftAt = null; on = false; after = 1 }
}

/**
 * The lock on Progress photos, whether App lock is on or not: the page opens with the fingerprint (or face or phone PIN) every
 * time, and closes again when you leave it or the app. Only a phone without any screen lock opens it straight away: there is
 * nothing to ask for. Nothing is saved, so a fresh start of the app is always locked.
 */
object PhotoLock {
    var open by mutableStateOf(false); private set
    private var awayUntil = 0L           // in the camera or the picture picker, which hide the app too

    fun unlocked() { open = true }
    fun lock() { open = false; awayUntil = 0 }

    /** The camera or the picture picker opens over the page: coming back within five minutes does not ask again. */
    fun expectReturn() { awayUntil = AppLock.clock() + 5 * 60_000 }

    /** The app left the screen. When it is only App lock's own screen over it ([covered]), one fingerprint is enough for both. */
    fun left(covered: Boolean = false) { if (awayUntil == 0L && !covered) lock() }

    /** And is back. */
    fun returned() { if (awayUntil != 0L && AppLock.clock() > awayUntil) lock(); awayUntil = 0 }
}

/**
 * No screenshots, no screen recording and an empty picture in the list of recent apps (Android's FLAG_SECURE), for as long as
 * something asks for it: the photos page, and before Android 13 also App lock, which has no other way to hide that picture.
 */
object Privacy {
    private var pages = 0

    fun apply(activity: android.app.Activity) {
        val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
        if (pages > 0 || (AppLock.on && android.os.Build.VERSION.SDK_INT < 33)) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
    }

    fun enter(activity: android.app.Activity) { pages++; apply(activity) }
    fun leave(activity: android.app.Activity) { pages = (pages - 1).coerceAtLeast(0); apply(activity) }
}

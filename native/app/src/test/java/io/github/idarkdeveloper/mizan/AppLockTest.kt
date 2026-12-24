package io.github.idarkdeveloper.mizan

import android.app.KeyguardManager
import android.content.Context
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.AppLock
import io.github.idarkdeveloper.mizan.data.PhotoLock
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.ui.LockPage
import io.github.idarkdeveloper.mizan.ui.LockView
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** App lock: when it asks, that nothing shows before it is answered, and that it cannot lock you out for good. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AppLockTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var now = 1_000_000L
    private val context: Context get() = rule.activity

    @Before fun fresh() { AppLock.restart(); AppLock.clock = { now }; PhotoLock.lock(); phoneLock(true) }
    @After fun tidy() { context.getSharedPreferences("lock", Context.MODE_PRIVATE).edit().clear().commit(); AppLock.restart(); AppLock.clock = android.os.SystemClock::elapsedRealtime }
    private fun phoneLock(on: Boolean) = shadowOf(context.getSystemService(KeyguardManager::class.java)).setIsDeviceSecure(on)
    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }

    @Test fun offUntilSwitchedOn() { assertFalse(AppLock.needed(context)) }

    @Test fun asksOnOpeningAndAfterBeingAway() {
        AppLock.change(context, true)
        assertFalse("not right after switching it on", AppLock.needed(context))
        AppLock.restart()                                   // the app was closed and opened again
        assertTrue(AppLock.needed(context))
        AppLock.left(); now += 10; assertTrue("leaving the lock screen does not open it", AppLock.needed(context))
        AppLock.unlocked(); assertFalse(AppLock.needed(context))
        AppLock.left(); now += 59_000; assertFalse("back within a minute", AppLock.needed(context)); AppLock.entered()
        now += 600_000; assertFalse("time spent in the app does not count", AppLock.needed(context))
        AppLock.left(); now += 60_000; assertTrue("away for a minute", AppLock.needed(context))
        now += 1; assertTrue("and it stays locked", AppLock.needed(context))
        AppLock.changeAfter(context, 0); AppLock.unlocked(); AppLock.left(); assertTrue("right away", AppLock.needed(context))
        AppLock.changeAfter(context, 5); AppLock.unlocked(); AppLock.left(); now += 299_000; assertFalse(AppLock.needed(context))
    }

    @Test fun neverLocksYouOutWithoutAPhoneLock() {
        AppLock.change(context, true); AppLock.restart(); phoneLock(false)
        assertFalse(AppLock.needed(context))
        phoneLock(true); assertTrue("and it is back as soon as the phone has a lock again", AppLock.needed(context))
    }

    @Test fun aResetKeepsTheLockAndAnExportLeavesItOut() {
        AppLock.change(context, true)
        val store = Store(context); store.reset(); AppLock.restart()
        assertTrue(AppLock.needed(context))
        assertFalse(store.export().toString().contains("\"lock\""))
    }

    @Test fun theAppStaysHiddenUntilUnlocked() {
        AppLock.change(context, true); AppLock.restart()
        val c = Robolectric.buildActivity(MainActivity::class.java).create().start()
        assertEquals(View.INVISIBLE, c.get().window.decorView.visibility)
        val next = shadowOf(c.get()).nextStartedActivity
        assertEquals(LockActivity::class.java.name, next.component!!.className); assertFalse(next.getBooleanExtra(LockActivity.CONFIRM, true))
        assertTrue("the launch screen waits", c.get().booting && c.get().locked)
        c.resume(); assertEquals("still hidden", View.INVISIBLE, c.get().window.decorView.visibility)
        c.pause().stop(); AppLock.unlocked()
        c.restart().resume(); assertEquals(View.VISIBLE, c.get().window.decorView.visibility)
        assertTrue("and plays after the fingerprint", c.get().booting && !c.get().locked)
        c.pause().stop(); now += 60_000; c.restart()
        assertEquals("away for a minute", View.INVISIBLE, c.get().window.decorView.visibility)
        assertTrue("and the lock screen opens again", generateSequence { shadowOf(c.get()).nextStartedActivity }.any { it.component?.className == LockActivity::class.java.name })
        c.stop().destroy()
    }

    @Test fun withoutTheLockTheAppJustOpens() {
        val c = Robolectric.buildActivity(MainActivity::class.java).create().start()
        assertEquals(View.VISIBLE, c.get().window.decorView.visibility)
        assertNull(generateSequence { shadowOf(c.get()).nextStartedActivity }.firstOrNull { it.component?.className == LockActivity::class.java.name })
        c.stop().destroy()
    }

    private fun secure() = rule.activity.window.attributes.flags and android.view.WindowManager.LayoutParams.FLAG_SECURE != 0

    @Test fun photosAskEachTimeAndRefuseScreenshots() {
        val store = Store(context); var page by androidx.compose.runtime.mutableStateOf(true)
        rule.setContent { MizanTheme { if (page) io.github.idarkdeveloper.mizan.ui.PhotosScreen(store) { page = false } else androidx.compose.material3.Text("elsewhere") } }
        fun asked() = generateSequence { shadowOf(rule.activity).nextStartedActivity }.count { it.component?.className == LockActivity::class.java.name }
        rule.waitForIdle(); assertEquals("asks by itself on opening", 1, asked())
        rule.onNodeWithText("Your photos are locked").assertExists(); rule.onNodeWithText("Take a front photo").assertDoesNotExist()
        assertTrue("no screenshots, also while locked", secure()); shot("photos-locked")
        rule.runOnIdle { PhotoLock.unlocked() }
        rule.onNodeWithText("Take a front photo").assertExists(); assertTrue(secure()); shot("photos-unlocked")
        // The app leaves the screen: locked again, and it waits for a tap instead of asking a second time by itself
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED); rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        rule.onNodeWithText("Your photos are locked").assertExists(); assertEquals(0, asked())
        rule.onNodeWithText("Unlock").performClick(); rule.waitForIdle(); assertEquals(1, asked())
        rule.runOnIdle { PhotoLock.unlocked() }
        // Another page: locked, and screenshots work there
        rule.runOnIdle { page = false }; rule.waitForIdle(); assertFalse(PhotoLock.open); assertFalse(secure())
        rule.runOnIdle { page = true }; rule.onNodeWithText("Your photos are locked").assertExists(); assertTrue(secure())
    }

    @Test fun theCameraDoesNotLockThePhotos() {
        PhotoLock.unlocked(); PhotoLock.expectReturn(); PhotoLock.left(); now += 60_000; PhotoLock.returned(); assertTrue(PhotoLock.open)
        PhotoLock.left(covered = true); assertTrue("App lock's own screen", PhotoLock.open)
        PhotoLock.expectReturn(); PhotoLock.left(); now += 301_000; PhotoLock.returned(); assertFalse("away too long", PhotoLock.open)
        PhotoLock.unlocked(); PhotoLock.left(); assertFalse(PhotoLock.open)
    }

    @Test fun photosOpenOnAPhoneWithoutAScreenLock() {
        phoneLock(false); rule.setContent { MizanTheme { io.github.idarkdeveloper.mizan.ui.PhotosScreen(Store(context)) { } } }
        rule.onNodeWithText("Take a front photo").assertExists(); assertTrue(secure())
    }

    @Test fun screens() {
        AppLock.change(context, true)
        var tapped = 0
        rule.setContent { MizanTheme { LockView("Not unlocked.", false) { tapped++ } } }
        rule.onNodeWithText("Unlock").performClick(); assertEquals(1, tapped)
        shot("lock-screen")
    }

    @Test fun settings() {
        AppLock.change(context, true)
        rule.setContent { MizanTheme { androidx.compose.material3.Surface(color = io.github.idarkdeveloper.mizan.ui.Garden.Bg) { io.github.idarkdeveloper.mizan.ui.MealPage { LockPage {} } } } }
        rule.onNodeWithText("Right away").performClick(); assertEquals(0, AppLock.after)
        shot("lock-settings")
        rule.onNodeWithText("Lock Mizan", substring = true).performClick()      // switching off asks first
        assertTrue(shadowOf(rule.activity).nextStartedActivity.getBooleanExtra(LockActivity.CONFIRM, false)); assertTrue(AppLock.on)
    }
}

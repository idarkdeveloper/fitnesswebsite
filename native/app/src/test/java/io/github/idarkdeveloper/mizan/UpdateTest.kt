package io.github.idarkdeveloper.mizan

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.AppUpdate
import io.github.idarkdeveloper.mizan.data.UpdateInstall
import io.github.idarkdeveloper.mizan.data.UpdateInstall.State
import io.github.idarkdeveloper.mizan.ui.MealPage
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.UpdateBanner
import io.github.idarkdeveloper.mizan.ui.VersionRow
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException

/** In-app update, with a pretend server: what is offered to Android's installer, and what never is. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class UpdateTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val context: Context get() = rule.activity
    private val open = UpdateInstall.open; private val inspect = UpdateInstall.inspect; private val fetch = AppUpdate.fetch
    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val part get() = File(context.cacheDir, "update/mizan.part")

    @Before fun installedBuild62() {
        // FileProvider remembers its folders for the whole process, but every test here gets new ones
        androidx.core.content.FileProvider::class.java.getDeclaredField("sCache").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).longVersionCode = 62
        reset(); UpdateInstall.inspect = { _, _ -> null }
        AppUpdate.fetch = { """{"name":"Mizan Native · build 63","draft":false}""" }
    }
    @After fun tidy() { reset(); UpdateInstall.open = open; UpdateInstall.inspect = inspect; AppUpdate.fetch = fetch }
    private fun reset() {
        UpdateInstall.state = State.Idle; UpdateInstall.openNow = false; AppUpdate.forget()
        context.getSharedPreferences("mizan-update", Context.MODE_PRIVATE).edit().clear().commit(); File(context.cacheDir, "update").deleteRecursively()
    }
    private fun serve(bytes: ByteArray, length: Long = bytes.size.toLong()) { UpdateInstall.open = { UpdateInstall.Source(bytes.inputStream(), length) } }
    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }

    @Test fun aCompleteDownloadIsReady() {
        serve(apk); UpdateInstall.download(context)
        assertEquals(State.Ready, UpdateInstall.state); assertTrue(UpdateInstall.openNow)
        assertArrayEquals(apk, UpdateInstall.file(context).readBytes()); assertFalse(part.exists())
        val i = UpdateInstall.installer(context)
        assertEquals("application/vnd.android.package-archive", i.type)
        assertEquals("content://${context.packageName}.files/update/mizan.apk", i.data.toString())
        assertTrue(i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test fun aBrokenDownloadNeverReachesTheInstaller() {
        serve(apk, length = apk.size + 1L); UpdateInstall.download(context)
        assertTrue(UpdateInstall.state is State.Failed); assertFalse(UpdateInstall.file(context).exists()); assertFalse(part.exists())
        UpdateInstall.open = { throw IOException("offline") }; UpdateInstall.download(context)
        assertTrue(UpdateInstall.state is State.Failed)
        serve(ByteArray(0), -1); UpdateInstall.download(context)
        assertTrue(UpdateInstall.state is State.Failed); assertFalse(UpdateInstall.openNow)
        UpdateInstall.inspect = { _, _ -> "wrong file" }; serve(apk); UpdateInstall.download(context)
        assertEquals(State.Failed("wrong file"), UpdateInstall.state); assertFalse(UpdateInstall.file(context).exists()); assertFalse(part.exists())
    }

    @Test fun theRealCheckRefusesAFileThatIsNoApp() {
        UpdateInstall.inspect = inspect; serve(apk); UpdateInstall.download(context)
        assertTrue((UpdateInstall.state as State.Failed).message.contains("not a Mizan update"))
    }

    @Test fun onlyANewerMizanFromTheSameMaker() {
        val key = setOf("a")
        assertNull(UpdateInstall.compare("m", 63, key, "m", 62, key))
        assertNull("Android did not report the file's signature", UpdateInstall.compare("m", 63, emptySet(), "m", 62, key))
        assertTrue(UpdateInstall.compare("x", 63, key, "m", 62, key)!!.contains("not a Mizan update"))
        assertTrue(UpdateInstall.compare(null, 0, emptySet(), "m", 62, key)!!.contains("not a Mizan update"))
        assertTrue(UpdateInstall.compare("m", 63, setOf("b"), "m", 62, key)!!.contains("different key"))
        assertTrue(UpdateInstall.compare("m", 62, key, "m", 62, key)!!.contains("still being published"))
    }

    @Test fun checkingAndTidying() {
        assertTrue(AppUpdate.check(context, now = 100_000_000)); assertTrue(AppUpdate.newer(context))
        AppUpdate.fetch = { """{"name":"build 64"}""" }
        AppUpdate.check(context, now = 100_000_001); assertEquals("at most every 6 hours", 63L, AppUpdate.latest)
        AppUpdate.check(context, now = 100_000_002, force = true); assertEquals(64L, AppUpdate.latest)
        AppUpdate.fetch = { throw IOException() }; assertFalse(AppUpdate.check(context, force = true)); assertEquals(64L, AppUpdate.latest)
        serve(apk); UpdateInstall.download(context); UpdateInstall.state = State.Idle
        UpdateInstall.tidy(context); assertTrue("still needed", UpdateInstall.file(context).exists())
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).longVersionCode = 64
        UpdateInstall.tidy(context); assertFalse("installed, so gone", UpdateInstall.file(context).exists())
    }

    @Test fun banner() {
        rule.setContent { MizanTheme { MealPage { UpdateBanner(); VersionRow() } } }
        rule.onNodeWithText("Update").assertIsDisplayed()
        UpdateInstall.state = State.Loading(42); rule.waitForIdle(); rule.onNodeWithText("Downloading the update… 42%").assertIsDisplayed(); shot("update-loading")
        UpdateInstall.state = State.Failed("The update didn't download. Check your connection and try again."); rule.waitForIdle()
        rule.onNodeWithText("Try again").assertIsDisplayed(); rule.onNodeWithText("Download in the browser instead").assertIsDisplayed(); shot("update-failed")
        assertNull(shadowOf(rule.activity).nextStartedActivity)
        serve(apk); UpdateInstall.download(context); rule.waitForIdle()
        assertEquals("the installer opens by itself, once", Intent.ACTION_VIEW, shadowOf(rule.activity).nextStartedActivity.action)
        assertNull(shadowOf(rule.activity).nextStartedActivity)
        rule.onNodeWithText("Install").performClick(); assertEquals(Intent.ACTION_VIEW, shadowOf(rule.activity).nextStartedActivity.action)
        rule.onNodeWithText("Build 62", substring = true).assertIsDisplayed()
    }
}

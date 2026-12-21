package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the app on the build machine and saves pictures to build/outputs/roborazzi, and checks the basics work. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun today() {
        val store = Store(rule.activity)
        store.rename("Affaf")
        store.set(todayKey(), "weight", 112.7f); store.changeGoalWeight(85f)
        store.set(todayKey(), "steps", 4200f); store.set(todayKey(), "mood", 3f)
        rule.setContent { MizanTheme { MizanApp(store) } }
        rule.mainClock.advanceTimeBy(3000)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/today-top.png")

        // adding a glass saves 250 ml and survives a fresh Store (i.e. an app restart)
        rule.onNodeWithContentDescription("Add a glass of water, 250 millilitres").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(1200)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/today-pouring.png")
        rule.mainClock.advanceTimeBy(4000)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/today-after.png")
        assertEquals(250f, Store(rule.activity).get(todayKey(), "water"))

        rule.onNodeWithText("More").performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/more.png")
    }
}

package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.ui.Garden
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.PALETTES
import io.github.idarkdeveloper.mizan.ui.firstPull
import io.github.idarkdeveloper.mizan.ui.typography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The look: theme tokens against styles.css, the fonts, the progression hero, the first-pull skeleton. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LookParityTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(900); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }

    private fun hex(c: Color) = "#%06x".format(c.toArgb() and 0xFFFFFF)

    /** Every theme defines every token, with the web app's value. */
    @Test fun tokensMatchStylesCss() {
        val css = File("../../styles.css").readText()
        for (p in PALETTES) {
            val block = css.substringAfter(":root[data-theme=\"${p.id}\"] {").substringBefore("}")
            val web = Regex("--([a-z0-9-]+):\\s*(#[0-9a-fA-F]{6})").findAll(block).associate { it.groupValues[1] to it.groupValues[2].lowercase() }
            val ours = mapOf(
                "bg-top" to p.bgTop, "bg-bottom" to p.bg, "surface" to p.surface, "surface-2" to p.surface2, "border" to p.border,
                "text" to p.text, "muted" to p.muted, "primary" to p.primary, "primary-ink" to p.ink, "accent" to p.accent, "success" to p.success,
                "warn" to p.warn, "danger" to p.danger, "danger-ink" to p.dangerInk, "success-ink" to p.successInk, "info-bg" to p.infoBg, "info-ink" to p.infoInk,
            )
            ours.forEach { (name, colour) -> assertEquals("${p.id} --$name", web[name], hex(colour)) }
        }
        // theme-color, as applyTheme() in app.js sets it
        val line = File("../../app.js").readText().substringAfter("meta.content = {").substringBefore("}")
        for (p in PALETTES) assertEquals(p.id, Regex("${p.id}: '(#[0-9a-f]{6})'").find(line)!!.groupValues[1], hex(p.bar))
    }

    @Test fun fontsPerTheme() {
        val garden = typography("garden"); val other = typography("midnight")
        assertNotEquals(garden.displaySmall.fontFamily, other.displaySmall.fontFamily)
        assertEquals(garden.bodyLarge.fontFamily, other.bodyLarge.fontFamily)
        for (t in listOf("light", "dark")) assertEquals(other.headlineSmall.fontFamily, typography(t).headlineSmall.fontFamily)
    }

    @Test fun screensInEveryTheme() {
        val day = todayKey()
        val store = Store(rule.activity)
        store.rename("Affaf")
        store.set(day, "weight", 112.7f); store.changeGoalWeight(85f); store.set(day, "steps", 4200f)
        store.lifePut("m:m1", obj("label" to "Groceries", "amount" to 340.0, "kind" to "out", "day" to day))
        store.lifePut("cfg", obj("budget" to 300.0))
        val content = Content(rule.activity)
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        fun inEveryTheme(name: String) = PALETTES.forEach { p -> rule.runOnUiThread { Garden.use(p.id) }; shot("look-$name-${p.id}") }

        rule.mainClock.advanceTimeBy(2000)
        inEveryTheme("today")

        rule.onNodeWithText("More").performClick()
        inEveryTheme("more")
        rule.onNodeWithText("Money").performScrollTo().performClick()           // over the limit: the warn colour
        inEveryTheme("money")

        rule.onNodeWithText("Exercise").performClick()
        rule.mainClock.advanceTimeBy(1000)
        val ladder = content.training(store).ladders.first { it.id == "pushups" || it.id.startsWith("push") }
        rule.onNodeWithTag("ladder-${ladder.id}").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Progression 3", substring = true).performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(1000)
        rule.onNodeWithTag("hero").assertIsDisplayed()
        rule.onNodeWithText("${ladder.name} · 3 of ${ladder.steps.size}").assertIsDisplayed()
        rule.onNodeWithText("PROGRESSION 3").assertIsDisplayed()
        rule.onNodeWithText(ladder.steps[2].name).assertIsDisplayed()
        Thread.sleep(1200)                                                       // the photo is decoded off the main thread
        inEveryTheme("hero")
        rule.onNodeWithText("Form cues").performScrollTo().performClick()
        shot("look-hero-scrolled")
        rule.onNodeWithText("Swap").performScrollTo()
        rule.onNodeWithText("Form cues").assertIsDisplayed()
        rule.runOnUiThread { Garden.use("garden") }
    }

    @Test fun skeletonOnlyBeforeTheFirstSync() {
        val store = Store(rule.activity)
        val content = Content(rule.activity)
        assertFalse(firstPull(store))
        store.signedIn("someone@example.com", "token")
        assertFalse("syncing is off", firstPull(store))
        store.changeSyncOn(true)
        assertTrue(firstPull(store))
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithContentDescription("Getting your data from your account").assertIsDisplayed()
        shot("look-skeleton")
        rule.runOnUiThread { store.set(todayKey(), "water", 250f) }               // the account's data arrived
        rule.mainClock.advanceTimeBy(500)
        assertFalse(firstPull(store))
        rule.onNodeWithContentDescription("Getting your data from your account").assertDoesNotExist()
        rule.runOnUiThread { store.changeSyncOn(false); store.signedOut() }
    }
}

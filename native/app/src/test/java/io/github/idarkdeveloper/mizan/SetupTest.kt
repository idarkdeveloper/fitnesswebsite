package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Cloud
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.HttpReply
import io.github.idarkdeveloper.mizan.data.HttpRequest
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.addFood
import io.github.idarkdeveloper.mizan.data.breadKind
import io.github.idarkdeveloper.mizan.data.dislikes
import io.github.idarkdeveloper.mizan.data.goalPlan
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.readBackup
import io.github.idarkdeveloper.mizan.data.replaceWithBackup
import io.github.idarkdeveloper.mizan.data.shiftForWeek
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.webBackup
import io.github.idarkdeveloper.mizan.ui.AccountOffer
import io.github.idarkdeveloper.mizan.ui.AccountScreen
import io.github.idarkdeveloper.mizan.ui.DIETS
import io.github.idarkdeveloper.mizan.ui.MealPage
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.PlanCard
import io.github.idarkdeveloper.mizan.ui.PlanPage
import io.github.idarkdeveloper.mizan.ui.SetupScreen
import io.github.idarkdeveloper.mizan.ui.flipReason
import io.github.idarkdeveloper.mizan.ui.lightestGoal
import io.github.idarkdeveloper.mizan.ui.routineFor
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** The first-time setup, the private weight plan, agreeing before signing in, and deleting the account (always a fake server). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SetupTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }
    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); rule.waitForIdle() }
    private fun type(label: String, text: String) { rule.onNodeWithText(label).performScrollTo().performTextInput(text) }
    private fun missing(text: String) = assertTrue(text, rule.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty())
    private fun oldPhone(life: String? = null) = rule.activity.getSharedPreferences("mizan", 0).edit().putBoolean("planSeeded", true).also { if (life != null) it.putString("life", life) }.commit()

    @Test fun aNewPhoneStartsEmpty() {
        val store = Store(rule.activity); val training = Content(rule.activity).training(store)
        assertFalse(store.setupDone); assertNull(store.goalPlan()); assertNull(store.goalWeight); assertNull(store.shiftForWeek(mondayOfDay(todayKey())))
        assertEquals(emptyList<String>(), store.dislikes()); assertEquals("roti", store.breadKind()); assertEquals(8000f, store.stepGoal); assertEquals(0.5f, store.rate)
        assertEquals("foundation", training.plan.id); assertEquals(listOf(1, 2, 4, 5), training.days)
    }

    @Test fun aPhoneThatUsedTheAppBeforeKeepsWhatItHad() {
        oldPhone()
        val store = Store(rule.activity); val training = Content(rule.activity).training(store)
        assertTrue(store.setupDone); assertEquals("dumbbell-full", training.plan.id); assertEquals(listOf(2, 4, 6), training.days)
        store.reset(); assertFalse(store.setupDone); assertEquals("foundation", training.plan.id)
        assertFalse(Store(rule.activity).setupDone)
    }

    @Test fun aRoutineAlreadyChosenIsNotTouched() {
        oldPhone("""{"tr":{"routineId":"full-body","trainingDays":[1]}}""")
        val training = Content(rule.activity).training(Store(rule.activity))
        assertEquals("full-body", training.plan.id); assertEquals(listOf(1), training.days)
    }

    @Test fun severalReasonsButJustKeepTrackStandsAlone() {
        assertEquals(listOf("lose", "habits"), flipReason(listOf("lose"), "habits")); assertEquals(listOf("habits"), flipReason(listOf("lose", "habits"), "lose"))
        assertEquals(listOf("track"), flipReason(listOf("lose", "habits"), "track")); assertEquals(listOf("strong"), flipReason(listOf("track"), "strong"))
    }

    @Test fun theSetupKeepsYourAnswers() {
        val store = Store(rule.activity); val content = Content(rule.activity); var to: String? = "nowhere"
        rule.setContent { MizanTheme { SetupScreen(store, content) { to = it } } }
        rule.onNodeWithText("Welcome to Mizan").assertIsDisplayed(); shot("setup-welcome")
        tap("Start")
        tap("Next"); rule.onNodeWithText("Pick at least one, or skip this step").assertExists()
        tap("Just keep track"); tap("Get stronger"); tap("Lose weight"); shot("setup-goal")
        rule.onNodeWithText("Just keep track").assertIsOff(); rule.onNodeWithText("Get stronger").assertIsOn(); rule.onNodeWithText("Lose weight").assertIsOn(); tap("Next")
        tap("Next"); rule.onNodeWithText("Fill in sex, age, height and weight, or skip this step").assertExists()
        type("Name (optional)", "Sam"); tap("Female"); type("Age", "40"); type("Height (cm)", "165"); type("Weight (kg)", "80"); type("Goal weight (kg)", "40")
        tap("Next"); rule.onNodeWithText("For your height, choose a goal of 51 kg or more").assertExists()
        rule.onNodeWithText("Goal weight (kg)").performScrollTo().performTextReplacement("70"); shot("setup-about"); tap("Next")
        missing("For your height, choose a goal of 51 kg or more")
        tap("I train now and then"); tap("Dumbbells and a bench"); tap("Tue"); shot("setup-training"); tap("Next")
        tap("Vegetarian without eggs"); tap("Shop-bought dürüm"); tap("Okra"); shot("setup-food"); tap("Next")
        tap("Yes, late shift this week"); tap("Show prayer times"); shot("setup-day"); tap("Next")
        rule.onNodeWithText("Training: ", substring = true).performScrollTo().assertExists(); shot("setup-plan")
        rule.onNodeWithText("Steps a day").performScrollTo().performTextReplacement("7000")
        assertFalse(store.setupDone)
        tap("Open Today")
        assertTrue(store.setupDone); assertTrue(store.offerAccount); assertEquals("prayers", to)
        val again = Store(rule.activity)
        assertEquals("Sam", again.name); assertEquals(70f, again.goalWeight); assertEquals(80f, again.get(todayKey(), "weight")); assertEquals(7000f, again.stepGoal)
        assertEquals("dumbbell-full", Content(rule.activity).training(again).plan.id); assertEquals(listOf(1, 4, 5), Content(rule.activity).training(again).days)
        assertEquals(DIETS.getValue("veg") + "okra", again.dislikes()); assertEquals("durum", again.breadKind())
        assertEquals("evening", again.shiftForWeek(mondayOfDay(todayKey()))); assertEquals("07:00", again.hp().getString("wake"))
        assertNotNull(again.targets(todayKey()))
    }

    @Test fun everythingAfterTheFirstScreenCanBeSkipped() {
        val store = Store(rule.activity); var to: String? = "nowhere"
        rule.setContent { MizanTheme { SetupScreen(store, Content(rule.activity)) { to = it } } }
        tap("Start"); repeat(5) { tap("Skip") }
        rule.onNodeWithContentDescription("Back").performClick(); rule.onNodeWithText("Your day").assertExists(); tap("Skip")
        tap("Open Today")
        assertTrue(store.setupDone); assertNull(to); assertEquals(0, store.hp().length()); assertNull(store.targets(todayKey()))
    }

    @Test fun rulesMatchTheWebsite() {
        assertEquals("dumbbell-gentle", routineFor("db", "new", 5)); assertEquals("dumbbell-ul", routineFor("db", "some", 4)); assertEquals("dumbbell-full", routineFor("db", "fit", 3))
        assertEquals("foundation", routineFor("bw", "new", 3)); assertEquals("push-pull-legs", routineFor("bw", "some", 3)); assertEquals("strength-pro", routineFor("bw", "fit", 3))
        assertEquals(60, lightestGoal(180.0))
        val content = Content(rule.activity); val plans = content.training(Store(rule.activity)).plans.map { it.id }
        assertTrue(plans.containsAll(listOf("dumbbell-gentle", "dumbbell-ul", "dumbbell-full", "foundation", "push-pull-legs", "strength-pro")))
        // no meat, fish or eggs in nine weeks of the vegetarian plan
        val veg = DIETS.getValue("veg")
        for (w in 0L..8L) content.planner.weekPlan(LocalDate.parse("2027-01-04").plusWeeks(w).toString(), veg, "roti").flatMap { d -> d.flatMap { it.second } }
            .forEach { (dish, _) -> assertTrue(dish, content.dishes.getValue(dish).ing.keys.none { it in veg }) }
    }

    private val plan = """{"start":"${LocalDate.parse(mondayOfDay(todayKey())).minusWeeks(1)}","weeks":4,"startKg":90,"goalKg":75,"recovery":3,"targets":[89.5,89,88.5,88],"trainingDays":[0,2,4],
        "phases":[{"name":"Easy start","from":1,"to":1,"steps":6000,"strength":"Three sessions.","cardio":["Sunday: brisk walk."],"focus":"Learn."},{"name":"Build","from":2,"to":4,"steps":9500,"strength":"Three sessions.","cardio":[],"focus":"Go on."}],
        "by":"by spring","later":"next year","food":"Eat to your target."}"""

    @Test fun yourOwnPlanComesFromYourAccount() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        store.importCloud(JSONObject("""{"life":{"goalplan":$plan}}"""))
        store.followPlan(todayKey()); assertEquals(9500f, store.stepGoal)
        store.changeGoals(steps = 7000f); store.followPlan(todayKey()); assertEquals("your own goal stays", 7000f, store.stepGoal)
        rule.setContent { MizanTheme { MealPage { PlanCard(store, store.goalPlan()!!, todayKey()) {}; PlanPage(store, content, todayKey(), {}) {} } } }
        rule.onNodeWithText("Week 2 of 4 · Build").assertExists(); rule.onNodeWithText("strength Tue, Thu, Sun", substring = true).assertExists()
        rule.onNodeWithText("From 90.0 kg to about 88.0 kg by spring", substring = true).assertExists(); shot("plan-own")
        // a backup carries it, and nothing half-written breaks the app
        val file = store.webBackup().toString(); store.lifePut("goalplan", null); store.replaceWithBackup(readBackup(file)!!)
        assertEquals(4, Store(rule.activity).goalPlan()!!.weeks)
        for (bad in listOf("{}", """{"start":"x"}""", plan.replace("89.5,89,88.5,88", "89.5"))) { store.lifePut("goalplan", JSONObject(bad)); assertNull(store.goalPlan()) }
    }

    @Test fun theAccountIsOfferedOnceThereIsSomethingToSave() {
        val store = Store(rule.activity); store.finishSetup(offer = true); var asked = false
        rule.setContent { MizanTheme { MealPage { AccountOffer(store, Content(rule.activity)) { asked = true } } } }
        missing("Save this to your account?")
        store.addFood(todayKey(), "Oats", 380.0); rule.waitForIdle()
        shot("account-offer"); tap("Sign in"); assertTrue(asked)
        tap("Not now"); missing("Save this to your account?"); assertFalse(Store(rule.activity).offerAccount)
    }

    @Test fun noEmailBeforeYouAgree() {
        val store = Store(rule.activity); val sent = mutableListOf<HttpRequest>()
        rule.setContent { MizanTheme { AccountScreen(store, Cloud("https://example.invalid", "anon", { sent += it; HttpReply(200, "{}") })) {} } }
        type("Email of your Mizan account", "me@example.com"); shot("account-consent")
        tap("Email me a sign-in link"); rule.onNodeWithText("Tick the box first: without it nothing may be stored.").assertExists(); assertTrue(sent.isEmpty())
        rule.onNodeWithText("I agree that Mizan stores", substring = true).performScrollTo().performClick()
        tap("Email me a sign-in link"); rule.waitUntil(5000) { sent.size == 1 }
        assertTrue(store.consentAt > 0)
    }

    @Test fun deletingTheCloudCopyAsksFirstAndKeepsTheRest() {
        val store = Store(rule.activity); store.signedIn("me@example.com", "r1"); store.set(todayKey(), "water", 500f)
        val sent = mutableListOf<HttpRequest>(); var works = false
        val cloud = Cloud("https://example.invalid", "anon", { r -> synchronized(sent) { sent += r }
            when { "/token" in r.url -> HttpReply(200, """{"access_token":"a1","refresh_token":"r2"}"""); r.method == "DELETE" && !works -> HttpReply(500, "{}"); else -> HttpReply(204, "") } })
        fun gone() = synchronized(sent) { sent.filter { it.method == "DELETE" } }
        rule.setContent { MizanTheme { AccountScreen(store, cloud) {} } }
        tap("Delete cloud copy"); shot("cloud-delete"); assertEquals(0, gone().size)
        tap("Keep the cloud copy"); missing("Delete your cloud copy?")
        tap("Delete cloud copy"); tap("Delete cloud copy"); rule.waitUntil(5000) { gone().size == 1 }
        rule.waitUntil(5000) { rule.onAllNodesWithText("The server answered 500").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("a failure changes nothing", "me@example.com", store.email)
        works = true; tap("Delete cloud copy"); rule.waitUntil(5000) { store.email.isEmpty() }
        assertEquals("https://example.invalid/rest/v1/sync_doc?user_id=not.is.null", gone().last().url); assertEquals("Bearer a1", gone().last().headers["Authorization"])
        assertTrue("the account itself stays", synchronized(sent) { sent.none { "delete_my_account" in it.url } })
        assertEquals(500f, Store(rule.activity).get(todayKey(), "water"))
    }

    @Test fun deletingTheAccountAsksFirstAndKeepsThePhonesData() {
        val store = Store(rule.activity); store.signedIn("me@example.com", "r1"); store.set(todayKey(), "water", 500f)
        val sent = mutableListOf<HttpRequest>(); var works = false
        val cloud = Cloud("https://example.invalid", "anon", { r -> synchronized(sent) { sent += r }
            when { "/token" in r.url -> HttpReply(200, """{"access_token":"a1","refresh_token":"r2"}"""); "/rpc/" in r.url && !works -> HttpReply(500, "{}"); else -> HttpReply(204, "") } })
        fun rpc() = synchronized(sent) { sent.count { it.url.endsWith("/rest/v1/rpc/delete_my_account") } }
        rule.setContent { MizanTheme { AccountScreen(store, cloud) {} } }
        tap("Delete my account"); shot("account-delete"); assertEquals(0, rpc())
        tap("Keep my account"); missing("Delete your account?")
        tap("Delete my account"); tap("Delete my account"); rule.waitUntil(5000) { rpc() == 1 }
        rule.waitUntil(5000) { rule.onAllNodesWithText("The server answered 500").fetchSemanticsNodes().isNotEmpty() }
        assertEquals("a failure changes nothing", "me@example.com", store.email)
        works = true; tap("Delete my account"); rule.waitUntil(5000) { store.email.isEmpty() }
        assertEquals(2, rpc()); assertEquals("Bearer a1", synchronized(sent) { sent.last { "/rpc/" in it.url }.headers["Authorization"] })
        rule.onNodeWithText("Your account is deleted. Your data on this phone is unchanged.").assertExists()
        assertEquals(500f, Store(rule.activity).get(todayKey(), "water"))
    }
}

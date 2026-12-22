package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.*
import io.github.idarkdeveloper.mizan.ui.AccountScreen
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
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
import java.time.Instant

/** Two-way sync against a pretend account. Nothing here touches the network. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SyncTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val me = "me@example.com"
    private val day = "2026-12-20"
    private var clock = Instant.parse("2026-12-22T10:00:00Z")
    private val content by lazy { Content(rule.activity) }

    /** The account's row, kept as text like the server does. */
    private class Fake(text: String?, var version: Long = 4) : SyncTransport {
        var text: String? = text
        val puts = mutableListOf<Pair<String, Long?>>()
        var gets = 0
        var conflicts = 0
        var failGet = false
        var failPut = false
        var onPut: () -> Unit = {}
        val doc get() = JSONObject(text!!)
        override suspend fun get(): Remote? {
            gets++
            if (failGet) throw Cloud.Failed("No connection. Check the internet and try again.")
            return text?.let { Remote(JSONObject(it), version) }
        }
        override suspend fun put(doc: JSONObject, version: Long?): PutResult {
            puts += doc.toString() to version
            onPut()
            if (failPut) throw IllegalStateException("boom")
            if (conflicts > 0) { conflicts--; return PutResult.Conflict }
            if (version != null && version != this.version) return PutResult.Conflict
            text = doc.toString(); this.version = if (version == null) 1 else version + 1
            return PutResult.Ok(this.version)
        }
    }

    /* ---------- A document with every synced family, in the web app's shapes ---------- */

    private fun workout(id: String, at: String) = """{"id":"$id","at":"$at","routineName":"Dumbbell full body","entries":[{"progId":"wall-pushups","level":1,"values":[10,12],"passed":true}]}"""
    private fun meal(id: String, at: String, name: String) = """{"id":"$id","day":"$day","at":"$at","name":"$name","kcal":420,"protein":31.5,"fat":9,"salt":1.25}"""

    private val rich = """{"schema":1,"gen":0,"data":{
        "profile":{"name":"Sam Example-Very-Long-Name Of The Account","theme":"midnight","pro":false},
        "routineId":"foundation","trainingDays":[0,2,4],"restSeconds":60,"warmup":false,
        "reminders":{"daily":{"enabled":true,"time":"07:30","extra":1},"plan":{"enabled":true,"day":6,"time":"18:00"},"water":{"enabled":false,"every":2,"from":"09:00","to":"21:00"}},
        "current":{"pushups":1},"levels":{"wall-pushups":2,"incline-pushups":1},"joined":{"pushups":"2026-12-01"},
        "workouts":[${workout("w1", "2026-12-18T07:00:00.000Z")},${workout("w2", "2026-12-19T07:00:00.000Z")}],
        "meals":[${meal("m1", "2026-12-20T08:00:00.000Z", "Breakfast: Oats")},${meal("m2", "2026-12-20T12:00:00.000Z", "Kebab 🌯")}],
        "hprofile":{"sex":"female","age":30,"height":168,"activity":1.375,"rate":0.75,"adaptive":false,"goalWeight":72.5,"stepGoal":7000,"sleepGoal":465,"waterGoal":2750,
            "shift|2026-12-21":"evening","shiftDays":"1,2,3,4","dislikes":"okra,tea","bread":"roti","wake":"07:15","sleepAt":"23:00",
            "prayer":{"on":true,"lat":50.11,"lon":8.682,"place":"Frankfurt","method":"isna","asr":"hanafi"},
            "shiftSeeded":1,"dislikesSeeded":1,"breadSeeded":1,"teaSeeded":1,"meter":{"addr":"aa:bb","name":"LYWSD03"}},
        "hlog":{"$day|weight":80.5,"$day|water":2500,"$day|sleep":437,"$day|steps":8123,"$day|waist":7.25,"$day|bodyfat":31.4,
            "$day|rt:wake":1,"$day|rt:hab:h1":1,"$day|care:m-am":1,"$day|cs:m-pm":5},
        "foods":{"f1":{"name":"Oats","kcal":380,"protein":13.2,"fat":7}},
        "grocery":{"2026-12-21|eggs":1,"2026-12-21|spinach":{"b":0.5,"sub":"kale","sb":0.25}},
        "videos":{"wall-pushups":"dQw4w9WgXcQ"},
        "stock":{"sun":{"name":"SPF 50","size":50,"unit":"ml","perUse":1.25,"left":33.75}},
        "careshop":{"sun":1},
        "life":{"j:$day":{"mood":3,"energy":7,"good":["tea","",""],"text":"A calm day."},"ev:e1":{"title":"Dentist","day":"$day","start":"14:00","end":"15:00"},
            "hab:h1":{"name":"Read","at":"21:00"},"g:g1":{"title":"Read 24 books","target":24,"value":3,"unit":"books","at":1766000000000,"tone":2},
            "b:b1":{"title":"Dune","author":"H","status":"want","at":1766000000001},"m:x1":{"label":"Groceries","amount":23.45,"kind":"out","day":"$day"},
            "v:v1":{"text":"Sea","img":"data:image/jpeg;base64,AAAA/+9k","at":5},"n:n1":{"title":"List","body":"a\nb","at":6},
            "r:2026-12-14":{"checks":{"0":true},"top":["x","",""]},"areas":{"Mind":6},"cfg":{"budget":300}},
        "futureThing":{"nested":[1,2.5,{"a":null}],"flag":false}},
      "stamps":{"restSeconds":"2026-12-10T09:00:00.000Z","hlog.$day|weight":"2026-12-20T09:00:00.000Z"},
      "deleted":{"wGone":"2026-12-01T09:00:00.000Z"}}"""

    private fun richDoc() = JSONObject(rich)
    private fun account(edit: (JSONObject) -> Unit = {}) = Fake(richDoc().also(edit).toString())
    private fun data(d: JSONObject) = d.getJSONObject("data")

    private fun blankStore(): Store {
        val s = Store(rule.activity)
        s.reset()
        s.signedIn(me, "refresh")
        s.seedFoods(content.quickFoods)     // as the first screen does
        return s
    }

    /** A phone that brought the account's data in, as "Bring my data now" does. */
    private fun imported(fake: Fake): Store {
        val s = blankStore()
        s.importCloud(data(fake.doc))
        noteImport(s, SyncState(s.syncDir), me, fake.doc, fake.version)
        return s
    }

    private fun sync(store: Store, fake: Fake): SyncOutcome { clock = clock.plusSeconds(60); return runBlocking { Sync(store, { fake }, { clock }).run() } }
    private fun stateOf(store: Store) = SyncState(store.syncDir).load()
    private fun untouchedState(store: Store) = stateOf(store).let { d -> "${d.version} ${SyncCore.stable(d.base)} ${SyncCore.stable(JSONObject(d.snapRegs as Map<*, *>))} ${d.snapIds}" }

    /** Every place two documents differ. */
    private fun diff(a: JSONObject, b: JSONObject): Set<String> {
        val out = sortedSetOf<String>()
        val x = SyncCore.registers(data(a)); val y = SyncCore.registers(data(b))
        for (p in x.keys + y.keys) if (SyncCore.stable(x[p]) != SyncCore.stable(y[p])) out += p
        for (c in listOf("workouts", "meals")) {
            val i = data(a).getJSONArray(c).objects().associate { it.str("id") to SyncCore.stable(it) }
            val j = data(b).getJSONArray(c).objects().associate { it.str("id") to SyncCore.stable(it) }
            for (id in i.keys + j.keys) if (i[id] != j[id]) out += when { id !in i -> "+$c:$id"; id !in j -> "-$c:$id"; else -> "~$c:$id" }
        }
        for (name in listOf("levels", "stamps", "deleted")) {
            val i = if (name == "levels") data(a).getJSONObject(name) else a.getJSONObject(name)
            val j = if (name == "levels") data(b).getJSONObject(name) else b.getJSONObject(name)
            for (k in (i.keys().asSequence() + j.keys().asSequence()).toSet()) if (SyncCore.stable(i.opt(k)) != SyncCore.stable(j.opt(k))) out += "$name:$k"
        }
        val registerHeads = SyncCore.MAP_REGS + SyncCore.COLLECTIONS + "levels" + SyncCore.FIXED_REGS.map { it.substringBefore('.') }
        for (k in (data(a).keys().asSequence() + data(b).keys().asSequence()).toSet()) if (k !in registerHeads && SyncCore.stable(data(a).opt(k)) != SyncCore.stable(data(b).opt(k))) out += "data:$k"
        if (a.opt("gen") != b.opt("gen")) out += "gen"
        return out
    }

    private fun sameData(a: JSONObject, b: JSONObject, vararg keys: String) = keys.forEach { assertEquals(it, SyncCore.stable(data(a).opt(it)), SyncCore.stable(data(b).opt(it))) }

    /* ---------- Nothing changed: nothing written ---------- */

    @Test fun aRoundTripUploadsNothing() {
        val fake = account()
        val store = imported(fake)
        val out = sync(store, fake)
        assertEquals("Up to date", out.message)
        assertTrue(fake.puts.isEmpty())
        assertEquals(SyncCore.stable(richDoc()), SyncCore.stable(stateOf(store).base))
        assertTrue(stateOf(store).pending.isEmpty())
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
        // after closing and opening the app
        assertEquals("Up to date", sync(Store(rule.activity), fake).message)
        assertTrue(fake.puts.isEmpty())
    }

    @Test fun firstRunDefaultsNeverGoOverTheAccount() {
        val fake = account()
        val store = Store(rule.activity)
        store.reset(); store.signedIn(me, "r")       // deleted everything, signed in again: nothing seeded yet
        store.importCloud(data(fake.doc)); noteImport(store, SyncState(store.syncDir), me, fake.doc, fake.version)
        val later = Store(rule.activity)             // the next launch
        later.seedPlan(85f, 9999); later.seedFoods(content.quickFoods)
        assertEquals(7000f, later.stepGoal); assertEquals(setOf("f1"), later.savedFoods.keys)
        assertEquals("Up to date", sync(later, fake).message)
        assertTrue(fake.puts.isEmpty())
    }

    @Test fun healthConnectDoesNotReplaceANumberThatCameFromTheAccount() {
        val fake = account(); val store = imported(fake)
        store.set(day, "steps", 8123f); store.set(day, "hc:steps", 1f); store.set(day, "hc:sleep", 1f)
        fake.text = fake.doc.also { data(it).getJSONObject("hlog").put("$day|steps", 9999); it.getJSONObject("stamps").put("hlog.$day|steps", "2026-12-22T10:00:30.000Z") }.toString(); fake.version = 5
        assertTrue(sync(store, fake).ok)
        assertEquals(9999f, store.get(day, "steps")); assertNull(store.get(day, "hc:steps"))
        assertEquals(1f, store.get(day, "hc:sleep"))       // unchanged: still Health Connect's
    }

    @Test fun aFirstSyncWithoutAnImportUploadsNothing() {
        val fake = account()
        val store = blankStore()
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
        assertEquals(SyncCore.stable(richDoc()), SyncCore.stable(stateOf(store).base))
        // and the account's data is now on the phone
        assertEquals(80.5f, store.get(day, "weight")); assertEquals(72.5f, store.goalWeight); assertEquals(60, store.restSeconds)
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
    }

    /* ---------- One change at a time ---------- */

    private fun one(name: String, expected: Set<String>? = null, change: (Store) -> Unit): JSONObject {
        val fake = account()
        val store = imported(fake)
        change(store)
        val out = sync(store, fake)
        assertTrue("$name: ${out.message}", out.ok)
        assertEquals("$name: ${out.message}", 1, fake.puts.size)
        val sent = JSONObject(fake.puts.single().first)
        assertEquals(name, 4L, fake.puts.single().second)
        if (expected != null) assertEquals(name, expected.toSortedSet(), diff(richDoc(), sent))
        sameData(richDoc(), sent, "grocery", "stock", "careshop", "futureThing", "videos", "joined")
        assertEquals(name, "Up to date", sync(store, fake).message)
        assertEquals(name, 1, fake.puts.size)
        return sent
    }

    private fun reg(path: String) = setOf(path, "stamps:$path")

    @Test fun eachChangeWritesOnlyItself() {
        one("water", reg("hlog.$day|water")) { it.set(day, "water", 2750f) }
        one("untick", reg("hlog.$day|rt:wake")) { it.set(day, "rt:wake", null) }
        one("habit", reg("hlog.2026-12-22|rt:hab:h1")) { it.set("2026-12-22", "rt:hab:h1", 1f) }
        one("care step", reg("hlog.$day|cs:m-pm")) { it.set(day, "cs:m-pm", 7f) }

        var id = ""
        val added = one("add a meal") { id = it.addFood("2026-12-22", "Apple", 95.0) }
        assertEquals(sortedSetOf("+meals:$id"), diff(richDoc(), added))
        one("delete a meal", setOf("-meals:m2", "deleted:m2")) { it.removeFood("m2") }
        // deleting the logged breakfast also unticks it on the phone; that tick is not the web app's
        one("delete a planned meal", setOf("-meals:m1", "deleted:m1")) { it.removeFood("m1") }

        one("saved food", reg("foods.f9")) { it.foodPut("f9", obj("name" to "Dal", "kcal" to 220, "protein" to 14.5)) }
        one("remove saved food", reg("foods.f1")) { it.foodPut("f1", null) }

        one("finish a workout", setOf("+workouts:nw")) { it.addWorkout(Workout("nw", Instant.parse("2026-12-22T07:00:00Z"), "Foundation", listOf(WorkoutEntry("wall-pushups", 3, listOf(30), true)))) }
        one("delete a workout", setOf("-workouts:w1", "deleted:w1")) { it.deleteWorkout("w1") }

        one("rest seconds", reg("restSeconds")) { it.changeRest(120) }
        one("warm-up", reg("warmup")) { it.changeWarmup(true) }
        val reminded = one("reminder", reg("reminders")) { it.changeReminders(it.reminders.copy(water = it.reminders.water.copy(enabled = true))) }
        assertEquals(1, data(reminded).getJSONObject("reminders").getJSONObject("daily").getInt("extra"))     // a field this app does not know stays

        one("shift", reg("hprofile.shift|2026-12-28")) { it.setShift("2026-12-28", "morning") }
        one("wake", reg("hprofile.wake")) { it.hpSet("wake" to "06:45") }
        one("goal weight", reg("hprofile.goalWeight")) { it.changeGoalWeight(70f) }
        one("no goal weight", reg("hprofile.goalWeight")) { it.changeGoalWeight(null) }
        one("water goal", reg("hprofile.waterGoal")) { it.changeGoals(water = 3000f) }
        one("prayer", reg("hprofile.prayer")) { it.setPrayer("asr" to "shafi") }

        one("journal", reg("life.j:2026-12-22")) { it.lifePut("j:2026-12-22", obj("mood" to 4, "text" to "Good")) }
        one("delete an event", reg("life.ev:e1")) { it.lifePut("ev:e1", null) }
        val budget = one("budget", reg("life.cfg")) { it.lifePut("cfg", it.life("cfg")!!.with("budget" to 350.0)) }
        assertEquals("""{"budget":350}""", data(budget).getJSONObject("life").getJSONObject("cfg").toString())

        one("rename", reg("profile.name")) { it.rename("Alex") }
        one("theme", reg("profile.theme")) { it.changeTheme("dark") }
        one("plan", reg("routineId")) { Content(rule.activity).training(it).choosePlan("dumbbell-full") }
        val days = one("training days", reg("trainingDays")) { Content(rule.activity).training(it).toggleDay(7); Content(rule.activity).training(it).toggleDay(5) }
        assertEquals("[2,4,5]", data(days).getJSONArray("trainingDays").toString())       // Sunday off, Friday on, counted from Sunday = 0
        assertFalse(data(days).getJSONObject("life").getJSONObject("cfg").has("trainingDays"))
        one("current step", reg("current.pushups")) { it.lifePut("cur", it.life("cur")!!.with("pushups" to 2)) }
        one("level", setOf("levels:wall-pushups")) { it.lifePut("lv", it.life("lv")!!.with("wall-pushups" to 3)) }
    }

    @Test fun numbersGoUpExactlyAsTheyCameDown() {
        val fake = account()
        val store = imported(fake)
        store.set(day, "steps", 9000f)
        store.set("2026-12-22", "weight", 79.3f)
        assertTrue(sync(store, fake).ok)
        val text = fake.puts.single().first
        for (piece in listOf("\"$day|weight\":80.5,", "\"$day|water\":2500", "\"$day|waist\":7.25", "\"$day|steps\":9000", "\"2026-12-22|weight\":79.3",
            "\"wall-pushups\":2", "\"incline-pushups\":1", "\"lat\":50.11", "\"left\":33.75", "\"amount\":23.45", "\"at\":1766000000000", "\"gen\":0"))
            assertTrue("$piece in $text", text.contains(piece))
        assertFalse(text.contains("2500.0")); assertFalse(text.contains("9000.0")); assertFalse(text.contains("\"gen\":0.0"))
    }

    @Test fun whatThisPhoneKeepsToItselfNeverGoesUp() {
        val fake = account()
        val store = imported(fake)
        store.set(day, "hc:steps", 1f); store.set(day, "rt:meal:Lunch", 1f); store.set(day, "rt:workout", 1f); store.set(day, "mood", 2f)
        store.lifePut("gro:2026-12-21", obj("eggs" to true)); store.lifePut("videos", obj("x" to "y")); Content(rule.activity).training(store).join(Content(rule.activity).training(store).challenges.first())
        store.changeVoice(false)
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
    }

    @Test fun aFocusRoutineIsNeverWrittenOver() {
        val fake = account { data(it).put("routineId", "focus:chest:db") }
        val store = imported(fake)
        Content(rule.activity).training(store).choosePlan("dumbbell-full")
        assertEquals("Up to date", sync(store, fake).message)
        assertEquals("focus:chest:db", data(fake.doc).getString("routineId"))
    }

    @Test fun somethingThatVanishedWithoutYouRemovingItIsNotDeleted() {
        val fake = account()
        val store = imported(fake)
        store.quietly { store.set(day, "water", null); store.foodPut("f1", null); store.lifePut("j:$day", null); store.changeMealLog(emptyList()) }     // as if storage was damaged
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
        assertEquals(2500f, store.get(day, "water")); assertNotNull(store.savedFoods["f1"]); assertNotNull(store.life("j:$day")); assertEquals(2, store.mealLog.size)
    }

    /* ---------- Two devices ---------- */

    @Test fun changesOnBothSidesBothSurvive() {
        val fake = account()
        val store = imported(fake)
        store.set(day, "water", 3000f)
        store.addWorkout(Workout("phone", Instant.parse("2026-12-22T07:00:00Z"), "Foundation", emptyList()))
        fake.text = fake.doc.also { d ->
            data(d).put("restSeconds", 150); d.getJSONObject("stamps").put("restSeconds", "2026-12-22T10:00:30.000Z")
            data(d).getJSONArray("workouts").put(JSONObject(workout("web", "2026-12-21T07:00:00.000Z")))
        }.toString()
        fake.version = 5
        assertEquals("Uploaded 2 changes", sync(store, fake).message)
        val sent = fake.doc
        assertEquals(150, data(sent).getInt("restSeconds"))
        assertEquals(3000, data(sent).getJSONObject("hlog").getInt("$day|water"))
        assertEquals(listOf("w1", "w2", "web", "phone"), data(sent).getJSONArray("workouts").objects().map { it.str("id") })
        assertEquals(150, store.restSeconds); assertEquals(3000f, store.get(day, "water")); assertEquals(4, store.workouts().size)
    }

    @Test fun onTheSameValueTheNewerChangeWins() {
        for (webIsNewer in listOf(true, false)) {
            val fake = account()
            val store = imported(fake)
            store.changeRest(120)
            clock = Instant.parse("2026-12-22T11:00:00Z")
            Sync(store, { fake }, { clock }).note()                                   // the phone's change is stamped 11:00
            val web = if (webIsNewer) "2026-12-22T11:30:00.000Z" else "2026-12-22T10:30:00.000Z"
            fake.text = fake.doc.also { data(it).put("restSeconds", 180); it.getJSONObject("stamps").put("restSeconds", web) }.toString(); fake.version = 5
            clock = Instant.parse("2026-12-22T12:00:00Z")
            assertTrue(sync(store, fake).ok)
            val want = if (webIsNewer) 180 else 120
            assertEquals(want, data(fake.doc).getInt("restSeconds")); assertEquals(want, store.restSeconds)
            assertEquals(if (webIsNewer) 0 else 1, fake.puts.size)
        }
    }

    @Test fun deletionsInTheAccountReachThePhoneAndPhoneOnlyThingsStay() {
        val fake = account()
        val store = imported(fake)
        store.lifePut("gro:2026-12-21", obj("eggs" to true))
        fake.text = fake.doc.also { d ->
            val data = data(d); val t = "2026-12-22T09:00:00.000Z"
            data.getJSONObject("hlog").remove("$day|water"); data.getJSONObject("life").remove("ev:e1"); data.getJSONObject("foods").remove("f1"); data.getJSONObject("hprofile").remove("goalWeight")
            for (p in listOf("hlog.$day|water", "life.ev:e1", "foods.f1", "hprofile.goalWeight")) d.getJSONObject("stamps").put(p, t)
            data.put("meals", JSONArray().put(data.getJSONArray("meals").get(1))); data.put("workouts", JSONArray().put(data.getJSONArray("workouts").get(1)))
            d.getJSONObject("deleted").put("m1", t).put("w1", t)
        }.toString(); fake.version = 9
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
        assertNull(store.get(day, "water")); assertNull(store.life("ev:e1")); assertNull(store.savedFoods["f1"]); assertNull(store.goalWeight)
        assertEquals(listOf("m2"), store.mealLog.map { it.str("id") }); assertEquals(listOf("w2"), store.workouts().map { it.id })
        assertNotNull(store.life("gro:2026-12-21"))
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
    }

    @Test fun aResetElsewhereReplacesThePhoneAndKeepsABackup() {
        val fake = account()
        val store = imported(fake)
        store.addFood("2026-12-22", "Apple", 95.0); store.set(day, "water", 999f)
        val empty = """{"schema":1,"gen":1,"data":{"profile":{"name":"Sam","theme":"garden","pro":false},"current":{},"levels":{},"joined":{},"workouts":[],"meals":[],"hlog":{},"hprofile":{},"foods":{},"life":{}},"stamps":{},"deleted":{}}"""
        fake.text = empty; fake.version = 5
        assertTrue(sync(store, fake).ok)
        assertTrue(fake.puts.isEmpty())
        assertTrue(store.mealLog.isEmpty()); assertTrue(store.workouts().isEmpty()); assertNull(store.get(day, "water")); assertNull(store.life("j:$day"))
        val backup = SyncState(store.syncDir).backups("phone").last().readText()
        assertTrue(backup.contains("Apple") && backup.contains("999"))
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
    }

    @Test fun aChangeMadeWhileUploadingStaysAndGoesUpNext() {
        val fake = account()
        val store = imported(fake)
        store.changeRest(120)
        fake.onPut = { fake.onPut = {}; clock = clock.plusSeconds(1); store.set(day, "water", 3500f); store.changeRest(150); store.removeFood("m2"); store.addFood("2026-12-22", "Late snack", 50.0) }
        assertTrue(sync(store, fake).ok)
        assertEquals(120, data(fake.doc).getInt("restSeconds"))
        assertEquals(150, store.restSeconds); assertEquals(3500f, store.get(day, "water")); assertEquals(2, store.mealLog.size)
        assertTrue(sync(store, fake).ok)
        assertEquals(150, data(fake.doc).getInt("restSeconds")); assertEquals(3500, data(fake.doc).getJSONObject("hlog").getInt("$day|water"))
        assertEquals(listOf("Breakfast: Oats", "Late snack"), data(fake.doc).getJSONArray("meals").objects().map { it.str("name") })
        assertTrue(fake.doc.getJSONObject("deleted").has("m2"))
    }

    /* ---------- First sync, new account ---------- */

    @Test fun aFirstSyncOverwritesNothingAndAddsPhoneOnlyEntries() {
        val fake = account()
        val store = blankStore()
        store.set(day, "water", 100f); store.changeRest(200); store.rename("Phone"); store.changeGoalWeight(99f); store.lifePut("j:$day", obj("text" to "phone text"))
        val meal = store.addFood("2026-12-22", "Apple", 95.0)
        store.addWorkout(Workout("phone", Instant.parse("2026-12-22T07:00:00Z"), "Foundation", emptyList()))
        val out = sync(store, fake)
        assertEquals("Uploaded 2 changes", out.message)
        assertEquals(sortedSetOf("+meals:$meal", "+workouts:phone"), diff(richDoc(), fake.doc))
        assertEquals(2500f, store.get(day, "water")); assertEquals(60, store.restSeconds); assertEquals("A calm day.", store.life("j:$day")!!.str("text"))
        assertEquals("Up to date", sync(store, fake).message)
        assertEquals(1, fake.puts.size)
    }

    @Test fun anAccountWithNoDataYetGetsThePhonesData() {
        val fake = Fake(null)
        val store = blankStore()
        store.set(day, "water", 500f); store.addFood(day, "Apple", 95.0)
        assertTrue(sync(store, fake).ok)
        assertNull(fake.puts.single().second)
        assertNull(SyncCore.validateDoc(fake.doc))
        assertEquals(500, data(fake.doc).getJSONObject("hlog").getInt("$day|water"))
        assertFalse(data(fake.doc).getJSONObject("life").has("cfg"))
        assertEquals("Up to date", sync(store, fake).message)
    }

    /* ---------- Things going wrong ---------- */

    @Test fun aConflictIsRetried() {
        val fake = account(); val store = imported(fake)
        store.changeRest(120); fake.conflicts = 1
        assertEquals("Uploaded 1 change", sync(store, fake).message)
        assertEquals(2, fake.puts.size); assertEquals(2, fake.gets)
        assertEquals(5L, stateOf(store).version)
    }

    @Test fun threeConflictsGiveUpAndKeepTheChange() {
        val fake = account(); val store = imported(fake)
        store.changeRest(120); fake.conflicts = 3
        val before = untouchedState(store)
        val out = sync(store, fake)
        assertFalse(out.ok); assertEquals(3, fake.puts.size)
        assertEquals(before, untouchedState(store)); assertEquals(SyncCore.stable(richDoc()), SyncCore.stable(fake.doc))
        assertTrue("restSeconds" in stateOf(store).pending)
        assertEquals(0L, store.lastSync)
        assertEquals("Uploaded 1 change", sync(store, fake).message)
    }

    @Test fun anInvalidAccountDocumentStopsEverything() {
        val fake = account { data(it).getJSONObject("levels").put("wall-pushups", 9) }
        val store = blankStore(); store.addFood(day, "Apple", 95.0)
        val out = sync(store, fake)
        assertFalse(out.ok); assertTrue(out.message, out.message.contains("bad levels"))
        assertTrue(fake.puts.isEmpty()); assertNull(stateOf(store).base); assertNull(store.get(day, "water"))
    }

    @Test fun aConnectionOrServerErrorChangesNothing() {
        val fake = account(); val store = imported(fake)
        store.changeRest(120)
        clock = Instant.parse("2026-12-22T10:00:00Z"); Sync(store, { fake }, { clock }).note()
        val stamp = stateOf(store).pending.getValue("restSeconds").at
        val before = untouchedState(store)
        fake.failGet = true
        assertEquals("No connection. Check the internet and try again.", sync(store, fake).message)
        fake.failGet = false; fake.failPut = true
        assertEquals("Something went wrong, so nothing was changed.", sync(store, fake).message)
        assertEquals(before, untouchedState(store)); assertEquals(SyncCore.stable(richDoc()), SyncCore.stable(fake.doc))
        assertEquals(stamp, stateOf(store).pending.getValue("restSeconds").at)          // the time of the change survives
        assertEquals(120, store.restSeconds)
        val refresh = runBlocking { Sync(store, { throw Cloud.Failed("Token refused") }, { clock }).run() }
        assertEquals("Token refused", refresh.message); assertEquals(before, untouchedState(store))
    }

    @Test fun theAccountIsBackedUpBeforeEveryUploadAndFiveAreKept() {
        val fake = account(); val store = imported(fake)
        for (i in 1..7) { val there = fake.text; store.changeRest(100 + i); assertTrue(sync(store, fake).ok); assertEquals(there, SyncState(store.syncDir).backups().last().readText()) }
        assertEquals(5, SyncState(store.syncDir).backups().size)
    }

    @Test fun neverWithoutSigningIn() {
        val fake = account(); val store = imported(fake)
        store.changeRest(120); store.signedOut()
        val out = sync(store, fake)
        assertFalse(out.ok); assertEquals(0, fake.gets); assertTrue(fake.puts.isEmpty())
    }

    @Test fun signingOutWhileDownloadingStopsTheUpload() {
        val store = imported(account()); store.changeRest(120)
        val leaving = object : SyncTransport {
            override suspend fun get(): Remote { store.signedOut(); return Remote(richDoc(), 4) }
            override suspend fun put(doc: JSONObject, version: Long?): PutResult = throw AssertionError("uploaded after signing out")
        }
        assertFalse(runBlocking { Sync(store, { leaving }, { clock }).run() }.ok)
        assertNull(stateOf(store).base)
    }

    @Test fun anotherAccountsDataIsNotSentToThisOne() {
        val fake = account(); val store = imported(fake)
        store.signedOut(); store.signedIn("other@example.com", "r2")
        assertFalse(sync(store, fake).ok); assertEquals(0, fake.gets)
    }

    @Test fun deletedOrReplacedAccountDataIsNotFilledAgain() {
        val store = imported(account()); store.changeRest(120)
        val gone = Fake(null)
        assertFalse(sync(store, gone).ok); assertTrue(gone.puts.isEmpty())
        val recreated = account().apply { version = 1 }
        assertFalse(sync(store, recreated).ok); assertTrue(recreated.puts.isEmpty())
        // signing out and in again starts over
        store.signedOut(); store.signedIn(me, "r3")
        assertTrue(sync(store, recreated).ok)
    }

    @Test fun deletingEverythingOnThePhoneForgetsTheSync() {
        val fake = account(); val store = imported(fake)
        store.changeSyncOn(true); store.removeFood("m1")
        store.reset()
        assertFalse(store.syncDir.exists()); assertFalse(store.syncOn); assertTrue(store.removedPaths.isEmpty()); assertEquals("", store.email)
        assertTrue(fake.puts.isEmpty())
    }

    @Test fun theLastGuards() {
        val remote = richDoc()
        fun with(edit: (JSONObject) -> Unit) = uploadBlocker(richDoc().also(edit), remote, emptySet())
        assertNull(with {})
        assertNotNull(with { it.put("schema", 2) })
        assertNotNull(with { it.put("gen", 1) })
        assertNotNull(with { data(it).remove("futureThing") })
        assertNotNull(with { data(it).put("futureThing", 1) })
        assertNotNull(with { data(it).put("workouts", JSONArray()) })
        assertNotNull(with { data(it).getJSONArray("meals").remove(0) })
        assertNull(with { data(it).getJSONArray("meals").remove(0); it.getJSONObject("deleted").put("m1", "2026-12-22T00:00:00.000Z") })
        assertNotNull(with { data(it).getJSONArray("meals").getJSONObject(0).put("kcal", 1) })
        assertNotNull(with { data(it).getJSONObject("hlog").remove("$day|weight") })
        assertNotNull(with { data(it).getJSONObject("grocery").remove("2026-12-21|eggs") })
        assertNotNull(with { data(it).put("restSeconds", 61) })
        assertNull(uploadBlocker(richDoc().also { data(it).put("restSeconds", 61) }, remote, setOf("restSeconds")))
        assertNotNull(with { data(it).getJSONObject("profile").put("email", "x") })
        assertNotNull(with { data(it).getJSONObject("levels").put("wall-pushups", 1) })
        assertNotNull(with { data(it).getJSONObject("hlog").put("$day|water", "2500") })
    }

    /* ---------- The requests to the server, without a server ---------- */

    @Test fun theRequestsAreTheOnesTheWebAppMakes() {
        val seen = mutableListOf<HttpRequest>()
        var reply = HttpReply(200, """[{"doc":{"schema":1},"version":3}]""")
        val cloud = Cloud("https://example.invalid", "anon", { seen += it; reply })
        runBlocking {
            assertEquals(3L, cloud.getDoc("tok")!!.version)
            assertEquals("GET https://example.invalid/rest/v1/sync_doc?select=doc,version", seen.last().run { "$method $url" })
            assertEquals("Bearer tok", seen.last().headers["Authorization"])
            reply = HttpReply(200, "[]"); assertNull(cloud.getDoc("tok"))

            reply = HttpReply(201, """[{"version":1}]""")
            assertEquals(PutResult.Ok(1), cloud.putDoc("tok", JSONObject().put("schema", 1), null))
            assertEquals("POST https://example.invalid/rest/v1/sync_doc?select=version", seen.last().run { "$method $url" })
            assertEquals("return=representation", seen.last().headers["Prefer"])
            assertEquals("""{"doc":{"schema":1}}""", seen.last().body)           // no user_id and no version: the server fills them in
            reply = HttpReply(409, """{"code":"23505","message":"duplicate key"}""")
            assertEquals(PutResult.Conflict, cloud.putDoc("tok", JSONObject(), null))

            reply = HttpReply(200, """[{"version":8}]""")
            assertEquals(PutResult.Ok(8), cloud.putDoc("tok", JSONObject(), 7))
            assertEquals("PATCH https://example.invalid/rest/v1/sync_doc?version=eq.7&select=version", seen.last().run { "$method $url" })
            reply = HttpReply(200, "[]"); assertEquals(PutResult.Conflict, cloud.putDoc("tok", JSONObject(), 7))
            for (code in listOf(401, 403, 500)) {
                reply = HttpReply(code, """{"message":"x"}""")
                val error = runCatching { cloud.putDoc("tok", JSONObject(), 7) }.exceptionOrNull()
                assertTrue("$code", error is Cloud.Failed && error.message!!.contains("Nothing was changed"))
            }
        }
    }

    @Test fun thePlanMovesOutOfTheWebAppsBudgetEntry() {
        val store = blankStore()
        rule.activity.getSharedPreferences("mizan", 0).edit().putString("life", """{"cfg":{"budget":200,"routineId":"full-body","trainingDays":[1,4]}}""").commit()
        val again = Store(rule.activity)
        assertEquals("""{"budget":200}""", again.life("cfg").toString())
        assertEquals("full-body", again.life("tr")!!.str("routineId"))
        assertEquals("[1,4]", again.life("tr")!!.getJSONArray("trainingDays").toString())
        assertTrue(again.removedPaths.isEmpty())
        assertEquals("""{"budget":200}""", again.exportRegs().getValue("life.cfg").toString())
    }

    /* ---------- The screen ---------- */

    @Test fun theAccountScreenOffersSyncAndItStartsOff() {
        val store = imported(account())
        rule.setContent { MizanTheme { AccountScreen(store, Cloud("https://example.invalid", "anon", { HttpReply(500, "") })) {} } }
        rule.onNodeWithText("Bring my data now").performScrollTo()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/account-sync-off.png")
        assertFalse(store.syncOn)
        rule.onNodeWithText("Sync changes back to your account").performClick()
        assertTrue(store.syncOn)
        store.noteSync("Up to date", 1766397600000)
        rule.onNodeWithText("Sync now").performScrollTo()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/account-sync-on.png")
    }
}

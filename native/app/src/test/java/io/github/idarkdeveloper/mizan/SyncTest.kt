package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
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
        "current":{"pushups":1},"levels":{"wall-pushups":2,"incline-pushups":1},"joined":{"pushup-ladder":"2026-12-01"},
        "workouts":[${workout("w1", "2026-12-18T07:00:00.000Z")},${workout("w2", "2026-12-19T07:00:00.000Z")}],
        "meals":[${meal("m1", "2026-12-20T08:00:00.000Z", "Breakfast: Oats")},${meal("m2", "2026-12-20T12:00:00.000Z", "Kebab 🌯")}],
        "hprofile":{"sex":"female","age":30,"height":168,"activity":1.375,"rate":0.75,"adaptive":false,"goalWeight":72.5,"stepGoal":7000,"sleepGoal":465,"waterGoal":2750,
            "shift|2026-12-21":"evening","shiftDays":"1,2,3,4","dislikes":"okra,tea","bread":"roti","wake":"07:15","sleepAt":"23:00",
            "prayer":{"on":true,"lat":50.11,"lon":8.682,"place":"Frankfurt","method":"isna","asr":"hanafi"},
            "ramadan":{"on":true,"shift":-1},"land":"NW",
            "planStepsSet":7000,"shiftSeeded":1,"dislikesSeeded":1,"breadSeeded":1,"teaSeeded":1,"meter":{"addr":"aa:bb","name":"LYWSD03"}},
        "hlog":{"$day|weight":80.5,"$day|water":2500,"$day|sleep":437,"$day|steps":8123,"$day|waist":7.25,"$day|bodyfat":31.4,"$day|muscle":44.1,"$day|visceral":9,"$day|bmr":1452,"$day|bmi":28.3,"$day|armL":31,"$day|mood":3,"$day|rt:mobility":1,
            "$day|rt:wake":1,"$day|fast":1,"$day|rt:hab:h1":1,"$day|care:m-am":1,"$day|cs:m-pm":5},
        "foods":{"f1":{"name":"Oats","kcal":380,"protein":13.2,"fat":7}},
        "grocery":{"2026-12-21|eggs":1,"2026-12-21|spinach":{"b":0.5,"sub":"kale","sb":0.25},"2020-01-06|rice":1,"2026-12-21|semolina":{"b":0,"sub":"other","cn":"Bulgur","ck":342,"cp":12.3}},
        "videos":{"wall-pushups":"dQw4w9WgXcQ"},
        "stock":{"sun":{"name":"SPF 50","size":50,"unit":"ml","perUse":1.25,"left":33.75},
            "c-k1":{"pid":"c-k1","name":"Shaving gel","brand":"","size":200,"unit":"ml","perUse":2.5,"kind":"hair","left":150,"note":"web only field"}},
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
        later.followPlan(day); later.seedFoods(content.quickFoods)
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

    @Test fun undoingADeleteAlsoWorksWithSync() {
        val fake = account(); val store = imported(fake); val was = store.life("ev:e1")!!
        store.lifePut("ev:e1", null); store.lifePut("ev:e1", was)                                   // undone before a sync: nothing to send
        assertTrue(sync(store, fake).ok); assertTrue(fake.puts.isEmpty()); assertNotNull(store.life("ev:e1"))
        store.lifePut("ev:e1", null); assertTrue(sync(store, fake).ok)                              // sent, then undone: it comes back everywhere
        assertFalse(data(fake.doc).getJSONObject("life").has("ev:e1"))
        store.lifePut("ev:e1", was); assertTrue(sync(store, fake).ok)
        assertEquals("Dentist", data(fake.doc).getJSONObject("life").getJSONObject("ev:e1").getString("title"))
        assertEquals("Dentist", store.life("ev:e1")!!.getString("title"))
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
        sameData(richDoc(), sent, "futureThing")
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
        one("ramadan", reg("hprofile.ramadan")) { it.setRamadan("shift" to 1) }
        one("state", reg("hprofile.land")) { it.hpSet("land" to "BE") }
        one("no state", reg("hprofile.land")) { it.hpSet("land" to "") }
        one("ramadan off", reg("hprofile.ramadan")) { it.setRamadan("on" to false) }
        one("fast mark", reg("hlog.2026-12-22|fast")) { it.setFast("2026-12-22", 3) }
        one("could not fast", reg("hlog.$day|fast")) { it.setFast(day, 2) }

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
        store.lifePut("gro:2026-12-21", obj("eggs" to true)); store.hpSet("planStepsSet" to 9000)
        store.changeVoice(false)
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
    }

    @Test fun aFocusRoutineIsWrittenOnlyWhenChosenHere() {
        val fake = account { data(it).put("routineId", "focus:chest:db") }
        val store = imported(fake)
        assertEquals("Up to date", sync(store, fake).message)
        assertTrue(fake.puts.isEmpty())
        Content(rule.activity).training(store).choosePlan("dumbbell-full")
        assertEquals("Uploaded 1 change", sync(store, fake).message)
        assertEquals("dumbbell-full", data(fake.doc).getString("routineId"))
        Content(rule.activity).training(store).toggleFocus("legs", "bw")
        assertEquals("Uploaded 1 change", sync(store, fake).message)
        assertEquals("focus:legs:bw", data(fake.doc).getString("routineId"))
        assertEquals("Up to date", sync(store, fake).message)
    }

    @Test fun onlyRoutineIdsAsTheWebAppWritesThemGoUp() {
        for (id in listOf("foundation", "focus:full:db", "focus:legs+arms:bw", "focus:core+legs+chest+back+shoulders:db")) assertTrue(id, webRoutineId(id))
        for (id in listOf("", "focus:arms+legs:db", "focus:legs+legs:db", "focus:full+legs:db", "focus:core+legs+chest+back+shoulders+arms:db", "focus:neck:db", "focus:legs:kb", "focus:legs"))
            assertFalse(id, webRoutineId(id))
        // every choice the routine sheet can make is one of them
        val t = Content(rule.activity).training(Store(rule.activity))
        val parts = t.focusParts.map { it.id }
        for (mask in 0 until (1 shl parts.size)) for (gear in listOf("db", "bw")) assertTrue(webRoutineId(t.focusPlan(parts.filterIndexed { i, _ -> mask and (1 shl i) != 0 }, gear).id))
    }

    /* ---------- Ramadan and fasting ---------- */

    @Test fun fastingGoesThereAndBack() {
        val fake = account(); val store = imported(fake)
        assertEquals(-1, store.ramadanShift()); assertTrue(store.ramadanOn()); assertEquals(1, store.fastMark(day))
        assertEquals("""{"on":true,"shift":-1}""".let { SyncCore.stable(JSONObject(it)) }, held(store, "hprofile.ramadan"))
        assertEquals("1", store.exportRegs()["hlog.$day|fast"].toString())
        assertEquals("Up to date", sync(store, fake).message); assertTrue(fake.puts.isEmpty())
        // and a change made on the web reaches the phone
        webWrites(fake, "hprofile.ramadan", JSONObject("""{"on":false,"shift":1}"""), "2026-12-22T10:00:30.000Z")
        webWrites(fake, "hlog.$day|fast", 2, "2026-12-22T10:00:30.000Z")
        assertEquals("Up to date", sync(store, fake).message)
        assertFalse(store.ramadanOn()); assertEquals(1, store.ramadanShift()); assertEquals(2, store.fastMark(day))
        assertTrue(fake.puts.isEmpty())
    }

    @Test fun fastingRemovalsGoUpAndComeDown() {
        val sent = one("clear a fast", reg("hlog.$day|fast")) { it.setFast(day, null) }
        assertFalse(data(sent).getJSONObject("hlog").has("$day|fast"))
        val without = one("no ramadan settings", reg("hprofile.ramadan")) { it.lifePut("hp", it.life("hp")!!.with("ramadan" to null)) }
        assertFalse(data(without).getJSONObject("hprofile").has("ramadan"))

        val fake = account(); val store = imported(fake)
        for (p in listOf("hprofile.ramadan", "hlog.$day|fast")) webWrites(fake, p, null, "2026-12-22T10:00:30.000Z")
        assertEquals("Up to date", sync(store, fake).message)
        assertNull(store.ramadanCfg()); assertNull(store.fastMark(day))
        assertEquals("Up to date", sync(store, fake).message); assertTrue(fake.puts.isEmpty())
    }

    /** A phone that synced under list 2, before fasting: the account's values are not its changes, and its own waiting ones still are. */
    @Test fun theFastingUpgradeUploadsNothingOfTheAccounts() {
        val fake = account(); val store = imported(fake)
        store.tickGrocery("2026-12-21", "milk", true)                       // waiting from before the update, under list 2
        val state = SyncState(store.syncDir)
        val d = state.load()
        d.snapRegs = d.snapRegs!!.filterKeys { it != "hprofile.ramadan" && !it.endsWith("|fast") }
        d.list = 2
        state.save(d)
        store.lifePut("hp", store.life("hp")!!.with("ramadan" to null))     // an old phone never brought the settings in
        store.consumeRemoved(store.removedPaths)
        // the web has moved on since: the phone's old fast mark must not go over it
        webWrites(fake, "hlog.$day|fast", 2, "2026-12-22T09:00:00.000Z")
        val opened = Store(rule.activity)
        assertEquals("Uploaded 1 change", sync(opened, fake).message)
        assertEquals(reg("grocery.2026-12-21|milk").toSortedSet(), diff(JSONObject(richDoc().also { SyncCore.setRegister(data(it), "hlog.$day|fast", 2); it.getJSONObject("stamps").put("hlog.$day|fast", "2026-12-22T09:00:00.000Z") }.toString()), fake.doc))
        assertEquals(2, opened.fastMark(day)); assertEquals(-1, opened.ramadanShift())
    }

    /** A phone that synced under list 3, before the state for public holidays: the account's choice comes in and nothing goes up. */
    @Test fun theHolidayUpgradeUploadsNothing() {
        val fake = account(); val store = imported(fake)
        assertEquals("NW", store.hp().str("land"))
        val state = SyncState(store.syncDir); val d = state.load()
        d.snapRegs = d.snapRegs!!.filterKeys { it != "hprofile.land" }; d.list = 3
        state.save(d)
        store.lifePut("hp", store.life("hp")!!.with("land" to null))
        store.consumeRemoved(store.removedPaths)
        webWrites(fake, "hprofile.land", "BE", "2026-12-22T09:00:00.000Z")
        val opened = Store(rule.activity)
        assertEquals("Up to date", sync(opened, fake).message); assertTrue(fake.puts.isEmpty())
        assertEquals("BE", opened.hp().str("land"))
    }

    /* ---------- The families added to the list later ---------- */

    private fun training(s: Store) = Content(rule.activity).training(s)

    @Test fun everyListedValueComesOutOfThePhoneAsItWentIn() {
        val store = imported(account())
        val mine = store.exportRegs()
        val theirs = SyncCore.registers(data(richDoc())).filter { (p, v) -> v != null && syncedPath(p) && p != "profile.name" && p != "reminders" }   // both hold more than this app uses
        for ((p, v) in theirs) assertEquals(p, SyncCore.stable(v), SyncCore.stable(mine[p]))
        for (p in listOf("grocery.2026-12-21|semolina", "grocery.2026-12-21|eggs", "stock.sun", "stock.c-k1", "careshop.sun", "videos.wall-pushups", "joined.pushup-ladder",
            "hlog.$day|bodyfat", "hlog.$day|visceral", "hlog.$day|armL", "hlog.$day|rt:mobility", "hlog.$day|rt:hab:h1")) assertTrue(p, p in theirs)
        assertFalse(syncedPath("hprofile.planStepsSet")); assertFalse(syncedPath("hlog.$day|mood")); assertFalse(syncedPath("profile.pro"))
    }

    @Test fun eachNewFamilyWritesOnlyItself() {
        one("tick grocery", reg("grocery.2026-12-21|milk")) { it.tickGrocery("2026-12-21", "milk", true) }
        one("untick grocery", reg("grocery.2026-12-21|eggs")) { it.tickGrocery("2026-12-21", "eggs", false) }
        val bought = one("bought", reg("grocery.2026-12-21|milk")) { it.saveGrocery("2026-12-21", "milk", 1.5, null, null) }
        assertEquals("""{"b":1.5}""", data(bought).getJSONObject("grocery").getJSONObject("2026-12-21|milk").toString())
        one("clear the week", reg("grocery.2026-12-21|eggs") + reg("grocery.2026-12-21|spinach") + reg("grocery.2026-12-21|semolina")) { it.clearGrocery("2026-12-21") }

        val used = one("use a product", reg("stock.sun")) { it.useProducts(listOf("sun"), 1) }
        assertEquals(32.5, data(used).getJSONObject("stock").getJSONObject("sun").getDouble("left"), 0.0)
        val refilled = one("new pack", reg("stock.c-k1")) { it.stockRefill("c-k1") }
        assertEquals("web only field", data(refilled).getJSONObject("stock").getJSONObject("c-k1").getString("note"))
        var id = ""
        val added = one("own product") { id = it.addCustomProduct("Gel", 200.0, "ml", 2.0, "hair", 1_766_000_000_000)!! }
        assertEquals((reg("stock.$id")).toSortedSet(), diff(richDoc(), added))
        assertEquals(SyncCore.stable(obj("pid" to id, "name" to "Gel", "brand" to "", "size" to 200, "unit" to "ml", "perUse" to 2, "kind" to "hair", "left" to 200)),
            SyncCore.stable(data(added).getJSONObject("stock").getJSONObject(id)))
        one("remove a product", reg("stock.sun") + reg("careshop.sun")) { it.stockRemove("sun") }
        one("on the dm list", reg("careshop.c-k1")) { it.careshopPut("c-k1", true) }
        one("off the dm list", reg("careshop.sun")) { it.careshopPut("sun", false) }

        one("own video", reg("videos.db-goblet")) { training(it).setVideo("db-goblet", "abcdefghijk") }
        val suggested = one("suggested video again", reg("videos.wall-pushups")) { training(it).setVideo("wall-pushups", null) }
        assertFalse(data(suggested).getJSONObject("videos").has("wall-pushups"))

        // joining also starts the exercise when it was not started (as the web app does)
        val joined = one("join a challenge", reg("joined.pullup-ladder") + reg("current.pullups")) { s -> training(s).let { t -> t.join(t.challenges.first { it.id == "pullup-ladder" }) } }
        assertEquals(todayKey(), data(joined).getJSONObject("joined").getString("pullup-ladder"))

        val body = one("body fat", reg("hlog.$day|bodyfat")) { it.setByHand(day, "bodyfat", 30.9f) }
        assertEquals("30.9", data(body).getJSONObject("hlog").get("$day|bodyfat").toString())
        one("waist", reg("hlog.2026-12-22|waist")) { it.setByHand("2026-12-22", "waist", 82.3f) }
        one("remove a measurement", reg("hlog.$day|armL")) { it.setByHand(day, "armL", null) }
        one("mobility", reg("hlog.2026-12-22|rt:mobility")) { it.set("2026-12-22", "rt:mobility", 1f) }
        one("focus routine", reg("routineId")) { training(it).toggleFocus("arms", "db") }
    }

    /** One register changed by the web and one by the phone, then the same register by both, each side newer once. */
    private class Two(val phonePath: String, val webPath: String, val web: Any?, val phone: (Store) -> Unit, val webSame: Any?)

    private val families by lazy {
        fun sun(left: Int) = JSONObject("""{"name":"SPF 50","size":50,"unit":"ml","perUse":1.25,"left":$left}""")
        listOf(
            Two("grocery.2026-12-21|eggs", "grocery.2026-12-21|spinach", JSONObject("""{"b":2}"""), { it.saveGrocery("2026-12-21", "eggs", 6.0, null, null) }, JSONObject("""{"b":12}""")),
            Two("stock.sun", "stock.c-k1", null, { it.stockAdjust("sun", -5.0) }, sun(11)),
            Two("careshop.sun", "careshop.c-k1", 1, { it.careshopPut("sun", false) }, 1),
            Two("videos.wall-pushups", "videos.db-goblet", "bbbbbbbbbbb", { training(it).setVideo("wall-pushups", "ccccccccccc") }, "ddddddddddd"),
            Two("hlog.$day|bodyfat", "hlog.$day|waist", 80, { it.setByHand(day, "bodyfat", 29.5f) }, 33),
        )
    }

    private fun webWrites(fake: Fake, path: String, value: Any?, at: String) {
        fake.text = fake.doc.also { SyncCore.setRegister(data(it), path, value); it.getJSONObject("stamps").put(path, at) }.toString()
        fake.version++
    }

    private fun held(store: Store, path: String) = SyncCore.stable(store.exportRegs()[path])

    @Test fun changesToDifferentKeysBothSurvive() {
        for (f in families) {
            val fake = account(); val store = imported(fake)
            f.phone(store)
            webWrites(fake, f.webPath, f.web, "2026-12-22T10:00:30.000Z")
            val sentValue = held(store, f.phonePath)
            assertTrue(f.phonePath, sync(store, fake).ok)
            val regs = SyncCore.registers(data(fake.doc))
            assertEquals(f.phonePath, sentValue, SyncCore.stable(regs[f.phonePath]))
            assertEquals(f.webPath, SyncCore.stable(f.web), SyncCore.stable(regs[f.webPath]))
            assertEquals(f.webPath, SyncCore.stable(f.web), held(store, f.webPath))
            assertEquals(f.phonePath, sentValue, held(store, f.phonePath))
            val puts = fake.puts.size
            assertEquals("Up to date", sync(store, fake).message); assertEquals(puts, fake.puts.size)
        }
    }

    @Test fun onTheSameKeyTheNewerChangeWins() {
        for (f in families) for (webIsNewer in listOf(true, false)) {
            val fake = account(); val store = imported(fake)
            f.phone(store)
            clock = Instant.parse("2026-12-22T11:00:00Z")
            Sync(store, { fake }, { clock }).note()
            val phoneValue = held(store, f.phonePath)
            webWrites(fake, f.phonePath, f.webSame, if (webIsNewer) "2026-12-22T11:30:00.000Z" else "2026-12-22T10:30:00.000Z")
            assertTrue(f.phonePath, sync(store, fake).ok)
            val expected = if (webIsNewer) SyncCore.stable(f.webSame) else phoneValue
            val label = "${f.phonePath} webIsNewer=$webIsNewer"
            assertEquals(label, expected, SyncCore.stable(SyncCore.registers(data(fake.doc))[f.phonePath]))
            assertEquals(label, expected, held(store, f.phonePath))
            val puts = fake.puts.size
            assertEquals("Up to date", sync(store, fake).message); assertEquals(label, puts, fake.puts.size)
        }
    }

    @Test fun aNewerWebValueWinsEvenWhenItIsTheOneLastSeen() {
        for (path in listOf("grocery.2026-12-21|eggs", "routineId")) {
            val fake = account(); val store = imported(fake)
            if (path == "routineId") training(store).choosePlan("dumbbell-full") else store.tickGrocery("2026-12-21", "eggs", false)
            clock = Instant.parse("2026-12-22T11:00:00Z"); Sync(store, { fake }, { clock }).note()
            val before = SyncCore.registers(data(richDoc()))[path]
            webWrites(fake, path, before, "2026-12-22T11:30:00.000Z")
            assertTrue(sync(store, fake).ok)
            assertEquals(path, SyncCore.stable(before), held(store, path))
            assertEquals("Up to date", sync(store, fake).message)
        }
    }

    @Test fun removalsInTheAccountReachThePhone() {
        val fake = account(); val store = imported(fake)
        val gone = listOf("grocery.2026-12-21|eggs", "stock.sun", "careshop.sun", "videos.wall-pushups", "joined.pushup-ladder", "hlog.$day|waist")
        for (p in gone) webWrites(fake, p, null, "2026-12-22T10:00:30.000Z")
        assertEquals("Up to date", sync(store, fake).message)
        for (p in gone) assertNull(p, store.exportRegs()[p])
        assertEquals("Up to date", sync(store, fake).message); assertTrue(fake.puts.isEmpty())
    }

    @Test fun oldGroceryRecordsTidiedAwayHereStayInTheAccount() {
        val fake = account(); val store = imported(fake)
        store.saveGrocery("2026-12-21", "milk", 1.0, null, null)
        assertNull(store.grocery.opt("2020-01-06|rice"))
        assertTrue(sync(store, fake).ok)
        assertEquals(reg("grocery.2026-12-21|milk").toSortedSet(), diff(richDoc(), fake.doc))
        assertNull(store.grocery.opt("2020-01-06|rice"))
        assertEquals("Up to date", sync(store, fake).message)
    }

    @Test fun aGroceryChangeWaitingThroughAnImportStillGoesUp() {
        val fake = account(); val store = imported(fake)
        store.tickGrocery("2026-12-21", "eggs", false)
        Sync(store, { fake }, { clock }).note()
        store.importCloud(data(fake.doc)); noteImport(store, SyncState(store.syncDir), me, fake.doc, fake.version)
        assertTrue(sync(store, fake).ok)
        assertEquals(reg("grocery.2026-12-21|eggs").toSortedSet(), diff(richDoc(), fake.doc))
    }

    @Test fun whatIsNotOnTheListPassesThroughAnUploadUntouched() {
        val fake = account(); val store = imported(fake)
        store.set(day, "mood", 1f); store.hpSet("planStepsSet" to 9000); store.hpSet("meter" to "mine")
        store.useProducts(listOf("sun"), 1); store.changeRest(120)
        assertTrue(sync(store, fake).ok)
        val a = SyncCore.registers(data(richDoc())); val b = SyncCore.registers(data(fake.doc))
        for (p in a.keys + b.keys) if (!syncedPath(p)) assertEquals(p, SyncCore.stable(a[p]), SyncCore.stable(b[p]))
        sameData(richDoc(), fake.doc, "futureThing", "profile")
        val text = fake.puts.single().first
        for (piece in listOf("\"planStepsSet\":7000", "\"meter\":{", "\"$day|mood\":3", "\"note\":\"web only field\"", "\"shiftSeeded\":1")) assertTrue(piece, text.contains(piece))
    }

    /** A phone that synced before these parts were on the list: its snapshot has none of them. */
    private fun asTheOldList(store: Store) {
        val state = SyncState(store.syncDir)
        val d = state.load()
        val body = Regex("hlog\\..*\\|(bodyfat|muscle|visceral|bmr|bmi|armL|waist)")
        d.snapRegs = d.snapRegs!!.filterKeys { it.substringBefore('.') !in listOf("grocery", "stock", "careshop", "videos", "joined") && !body.matches(it) && it != "hprofile.ramadan" && it != "hprofile.land" && !it.endsWith("|fast") && !(it == "routineId" && d.base!!.getJSONObject("data").getString("routineId").startsWith("focus:")) }
        d.list = 1
        state.save(d)
    }

    @Test fun aLongerListUploadsNothingThatWasAlreadyThere() {
        val fake = account(); val store = imported(fake)
        // things that differ from the account from before, never stamped
        store.stockAdjust("sun", -10.0); store.stockRemove("c-k1"); store.setByHand(day, "bodyfat", 20f); store.setByHand("2026-12-22", "neck", 38f)
        store.consumeRemoved(store.removedPaths)
        asTheOldList(store)
        val opened = Store(rule.activity)
        assertEquals("Up to date", sync(opened, fake).message)
        assertTrue(fake.puts.isEmpty())
        assertEquals(31.4f, opened.get(day, "bodyfat"))          // the account's, as before
        // a change from now on goes up, and only it
        opened.careshopPut("c-k1", true)
        assertEquals("Uploaded 1 change", sync(opened, fake).message)
        assertEquals(reg("careshop.c-k1").toSortedSet(), diff(richDoc(), fake.doc))
    }

    @Test fun anOldFocusChoiceIsNotSentByTheUpgrade() {
        for ((theirs, mine) in listOf("focus:chest:db" to "dumbbell-full", "foundation" to "focus:legs:db", "focus:chest:db" to "focus:chest:db")) {
            val fake = account { data(it).put("routineId", theirs) }
            val store = imported(fake)
            training(store).choosePlan(mine)
            asTheOldList(store)
            val opened = Store(rule.activity)
            assertEquals("$theirs $mine", "Up to date", sync(opened, fake).message)
            assertTrue(fake.puts.isEmpty())
        }
    }

    @Test fun healthConnectBodyFatFollowsTheRuleForWeight() {
        val fake = account(); val store = imported(fake)
        Health.put(store, "2026-12-22", "bodyfat", 30.2f); Health.put(store, "2026-12-22", "weight", 80.1f)
        Health.put(store, day, "bodyfat", 12f)                     // the account's number is never replaced
        assertEquals(31.4f, store.get(day, "bodyfat"))
        assertEquals("Uploaded 2 changes", sync(store, fake).message)
        assertEquals(reg("hlog.2026-12-22|bodyfat") + reg("hlog.2026-12-22|weight"), diff(richDoc(), fake.doc))
        // a number brought in over one of Health Connect's is no longer Health Connect's
        store.importCloud(JSONObject("""{"hlog":{"2026-12-22|bodyfat":28}}"""))
        Health.put(store, "2026-12-22", "bodyfat", 30.2f)
        assertEquals(28f, store.get("2026-12-22", "bodyfat"))
    }

    @Test fun aPhasesStepGoalIsRaisedOnlyOnce() {
        val store = blankStore()
        store.planPhase(7000); store.planPhase(9000)
        assertEquals(9000f, store.stepGoal)
        store.changeGoals(steps = 8500f); store.hpSet("planStepsSet" to 7000)     // a sync brought the web app's older note back
        store.planPhase(9000)
        assertEquals(8500f, store.stepGoal)
    }

    @Test fun challengesJoinedAsATimeBecomeADay() {
        val store = blankStore()
        rule.activity.getSharedPreferences("mizan", 0).edit().remove("joinedDays")
            .putString("life", """{"joined":{"pushup-ladder":"2026-12-01T12:00:00.000Z","squat-ladder":"2026-11-30"}}""").commit()
        val again = Store(rule.activity)
        assertEquals("""{"pushup-ladder":"2026-12-01","squat-ladder":"2026-11-30"}""", SyncCore.stable(again.life("joined")))
        assertTrue(again.removedPaths.isEmpty())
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

    @Test fun signingOutEndsThisSignInOnTheServer() {
        val store = blankStore(); val seen = mutableListOf<HttpRequest>()
        var answer: (HttpRequest) -> HttpReply = { throw java.io.IOException("offline") }
        val cloud = Cloud("https://example.invalid", "anon", { seen += it; answer(it) })
        fun end() = runBlocking { Sync.endSignIns(store, cloud) }
        store.signedIn(me, "r1"); store.signedOut()
        assertEquals("", store.refreshToken); assertEquals(setOf("r1"), store.endingTokens)
        end(); assertEquals(setOf("r1"), store.endingTokens)                       // offline: remembered, also after a restart
        assertEquals(setOf("r1"), Store(rule.activity).endingTokens)

        val renewed = HttpReply(200, """{"access_token":"A","refresh_token":"r2"}""")
        answer = { if ("token" in it.url) renewed else HttpReply(503, "") }
        end(); assertEquals(setOf("r2"), store.endingTokens)                       // renewed, but not ended yet
        store.signedIn(me, "new")                                                  // signing in again is not touched
        answer = { if ("token" in it.url) renewed else HttpReply(204, "") }
        seen.clear(); end()
        assertEquals(emptySet<String>(), store.endingTokens); assertEquals("new", store.refreshToken)
        assertEquals("POST https://example.invalid/auth/v1/logout?scope=local", seen.last().run { "$method $url" }); assertEquals("Bearer A", seen.last().headers["Authorization"])

        store.signedOut(); answer = { HttpReply(400, """{"msg":"Invalid Refresh Token"}""") }
        end(); assertEquals(emptySet<String>(), store.endingTokens)                // the server had ended it already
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

    @Test fun bringingBackACopyOnlyAddsWhatIsMissing() {
        val store = Store(rule.activity); store.reset(); store.signedIn("me@example.com", "r")
        store.set(day, "weight", 79f)                                       // newer than the copy: stays
        val n = store.bringBack(rich)!!
        assertEquals(79f, store.get(day, "weight")!!, 0f); assertEquals(437f, store.get(day, "sleep")!!, 0f)
        assertEquals("A calm day.", store.life("j:$day")!!.getString("text")); assertEquals(2, store.lifeList("wo:").size)
        assertTrue(n > 10); assertEquals("a second time there is nothing left to add", 0, store.bringBack(rich))
        // a workout that the account knows as deleted stays deleted
        store.lifePut("wo:w1", null); store.lifePut("j:$day", null)
        val state = SyncState(store.syncDir)
        state.save(SyncState.Data("me@example.com", 4, JSONObject(rich).put("deleted", JSONObject().put("w1", "2026-12-21T09:00:00.000Z"))))
        assertEquals(1, store.bringBack(rich)); assertEquals(null, store.life("wo:w1")); assertEquals("A calm day.", store.life("j:$day")!!.getString("text"))
        // this phone's own copy, and something that is no backup
        val mine = store.export(); store.lifePut("n:n1", null)
        assertEquals(1, store.bringBack(mine)); assertEquals(null, store.bringBack("nonsense")); assertEquals(null, store.bringBack("{}"))
    }
}

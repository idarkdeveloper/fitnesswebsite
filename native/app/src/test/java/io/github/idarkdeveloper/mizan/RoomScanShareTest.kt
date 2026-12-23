package io.github.idarkdeveloper.mizan

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Advert
import io.github.idarkdeveloper.mizan.data.CameraScan
import io.github.idarkdeveloper.mizan.data.CodeScanner
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.MlKitReportReader
import io.github.idarkdeveloper.mizan.data.PlayCodeScanner
import io.github.idarkdeveloper.mizan.data.ReportReader
import io.github.idarkdeveloper.mizan.data.RoomMeter
import io.github.idarkdeveloper.mizan.data.RoomReading
import io.github.idarkdeveloper.mizan.data.BluetoothMeterScanner
import io.github.idarkdeveloper.mizan.data.MeterScanner
import io.github.idarkdeveloper.mizan.data.ScaleLine
import io.github.idarkdeveloper.mizan.data.ScanOutcome
import io.github.idarkdeveloper.mizan.data.ScanResultCode
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.meterParse
import io.github.idarkdeveloper.mizan.data.readScaleReport
import io.github.idarkdeveloper.mizan.data.roomAdvice
import io.github.idarkdeveloper.mizan.data.roomFresh
import io.github.idarkdeveloper.mizan.data.roomNow
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.windHint
import io.github.idarkdeveloper.mizan.ui.BarcodeScreen
import io.github.idarkdeveloper.mizan.ui.Garden
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.RoomMeterScreen
import io.github.idarkdeveloper.mizan.ui.SharedReport
import io.github.idarkdeveloper.mizan.ui.climateLine
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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

/** The room thermometer, camera barcode scanning and "Share to Mizan", against the web app's own functions (web-share.json). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class RoomScanShareTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val web by lazy { JSONObject(javaClass.classLoader!!.getResource("web-share.json")!!.readText()) }
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }
    private fun hex(s: String) = if (s.isEmpty()) null else s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun inner(content: @Composable () -> Unit) = rule.setContent {
        MizanTheme { Column(Modifier.fillMaxSize().background(Garden.Bg).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() } }
    }

    @Before fun fresh() { RoomMeter.load(rule.activity); RoomMeter.closed(); SharedReport.close() }
    @After fun restore() {
        RoomMeter.scanner = BluetoothMeterScanner; RoomMeter.closed(); CameraScan.scanner = PlayCodeScanner
        SharedReport.reader = MlKitReportReader; SharedReport.close()
    }

    @Test fun meterBytesAndAdviceMatchTheWebApp() {
        for (c in web.getJSONArray("meter").objects()) {
            val got = meterParse(Advert("AA:BB", hex(c.optString("mfr")), hex(c.optString("svc")), -60))
            val want = c.optJSONObject("result")
            if (want == null) assertNull(c.getString("name"), got)
            else {
                assertNotNull(c.getString("name"), got)
                assertEquals(c.getString("name"), want.getDouble("t"), got!!.t, 0.001)
                assertEquals(c.getString("name"), want.getInt("h"), got.h)
                assertEquals(c.getString("name"), if (want.isNull("batt")) null else want.getInt("batt"), got.batt)
                assertEquals(c.getString("name"), want.getString("model"), got.model)
            }
        }
        for (c in web.getJSONArray("advice").objects()) {
            val lines = c.getJSONArray("lines").let { a -> (0 until a.length()).map { a.getString(it) } }
            assertEquals("${c.getDouble("t")} ${c.getInt("h")}", lines, roomAdvice(RoomReading("x", c.getDouble("t"), c.getInt("h"), null, "Meter", 0)))
        }
    }

    @Test fun scaleReportsAreReadAsTheWebAppReadsThem() {
        val today = LocalDate.parse(web.getString("today"))
        val cases = web.getJSONArray("scale").objects()
        assertTrue(cases.size >= 6)
        for (c in cases) {
            val lines = c.getJSONArray("lines").objects().map { ScaleLine(it.getString("t"), it.getInt("x"), it.getInt("y"), it.getInt("w"), it.getInt("h")) }
            val got = readScaleReport(lines, today)
            val want = c.getJSONObject("result")
            val vals = want.getJSONObject("vals")
            assertEquals(c.getString("name"), want.getString("day"), got.day)
            assertEquals(c.getString("name"), vals.keys().asSequence().toSet(), got.vals.keys)
            for (k in vals.keys()) assertEquals("${c.getString("name")} $k", vals.getDouble(k), got.vals.getValue(k), 0.0001)
        }
    }

    private val meterPro = Advert("AA:BB:CC", hex("aabbccddeeff0102039a26"), hex("34004f"), -55)     // 26.3°, 38 %
    private val plain = Advert("DD:EE:FF", null, hex("540064059733"), -80)                            // 23.5°, 51 %

    @Test fun findPickReadAndStopUsingTheMeter() {
        val store = Store(rule.activity)
        shadowOf(rule.activity.application).grantPermissions(Manifest.permission.BLUETOOTH_SCAN)
        var heard = CompletableDeferred<ScanOutcome>()
        RoomMeter.scanner = MeterScanner { _: Context, _: Long -> heard.await() }
        var left = false
        inner { RoomMeterScreen(store) { left = true } }
        shot("room-1-start")
        rule.onNodeWithText("Find my meters").performClick()
        rule.onNodeWithText("Listening…").assertExists()
        heard.complete(ScanOutcome.Heard(listOf(plain, meterPro)))
        rule.waitForIdle()
        shot("room-2-nearby")
        rule.onAllNodesWithText("Use for my room")[0].performScrollTo().performClick()       // strongest first: the Meter Pro
        rule.waitForIdle()
        assertEquals("AA:BB:CC", store.hp().getJSONObject("meter").getString("addr"))
        assertEquals("Meter Pro", store.hp().getJSONObject("meter").getString("name"))
        val saved = JSONObject(rule.activity.getSharedPreferences("room", Context.MODE_PRIVATE).getString("pf-room", null)!!)
        assertEquals(26.3, saved.getDouble("t"), 0.001); assertEquals(38, saved.getInt("h")); assertEquals(79, saved.getInt("batt"))
        assertEquals("26.3°, 38% humidity", store.roomNow())
        assertEquals("Room 26.3°, 38% humidity", climateLine(store))
        assertEquals(" The room is 26.3°: air it now, sleep is best at 16–19°.", store.windHint(todayKey()))
        assertEquals("", store.windHint("2020-01-01"))
        assertNull(store.roomFresh(System.currentTimeMillis() + 3 * 3600_000))    // stale after 3 hours
        rule.onNodeWithText("The room is warm: air it and drink more.").assertExists()
        // The second meter goes outside: both are kept, and "Outside" comes from your own meter
        rule.onAllNodesWithText("Use for outside")[1].performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("DD:EE:FF", RoomMeter.outAddr)
        assertEquals("AA:BB:CC", store.hp().getJSONObject("meter").getString("addr"))
        assertEquals("Outside 23.5°, 51% humidity · Room 26.3°, 38% humidity", climateLine(store))
        shot("room-3-chosen")
        RoomMeter.removeOut()
        assertEquals("Room 26.3°, 38% humidity", climateLine(store))

        heard = CompletableDeferred(ScanOutcome.Heard(listOf(plain)))             // your meter is not among them
        rule.onNodeWithText("Read now").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Didn't hear your room meter this time.", substring = true).assertExists()
        shot("room-4-not-heard")
        heard = CompletableDeferred(ScanOutcome.Failed("off"))
        rule.onNodeWithText("Read now").performScrollTo().performClick()
        rule.onNodeWithText("Bluetooth is off. Switch it on and try again.").assertExists()
        shot("room-5-off")
        rule.onNodeWithText("Stop using this meter").performScrollTo().performClick()
        assertNull(store.hp().optJSONObject("meter"))
        assertEquals("", store.roomNow())
    }

    @Test fun nothingNearbyIsSaid() {
        val store = Store(rule.activity)
        shadowOf(rule.activity.application).grantPermissions(Manifest.permission.BLUETOOTH_SCAN)
        RoomMeter.scanner = MeterScanner { _, _ -> ScanOutcome.Heard(emptyList()) }
        inner { RoomMeterScreen(store) {} }
        rule.onNodeWithText("Find my meters").performClick()
        rule.onNodeWithText("No SwitchBot meter heard. Hold the phone near the meter and try again.").assertExists()
    }

    @Test fun cameraScanFallsBackToTyping() {
        var next: ScanResultCode = ScanResultCode.Cancelled
        CameraScan.scanner = CodeScanner { _, done -> done(next) }
        val content = Content(rule.activity)
        inner { BarcodeScreen(content, {}) {} }
        rule.onNodeWithText("Scan with the camera").performClick()
        rule.onNodeWithText("No barcode scanned.", substring = true).assertExists()
        shot("barcode-1-cancelled")
        next = ScanResultCode.Unavailable
        rule.onNodeWithText("Scan with the camera").performClick()
        rule.onNodeWithText("The camera scanner isn't available right now.", substring = true).assertExists()
        shot("barcode-2-unavailable")
        next = ScanResultCode.Code("1234")        // too short to be looked up, so nothing goes to the network
        rule.onNodeWithText("Scan with the camera").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Enter the 8 or 13 digits under the barcode.").assertExists()
        rule.onNodeWithText("1234").assertExists()      // the scanned number lands in the typed field
    }

    private fun share(uri: String = "content://scale.app/report.png") =
        Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))

    @Test fun theAppIsAShareTargetForImages() {
        val found = rule.activity.packageManager.queryIntentActivities(Intent(Intent.ACTION_SEND).setType("image/jpeg").setPackage(rule.activity.packageName), 0)
        assertTrue(found.any { it.activityInfo.name.endsWith(".MainActivity") })
    }

    @Test fun aSharedReportFillsTheEditorAndSavesOnlyOnSave() {
        val store = Store(rule.activity)
        val content = Content(rule.activity)
        var reads = 0
        val lines = listOf(ScaleLine("Weight 72,4 kg", 20, 60, 300, 30), ScaleLine("Body Fat 18,5 %", 20, 100, 300, 30), ScaleLine("BMI 23,1", 20, 140, 200, 30))
        SharedReport.reader = ReportReader { _, _, done -> reads++; done(lines) }
        SharedReport.accept(rule.activity, share("file:///data/data/x"))
        assertEquals(0, reads)                                              // only what another app hands over
        val intent = share()
        SharedReport.accept(rule.activity, intent)
        SharedReport.accept(rule.activity, intent)                          // the same intent after a recreation
        assertEquals(1, reads)
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.onNodeWithText(SharedReport.NOTE).assertExists()
        rule.onNodeWithText("72.4").assertExists(); rule.onNodeWithText("18.5").assertExists(); rule.onNodeWithText("23.1").assertExists()
        assertNull(store.get(todayKey(), "weight"))                         // nothing is saved yet
        assertEquals("""[["Weight 72,4 kg",20,60,300,30],["Body Fat 18,5 %",20,100,300,30],["BMI 23,1",20,140,200,30]]""", SharedReport.rawText())
        shot("share-1-editor")
        rule.onNodeWithText("Numbers wrong or missing? Copy what the app read").performScrollTo().assertExists()
        shot("share-2-copy")
        rule.onNodeWithText("Save").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(72.4f, store.get(todayKey(), "weight")!!, 0.001f)
        assertEquals(18.5f, store.get(todayKey(), "bodyfat")!!, 0.001f)
        assertEquals(23.1f, store.get(todayKey(), "bmi")!!, 0.001f)
        assertNull(SharedReport.active)                                     // back to the tab you were on
    }

    @Test fun aReportThatCannotBeReadOnlySaysSo() {
        SharedReport.reader = ReportReader { _, _, done -> done(null) }
        SharedReport.accept(rule.activity, share())
        assertNull(SharedReport.active)
        SharedReport.take(listOf(ScaleLine("Protein 16 %", 0, 0, 100, 20)))
        assertNull(SharedReport.active)
    }
}

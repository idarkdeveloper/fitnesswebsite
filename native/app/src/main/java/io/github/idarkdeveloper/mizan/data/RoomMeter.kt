package io.github.idarkdeveloper.mizan.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/*
 * The room thermometer (SwitchBot Meter over Bluetooth), the web app's app.js "Room thermometer" section and its
 * BleBridgePlugin. A meter broadcasts its reading every few seconds; the app listens for a few seconds and never
 * connects to anything.
 *
 * Stored:
 *  - hprofile.meter = { addr, name }: the meter you picked (planner entry "hp", field "meter"), the web's key.
 *  - "pf-room" = { addr, t, h, batt, model, rssi, at }: the last reading, the web's localStorage key and shape.
 *    It stays on this phone (preferences file "room") and is never synced.
 */

/** What one device broadcast: the bytes after SwitchBot's company id, and its fd3d service data. */
class Advert(val addr: String, val mfr: ByteArray?, val svc: ByteArray?, val rssi: Int = -99)

data class RoomReading(val addr: String, val t: Double, val h: Int, val batt: Int?, val model: String, val rssi: Int, val at: Long = 0L) {
    fun json(): JSONObject = JSONObject().put("addr", addr).put("t", t).put("h", h).put("batt", batt ?: JSONObject.NULL).put("model", model).put("rssi", rssi).put("at", at)

    companion object {
        fun from(o: JSONObject): RoomReading? {
            if (!o.has("addr") || !o.has("t") || !o.has("h")) return null
            return RoomReading(o.optString("addr"), o.optDouble("t"), o.optInt("h"), if (o.isNull("batt")) null else o.optInt("batt"),
                o.optString("model", "SwitchBot meter"), o.optInt("rssi", -99), o.optLong("at"))
        }
    }
}

private val METER_MODELS = mapOf('T' to "Meter", 'i' to "Meter Plus", 'w' to "Outdoor Meter", '4' to "Meter Pro", '5' to "Meter Pro CO2", 'v' to "Hub 2")

/**
 * The web app's meterParse. SwitchBot's published format: service data byte 0 = model letter, byte 2 = battery %;
 * the reading is 3 bytes, at 8..10 of the manufacturer data (Meter Pro, Outdoor Meter) or 3..5 of the service data
 * (Meter, Meter Plus): tenths of a degree, then sign bit + whole degrees, then humidity %.
 */
fun meterParse(dev: Advert): RoomReading? {
    val mfr = dev.mfr ?: ByteArray(0); val svc = dev.svc ?: ByteArray(0)
    val model = if (svc.isNotEmpty()) (svc[0].toInt() and 0x7f).toChar() else null
    val td = when { mfr.size >= 11 -> mfr.copyOfRange(8, 11); svc.size >= 6 -> svc.copyOfRange(3, 6); else -> return null }
    val whole = td[1].toInt()
    val t = (if (whole and 0x80 != 0) 1 else -1) * ((whole and 0x7f) + (td[0].toInt() and 0x0f) / 10.0)
    val h = td[2].toInt() and 0x7f
    if (t < -40 || t > 70 || h < 1 || h > 100 || (model != null && model !in METER_MODELS)) return null
    return RoomReading(dev.addr, (t * 10).roundToInt() / 10.0, h, if (svc.size >= 3) svc[2].toInt() and 0x7f else null, METER_MODELS[model] ?: "SwitchBot meter", dev.rssi)
}

/** "21.5", and "21" for a whole number, as JavaScript prints it. */
fun degrees(t: Double): String = if (t == Math.floor(t)) t.toInt().toString() else t.toString()

/** What the room reading means for you, if anything (the web app's roomAdvice). */
fun roomAdvice(r: RoomReading): List<String> = buildList {
    if (r.h < 35) add("The air is dry: drink water through the day and moisturise after washing.")
    else if (r.h > 65) add("The air is humid: open the windows wide for ten minutes to keep mould away.")
    if (r.t > 26) add("The room is warm: air it and drink more.")
    else if (r.t < 17) add("The room is cold: put on a layer before you sit still.")
}

/** "read at 14:05" */
fun readAt(at: Long, zone: ZoneId = ZoneId.systemDefault()): String = DateTimeFormatter.ofPattern("HH:mm", Locale.UK).format(Instant.ofEpochMilli(at).atZone(zone))

sealed class ScanOutcome {
    data class Heard(val adverts: List<Advert>) : ScanOutcome()
    /** "denied", "off" or "failed", as the web shell's plugin rejects. */
    data class Failed(val why: String) : ScanOutcome()
}

/** Listening for SwitchBot broadcasts; tests give a fake. */
fun interface MeterScanner { suspend fun scan(context: Context, ms: Long): ScanOutcome }

/** The permission a scan needs: "Nearby devices" on Android 12+, before that the location permission. */
val scanPermission: String get() = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_SCAN else Manifest.permission.ACCESS_FINE_LOCATION

object BluetoothMeterScanner : MeterScanner {
    private const val SWITCHBOT = 0x0969   // SwitchBot's Bluetooth company id
    private val SERVICE = ParcelUuid.fromString("0000fd3d-0000-1000-8000-00805f9b34fb")

    @SuppressLint("MissingPermission")     // checked first; a SecurityException is reported as "denied"
    override suspend fun scan(context: Context, ms: Long): ScanOutcome {
        if (context.checkSelfPermission(scanPermission) != PackageManager.PERMISSION_GRANTED) return ScanOutcome.Failed("denied")
        return try {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
            if (adapter == null || !adapter.isEnabled) return ScanOutcome.Failed("off")
            val scanner = adapter.bluetoothLeScanner ?: return ScanOutcome.Failed("off")
            val found = LinkedHashMap<String, Advert>()
            var failed = false
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val record = result.scanRecord ?: return
                    val mfr = record.getManufacturerSpecificData(SWITCHBOT)
                    val svc = record.getServiceData(SERVICE)
                    if (mfr == null && svc == null) return
                    val addr = result.device.address
                    synchronized(found) {
                        val before = found[addr]
                        // The two halves of a broadcast can arrive separately: keep the latest of each.
                        found[addr] = Advert(addr, mfr ?: before?.mfr, svc ?: before?.svc, result.rssi)
                    }
                }

                override fun onScanFailed(errorCode: Int) { failed = true }
            }
            scanner.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback)
            try { delay(ms.coerceIn(2000, 15000)) } finally { runCatching { scanner.stopScan(callback) } }   // Bluetooth may be off by now
            val list = synchronized(found) { found.values.toList() }
            if (failed && list.isEmpty()) ScanOutcome.Failed("failed") else ScanOutcome.Heard(list)
        } catch (e: SecurityException) {
            ScanOutcome.Failed("denied")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            ScanOutcome.Failed("failed")
        }
    }
}

/** The last reading and the scan in progress, one for the whole app (the screens redraw when they change). */
object RoomMeter {
    var scanner: MeterScanner = BluetoothMeterScanner
    var last by mutableStateOf<RoomReading?>(null); private set
    /** A second meter kept outside (this phone only; the web app knows one meter). */
    var lastOut by mutableStateOf<RoomReading?>(null); private set
    var outAddr by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    /** The meters heard by the last search, strongest first; null while there is nothing to pick from. */
    var found by mutableStateOf<List<RoomReading>?>(null)
    var message by mutableStateOf("")
    private var prefs: SharedPreferences? = null
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun load(context: Context) {
        val p = context.applicationContext.getSharedPreferences("room", Context.MODE_PRIVATE).also { prefs = it }
        last = runCatching { p.getString("pf-room", null)?.let { RoomReading.from(JSONObject(it)) } }.getOrNull()
        lastOut = runCatching { p.getString("pf-out", null)?.let { RoomReading.from(JSONObject(it)) } }.getOrNull()
        outAddr = p.getString("out-meter", null)?.takeIf { it.isNotEmpty() }
    }

    private fun keep(r: RoomReading?) {
        last = r
        prefs?.edit()?.apply { if (r == null) remove("pf-room") else putString("pf-room", r.json().toString()) }?.apply()
    }

    private fun keepOut(r: RoomReading?) {
        lastOut = r
        prefs?.edit()?.apply { if (r == null) remove("pf-out") else putString("pf-out", r.json().toString()) }?.apply()
    }

    /** Listen for the meters nearby. Returns the readings (strongest signal first), or null on failure. */
    private suspend fun listen(context: Context, ms: Long): List<RoomReading>? {
        if (busy) return null
        busy = true; message = ""
        try {
            return when (val r = scanner.scan(context.applicationContext, ms)) {
                is ScanOutcome.Heard -> r.adverts.mapNotNull { meterParse(it) }.sortedByDescending { it.rssi }
                is ScanOutcome.Failed -> { message = failure(r.why); null }
            }
        } finally { busy = false }
    }

    fun failure(why: String): String = when (why) {
        "denied" -> "Mizan needs the \"Nearby devices\" permission to hear the meter. Allow it in Android Settings → Apps → Mizan → Permissions."
        "off" -> "Bluetooth is off. Switch it on and try again."
        else -> "Couldn't listen for the meter. Try again."
    }

    /** "Find my meters" (shows the list to pick from) and "Read now". The work goes on if you leave the screen. */
    fun scan(context: Context, store: Store, list: Boolean = false) {
        work.launch {
            val meter = store.meterAddr(); val out = outAddr
            val heard = listen(context, 8000) ?: return@launch
            val now = System.currentTimeMillis()
            val hit = heard.firstOrNull { it.addr == meter }
            val hitOut = heard.firstOrNull { it.addr == out }
            if (hit != null) keep(hit.copy(at = now))
            if (hitOut != null) keepOut(hitOut.copy(at = now))
            val missed = (meter != null && hit == null) || (out != null && hitOut == null)
            found = if (list || (meter == null && out == null) || missed) heard else null
            if (missed) message = "Didn't hear " + (if (meter != null && hit == null && out != null && hitOut == null) "your meters" else if (meter != null && hit == null) "your room meter" else "your outdoor meter") +
                " this time. Hold the phone nearer and try again, or pick it again below."
        }
    }

    /** Refresh the readings of your meters, quietly: at most every 10 minutes, when the app is open. Never asks for a permission. */
    fun refresh(context: Context, store: Store) {
        load(context)
        val addr = store.meterAddr(); val out = outAddr
        if (addr == null && out == null) return
        val now = System.currentTimeMillis()
        fun recent(r: RoomReading?, a: String?) = a == null || (r != null && r.addr == a && now - r.at < 10 * 60_000)
        if (recent(last, addr) && recent(lastOut, out)) return
        if (context.checkSelfPermission(scanPermission) != PackageManager.PERMISSION_GRANTED) return
        work.launch {
            val heard = listen(context, 6000)
            message = ""
            heard?.firstOrNull { it.addr == addr }?.let { keep(it.copy(at = System.currentTimeMillis())) }
            heard?.firstOrNull { it.addr == out }?.let { keepOut(it.copy(at = System.currentTimeMillis())) }
        }
    }

    /** Use this meter as the outdoor one (and not as the room one). */
    fun pickOut(store: Store, r: RoomReading) {
        if (store.meterAddr() == r.addr) { store.hpSet("meter" to null); keep(null) }
        outAddr = r.addr
        prefs?.edit()?.putString("out-meter", r.addr)?.apply()
        keepOut(r.copy(at = System.currentTimeMillis()))
        message = ""
    }

    fun removeOut() {
        outAddr = null
        prefs?.edit()?.remove("out-meter")?.apply()
        keepOut(null)
    }

    fun pick(store: Store, r: RoomReading) {
        if (outAddr == r.addr) removeOut()
        store.hpSet("meter" to JSONObject().put("addr", r.addr).put("name", r.model))
        keep(r.copy(at = System.currentTimeMillis()))
        message = ""
    }

    fun remove(store: Store) {
        store.hpSet("meter" to null)
        keep(null)
        found = null; message = ""
    }

    /** Leaving the screen forgets the list and the message. */
    fun closed() { found = null; message = "" }
}

fun Store.meterAddr(): String? = hp().optJSONObject("meter")?.optString("addr")?.takeIf { it.isNotEmpty() }

/** The last reading of your meter, while it is under 3 hours old. */
fun Store.roomFresh(now: Long = System.currentTimeMillis()): RoomReading? =
    RoomMeter.last?.takeIf { it.addr == meterAddr() && now - it.at < 3 * 3600_000 }

/** The outdoor meter's last reading, while it is under 3 hours old. */
fun outFresh(now: Long = System.currentTimeMillis()): RoomReading? = RoomMeter.lastOut?.takeIf { it.addr == RoomMeter.outAddr && now - it.at < 3 * 3600_000 }

/** "1.6°, 99% humidity" from your outdoor meter, or empty. */
fun outNow(now: Long = System.currentTimeMillis()): String = outFresh(now)?.let { "${degrees(it.t)}°, ${it.h}% humidity" } ?: ""

/** "21.5°, 48% humidity", or empty. */
fun Store.roomNow(now: Long = System.currentTimeMillis()): String = roomFresh(now)?.let { "${degrees(it.t)}°, ${it.h}% humidity" } ?: ""

/** The extra sentence on today's "Wind down" when the room is warm. */
fun Store.windHint(day: String, now: Long = System.currentTimeMillis()): String {
    val r = if (day == todayKey()) roomFresh(now) else null
    return if (r != null && r.t > 21) " The room is ${degrees(r.t)}°: air it now, sleep is best at 16–19°." else ""
}

package io.github.idarkdeveloper.mizan.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.prayerCfg
import io.github.idarkdeveloper.mizan.data.rtClock
import io.github.idarkdeveloper.mizan.data.setPrayer
import io.github.idarkdeveloper.mizan.data.str
import java.time.LocalDate
import java.util.Locale

private val ASR_CHOICES = listOf("hanafi" to "Hanafi (later)", "standard" to "Shafi'i, Maliki, Hanbali")

/** The web app's "Prayer times" sheet, as a screen: today's times, the place and how to calculate them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrayerView(store: Store, content: Content, back: () -> Unit) {
    val context = LocalContext.current
    val data = content.prayer
    val cfg = store.prayerCfg()
    var city by rememberSaveable { mutableStateOf(cfg?.str("place").orEmpty()) }
    var method by rememberSaveable { mutableStateOf(cfg?.str("method")?.ifEmpty { null } ?: "mwl") }
    var asr by rememberSaveable { mutableStateOf(cfg?.str("asr")?.ifEmpty { null } ?: "hanafi") }
    var note by remember { mutableStateOf("") }

    fun use(location: Location?) {
        if (location == null) { note = "Location is not available here. Pick a city instead."; return }
        store.setPrayer("lat" to Math.round(location.latitude * 1000) / 1000.0, "lon" to Math.round(location.longitude * 1000) / 1000.0,
            "place" to "My location", "method" to method, "asr" to asr)
        city = "My location"
        note = "Location saved."
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate(context, ::use) else note = "Location was blocked. Pick a city instead, or allow location for Mizan in your phone settings."
    }

    ScreenHeader("Prayer times", "Worked out on your phone from your location and the date. Shown in your Routine, around your shifts.", back)
    if (note.isNotEmpty()) Text(note, color = Garden.Text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    val today = cfg?.let { data.times(LocalDate.now(), it) }
    if (cfg != null && today != null) Panel {
        (listOf("fajr" to "Fajr", "sunrise" to "Sunrise") + data.names.filter { it.first != "fajr" }).forEach { (k, name) ->
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 4.dp)) {
                Text(name, color = if (k == "sunrise") Garden.Muted else Garden.Text, modifier = Modifier.weight(1f))
                Text(rtClock(today.getValue(k)), color = Garden.Text, fontFamily = Garden.Display, fontSize = 17.sp)
            }
        }
        Text(cfg.str("place").ifEmpty { "%.2f, %.2f".format(Locale.UK, cfg.optDouble("lat"), cfg.optDouble("lon")) }, color = Garden.Muted, fontSize = 14.sp)
    }
    OutlinedButton(onClick = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate(context, ::use)
        else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Use my location") }

    GroupLabel("Or pick a city")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        data.cities.forEach { c ->
            FilterChip(selected = city == c.name, onClick = { city = c.name }, label = { Text(c.name) }, modifier = Modifier.heightIn(min = 48.dp))
        }
    }
    GroupLabel("Calculation")
    Choices(data.methods.map { it.id to it.name }, method) { method = it }
    GroupLabel("Asr")
    Choices(ASR_CHOICES, asr) { asr = it }
    Text("Check against your local mosque's timetable and pick the calculation that matches it.", color = Garden.Muted, fontSize = 14.sp)
    BigButton("Save") { if (savePrayer(store, content, city, method, asr)) { Toasts.show("Prayer times added to your routine"); back() } else note = "Pick a city or use your location first." }
    if (cfg != null) OutlinedButton(onClick = { store.setPrayer("on" to !cfg.optBoolean("on")); back() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(if (cfg.optBoolean("on")) "Hide prayer times" else "Show prayer times")
    }
}

/** Save the picked city, method and Asr rule; false when there is no place yet. */
internal fun savePrayer(store: Store, content: Content, city: String, method: String, asr: String): Boolean {
    val hit = content.prayer.cities.firstOrNull { it.name == city }
    if (hit == null && store.prayerCfg()?.has("lat") != true) return false
    val place = hit?.let { arrayOf<Pair<String, Any?>>("place" to it.name, "lat" to it.lat, "lon" to it.lon) } ?: emptyArray()
    store.setPrayer("method" to method, "asr" to asr, "on" to true, *place)
    return true
}

@Composable
internal fun Choices(options: List<Pair<String, String>>, picked: String, onPick: (String) -> Unit) {
    RowGroup(options.map { (id, name) ->
        {
            Row(Modifier.fillMaxWidth().clickable(role = androidx.compose.ui.semantics.Role.RadioButton) { onPick(id) }.semantics(mergeDescendants = true) { selected = id == picked }
                .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tick(id == picked)
                Text(name, color = Garden.Text)
            }
        }
    })
}

/** One rough position fix (the web app asks for low accuracy too); null when the phone cannot say. Needs the permission. */
@SuppressLint("MissingPermission")
private fun locate(context: Context, done: (Location?) -> Unit) {
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    runCatching {
        val provider = listOf("fused", LocationManager.NETWORK_PROVIDER).firstOrNull { it in manager.getProviders(true) }
        if (provider == null) done(manager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER))
        else LocationManagerCompat.getCurrentLocation(manager, provider, null as android.os.CancellationSignal?, ContextCompat.getMainExecutor(context)) { fix ->
            done(fix ?: manager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER))
        }
    }.onFailure { done(null) }
}

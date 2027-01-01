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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Place
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.prayerCfg
import io.github.idarkdeveloper.mizan.data.rtClock
import io.github.idarkdeveloper.mizan.data.search
import io.github.idarkdeveloper.mizan.data.setPrayer
import io.github.idarkdeveloper.mizan.data.str
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MY_LOCATION = "My location"
private val ASR_CHOICES = listOf("hanafi" to "Hanafi (later)", "standard" to "Shafi'i, Maliki, Hanbali")

/** The web app's "Prayer times" sheet, as a screen: today's times, the place and how to calculate them. */
@Composable
internal fun PrayerView(store: Store, content: Content, back: () -> Unit) {
    val context = LocalContext.current
    val data = content.prayer
    val cfg = store.prayerCfg()
    val saved = cfg?.str("place").orEmpty()
    var typed by rememberSaveable { mutableStateOf(if (saved == MY_LOCATION) "" else saved) }
    var picked by remember { mutableStateOf<Place?>(null) }
    var say by remember { mutableStateOf("") }               // what to do about the typed place
    val places by produceState<List<Place>?>(null) { value = withContext(Dispatchers.Default) { content.places } }
    val searching = picked == null && typed.trim() != saved
    val hits = remember(typed, searching, places) { if (searching) places?.search(typed).orEmpty() else emptyList() }
    val focus = LocalFocusManager.current
    val field = remember { FocusRequester() }               // back to the field (and into view) when Save needs a place
    var method by rememberSaveable { mutableStateOf(cfg?.str("method")?.ifEmpty { null } ?: "mwl") }
    var asr by rememberSaveable { mutableStateOf(cfg?.str("asr")?.ifEmpty { null } ?: "hanafi") }
    var note by remember { mutableStateOf("") }

    fun choose(p: Place) { picked = p; typed = p.name; say = ""; focus.clearFocus() }
    fun keep() {
        // Typed but not tapped: fine when only one place can be meant.
        val place = picked ?: (hits.filter { it.sure }.singleOrNull() ?: hits.singleOrNull())?.place
        when {
            place == null && searching && typed.isNotBlank() -> { say = if (places == null) "Still loading the list of places. Try again in a moment." else if (hits.isEmpty()) "" else "Tap your place in the list."; field.requestFocus() }
            savePrayer(store, place, method, asr) -> { Toasts.show("Prayer times added to your routine"); back() }
            else -> { say = "Type your postcode or city, or use your location."; field.requestFocus() }
        }
    }
    fun use(location: Location?) {
        if (location == null) { note = "Location is not available here. Type a postcode or city instead."; return }
        store.setPrayer("lat" to Math.round(location.latitude * 1000) / 1000.0, "lon" to Math.round(location.longitude * 1000) / 1000.0,
            "place" to MY_LOCATION, "method" to method, "asr" to asr)
        typed = ""; picked = null; say = ""
        note = "Location saved."
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) locate(context, ::use) else note = "Location was blocked. Type a postcode or city instead, or allow location for Mizan in your phone settings."
    }

    ScreenHeader("Prayer times", "Worked out on your phone from your location and the date. Shown in your Routine, around your shifts.", back)
    if (note.isNotEmpty()) Text(note, color = Garden.Text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    val today = cfg?.let { data.times(LocalDate.now(), it) }
    if (cfg != null && today != null) Panel {
        (listOf("fajr" to "Fajr", "sunrise" to "Sunrise") + data.names.filter { it.first != "fajr" }).forEach { (k, name) ->
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 4.dp)) {
                Text(name, color = if (k == "sunrise") Garden.Muted else Garden.Text, modifier = Modifier.weight(1f))
                Text(rtClock(today.getValue(k)), color = Garden.Text, fontFamily = Garden.Display, fontSize = TextSize.Row)
            }
        }
        Text(cfg.str("place").ifEmpty { "%.2f, %.2f".format(Locale.UK, cfg.optDouble("lat"), cfg.optDouble("lon")) }, color = Garden.Muted, fontSize = TextSize.Label)
    }
    OutlinedButton(onClick = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) locate(context, ::use)
        else permission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Use my location") }

    OutlinedTextField(typed, { typed = it.take(60); picked = null; say = "" }, Modifier.fillMaxWidth().focusRequester(field), label = { Text("Or type a postcode or city") }, singleLine = true,
        leadingIcon = { Icon(Sym.Search, contentDescription = null) },
        trailingIcon = { if (typed.isNotEmpty()) IconButton(onClick = { typed = ""; picked = null; say = "" }) { Icon(Sym.Close, contentDescription = "Clear") } },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { hits.singleOrNull()?.let { choose(it.place) } ?: focus.clearFocus() }))
    val line = say.ifEmpty {
        picked?.let { "${it.name}, ${it.region}. Tap Save to use it." }
            ?: if (searching && places != null && hits.isEmpty() && typed.trim().length > 1) "No place found. Check the spelling, try the postcode, or use your location." else ""
    }
    if (line.isNotEmpty()) Text(line, color = Garden.Text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (hits.isNotEmpty()) RowGroup(hits.map { h -> { ListRow(h.place.name, h.note, onClick = { choose(h.place) }) } })
    GroupLabel("Calculation")
    Choices(data.methods.map { it.id to it.name }, method) { method = it }
    GroupLabel("Asr")
    Choices(ASR_CHOICES, asr) { asr = it }
    Text("Check against your local mosque's timetable and pick the calculation that matches it.", color = Garden.Muted, fontSize = TextSize.Label)
    BigButton("Save") { keep() }
    if (cfg != null) OutlinedButton(onClick = { store.setPrayer("on" to !cfg.optBoolean("on")); back() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(if (cfg.optBoolean("on")) "Hide prayer times" else "Show prayer times")
    }
}

/** Save the place (null keeps the one from before), method and Asr rule; false when there is no place yet. */
internal fun savePrayer(store: Store, place: Place?, method: String, asr: String): Boolean {
    if (place == null && store.prayerCfg()?.has("lat") != true) return false
    val where = place?.let { arrayOf<Pair<String, Any?>>("place" to it.name, "lat" to it.lat, "lon" to it.lon) } ?: emptyArray()
    store.setPrayer("method" to method, "asr" to asr, "on" to true, *where)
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

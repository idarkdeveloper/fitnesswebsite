package io.github.idarkdeveloper.mizan.ui

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import io.github.idarkdeveloper.mizan.data.RoomMeter
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.degrees
import io.github.idarkdeveloper.mizan.data.meterAddr
import io.github.idarkdeveloper.mizan.data.outFresh
import io.github.idarkdeveloper.mizan.data.outNow
import io.github.idarkdeveloper.mizan.data.readAt
import io.github.idarkdeveloper.mizan.data.roomAdvice
import io.github.idarkdeveloper.mizan.data.roomFresh
import io.github.idarkdeveloper.mizan.data.roomNow
import io.github.idarkdeveloper.mizan.data.scanPermission
import io.github.idarkdeveloper.mizan.data.weatherNow

/** Today's header: the weather outside and the room reading, when known (the web app's climateLine). */
internal fun climateLine(store: Store): String = listOfNotNull(
    (outNow().takeIf { it.isNotEmpty() } ?: store.weatherNow().takeIf { it.isNotEmpty() })?.let { "Outside $it" },   // your own meter first
    store.roomNow().takeIf { it.isNotEmpty() }?.let { "Room $it" },
).joinToString(" · ")

/** The Profile row that opens the screen. */
@Composable
internal fun RoomMeterRow(store: Store, open: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { RoomMeter.load(context) }
    val has = store.meterAddr() != null || RoomMeter.outAddr != null
    val line = listOfNotNull(store.roomNow().takeIf { it.isNotEmpty() }?.let { "Room $it" }, outNow().takeIf { it.isNotEmpty() }?.let { "Outside $it" }).joinToString(" · ")
    ListRow("Room & outdoor thermometers", if (has) line.ifEmpty { "No recent reading" } else "SwitchBot meters over Bluetooth", open) { Chevron() }
}

/** "Room thermometer": Find my meter, Read now, pick from the meters nearby, Stop using this meter. */
@Composable
internal fun RoomMeterScreen(store: Store, back: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { RoomMeter.load(context) }
    DisposableEffect(Unit) { onDispose { RoomMeter.closed() } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) RoomMeter.scan(context, store, true) else RoomMeter.message = RoomMeter.failure("denied")
    }
    val meter = store.meterAddr()
    val out = RoomMeter.outAddr
    val r = store.roomFresh()
    val o = outFresh()

    ScreenHeader("Thermometers", "", back)
    Text("Shows the temperature and humidity from your SwitchBot meters: one in your room and, if you have one, one outside. The app listens to what the meters broadcast over Bluetooth while your phone is near them. No hub, account or internet needed.", color = Garden.Muted, fontSize = TextSize.Label)

    if (meter != null) Panel(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text("Room", color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = TextSize.Small)
        Text(if (r != null) "${degrees(r.t)}° · ${r.h}% humidity" else "No recent reading", color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Title)
        Text(if (r != null) r.model + (r.batt?.let { " · battery $it%" } ?: "") + " · read at ${readAt(r.at)}" else "Bring the phone near the meter and tap Read now.", color = Garden.Muted, fontSize = TextSize.Label)
        r?.let { roomAdvice(it).forEach { line -> Text(line, color = Garden.Text, fontSize = TextSize.Label, modifier = Modifier.padding(top = 8.dp)) } }
        TextButton(onClick = { RoomMeter.remove(store); Toasts.show("Room meter removed") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop using this meter", color = Garden.Apricot) }
    }
    if (out != null) Panel(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text("Outside", color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = TextSize.Small)
        Text(if (o != null) "${degrees(o.t)}° · ${o.h}% humidity" else "No recent reading", color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Title)
        Text(if (o != null) o.model + (o.batt?.let { " · battery $it%" } ?: "") + " · read at ${readAt(o.at)}" else "Bring the phone within reach of the meter and tap Read now.", color = Garden.Muted, fontSize = TextSize.Label)
        TextButton(onClick = { RoomMeter.removeOut(); Toasts.show("Outdoor meter removed") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop using this meter", color = Garden.Apricot) }
    }

    if (RoomMeter.message.isNotEmpty()) Text(RoomMeter.message, color = Garden.Apricot, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })

    RoomMeter.found?.let { found ->
        if (found.isEmpty()) Text("No SwitchBot meter heard. Hold the phone near the meter and try again.", color = Garden.Muted)
        else {
            GroupLabel("Meters nearby")
            Text("Match each one to its display, then say where it is.", color = Garden.Muted, fontSize = TextSize.Label)
            RowGroup(found.map { d ->
                {
                    androidx.compose.foundation.layout.Column {
                        ListRow("${degrees(d.t)}° · ${d.h}%", d.model + (d.batt?.let { " · battery $it%" } ?: "") + when (d.addr) { meter -> " · your room meter"; out -> " · your outdoor meter"; else -> "" })
                        androidx.compose.foundation.layout.Row(Modifier.padding(start = 12.dp, bottom = 6.dp)) {
                            TextButton(enabled = d.addr != meter, onClick = { RoomMeter.pick(store, d); Toasts.show("Room: ${degrees(d.t)}°, ${d.h}%") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Use for my room") }
                            TextButton(enabled = d.addr != out, onClick = { RoomMeter.pickOut(store, d); Toasts.show("Outside: ${degrees(d.t)}°, ${d.h}%") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Use for outside") }
                        }
                    }
                }
            })
        }
    }

    val any = meter != null || out != null
    fun listen(list: Boolean) { if (context.checkSelfPermission(scanPermission) == PackageManager.PERMISSION_GRANTED) RoomMeter.scan(context, store, list) else ask.launch(scanPermission) }
    Button(enabled = !RoomMeter.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), onClick = { listen(!any) }) {
        Text(if (RoomMeter.busy) "Listening…" else if (any) "Read now" else "Find my meters", fontWeight = FontWeight.Bold, fontSize = TextSize.Row)
    }
    if (any) TextButton(enabled = !RoomMeter.busy, onClick = { listen(true) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (meter != null && out != null) "Choose different meters" else "Add another meter", color = Garden.Apricot) }
}

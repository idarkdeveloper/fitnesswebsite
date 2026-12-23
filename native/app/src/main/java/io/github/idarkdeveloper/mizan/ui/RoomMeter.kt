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
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import io.github.idarkdeveloper.mizan.data.RoomMeter
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.degrees
import io.github.idarkdeveloper.mizan.data.meterAddr
import io.github.idarkdeveloper.mizan.data.readAt
import io.github.idarkdeveloper.mizan.data.roomAdvice
import io.github.idarkdeveloper.mizan.data.roomFresh
import io.github.idarkdeveloper.mizan.data.roomNow
import io.github.idarkdeveloper.mizan.data.scanPermission
import io.github.idarkdeveloper.mizan.data.weatherNow

/** Today's header: the weather outside and the room reading, when known (the web app's climateLine). */
internal fun climateLine(store: Store): String = listOfNotNull(
    store.weatherNow().takeIf { it.isNotEmpty() }?.let { "Outside $it" },
    store.roomNow().takeIf { it.isNotEmpty() }?.let { "Room $it" },
).joinToString(" · ")

/** The Profile row that opens the screen. */
@Composable
internal fun RoomMeterRow(store: Store, open: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { RoomMeter.load(context) }
    ListRow("Room thermometer", if (store.meterAddr() != null) store.roomNow().ifEmpty { "No recent reading" } else "SwitchBot meter over Bluetooth", open) { Chevron() }
}

/** "Room thermometer": Find my meter, Read now, pick from the meters nearby, Stop using this meter. */
@Composable
internal fun RoomMeterScreen(store: Store, back: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { RoomMeter.load(context) }
    DisposableEffect(Unit) { onDispose { RoomMeter.closed() } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) RoomMeter.scan(context, store) else RoomMeter.message = RoomMeter.failure("denied")
    }
    val meter = store.meterAddr()
    val r = store.roomFresh()

    ScreenHeader("Room thermometer", "", back)
    Text("Shows your room's temperature and humidity from a SwitchBot meter. The app listens to what the meter broadcasts over Bluetooth while your phone is near it. No hub, account or internet needed.", color = Garden.Muted, fontSize = 14.sp)

    if (meter != null) Panel(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text(if (r != null) "${degrees(r.t)}° · ${r.h}% humidity" else "No recent reading", color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        Text(if (r != null) r.model + (r.batt?.let { " · battery $it%" } ?: "") + " · read at ${readAt(r.at)}" else "Bring the phone near the meter and tap Read now.", color = Garden.Muted, fontSize = 14.sp)
        r?.let { roomAdvice(it).forEach { line -> Text(line, color = Garden.Text, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) } }
    }

    if (RoomMeter.message.isNotEmpty()) Text(RoomMeter.message, color = Garden.Apricot, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })

    RoomMeter.found?.let { found ->
        if (found.isEmpty()) Text("No SwitchBot meter heard. Hold the phone near the meter and try again.", color = Garden.Muted)
        else {
            GroupLabel("Meters nearby")
            RowGroup(found.map { d ->
                {
                    val on = d.addr == meter
                    val pick = {
                        RoomMeter.pick(store, d)
                        Toasts.show("Room thermometer: ${degrees(d.t)}°, ${d.h}%")
                    }
                    androidx.compose.foundation.layout.Box(Modifier.selectable(selected = on, role = Role.RadioButton, onClick = pick)) {
                        ListRow("${degrees(d.t)}° · ${d.h}%", d.model + (d.batt?.let { " · battery $it%" } ?: "") + " · pick the one that matches the meter's display",
                            leading = { RadioButton(selected = on, onClick = null) })
                    }
                }
            })
        }
    }

    Button(
        enabled = !RoomMeter.busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        onClick = {
            if (context.checkSelfPermission(scanPermission) == PackageManager.PERMISSION_GRANTED) RoomMeter.scan(context, store) else ask.launch(scanPermission)
        },
    ) { Text(if (RoomMeter.busy) "Listening…" else if (meter != null) "Read now" else "Find my meter", fontWeight = FontWeight.Bold, fontSize = 17.sp) }

    if (meter != null) TextButton(onClick = { RoomMeter.remove(store); Toasts.show("Room thermometer removed"); back() }, modifier = Modifier.heightIn(min = 48.dp)) {
        Text("Stop using this meter", color = Garden.Apricot)
    }
}

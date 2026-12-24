package io.github.idarkdeveloper.mizan.ui

import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.LockActivity
import io.github.idarkdeveloper.mizan.data.AppLock

/** What LockActivity shows behind Android's fingerprint panel. */
@Composable
internal fun LockView(message: String, confirm: Boolean, onUnlock: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Garden.BgTop, Garden.Bg))).safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Outlined.Lock, contentDescription = null, tint = Garden.Apricot, modifier = Modifier.size(44.dp))
        Text(if (confirm) "Confirm it is you" else "Mizan is locked", style = MaterialTheme.typography.headlineMedium, color = Garden.Text, modifier = Modifier.padding(top = 16.dp))
        Text("Use your fingerprint, face or phone PIN.", color = Garden.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        if (message.isNotEmpty()) Text(message, color = Garden.Text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })
        Button(onClick = onUnlock, modifier = Modifier.padding(top = 24.dp).fillMaxWidth().heightIn(min = 52.dp)) {
            Text(if (confirm) "Confirm" else "Unlock", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        }
    }
}

/** The Profile row's second line. */
internal fun lockLine(): String = if (AppLock.on) "On · asks ${AppLock.CHOICES.first { it.first == AppLock.after }.second.lowercase()}" else "Off"

/** Profile, App lock. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LockPage(back: () -> Unit) {
    val context = LocalContext.current
    AppLock.load(context)
    val secure = AppLock.secure(context)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) { AppLock.change(context, !AppLock.on); Toasts.show(if (AppLock.on) "App lock is on" else "App lock is off") }
    }
    ScreenHeader("App lock", "", back)
    Panel {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(value = AppLock.on, enabled = secure, role = Role.Switch) { ask.launch(LockActivity.intent(context, confirm = true)) },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Lock Mizan", color = Garden.Text, fontWeight = FontWeight.Bold)
                Text("Opens with your fingerprint, face or phone PIN.", color = Garden.Muted, fontSize = 14.sp)
            }
            Switch(checked = AppLock.on, onCheckedChange = null, enabled = secure)
        }
        if (!secure) {
            Text("Your phone has no screen lock yet. Set a PIN or fingerprint in its settings first.", color = Garden.Text, modifier = Modifier.padding(top = 10.dp))
            OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } }, modifier = Modifier.padding(top = 10.dp).heightIn(min = 48.dp)) { Text("Open phone settings") }
        }
    }
    if (AppLock.on) Panel {
        Text("Ask again", color = Garden.Text, fontWeight = FontWeight.Bold)
        Text("How long you can be away from Mizan first.", color = Garden.Muted, fontSize = 14.sp)
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLock.CHOICES.forEach { (n, label) ->
                FilterChip(selected = AppLock.after == n, onClick = { AppLock.changeAfter(context, n) }, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp),
                    leadingIcon = if (AppLock.after == n) { { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(18.dp)) } } else null)
            }
        }
    }
    Text("Mizan never sees your fingerprint or PIN: Android checks it and only says yes or no. There is no separate password to forget.", color = Garden.Muted, fontSize = 14.sp)
    Text("The home screen widget and reminders still show their text without unlocking. Anyone who knows your phone's PIN can open Mizan too.${if (android.os.Build.VERSION.SDK_INT < 33) " While the lock is on, screenshots of Mizan are blocked." else ""}", color = Garden.Muted, fontSize = 14.sp)
}

package io.github.idarkdeveloper.mizan.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.idarkdeveloper.mizan.data.AppUpdate
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.ReminderSettings
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.todayKey
import java.time.LocalTime

/** The web app's reminderBanner(): the daily reminder is on, its time has passed, and today's session is not done. */
internal fun lateWorkout(now: LocalTime, s: ReminderSettings.Daily, hasSession: Boolean, trained: Boolean): Boolean =
    s.enabled && hasSession && !trained && runCatching { LocalTime.parse(s.time) }.getOrNull()?.let { !now.isBefore(it) } == true

@Composable
internal fun Banner(icon: ImageVector, text: String, action: (@Composable () -> Unit)? = null) {
    Surface(shape = RoundedCornerShape(18.dp), color = Garden.Warn.copy(alpha = 0.18f).compositeOver(Garden.Surface), border = BorderStroke(1.dp, Garden.Warn.copy(alpha = 0.55f)), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, tint = Garden.Warn)
            Text(text, color = Garden.Text, modifier = Modifier.weight(1f))
            action?.invoke()
        }
    }
}

/** What Today shows under the garden: a newer build of the app, and a workout still waiting after your reminder time. */
@Composable
internal fun TodayBanners(store: Store, content: Content, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(LocalTime.now()) }
    LifecycleResumeEffect(Unit) { now = LocalTime.now(); onPauseOrDispose { } }
    val update = AppUpdate.latest > 0 && AppUpdate.newer(context)
    val daily = store.reminders.daily
    val late = daily.enabled && todayKey().let { day -> content.training(store).let { t -> lateWorkout(now, daily, t.session(day).isNotEmpty(), t.didWorkout(day)) } }
    if (!update && !late) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (update) Banner(Icons.Outlined.Download, "A new version of the app is ready.") {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdate.APK_URL))) }
                    .onSuccess { Toasts.show("Downloading in your browser. Open the file when it finishes, then tap Install.") }
            }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Update") }
        }
        if (late) Banner(Icons.Outlined.Notifications, "It's past ${daily.time}. Today's session is still waiting for you.")
    }
}

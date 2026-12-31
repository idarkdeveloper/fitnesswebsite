package io.github.idarkdeveloper.mizan.ui

import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.DayWidget
import io.github.idarkdeveloper.mizan.data.bringBack
import io.github.idarkdeveloper.mizan.data.Cloud
import io.github.idarkdeveloper.mizan.data.Store
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import io.github.idarkdeveloper.mizan.data.Reminders
import io.github.idarkdeveloper.mizan.data.Sync
import io.github.idarkdeveloper.mizan.data.SyncCore
import io.github.idarkdeveloper.mizan.data.SyncState
import io.github.idarkdeveloper.mizan.data.noteImport
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import java.io.File
import java.time.Instant
import java.time.ZoneId
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.core.content.FileProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.font.FontWeight

/** The web app's status line (syncLine in app.js), from what the last run here reported. */
internal fun syncLine(result: String, lastSync: Long, busy: Boolean, now: Long = System.currentTimeMillis()): String = when {
    busy -> "Syncing…"
    result.startsWith("No connection") -> "Offline: changes are saved on this device"
    result.startsWith("The server answered 5") -> "Can't reach the cloud (it may be paused). Changes are saved on this device."
    result.startsWith("The server answered 401") || result.startsWith("The server answered 403") || result.contains("refresh token", true) || result.contains("JWT") -> "Sign in again to sync"
    result.isEmpty() || result == "Up to date" || result.startsWith("Uploaded") -> if (lastSync > 0) "Synced ${ago(lastSync, now)}" else "Not synced yet"
    else -> result
}

private fun ago(at: Long, now: Long): String {
    val s = maxOf(0, (now - at) / 1000)
    return when {
        s < 60 -> "just now"
        s < 3600 -> "${Math.round(s / 60.0)} min ago"
        s < 86400 -> "${Math.round(s / 3600.0)} h ago"
        else -> "on " + shortDate(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate().toString())
    }
}

/** The line under your name on Profile. */
internal fun syncSubline(store: Store): String = when {
    store.email.isEmpty() -> "Not signed in · back up & sync"
    !store.syncOn -> "Signed in · syncing is off"
    else -> syncLine(store.lastSyncResult, store.lastSync, false)
}

/** The copies kept in files/sync/: the account before each upload ("backup-") and this phone before a first sync or reset ("phone-"). Newest first. */
internal fun backupFiles(store: Store): List<File> {
    val state = SyncState(store.syncDir)
    return (state.backups("backup") + state.backups("phone")).sortedByDescending { it.lastModified() }
}

/** "Thu 24 Dec, 20:26", with the year when it is not this one. */
internal fun stamp(at: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    val t = Instant.ofEpochMilli(at).atZone(zone)
    return t.format(java.time.format.DateTimeFormatter.ofPattern(if (t.year == java.time.LocalDate.now(zone).year) "EEE d MMM, HH:mm" else "EEE d MMM yyyy, HH:mm", Locale.UK))
}

private fun backupTitle(f: File) = if (f.name.startsWith("phone-")) "This phone" else "Your account"
private fun backupDate(f: File): String = stamp(f.lastModified())

/** Every backup with its date and size; tap one to bring back what is missing here, or to share it. */
@Composable
private fun SyncBackups(store: Store, back: () -> Unit) {
    val context = LocalContext.current
    val files = backupFiles(store)
    var picked by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    val file = files.firstOrNull { it.name == picked }
    if (file != null) {
        BackHandler { picked = "" }
        ScreenHeader(backupTitle(file), backupDate(file), { picked = "" }, "Sync backups")
        Panel {
            Text("Bring back what is missing?", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
            Text("Adds entries from this copy that are not on this phone, such as journal pages, weights and workouts. Nothing you have now is removed or changed. Workouts and meals you deleted stay deleted.",
                color = Garden.Muted, modifier = Modifier.padding(vertical = 8.dp))
            BigButton("Bring back") {
                val n = runCatching { store.bringBack(file.readText()) }.getOrNull()
                note = when (n) { null -> "This copy can't be read."; 0 -> "Nothing was missing."; 1 -> "1 entry is back."; else -> "$n entries are back." }
                if (n != null) { Reminders.schedule(context, store); DayWidget.refresh(context) }
                picked = ""
            }
        }
        OutlinedButton(onClick = { shareBackup(context, file) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Save or share this copy") }
        return
    }
    ScreenHeader("Sync backups", "Copies made before syncing changed anything. Tap one to bring back what is missing, or to save it.", back)
    if (note.isNotEmpty()) Text(note, color = Garden.Text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (files.isEmpty()) EmptyNote("No backups yet. One is made before every upload.")
    else RowGroup(files.map { f ->
        { ListRow(backupTitle(f), "${backupDate(f)} · ${"%,d".format(Locale.UK, maxOf(1, (f.length() + 512) / 1024))} KB", { picked = f.name; note = "" }) { Chevron() } }
    })
}

private fun shareBackup(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val send = Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(send, "Share backup"))
}

/** Sign in to the Mizan account, bring its data into this app and, if you switch it on, sync your changes back. */
@Composable
internal fun AccountScreen(store: Store, cloud: Cloud, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    var sent by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }

    var page by rememberSaveable { mutableStateOf("") }      // "" or "backups"
    var agreed by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }  // "Delete your cloud copy?" is being asked
    var deleting by rememberSaveable { mutableStateOf(false) }  // "Delete your account?" is being asked
    var leaving by rememberSaveable { mutableStateOf(false) }   // "Sign out?" is being asked
    if (page == "backups") {
        BackHandler { page = "" }
        MealPage { SyncBackups(store) { page = "" } }
        return
    }

    fun run(block: suspend () -> Unit) { if (busy) return; busy = true; note = ""; scope.launch { try { block() } catch (e: Cloud.Failed) { note = e.message ?: "Something went wrong. Try again." } finally { busy = false } } }
    suspend fun bring() = Sync.lock.withLock {
        val epoch = store.epoch
        val remote = cloud.getDoc(Sync.freshAccess(store, cloud))
        val data = remote?.doc?.optJSONObject("data")
        if (store.epoch != epoch) return@withLock
        if (data == null) note = "Your account is empty so far. Switch on syncing below to fill it from this phone."
        else {
            val state = SyncState(store.syncDir)
            Sync(store, { error("not used") }).note()                  // keep the time of changes made before this
            val (logs, entries) = store.importCloud(data); Garden.use(store.theme)
            // From here on, only what you change is uploaded (if syncing is on).
            if (SyncCore.validateDoc(remote.doc) == null) noteImport(store, state, store.email, remote.doc, remote.version) else state.forget()
            note = "Done. Brought in $logs log entries and $entries planner entries."
        }
    }
    val context = LocalContext.current
    fun syncNow() = run {
        val result = Sync.forAccount(store, cloud).run()
        Garden.use(store.theme); Reminders.schedule(context, store)
        if (!result.ok) note = result.message
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Account", if (store.email.isEmpty()) "Sign in to back up and sync. Accounts are by invitation for now; the app works fully without one." else "Your data from the Mizan website, on this phone too.", back)
        when {
            !cloud.available -> EmptyNote("This build has no account settings, so sign-in is not available.")
            store.email.isNotEmpty() -> {
                Panel {
                    Text("Signed in as ${store.email}", color = Garden.Text)
                    Text(if (store.lastImport > 0) "Last brought in: ${stamp(store.lastImport)}" else "Nothing brought in yet.", color = Garden.Muted, modifier = Modifier.padding(top = 4.dp))
                }
                Panel {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = store.syncOn, role = Role.Switch) { store.changeSyncOn(it); note = "" },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("Sync changes back to your account", color = Garden.Text, modifier = Modifier.weight(1f))
                        Switch(checked = store.syncOn, onCheckedChange = null)
                    }
                    Text("New. Your account is backed up on this phone before every upload.", color = Garden.Muted, modifier = Modifier.padding(top = 4.dp))
                    if (store.syncOn) {
                        Text(syncLine(store.lastSyncResult, store.lastSync, busy), color = Garden.Text, modifier = Modifier.padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
                        if (store.lastSync > 0) Text("Last synced: ${stamp(store.lastSync)}", color = Garden.Muted, fontSize = TextSize.Label)
                        // what the last run did, unless the line above already says it
                        if (store.lastSyncResult.isNotEmpty() && syncLine(store.lastSyncResult, store.lastSync, false) != store.lastSyncResult) Text(store.lastSyncResult, color = Garden.Muted, fontSize = TextSize.Label)
                    }
                }
                if (store.syncOn) BigButton(if (busy) "Working…" else "Sync now") { syncNow() }
                else {
                    BigButton(if (busy) "Working…" else "Bring my data now") { run { bring() } }
                    Text("This copies your account's data into this app. Where both have the same item, the account's copy wins. Nothing is sent back, so what you enter here stays on this phone for now.", color = Garden.Muted)
                }
                if (leaving) Panel {
                    Text("Sign out?", color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text("Cloud sync stops on this phone. Your data stays here, and your other devices stay signed in.", color = Garden.Muted, modifier = Modifier.padding(vertical = 8.dp))
                    BigButton("Yes, sign out") { leaving = false; store.signedOut(); Sync.endSignInsSoon(store, cloud); note = "Signed out. Your data stays on this phone." }
                    TextButton(onClick = { leaving = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stay signed in") }
                } else OutlinedButton(onClick = { leaving = true; deleting = false; clearing = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Sign out") }
                if (clearing) Panel {
                    Text("Delete your cloud copy?", color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text("The copy in the cloud and its older copies are deleted for good, and you are signed out here. Data on this phone stays. Your sign-in stays too, so you can sync again later. Another device that still syncs would upload its data again: sign out there first.",
                        color = Garden.Muted, modifier = Modifier.padding(vertical = 8.dp))
                    BigButton("Keep the cloud copy") { clearing = false }
                    TextButton(onClick = { run {
                        Sync.lock.withLock { cloud.deleteDoc(Sync.freshAccess(store, cloud)) }
                        clearing = false; store.signedOut(); Sync.endSignInsSoon(store, cloud)
                        note = "Your cloud copy is deleted. Your data on this phone is unchanged."
                    } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (busy) "Working…" else "Delete cloud copy", color = Garden.Danger) }
                } else TextButton(onClick = { clearing = true; leaving = false; deleting = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete cloud copy", color = Garden.Danger) }
                if (deleting) Panel {
                    Text("Delete your account?", color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text("Your sign-in, the copy in the cloud and all its older copies are deleted for good. Your other devices are signed out. Data on this phone stays. New accounts are closed for now, so you cannot make a new one yourself. For a copy to keep, use Export data in Profile first.",
                        color = Garden.Muted, modifier = Modifier.padding(vertical = 8.dp))
                    BigButton("Keep my account") { deleting = false }
                    TextButton(onClick = { run {
                        Sync.lock.withLock { cloud.deleteAccount(Sync.freshAccess(store, cloud)) }
                        deleting = false; store.signedOut(); Sync.endSignInsSoon(store, cloud)
                        note = "Your account is deleted. Your data on this phone is unchanged."
                    } }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (busy) "Working…" else "Delete my account", color = Garden.Danger) }
                } else TextButton(onClick = { deleting = true; leaving = false; clearing = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete my account", color = Garden.Danger) }
            }
            else -> Panel {
                OutlinedTextField(value = email, onValueChange = { email = it.trim() }, label = { Text("Email of your Mizan account") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                if (sent) {
                    Text("The email has a button. Tap it to open Mizan. If your phone lists two apps called Mizan, or a website opens instead: press and hold the button, choose \"Copy link\", and paste it below.", color = Garden.Muted, modifier = Modifier.padding(top = 10.dp))
                    OutlinedTextField(value = link, onValueChange = { link = it.trim() }, label = { Text("Paste the link from the email") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                    OutlinedTextField(value = code, onValueChange = { code = it.filter(Char::isDigit).take(8) }, label = { Text("Or the code, if the email has one") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                }
                if (!sent) Row(Modifier.padding(top = 12.dp).fillMaxWidth().heightIn(min = 48.dp).toggleable(value = agreed, role = Role.Checkbox) { agreed = it; note = "" },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(checked = agreed, onCheckedChange = null)
                    Text("I agree that Mizan stores a copy of what I log, including health data such as weight, food, sleep and workouts, in its database in the EU (Ireland), to back it up and sync my devices. I can delete it at any time here.",
                        color = Garden.Text, fontSize = TextSize.Label, modifier = Modifier.weight(1f))
                }
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!sent) BigButton(if (busy) "Sending…" else "Email me a sign-in link") {
                        if (!email.contains('@')) note = "Enter the email address of your account."
                        else if (!agreed) note = "Tick the box first: without it nothing may be stored."
                        else run { store.consentAt = System.currentTimeMillis(); cloud.requestCode(email); store.pendingEmail = email; sent = true; note = "Check your email." }
                    } else {
                        BigButton(if (busy) "Signing in…" else "Sign in") {
                            if (link.isEmpty() && code.length < 6) note = "Paste the link from the email, or enter the code." else run {
                                val s = if (link.isNotEmpty()) cloud.verifyLink(link) else cloud.verify(email, code)
                                store.signedIn(email, s.refresh); code = ""; link = ""; sent = false; bring()
                            }
                        }
                        OutlinedButton(onClick = { sent = false; code = ""; link = ""; note = "" }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Use a different email") }
                    }
                }
            }
        }
        RowGroup(listOf({ ListRow("Sync backups", backupFiles(store).size.let { if (it == 0) "None yet" else "$it on this phone" }, { page = "backups" }) { Chevron() } }))
        if (note.isNotEmpty() && !(store.syncOn && note == store.lastSyncResult)) Text(note, color = Garden.Text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import java.text.DateFormat
import java.util.Date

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

    fun run(block: suspend () -> Unit) { if (busy) return; busy = true; note = ""; scope.launch { try { block() } catch (e: Cloud.Failed) { note = e.message ?: "Something went wrong. Try again." } finally { busy = false } } }
    suspend fun bring() = Sync.lock.withLock {
        val epoch = store.epoch
        val remote = cloud.getDoc(Sync.freshAccess(store, cloud))
        val data = remote?.doc?.optJSONObject("data")
        if (store.epoch != epoch) return@withLock
        if (data == null) note = "Your account has no saved data yet. Open the Mizan app or website and sign in there first."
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

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Account", "Bring your data from the Mizan app into this one.", back)
        when {
            !cloud.available -> EmptyNote("This build has no account settings, so sign-in is not available.")
            store.email.isNotEmpty() -> {
                Panel {
                    Text("Signed in as ${store.email}", color = Garden.Text)
                    Text(if (store.lastImport > 0) "Last brought in: ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(store.lastImport))}" else "Nothing brought in yet.", color = Garden.Muted, modifier = Modifier.padding(top = 4.dp))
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
                        val time = if (store.lastSync > 0) "Last synced: ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(store.lastSync))}" else "Not synced yet."
                        Text(time, color = Garden.Muted, modifier = Modifier.padding(top = 10.dp))
                        if (store.lastSyncResult.isNotEmpty()) Text(store.lastSyncResult, color = Garden.Text, modifier = Modifier.padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
                if (store.syncOn) BigButton(if (busy) "Working…" else "Sync now") { syncNow() }
                else {
                    BigButton(if (busy) "Working…" else "Bring my data now") { run { bring() } }
                    Text("This copies your account's data into this app. Where both have the same item, the account's copy wins. Nothing is sent back, so what you enter here stays on this phone for now.", color = Garden.Muted)
                }
                OutlinedButton(onClick = { store.signedOut(); note = "Signed out. Your data stays on this phone." }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Sign out") }
            }
            else -> Panel {
                OutlinedTextField(value = email, onValueChange = { email = it.trim() }, label = { Text("Email of your Mizan account") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                if (sent) {
                    Text("The email has a button. Tap it and choose Mizan Native if your phone asks which app. If that opens a website instead: press and hold the button, choose \"Copy link\", and paste it below.", color = Garden.Muted, modifier = Modifier.padding(top = 10.dp))
                    OutlinedTextField(value = link, onValueChange = { link = it.trim() }, label = { Text("Paste the link from the email") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                    OutlinedTextField(value = code, onValueChange = { code = it.filter(Char::isDigit).take(8) }, label = { Text("Or the code, if the email has one") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                }
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!sent) BigButton(if (busy) "Sending…" else "Email me a sign-in link") {
                        if (!email.contains('@')) note = "Enter the email address of your account." else run { cloud.requestCode(email); store.pendingEmail = email; sent = true; note = "Check your email." }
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
        if (note.isNotEmpty() && !(store.syncOn && note == store.lastSyncResult)) Text(note, color = Garden.Text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

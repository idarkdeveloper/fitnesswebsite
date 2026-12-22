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
import java.text.DateFormat
import java.util.Date

/** Sign in to the Mizan account and bring its data into this app. Nothing is uploaded. */
@Composable
internal fun AccountScreen(store: Store, cloud: Cloud, back: () -> Unit) {
    val scope = rememberCoroutineScope()
    var email by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var sent by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }

    fun run(block: suspend () -> Unit) { if (busy) return; busy = true; note = ""; scope.launch { try { block() } catch (e: Cloud.Failed) { note = e.message ?: "Something went wrong. Try again." } finally { busy = false } } }
    suspend fun bring() {
        val s = cloud.refresh(store.refreshToken); store.signedIn(store.email, s.refresh)
        val data = cloud.data(s.access)
        if (data == null) note = "Your account has no saved data yet. Open the Mizan app or website and sign in there first."
        else { val (logs, entries) = store.importCloud(data); Garden.use(store.theme); note = "Done. Brought in $logs log entries and $entries planner entries." }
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
                BigButton(if (busy) "Working…" else "Bring my data now") { run { bring() } }
                Text("This copies your account's data into this app. Where both have the same item, the account's copy wins. Nothing is sent back, so what you enter here stays on this phone for now.", color = Garden.Muted)
                OutlinedButton(onClick = { store.signedOut(); note = "Signed out. Your data stays on this phone." }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Sign out") }
            }
            else -> Panel {
                OutlinedTextField(value = email, onValueChange = { email = it.trim() }, label = { Text("Email of your Mizan account") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                if (sent) OutlinedTextField(value = code, onValueChange = { code = it.filter(Char::isDigit).take(8) }, label = { Text("Code from the email") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!sent) BigButton(if (busy) "Sending…" else "Email me a code") {
                        if (!email.contains('@')) note = "Enter the email address of your account." else run { cloud.requestCode(email); sent = true; note = "Check your email for a code and enter it here." }
                    } else {
                        BigButton(if (busy) "Signing in…" else "Sign in") {
                            if (code.length < 6) note = "Enter the code from the email." else run { val s = cloud.verify(email, code); store.signedIn(email, s.refresh); code = ""; sent = false; bring() }
                        }
                        OutlinedButton(onClick = { sent = false; code = ""; note = "" }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Use a different email") }
                    }
                }
            }
        }
        if (note.isNotEmpty()) Text(note, color = Garden.Text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
}

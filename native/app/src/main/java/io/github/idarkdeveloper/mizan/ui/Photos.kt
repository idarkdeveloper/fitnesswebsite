package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.produceState
import androidx.compose.ui.semantics.heading
import android.app.Activity
import android.app.DatePickerDialog
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.idarkdeveloper.mizan.LockActivity
import io.github.idarkdeveloper.mizan.data.AppLock
import io.github.idarkdeveloper.mizan.data.PhotoLock
import io.github.idarkdeveloper.mizan.data.Privacy
import io.github.idarkdeveloper.mizan.data.Photos
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.addDays
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.webShort
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

private val POSES = listOf("front" to "Front", "side" to "Side", "back" to "Back")
private fun label(day: String) = "${webShort(day)} ${day.take(4)}"

/** The weight on that day, or the last one of the six days before. */
private fun weightOn(store: Store, day: String): String =
    (0L..6L).firstNotNullOfOrNull { store.get(addDays(day, -it), "weight")?.takeIf { v -> v > 0 } }
        ?.let { "%.1f".format(Locale.US, it).removeSuffix(".0") + " kg" }.orEmpty()

@Composable
private fun Picture(file: File, description: String, modifier: Modifier, scale: ContentScale = ContentScale.Crop, sample: Int = 1) {
    // Read off the main thread, so scrolling never waits for a photo. Empty until read; null inside means unreadable.
    val read by produceState<Result<ImageBitmap?>?>(null, file.path, sample) {
        value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap() } }
    }
    val picture = read?.getOrNull()
    val m = modifier.clip(RoundedCornerShape(14.dp))
    if (picture != null) Image(picture, description, m, contentScale = scale)
    else if (read == null) Box(m.background(Garden.Surface2).semantics { if (description.isNotEmpty()) contentDescription = description })
    else Text("Picture unreadable", color = Garden.Muted, modifier = m)
}

/** The web app's "Progress photos": take or choose, compare the first and the latest, open one. */
@Composable
internal fun PhotosScreen(store: Store, back: () -> Unit) {
    val context = LocalContext.current
    val photos = store.photos
    val scope = rememberCoroutineScope()
    var pose by rememberSaveable { mutableStateOf("front") }
    var pickA by rememberSaveable { mutableStateOf("") }
    var pickB by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf("") }
    var taken by rememberSaveable { mutableStateOf("") }      // the file the camera is writing; survives the app being closed behind it

    /** Re-encode and keep; [then] runs afterwards either way. */
    fun add(uri: Uri?, file: File?, then: () -> Unit = {}) {
        val forPose = pose; val epoch = store.epoch
        scope.launch {
            val jpeg = withContext(Dispatchers.IO) { Photos.encode { file?.inputStream() ?: context.contentResolver.openInputStream(uri!!) } }
            then()
            if (store.epoch != epoch) return@launch
            if (jpeg == null || runCatching { photos.add(jpeg, forPose, todayKey(), Instant.now().toString()) }.isFailure) Toasts.show("That photo could not be saved. Try another one.")
            else { pickB = ""; Toasts.show("Photo added") }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = File(taken); taken = ""
        if (ok && file.path.isNotEmpty()) add(null, file) { photos.clearCapture() } else photos.clearCapture()
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) add(uri, null) }

    // The launchers above stay in place while the page is locked, so a photo taken with the camera is never lost.
    NoScreenshots()
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> if (r.resultCode == Activity.RESULT_OK) PhotoLock.unlocked() }
    val lockable = AppLock.secure(context)
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) { if (activityOf(context)?.isChangingConfigurations != true) PhotoLock.left(covered = AppLock.needed(context)) } else if (e == Lifecycle.Event.ON_START) PhotoLock.returned() }
        owner.lifecycle.addObserver(watch)
        onDispose { owner.lifecycle.removeObserver(watch); if (activityOf(context)?.isChangingConfigurations != true) PhotoLock.lock() }
    }
    var asked by rememberSaveable { mutableStateOf(false) }      // by itself only once, when you open the page
    if (lockable && !PhotoLock.open) {
        LaunchedEffect(Unit) { if (!asked) { asked = true; ask.launch(LockActivity.intent(context, confirm = true, title = "Open progress photos")) } }
        BackHandler(onBack = back)
        PhotosLocked(back) { ask.launch(LockActivity.intent(context, confirm = true, title = "Open progress photos")) }
        return
    }

    val all = photos.list()
    all.firstOrNull { it.id == open }?.let { shot ->
        PhotoView(store, shot, many = all.count { it.pose == shot.pose } > 1, before = { pickA = shot.id; open = "" }, after = { pickB = shot.id; open = "" }) { open = "" }
        return
    }
    BackHandler(onBack = back)
    val mine = all.filter { it.pose == pose }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Progress photos", "Only on this device. Never uploaded, synced or part of a backup.", back, "Progress photos")
        Text(if (lockable) "Locked with your fingerprint. Screenshots of this page are blocked." else "Screenshots of this page are blocked. Set a screen lock on your phone to lock the page with your fingerprint.", color = Garden.Muted, fontSize = TextSize.Label)
        SlidingSegmented(POSES.map { it.second }, POSES.indexOfFirst { it.first == pose }) { pose = POSES[it].first; pickA = ""; pickB = "" }
        BigButton("Take a $pose photo") {
            runCatching {
                val file = photos.captureFile()
                taken = file.path; PhotoLock.expectReturn()
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
            }.onFailure { PhotoLock.returned(); photos.clearCapture(); Toasts.show("No camera app found. Choose a photo instead.") }
        }
        OutlinedButton(onClick = { PhotoLock.expectReturn(); runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Choose a $pose photo") }
        if (mine.isEmpty()) {
            EmptyNote("No $pose photos yet. Stand in the same spot with the same light, once every two weeks.")
            return@Column
        }
        val a = mine.firstOrNull { it.id == pickA } ?: mine.first()
        val b = mine.firstOrNull { it.id == pickB } ?: mine.last()
        if (a.id != b.id) Panel {
            val gap = ChronoUnit.DAYS.between(LocalDate.parse(a.day), LocalDate.parse(b.day))
            Text(if (gap != 0L) "$gap day${if (gap == 1L) "" else "s"} apart" else "Same day", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Before" to a, "After" to b).forEach { (word, s) ->
                    Column(Modifier.weight(1f)) {
                        Picture(photos.file(s), "$word, ${label(s.day)}", Modifier.fillMaxWidth().aspectRatio(3f / 4f), sample = 2)
                        Text(word, color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Label, modifier = Modifier.padding(top = 6.dp))
                        Text(label(s.day) + weightOn(store, s.day).let { if (it.isEmpty()) "" else " · $it" }, color = Garden.Muted, fontSize = TextSize.Label)
                    }
                }
            }
        }
        GroupLabel("All $pose photos")
        mine.asReversed().chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { s ->
                    Column(
                        Modifier.weight(1f).clickable(role = Role.Button) { open = s.id }.clearAndSetSemantics { contentDescription = "Photo of ${label(s.day)}" },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Picture(photos.file(s), "", Modifier.fillMaxWidth().aspectRatio(3f / 4f), sample = 4)
                        Text(label(s.day), color = Garden.Muted, fontSize = TextSize.Tiny, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** While this is on screen Android refuses screenshots and screen recording, and shows an empty picture in the list of recent apps. */
@Composable
private fun NoScreenshots() {
    val activity = activityOf(LocalContext.current) ?: return
    DisposableEffect(activity) { Privacy.enter(activity); onDispose { Privacy.leave(activity) } }
}

private tailrec fun activityOf(context: Context): Activity? = when (context) { is Activity -> context; is ContextWrapper -> activityOf(context.baseContext); else -> null }

@Composable
private fun PhotosLocked(back: () -> Unit, unlock: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Progress photos", "", back, "Progress photos")
        Panel {
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Sym.Lock, contentDescription = null, tint = Garden.Apricot, modifier = Modifier.size(44.dp))
                Text("Your photos are locked", style = MaterialTheme.typography.titleLarge, color = Garden.Text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() }.padding(top = 12.dp))
                Text("Open them with your fingerprint, face or phone PIN.", color = Garden.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
                BigButton("Unlock", unlock)
            }
        }
    }
}

/** One photo (the web app's sheet): its date, use it as before or after, delete it. */
@Composable
private fun PhotoView(store: Store, shot: Photos.Shot, many: Boolean, before: () -> Unit, after: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    var day by rememberSaveable(shot.id) { mutableStateOf(shot.day) }
    var confirm by rememberSaveable(shot.id) { mutableStateOf(false) }      // asked on the page itself, not in a dialog
    BackHandler { if (confirm) confirm = false else close() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader(webShort(shot.day), "", close, "Progress photos")
        Picture(store.photos.file(shot), "${shot.pose} photo", Modifier.fillMaxWidth().heightIn(max = 420.dp), ContentScale.Fit)
        OutlinedButton(onClick = {
            val d = LocalDate.parse(day)
            DatePickerDialog(context, { _, y, m, dd -> day = LocalDate.of(y, m + 1, dd).toString() }, d.year, d.monthValue - 1, d.dayOfMonth).apply {
                datePicker.maxDate = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1
            }.show()
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Date: ${niceDate(day)}") }
        BigButton("Save date") { if (store.photos.redate(shot.id, day, todayKey())) close() else Toasts.show("Pick a day up to today.") }
        if (many) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = before, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Use as before") }
            OutlinedButton(onClick = after, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Use as after") }
        }
        if (!confirm) OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Delete photo") }
        else Panel {
            Text("Delete this photo?", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
            Text("It is only on this device, so it cannot be brought back.", color = Garden.Muted, modifier = Modifier.padding(top = 4.dp))
            OutlinedButton(onClick = { confirm = false }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 48.dp)) { Text("Keep it") }
            Button(onClick = { store.photos.delete(shot.id); close(); Toasts.show("Photo deleted") }, colors = dangerButtonColors(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { Text("Delete photo") }
        }
    }
}

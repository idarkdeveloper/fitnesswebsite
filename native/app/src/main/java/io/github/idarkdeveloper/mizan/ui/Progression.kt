package io.github.idarkdeveloper.mizan.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.IconButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Ladder
import io.github.idarkdeveloper.mizan.data.Step
import io.github.idarkdeveloper.mizan.data.Training
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.youtubeId
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.produceState
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** "2 sets of 15", "1 hold of 30 seconds per side": the web app's wording for a level's target. */
internal fun levelText(s: Step, level: Int): String {
    val (sets, target) = s.levels[level - 1]
    val side = if (s.perSide) " per side" else ""
    return if (s.hold) "$sets ${if (sets == 1) "hold" else "holds"} of $target seconds$side" else "$sets ${if (sets == 1) "set" else "sets"} of $target$side"
}

/** One progression: levels, how to do it, and where it sits on its exercise. */
@Composable
internal fun ProgressionScreen(t: Training, content: Content, l: Ladder, index: Int, open: (Int) -> Unit, swap: () -> Unit, back: () -> Unit) {
    val s = l.steps[index]
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf("how") }
    val done = t.levelsDone(s); val lvl = t.workingLevel(s); val mastered = done >= 3
    val isCurrent = t.isStarted(l) && t.current(l) == index
    var clipOpen by rememberSaveable { mutableStateOf(false) }
    val videoId = t.videoId(s.id); val clip = t.clip(s.id)
    val watch: (() -> Unit)? = if (videoId == null && clip == null) null else ({ if (clip != null) clipOpen = !clipOpen else videoId?.let { openVideo(context, it) } })
    val scroll = rememberScrollState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val height = HERO + statusTop
    val gone = with(LocalDensity.current) { (height - statusTop).toPx() }
    val past by remember(gone) { derivedStateOf { scroll.value > gone } }
    // The photo runs up under the status bar; once it has scrolled away the bar gets its colour back.
    DisposableEffect(Unit) { Chrome.bleed++; onDispose { Chrome.bleed--; Chrome.overPhoto = false } }
    SideEffect { Chrome.overPhoto = !past }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
    Hero(content, l, index, if (isCurrent) "Current progression" else "Progression ${index + 1}", height, statusTop, clipOpen, watch, back)
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        VideoSection(t, s, clipOpen)

        Panel {
            Text(if (mastered) "Mastered" else "Level $lvl of 3", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
            if (!mastered) Text("Target ${levelText(s, lvl)}", color = Garden.Muted)
            val hit = if (mastered) 0 else t.setsHit(s, lvl)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                s.levels.forEachIndexed { i, (sets, n) ->
                    val state = if (done > i) 2 else if (i == lvl - 1 && !mastered) 1 else 0
                    val part = when (state) { 2 -> 1f; 1 -> hit / sets.toFloat(); else -> 0f }
                    val label = "Level ${i + 1}: $sets × $n${if (s.hold) " seconds" else ""}, ${when (state) { 2 -> "done"; 1 -> "$hit of $sets sets"; else -> "not yet" }}"
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = label }) {
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Garden.Surface2)) { if (part > 0f) Box(Modifier.fillMaxHeight().fillMaxWidth(part).background(if (state == 2) Garden.Leaf else Garden.Apricot)) }
                        Text("Level ${i + 1}${if (state == 2) " ✓" else if (state == 1) "  $hit / $sets" else ""}", color = if (state == 0) Garden.Muted else Garden.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                        Text("$sets × $n${if (s.hold) " s" else ""}", color = Garden.Muted, fontSize = 13.sp)
                    }
                }
            }
            Text(if (mastered) "You have mastered this progression." else "Hit ${levelText(s, lvl)} in one workout to complete this level.", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
            if (!isCurrent) TextButton(onClick = {
                t.setCurrent(l, index)
                Toast.makeText(context, "${s.name} is now your current ${l.name.lowercase()} progression", Toast.LENGTH_SHORT).show()
            }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Make this my current progression") }
        }

        Text(s.overview, color = Garden.Text)
        Muscles(s.primary, s.secondary)

        SlidingSegmented(listOf("How to", "Form cues", "Easier / harder"), TABS.indexOf(tab)) { tab = TABS[it] }
        Panel {
            when (tab) {
                "how" -> s.steps.forEachIndexed { i, x -> Text("${i + 1}. $x", color = Garden.Text, modifier = Modifier.padding(top = 6.dp)) }
                "cues" -> s.cues.forEach { Text("• $it", color = Garden.Text, modifier = Modifier.padding(top = 6.dp)) }
                else -> {
                    Text("Make it easier", color = Garden.Lilac, fontWeight = FontWeight.Bold); Text(s.easier, color = Garden.Text)
                    Text("Make it harder", color = Garden.Lilac, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp)); Text(s.harder, color = Garden.Text)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(index - 1, index + 1).forEach { i ->
                Box(Modifier.weight(1f), contentAlignment = if (i < index) Alignment.CenterStart else Alignment.CenterEnd) {
                    l.steps.getOrNull(i)?.let { o -> TextButton(onClick = { open(i) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (i < index) "‹ ${o.name}" else "${o.name} ›", textAlign = if (i < index) TextAlign.Start else TextAlign.End) } }
                }
            }
        }
        BigButton("Log sets") { t.startQuick(todayKey(), s.id) }
        OutlinedButton(onClick = swap, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).semantics { contentDescription = "Swap to another ${l.name} progression" }) { Text("Swap") }
    }
    }
    if (past) Box(Modifier.fillMaxWidth().height(statusTop).background(Garden.palette.bar))
    }
}

private val HERO = 300.dp
private val TABS = listOf("how", "cues", "vary")
private val GLASS = Color(0x8C0A0C12)

/** The web app's .ex-hero2: the photo edge to edge, glass controls on it, the eyebrow and the big name at the foot. */
@Composable
private fun Hero(
    content: Content, l: Ladder, index: Int, eyebrow: String, height: Dp, statusTop: Dp,
    clipOpen: Boolean, watch: (() -> Unit)?, back: () -> Unit,
) {
    val s = l.steps[index]
    Box(Modifier.fillMaxWidth().height(height).testTag("hero")) {
        Photo(content, listOf(s.id, l.id, l.steps[0].id), Modifier.fillMaxSize(), RectangleShape)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x40000000), 0.3f to Color.Transparent, 0.45f to Color.Transparent, 1f to Garden.BgTop)))
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = statusTop + 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = back, modifier = Modifier.size(48.dp).clip(CircleShape).background(GLASS)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                "${l.name} · ${index + 1} of ${l.steps.size}", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.clip(CircleShape).background(GLASS).padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
        if (watch != null) Row(
            Modifier.align(Alignment.TopEnd).padding(end = 16.dp, top = statusTop + 76.dp).clip(CircleShape).background(GLASS)
                .clickable(role = Role.Button, onClick = watch).heightIn(min = 48.dp).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            Text(if (clipOpen) "Close the clip" else "Watch how", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
            Text(eyebrow.uppercase(), color = Garden.Lilac, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.07.em)
            Text(s.name, color = Garden.Text, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.02).em)
        }
    }
}

/**
 * "Watch how": Mizan's own demo clip when there is one (with the full tutorial beside it), else the YouTube tutorial.
 * "Use a different video" takes a pasted link and keeps it for this progression (the web app's state.videos).
 */
@Composable
private fun VideoSection(t: Training, s: Step, clipOpen: Boolean) {
    val context = LocalContext.current
    var editing by rememberSaveable { mutableStateOf(false) }
    var link by rememberSaveable { mutableStateOf("") }
    val id = t.videoId(s.id)
    val clip = t.clip(s.id)
    if (id == null && clip == null) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (clipOpen && clip != null) {
            DemoClip(clip, "${s.name}: short demonstration, no sound")
            Text("Mizan demo clip (AI-generated). Copy the slow, controlled tempo; the written cues are the reference for exact form.", color = Garden.Muted, fontSize = 13.sp)
            id?.let { OutlinedButton(onClick = { openVideo(context, it) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Full tutorial (YouTube)") } }
        }
        t.videoCredit(s.id).takeIf { it.isNotEmpty() }?.let { Text(it, color = Garden.Muted, fontSize = 13.sp) }
        Row {
            TextButton(onClick = { editing = !editing }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (editing) "Close" else "Use a different video") }
            if (t.ownVideo(s.id) != null) TextButton(onClick = { t.setVideo(s.id, null); Toasts.show("Using the suggested video") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Back to the suggested video") }
        }
        if (editing) {
            OutlinedTextField(value = link, onValueChange = { link = it }, label = { Text("YouTube link") }, placeholder = { Text("https://youtu.be/…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            BigButton("Use this video") {
                val found = youtubeId(link)
                if (found == null) Toasts.show("That doesn't look like a YouTube link")
                else { t.setVideo(s.id, found); link = ""; editing = false; Toasts.show("Video saved") }
            }
            Text("Tutorials are by other creators; follow the form cues in Mizan if anything differs.", color = Garden.Muted, fontSize = 13.sp)
        }
    }
}

/** A clip from the app's assets, looping without sound. VideoView needs a file, so it is copied to the cache first. */
@Composable
private fun DemoClip(asset: String, label: String) {
    val context = LocalContext.current
    val file by produceState<java.io.File?>(null, asset) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                java.io.File(context.cacheDir, asset.substringAfterLast('/')).also { f -> context.assets.open(asset).use { input -> f.outputStream().use { input.copyTo(it) } } }
            }.getOrNull()
        }
    }
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)).background(Garden.Surface2).semantics { contentDescription = label }) {
        file?.let { f ->
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                android.widget.VideoView(c).apply {
                    setVideoPath(f.absolutePath)
                    setOnPreparedListener { it.isLooping = true; it.setVolume(0f, 0f); start() }
                }
            })
        }
    }
}

/** Muscles as chips: the main ones filled, the helpers with a dashed outline. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Muscles(primary: List<String>, secondary: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        primary.forEach { Text(it, color = Garden.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clip(CircleShape).background(Garden.Lilac).padding(horizontal = 12.dp, vertical = 6.dp)) }
        val line = Garden.Muted
        secondary.forEach { m ->
            Text(m, color = Garden.Text, fontSize = 14.sp, modifier = Modifier.drawBehind {
                drawRoundRect(line, cornerRadius = CornerRadius(size.height / 2), style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))))
            }.padding(horizontal = 12.dp, vertical = 6.dp).semantics { contentDescription = "$m, helping muscle" })
        }
    }
}

/** The "Swap" list: pick another progression of this exercise. */
@Composable
internal fun SwapScreen(t: Training, l: Ladder, picked: (Int) -> Unit, back: () -> Unit) {
    val cur = t.current(l)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("${l.name} progression", "Pick the progression you can do comfortably with good form.", back)
        RowGroup(l.steps.mapIndexed { i, s ->
            {
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { t.setCurrent(l, i); picked(i) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(if (t.isMastered(s)) Garden.Leaf else Garden.Surface2).border(2.dp, if (t.isMastered(s)) Garden.Leaf else Garden.Muted, CircleShape), contentAlignment = Alignment.Center) {
                        if (t.isMastered(s)) Icon(Icons.Outlined.Check, null, tint = Garden.Ink, modifier = Modifier.size(16.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text("${i + 1}. ${s.name}", color = Garden.Text, fontSize = 17.sp)
                        Text(if (t.isMastered(s)) "Mastered" else "Level ${t.workingLevel(s)} · ${levelText(s, t.workingLevel(s))}", color = Garden.Muted, fontSize = 14.sp)
                    }
                    if (i == cur) Text("Current", color = Garden.Apricot, fontWeight = FontWeight.Bold)
                }
            }
        })
    }
}

package io.github.idarkdeveloper.mizan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Store

/** The top of an inner screen: a back arrow, the big title and one line under it. */
@Composable
internal fun ScreenHeader(title: String, sub: String, onBack: (() -> Unit)? = null) = Header(title, sub, onBack, "")

/** The same with the screen's name beside the back arrow, as in the web app's top bar. */
@Composable
internal fun ScreenHeader(title: String, sub: String, onBack: () -> Unit, section: String) = Header(title, sub, onBack, section)

@Composable
private fun Header(title: String, sub: String, onBack: (() -> Unit)?, section: String) {
    Column {
        if (onBack != null) Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Sym.Back, contentDescription = "Back", tint = Garden.Text) }
            if (section.isNotEmpty() && section != title) Text(section, color = Garden.Muted, fontWeight = FontWeight.Bold)
        }
        Text(title, style = MaterialTheme.typography.displaySmall, color = Garden.Text, modifier = Modifier.semantics { heading() })
        if (sub.isNotEmpty()) Text(sub, color = Garden.Muted, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
internal fun GroupLabel(text: String) {
    Text(text, color = Garden.Muted, fontWeight = FontWeight.Bold, fontSize = TextSize.Small, modifier = Modifier.semantics { heading() }.padding(start = 4.dp, top = 8.dp))
}

/** A rounded group of rows with hairlines between them. */
@Composable
internal fun RowGroup(rows: List<@Composable () -> Unit>) {
    Surface(shape = RoundedCornerShape(22.dp), color = Garden.Surface, border = BorderStroke(1.dp, Garden.Border), modifier = Modifier.fillMaxWidth()) {
        Column { rows.forEachIndexed { i, r -> if (i > 0) HorizontalDivider(color = Garden.Border); r() } }
    }
}

/** One row: optional leading slot, a title with a quieter line under it, optional trailing slot. */
@Composable
internal fun ListRow(
    title: String, sub: String = "", onClick: (() -> Unit)? = null, done: Boolean = false,
    leading: (@Composable () -> Unit)? = null, trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, color = if (done) Garden.Muted else Garden.Text, fontSize = TextSize.Row, textDecoration = if (done) TextDecoration.LineThrough else null)
            if (sub.isNotEmpty()) Text(sub, color = Garden.Muted, fontSize = TextSize.Label)
        }
        trailing?.invoke(this)
    }
}

@Composable
internal fun Chevron() = Icon(Sym.Next, contentDescription = null, tint = Garden.Muted)

@Composable
internal fun IconBadge(icon: ImageVector, label: String? = null) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(Garden.Surface2), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = Garden.Lilac)
    }
}

/** A round tick: empty outline, or filled green with a check. */
@Composable
internal fun Tick(on: Boolean) {
    Box(
        Modifier.popOnChange(on, on).size(26.dp).clip(CircleShape).background(if (on) Garden.Leaf else Color.Transparent).border(2.dp, if (on) Garden.Leaf else Garden.Muted, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Sym.Check, contentDescription = null, tint = Garden.SuccessInk, modifier = Modifier.size(16.dp)) }
}

@Composable
internal fun BigButton(text: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(text, fontWeight = FontWeight.Bold, fontSize = TextSize.Row) }
}

@Composable
internal fun EmptyNote(text: String) {
    Surface(shape = RoundedCornerShape(22.dp), color = Garden.Surface, border = BorderStroke(1.dp, Garden.Border), modifier = Modifier.fillMaxWidth()) {
        Text(text, color = Garden.Muted, modifier = Modifier.padding(16.dp))
    }
}

/* ---------- Motion. Compose scales every animation by the system's animator duration, so with
   "remove animations" on (scale 0) all of these jump straight to their end. ---------- */

/** [target], reached from empty when the screen opens and gliding there when it changes: bars and rings. */
@Composable
internal fun rememberGrown(target: Float): Float {
    val value = remember { Animatable(0f) }
    LaunchedEffect(target) { value.animateTo(target, tween(600, easing = FastOutSlowInEasing)) }
    return value.value
}

/** The web app's .pop: a quick squash, overshoot and settle when [value] changes (never on first showing). */
@Composable
internal fun Modifier.popOnChange(value: Any?, play: Boolean = true): Modifier {
    val scale = remember { Animatable(1f) }
    val last = remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (last.value == value) return@LaunchedEffect
        last.value = value
        if (!play) { scale.snapTo(1f); return@LaunchedEffect }
        scale.snapTo(0.82f)
        scale.animateTo(1.14f, tween(176, easing = FastOutSlowInEasing))
        scale.animateTo(1f, tween(144, easing = FastOutSlowInEasing))
    }
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** A segmented row whose pill slides to the choice (the web app's .segmented). */
@Composable
internal fun SlidingSegmented(options: List<String>, selected: Int, role: Role = Role.Tab, onPick: (Int) -> Unit) {
    val at by animateFloatAsState(selected.toFloat(), tween(220, easing = FastOutSlowInEasing), label = "segment")
    val pill = Garden.Chosen; val line = Garden.ChosenLine
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Garden.Surface2).padding(4.dp).drawBehind {
            val gap = 4.dp.toPx(); val w = (size.width - gap * (options.size - 1)) / options.size
            val edge = 1.5.dp.toPx()
            drawRoundRect(pill, Offset(at * (w + gap), 0f), Size(w, size.height), CornerRadius(13.dp.toPx()))
            drawRoundRect(line, Offset(at * (w + gap) + edge / 2, edge / 2), Size(w - edge, size.height - edge), CornerRadius(13.dp.toPx() - edge / 2), style = Stroke(edge))
        }.height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, name ->
            val on = i == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(13.dp)).clickable(role = role) { onPick(i) }.semantics { this.selected = on }.heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(name, textAlign = TextAlign.Center, color = Garden.Text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
        }
    }
}

/** A choice you can turn on: tinted with a thin outline when it is (the web app's --sel-bg). */
internal fun Modifier.choice(on: Boolean, shape: Shape, off: Color, line: Color = Color.Transparent): Modifier =
    clip(shape).background(if (on) Garden.Chosen else off).border(if (on) 1.5.dp else 1.dp, if (on) Garden.ChosenLine else line, shape)

/**
 * A very short vibration when something is marked done: a set, a prayer, a habit, a meal, a care routine. Never when it is undone,
 * and never on an ordinary tap. [MizanApp] points it at the window, so the phone's own "touch feedback" setting decides.
 */
internal object Feel {
    var tick: () -> Unit = {}
    fun done() = tick()
}

/* ---------- Destructive buttons (.btn.danger) ---------- */

@Composable
internal fun dangerButtonColors() = ButtonDefaults.buttonColors(containerColor = Garden.Danger, contentColor = Garden.DangerInk)

/* ---------- First sign-in: the web app's skeleton while the first sync fetches the account (app.js firstPull) ---------- */

/** Signed in with syncing on, never synced, and nothing on this phone yet. */
internal fun firstPull(store: Store): Boolean =
    store.syncOn && store.email.isNotEmpty() && store.lastSync == 0L && store.lastSyncResult.isEmpty() &&
        store.mealLog.isEmpty() && store.logEntries().isEmpty() && store.lifeList("wo:").isEmpty() && store.life("lv") == null

@Composable
internal fun SkeletonPage() {
    val move by rememberInfiniteTransition(label = "shimmer").animateFloat(0f, 1f, infiniteRepeatable(tween(1500, easing = LinearEasing)), label = "shimmer")
    val base = Garden.Surface2; val light = Garden.Border.copy(alpha = 0.55f)
    val block: @Composable (Modifier) -> Unit = { m ->
        Box(m.clip(RoundedCornerShape(14.dp)).drawBehind {
            val x = size.width * (move * 3f - 1f)
            drawRect(Brush.linearGradient(listOf(base, light, base), Offset(x - size.width / 2, 0f), Offset(x + size.width / 2, 0f)))
        })
    }
    Column(
        Modifier.fillMaxSize().padding(16.dp).clearAndSetSemantics { contentDescription = "Getting your data from your account" },
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        block(Modifier.fillMaxWidth(0.4f).height(14.dp)); block(Modifier.fillMaxWidth(0.62f).height(30.dp))
        Text("Getting your data from your account…", color = Garden.Muted, fontSize = TextSize.Label)
        block(Modifier.fillMaxWidth().height(120.dp))
        block(Modifier.fillMaxWidth().height(60.dp))
        block(Modifier.fillMaxWidth().height(200.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { block(Modifier.weight(1f).height(100.dp)); block(Modifier.weight(1f).height(100.dp)) }
    }
}

/** How much of the page's end the floating menu covers. Set by the app frame; 0 where there is no menu. */
internal val LocalUnder = compositionLocalOf { 0.dp }

/** The padding of a scrolling page, with room at the end so the last row can scroll clear of the floating menu. */
@Composable
internal fun Modifier.pagePadding(): Modifier = padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + LocalUnder.current)

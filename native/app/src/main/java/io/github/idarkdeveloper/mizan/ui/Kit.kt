package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = Garden.Text) }
            if (section.isNotEmpty()) Text(section, color = Garden.Muted, fontWeight = FontWeight.Bold)
        }
        Text(title, style = MaterialTheme.typography.displaySmall, color = Garden.Text)
        if (sub.isNotEmpty()) Text(sub, color = Garden.Muted, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
internal fun GroupLabel(text: String) {
    Text(text, color = Garden.Muted, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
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
            Text(title, color = if (done) Garden.Muted else Garden.Text, fontSize = 17.sp, textDecoration = if (done) TextDecoration.LineThrough else null)
            if (sub.isNotEmpty()) Text(sub, color = Garden.Muted, fontSize = 14.sp)
        }
        trailing?.invoke(this)
    }
}

@Composable
internal fun Chevron() = Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Garden.Muted)

@Composable
internal fun IconBadge(icon: ImageVector) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(Garden.Surface2), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Garden.Lilac)
    }
}

/** A round tick: empty outline, or filled green with a check. */
@Composable
internal fun Tick(on: Boolean) {
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(if (on) Garden.Leaf else Color.Transparent).border(2.dp, if (on) Garden.Leaf else Garden.Muted, CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Icons.Outlined.Check, contentDescription = null, tint = Garden.Ink, modifier = Modifier.size(16.dp)) }
}

@Composable
internal fun BigButton(text: String, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(text, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
}

@Composable
internal fun EmptyNote(text: String) {
    Surface(shape = RoundedCornerShape(22.dp), color = Garden.Surface, border = BorderStroke(1.dp, Garden.Border), modifier = Modifier.fillMaxWidth()) {
        Text(text, color = Garden.Muted, modifier = Modifier.padding(16.dp))
    }
}

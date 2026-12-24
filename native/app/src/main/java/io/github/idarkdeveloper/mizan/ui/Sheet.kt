package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** An editor that slides up from the bottom, as in the web app: drag it down, tap outside, press Back or ✕ to leave without saving. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditSheet(title: String, onDismiss: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = state, containerColor = Garden.Surface, contentColor = Garden.Text,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp).size(48.dp, 5.dp).clip(CircleShape).background(Garden.Border)) },
    ) { SheetBody(title, { scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } }, body) }
}

/** What is on the sheet: the title with ✕, then the fields. It scrolls, and stays above the keyboard. */
@Composable
internal fun SheetBody(title: String, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Garden.Text, modifier = Modifier.weight(1f).semantics { heading() })
            IconButton(onClick = close, modifier = Modifier.size(48.dp)) { Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Garden.Text) }
        }
        body()
    }
}

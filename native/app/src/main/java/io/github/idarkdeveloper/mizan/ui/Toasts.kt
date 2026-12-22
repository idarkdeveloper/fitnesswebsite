package io.github.idarkdeveloper.mizan.ui

import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.delay

internal class Toast(val text: String, val undo: (() -> Unit)?)

/** A short message at the bottom of the screen ("Added X · N kcal"), with Undo. */
internal object Toasts {
    var current by mutableStateOf<Toast?>(null)
        private set

    fun show(text: String, undo: (() -> Unit)? = null) { current = Toast(text, undo) }
    fun clear() { current = null }
}

@Composable
internal fun ToastHost(modifier: Modifier = Modifier) {
    val t = Toasts.current ?: return
    LaunchedEffect(t) { delay(5000); Toasts.clear() }
    Snackbar(
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
        containerColor = Garden.Surface2, contentColor = Garden.Text,
        action = t.undo?.let { undo -> { TextButton(onClick = { undo(); Toasts.clear() }) { Text("Undo", color = Garden.Apricot) } } },
    ) { Text(t.text, maxLines = 2) }
}

package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal enum class Kind { TEXT, LONG, NUMBER, DECIMAL, DATE, TIME, CHOICE }

/** One input of a form. [options] is for CHOICE; DATE holds "YYYY-MM-DD" (or empty), TIME holds "HH:MM". */
internal data class Field(val key: String, val label: String, val kind: Kind = Kind.TEXT, val initial: String = "", val options: List<Pair<String, String>> = emptyList(), val max: Int = 80)

internal fun niceDate(day: String): String = runCatching { LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK)) }.getOrDefault(day)
internal fun longDate(day: String): String = runCatching { LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)) }.getOrDefault(day)
internal fun shortDate(day: String): String = runCatching { LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)) }.getOrDefault(day)

/**
 * A form in a dialog. [validate] returns a message to show (and keeps the dialog open) or null to save.
 * [onDelete], when given, adds a delete button for editing an existing entry.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FormDialog(
    title: String, fields: List<Field>, confirm: String, onDismiss: () -> Unit,
    validate: (Map<String, String>) -> String? = { null }, onDelete: (() -> Unit)? = null, onSave: (Map<String, String>) -> Unit,
) {
    val values = remember { mutableStateMapOf<String, String>().apply { fields.forEach { put(it.key, it.initial) } } }
    var error by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf<Field?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Garden.Surface,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                fields.forEach { f ->
                    val v = values[f.key] ?: ""
                    when (f.kind) {
                        Kind.TEXT, Kind.LONG, Kind.NUMBER, Kind.DECIMAL -> OutlinedTextField(
                            value = v, onValueChange = { values[f.key] = it.take(f.max); error = null },
                            label = { Text(f.label) }, singleLine = f.kind != Kind.LONG, minLines = if (f.kind == Kind.LONG) 3 else 1,
                            keyboardOptions = KeyboardOptions(keyboardType = when (f.kind) { Kind.NUMBER -> KeyboardType.Number; Kind.DECIMAL -> KeyboardType.Decimal; else -> KeyboardType.Text }),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Kind.DATE, Kind.TIME -> OutlinedButton(onClick = { picking = f }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text("${f.label}: ${if (v.isEmpty()) "not set" else if (f.kind == Kind.DATE) niceDate(v) else v}")
                        }
                        Kind.CHOICE -> Column {
                            Text(f.label, color = Garden.Muted)
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                f.options.forEach { (id, name) -> FilterChip(selected = v == id, onClick = { values[f.key] = id }, label = { Text(name) }) }
                            }
                        }
                    }
                }
                error?.let { Text(it, color = Garden.Apricot) }
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete", color = Garden.Apricot) }
            }
        },
        confirmButton = { Button(onClick = { val msg = validate(values); if (msg != null) error = msg else onSave(values.toMap()) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )

    picking?.let { f ->
        if (f.kind == Kind.DATE) {
            val start = runCatching { LocalDate.parse(values[f.key]) }.getOrDefault(LocalDate.now())
            val state = rememberDatePickerState(initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            DatePickerDialog(
                onDismissRequest = { picking = null },
                confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { values[f.key] = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString() }; picking = null }) { Text("OK") } },
                dismissButton = { TextButton(onClick = { picking = null }) { Text("Cancel") } },
            ) { DatePicker(state) }
        } else {
            val (h, m) = (values[f.key] ?: "").split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 9) to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
            val state = rememberTimePickerState(initialHour = h, initialMinute = m, is24Hour = true)
            AlertDialog(
                onDismissRequest = { picking = null },
                containerColor = Garden.Surface,
                title = { Text(f.label) },
                text = { TimePicker(state) },
                confirmButton = { TextButton(onClick = { values[f.key] = "%02d:%02d".format(state.hour, state.minute); picking = null }) { Text("OK") } },
                dismissButton = { TextButton(onClick = { picking = null }) { Text("Cancel") } },
            )
        }
    }
}

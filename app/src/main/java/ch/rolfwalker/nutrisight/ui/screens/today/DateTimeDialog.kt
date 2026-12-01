package ch.rolfwalker.nutrisight.ui.screens.today

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ch.rolfwalker.nutrisight.core.Days
import ch.rolfwalker.nutrisight.core.Fmt
import ch.rolfwalker.nutrisight.ui.Brand
import ch.rolfwalker.nutrisight.ui.Tok
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Current time, refreshed every [periodMs] (TimelineView(.periodic) on iOS). */
@Composable
fun rememberNow(periodMs: Long = 30_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) {
        while (true) {
            delay(periodMs)
            now = System.currentTimeMillis()
        }
    }
    return now
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/**
 * Picks a date and time between [min] and [max] (DatePicker with .date and .hourAndMinute on iOS):
 * date button opening a calendar, time as hour/minute input. Returns epoch ms.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeDialog(
    title: String,
    initial: Long,
    min: Long,
    max: Long,
    footer: String? = null,
    confirm: String = "Sichern",
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val start = Fmt.zdt(initial)
    var day by remember { mutableStateOf(start.toLocalDate()) }
    var pickDay by remember { mutableStateOf(false) }
    val time = rememberTimePickerState(start.hour, start.minute, is24Hour = true)
    val value = Days.at(day, time.hour, time.minute).coerceIn(min, max)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Datum", modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { pickDay = true }) { Text(Fmt.date(day)) }
                }
                TimeInput(time)
                Text("→ ${Fmt.dateTime(value)}", style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
                if (footer != null) Text(footer, style = MaterialTheme.typography.bodySmall, color = Tok.secondary)
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(value) }) { Text(confirm, color = Brand.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )

    if (pickDay) {
        val minDay = Days.of(min)
        val maxDay = Days.of(max)
        val utc = { d: LocalDate -> d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
        val state = rememberDatePickerState(
            initialSelectedDateMillis = utc(day),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                    val d = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate()
                    return !d.isBefore(minDay) && !d.isAfter(maxDay)
                }
                override fun isSelectableYear(year: Int) = year in minDay.year..maxDay.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickDay = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDay = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickDay = false }) { Text("Abbrechen") } },
        ) { DatePicker(state) }
    }
}

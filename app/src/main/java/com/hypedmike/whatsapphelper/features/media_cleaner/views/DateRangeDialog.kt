package com.hypedmike.whatsapphelper.features.media_cleaner.views

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.hypedmike.whatsapphelper.R
import com.hypedmike.whatsapphelper.features.media_cleaner.data.DateRange
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Lets the user choose the first and last day, or all dates, which is null. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangeDialog(range: DateRange?, onChoose: (DateRange?) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = range?.first?.toPickerMillis(),
        initialSelectedEndDateMillis = range?.last?.toPickerMillis()
    )
    val first = state.selectedStartDateMillis?.toPickedDate()

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    if (first != null) {
                        // Only one day was picked if there is no end.
                        val last = state.selectedEndDateMillis?.toPickedDate() ?: first
                        onChoose(DateRange(first, last))
                    }
                },
                enabled = first != null
            ) {
                Text(stringResource(R.string.media_cleaner_dates_choose))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onChoose(null) }) {
                    Text(stringResource(R.string.media_cleaner_dates_all))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        }
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier.weight(1f),
            title = {
                Text(
                    text = stringResource(R.string.media_cleaner_dates),
                    // In line with the dates below it.
                    modifier = Modifier.padding(start = 64.dp, top = 16.dp, end = 12.dp)
                )
            }
        )
    }
}

// The picker uses midnight in UTC, whatever the time zone of the phone is.
private fun LocalDate.toPickerMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toPickedDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

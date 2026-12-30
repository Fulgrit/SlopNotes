package com.slopnotes.app.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.slopnotes.app.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val REMINDER_PREVIEW_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReminderPickerDialog(
    currentReminderAt: Long?,
    onSetReminder: (Long) -> Unit,
    onRemoveReminder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val zone = remember { ZoneId.systemDefault() }
    val now = remember { ZonedDateTime.now(zone) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pickedDateMillis by remember {
        mutableLongStateOf(
            currentReminderAt?.let {
                Instant.ofEpochMilli(it).atZone(zone).toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            } ?: now.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
    }

    val in15Min = remember(now) { now.plusMinutes(15).toInstant().toEpochMilli() }
    val in1Hour = remember(now) { now.plusHours(1).toInstant().toEpochMilli() }
    val tonight = remember(now) {
        val candidate = now.toLocalDate().atTime(20, 0).atZone(zone)
        if (candidate.isAfter(now)) candidate.toInstant().toEpochMilli()
        else now.toLocalDate().plusDays(1).atTime(20, 0).atZone(zone).toInstant().toEpochMilli()
    }
    val tomorrowMorning = remember(now) {
        now.toLocalDate().plusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
    }

    if (!showDatePicker && !showTimePicker) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.reminder_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (currentReminderAt != null) {
                        val formatted = remember(currentReminderAt) {
                            REMINDER_PREVIEW_FORMAT.format(Instant.ofEpochMilli(currentReminderAt).atZone(zone))
                        }
                        Text(
                            text = stringResource(R.string.reminder_current, formatted),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(onClick = { onSetReminder(in15Min); onDismiss() }) {
                            Text(stringResource(R.string.reminder_preset_15m))
                        }
                        FilledTonalButton(onClick = { onSetReminder(in1Hour); onDismiss() }) {
                            Text(stringResource(R.string.reminder_preset_1h))
                        }
                        FilledTonalButton(onClick = { onSetReminder(tonight); onDismiss() }) {
                            Text(stringResource(R.string.reminder_preset_tonight))
                        }
                        FilledTonalButton(onClick = { onSetReminder(tomorrowMorning); onDismiss() }) {
                            Text(stringResource(R.string.reminder_preset_tomorrow))
                        }
                    }
                    OutlinedButton(
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.CalendarMonth, contentDescription = null)
                        Text(
                            text = stringResource(R.string.reminder_pick_datetime),
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    if (currentReminderAt != null) {
                        TextButton(
                            onClick = { onRemoveReminder(); onDismiss() },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Filled.NotificationsOff, contentDescription = null)
                            Text(
                                text = stringResource(R.string.reminder_remove),
                                modifier = Modifier.padding(start = 8.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = pickedDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { pickedDateMillis = it }
                        showDatePicker = false
                        showTimePicker = true
                    },
                ) {
                    Text(stringResource(R.string.action_next))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val initialTime = remember(currentReminderAt, now) {
            currentReminderAt?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime() }
                ?: now.plusHours(1).toLocalTime().withSecond(0).withNano(0)
        }
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.reminder_pick_time)) },
            text = {
                TimePicker(state = timePickerState)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val date: LocalDate = Instant.ofEpochMilli(pickedDateMillis).atZone(ZoneOffset.UTC).toLocalDate()
                        val time = LocalTime.of(timePickerState.hour, timePickerState.minute)
                        val triggerAt = ZonedDateTime.of(date, time, zone).toInstant().toEpochMilli()
                        showTimePicker = false
                        onSetReminder(triggerAt)
                        onDismiss()
                    },
                ) {
                    Text(stringResource(R.string.input_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

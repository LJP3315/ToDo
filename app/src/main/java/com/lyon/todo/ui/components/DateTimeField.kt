package com.lyon.todo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lyon.todo.ui.theme.ToDoTheme
import com.lyon.todo.util.TimeUtils
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimeField(
    label: String,
    value: LocalDateTime?,
    onChange: (LocalDateTime?) -> Unit,
    modifier: Modifier = Modifier
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }

    OutlinedCard(
        onClick = { showDatePicker = true },
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = TimeUtils.formatFull(value),
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (value == null) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }
            if (value != null) {
                TextButton(onClick = { onChange(null) }) {
                    Text("清除")
                }
            }
        }
    }

    if (showDatePicker) {
        // DatePicker 的毫秒按 UTC 午夜解释，必须用 UTC 与 LocalDate 互转
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = (value?.toLocalDate() ?: LocalDate.now()).toUtcMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val selectedMillis = datePickerState.selectedDateMillis
                    showDatePicker = false
                    if (selectedMillis != null) {
                        pickedDate = selectedMillis.toLocalDateUtc()
                        showTimePicker = true
                    }
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val initialTime = value?.toLocalTime() ?: LocalTime.now()
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.hour,
            initialMinute = initialTime.minute,
            is24Hour = true
        )
        // 默认用数字输入（TimeInput），需要时再切回表盘（TimePicker）
        var useDial by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = {
                showTimePicker = false
                pickedDate = null
            },
            title = { Text("选择时间") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pickedDate?.let { date ->
                        Text(
                            text = "${date.year}年${date.monthValue}月${date.dayOfMonth}日",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (useDial) {
                        TimePicker(state = timePickerState)
                    } else {
                        TimeInput(
                            state = timePickerState,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    TextButton(onClick = { useDial = !useDial }) {
                        Text(if (useDial) "改用数字输入" else "改用表盘")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val date = pickedDate
                    if (date != null) {
                        onChange(date.atTime(timePickerState.hour, timePickerState.minute))
                    }
                    showTimePicker = false
                    pickedDate = null
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showTimePicker = false
                    pickedDate = null
                }) { Text("取消") }
            }
        )
    }
}

private fun LocalDate.toUtcMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toLocalDateUtc(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Preview(showBackground = true)
@Composable
private fun DateTimeFieldPreview() {
    ToDoTheme {
        var value by remember { mutableStateOf<LocalDateTime?>(null) }
        DateTimeField(
            label = "截止时间",
            value = value,
            onChange = { value = it },
            modifier = Modifier.padding(16.dp)
        )
    }
}

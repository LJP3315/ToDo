package com.lyon.todo.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.lyon.todo.ui.theme.AppSizes
import com.lyon.todo.ui.theme.AppSpacing
import com.lyon.todo.ui.theme.ToDoTheme
import com.lyon.todo.util.TimeUtils
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

private enum class TimeField { DUE, REMIND }

private val REMINDER_PRESETS: List<Pair<String, (LocalDateTime) -> LocalDateTime>> = listOf(
    "提前 10 分钟" to { due -> due.minusMinutes(10) },
    "提前 1 小时" to { due -> due.minusHours(1) },
    "提前 1 天" to { due -> due.minusDays(1) }
)

/**
 * 时间卡片：截止时间与提醒时间在同一张卡片内，中间用分隔线隔开。
 * - 点击整行打开日期/时间选择器
 * - 未设置时文字用 onSurfaceVariant、右侧显示箭头；已设置时右侧显示关闭图标
 * - 提醒时间下方提供提前量快捷标签，无截止时间时禁用
 * - 提醒时间已过时该行使用 error 色并显示说明
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TaskTimeCard(
    dueAt: LocalDateTime?,
    remindAt: LocalDateTime?,
    onDueAtChange: (LocalDateTime?) -> Unit,
    onRemindAtChange: (LocalDateTime?) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeField by remember { mutableStateOf<TimeField?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }

    val activeValue = when (activeField) {
        TimeField.DUE -> dueAt
        TimeField.REMIND -> remindAt
        null -> null
    }
    // 重组时重新取值：页面停留期间时间会流逝，提示需要随之刷新
    val isRemindPast = remindAt != null && remindAt.isBefore(LocalDateTime.now())

    OutlinedCard(modifier = modifier.fillMaxWidth()) {
        Column {
            TimeRow(
                label = "截止时间",
                value = dueAt,
                isError = false,
                onPick = {
                    activeField = TimeField.DUE
                    showDatePicker = true
                },
                onClear = { onDueAtChange(null) }
            )
            HorizontalDivider()
            TimeRow(
                label = "提醒时间",
                value = remindAt,
                isError = isRemindPast,
                onPick = {
                    activeField = TimeField.REMIND
                    showDatePicker = true
                },
                onClear = { onRemindAtChange(null) }
            )
            if (isRemindPast) {
                Text(
                    text = "提醒时间已过，保存后不会触发提醒",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .padding(horizontal = AppSpacing.pageHorizontal)
                        .padding(bottom = AppSpacing.group)
                )
            }
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = AppSpacing.pageHorizontal,
                        end = AppSpacing.pageHorizontal,
                        bottom = AppSpacing.itemPadding
                    ),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.group),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.group)
            ) {
                REMINDER_PRESETS.forEach { (label, compute) ->
                    val presetValue = dueAt?.let(compute)
                    FilterChip(
                        selected = presetValue != null && remindAt == presetValue,
                        onClick = { presetValue?.let(onRemindAtChange) },
                        enabled = dueAt != null,
                        label = { Text(label, style = MaterialTheme.typography.labelLarge) }
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        // DatePicker 的毫秒按 UTC 午夜解释，必须用 UTC 与 LocalDate 互转
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = (activeValue?.toLocalDate() ?: LocalDate.now()).toUtcMillis()
        )
        DatePickerDialog(
            onDismissRequest = {
                showDatePicker = false
                activeField = null
            },
            confirmButton = {
                TextButton(onClick = {
                    val selectedMillis = datePickerState.selectedDateMillis
                    showDatePicker = false
                    if (selectedMillis != null) {
                        pickedDate = selectedMillis.toLocalDateUtc()
                        showTimePicker = true
                    } else {
                        activeField = null
                    }
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    activeField = null
                }) { Text("取消") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val initialTime = activeValue?.toLocalTime() ?: LocalTime.now()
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
                activeField = null
            },
            title = { Text("选择时间") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.group)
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
                        val value = date.atTime(timePickerState.hour, timePickerState.minute)
                        when (activeField) {
                            TimeField.DUE -> onDueAtChange(value)
                            TimeField.REMIND -> onRemindAtChange(value)
                            null -> Unit
                        }
                    }
                    showTimePicker = false
                    pickedDate = null
                    activeField = null
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showTimePicker = false
                    pickedDate = null
                    activeField = null
                }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun TimeRow(
    label: String,
    value: LocalDateTime?,
    isError: Boolean,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    val labelColor = if (isError) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val valueColor = when {
        isError -> MaterialTheme.colorScheme.error
        value == null -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPick)
            .heightIn(min = AppSizes.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = AppSpacing.pageHorizontal,
                    top = AppSpacing.itemPadding,
                    bottom = AppSpacing.itemPadding
                )
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = labelColor
            )
            Text(
                text = TimeUtils.formatFull(value),
                style = MaterialTheme.typography.bodyLarge,
                color = valueColor
            )
        }
        if (value == null) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = AppSpacing.pageHorizontal)
            )
        } else {
            IconButton(onClick = onClear) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "清除$label",
                    tint = labelColor
                )
            }
        }
    }
}

private fun LocalDate.toUtcMillis(): Long =
    atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toLocalDateUtc(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Preview(showBackground = true)
@Composable
private fun TaskTimeCardPreview() {
    ToDoTheme {
        var dueAt by remember { mutableStateOf<LocalDateTime?>(LocalDateTime.now().plusDays(1)) }
        var remindAt by remember { mutableStateOf<LocalDateTime?>(null) }
        TaskTimeCard(
            dueAt = dueAt,
            remindAt = remindAt,
            onDueAtChange = { dueAt = it },
            onRemindAtChange = { remindAt = it },
            modifier = Modifier.padding(AppSpacing.pageHorizontal)
        )
    }
}

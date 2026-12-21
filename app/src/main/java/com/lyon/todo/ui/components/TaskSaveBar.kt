package com.lyon.todo.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.lyon.todo.ui.theme.AppSizes
import com.lyon.todo.ui.theme.AppSpacing
import com.lyon.todo.ui.theme.ToDoTheme

/**
 * 表单页底部保存栏，放在 Scaffold 的 bottomBar。
 * 背景延伸到系统导航栏，按钮避开导航栏；键盘避让由所在 Scaffold 的 imePadding 处理。
 */
@Composable
fun TaskSaveBar(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppSpacing.pageHorizontal, vertical = AppSpacing.itemPadding)
        ) {
            Button(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = AppSizes.minTouchTarget)
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun TaskSaveBarPreview() {
    ToDoTheme {
        TaskSaveBar(text = "保存任务", onClick = {})
    }
}

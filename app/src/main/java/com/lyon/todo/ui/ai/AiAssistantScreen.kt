package com.lyon.todo.ui.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lyon.todo.data.remote.ParsedTaskDraft
import com.lyon.todo.model.Priority
import com.lyon.todo.ui.components.CategorySelector
import com.lyon.todo.ui.components.DateTimeField
import com.lyon.todo.ui.components.PrioritySelector
import java.time.LocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    onBack: () -> Unit,
    onManualCreate: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AiViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.saved) {
        if (uiState.saved) onBack()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text("AI 助手") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!uiState.isConfigured) {
                UnconfiguredCard(onManualCreate = onManualCreate)
            }
            InputCard(
                input = uiState.input,
                isLoading = uiState.isLoading,
                onInputChange = viewModel::onInputChange,
                onParse = viewModel::parse
            )
            uiState.error?.let { error ->
                ErrorCard(
                    message = error,
                    onManualCreate = onManualCreate,
                    onRetry = viewModel::parse
                )
            }
            uiState.draft?.let { draft ->
                DraftCard(
                    draft = draft,
                    categories = categories,
                    onTitleChange = viewModel::onDraftTitleChange,
                    onDescriptionChange = viewModel::onDraftDescriptionChange,
                    onCategoryChange = viewModel::onDraftCategoryChange,
                    onPriorityChange = viewModel::onDraftPriorityChange,
                    onDueAtChange = viewModel::onDraftDueAtChange,
                    onRemindAtChange = viewModel::onDraftRemindAtChange,
                    onCreateCategory = viewModel::onCreateDraftCategory,
                    onDismiss = viewModel::dismissDraft,
                    onSave = viewModel::saveDraft
                )
            }
        }
    }
}

@Composable
private fun UnconfiguredCard(onManualCreate: () -> Unit) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "AI 服务未配置：请在 local.properties 中填写 AI_BASE_URL、AI_API_KEY、AI_MODEL 后重新构建。你仍然可以手动创建任务。",
                style = MaterialTheme.typography.bodyMedium
            )
            Button(onClick = onManualCreate) {
                Text("手动创建任务")
            }
        }
    }
}

@Composable
private fun InputCard(
    input: String,
    isLoading: Boolean,
    onInputChange: (String) -> Unit,
    onParse: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                label = { Text("用自然语言描述任务") },
                placeholder = {
                    Text("明天下午三点完成 Java 实验报告，优先级高，提前半小时提醒我。")
                },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            if (isLoading) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text("AI 正在解析…", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Button(
                    onClick = onParse,
                    enabled = input.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("解析")
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onManualCreate: () -> Unit,
    onRetry: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onManualCreate) {
                    Text("手动创建任务")
                }
                TextButton(onClick = onRetry) {
                    Text("重试")
                }
            }
        }
    }
}

@Composable
private fun DraftCard(
    draft: ParsedTaskDraft,
    categories: List<String>,
    onTitleChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onPriorityChange: (Priority) -> Unit,
    onDueAtChange: (LocalDateTime?) -> Unit,
    onRemindAtChange: (LocalDateTime?) -> Unit,
    onCreateCategory: (String) -> Unit,
    onDismiss: () -> Unit,
    onSave: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "解析结果（请确认后保存）",
                style = MaterialTheme.typography.titleMedium
            )
            if (draft.needsConfirmation) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "需要确认：${draft.clarification}",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
            OutlinedTextField(
                value = draft.title,
                onValueChange = onTitleChange,
                label = { Text("任务标题") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = draft.description,
                onValueChange = onDescriptionChange,
                label = { Text("描述") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "分类",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CategorySelector(
                    categories = categories,
                    selected = draft.category,
                    onSelect = onCategoryChange,
                    onCreateCategory = onCreateCategory
                )
            }
            PrioritySelector(
                selected = draft.priority,
                onSelect = onPriorityChange
            )
            DateTimeField(
                label = "截止时间",
                value = draft.dueAt,
                onChange = onDueAtChange
            )
            DateTimeField(
                label = "提醒时间",
                value = draft.remindAt,
                onChange = onRemindAtChange
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) {
                    Text("放弃")
                }
                Button(onClick = onSave) {
                    Text("确认保存")
                }
            }
        }
    }
}

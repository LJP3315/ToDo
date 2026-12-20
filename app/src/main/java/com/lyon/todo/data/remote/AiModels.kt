package com.lyon.todo.data.remote

import com.lyon.todo.model.Category
import com.lyon.todo.model.Priority
import kotlinx.serialization.Serializable
import java.time.LocalDateTime

/** AI 解析出的任务草稿：可编辑、可放弃，不落库 */
data class ParsedTaskDraft(
    val title: String,
    val description: String = "",
    val category: String = Category.DEFAULT,
    val priority: Priority = Priority.MEDIUM,
    val dueAt: LocalDateTime? = null,
    val remindAt: LocalDateTime? = null,
    val needsConfirmation: Boolean = false,
    val clarification: String = ""
)

class AiException(message: String) : Exception(message)

/** AI 规划出的一条时间安排建议 */
data class PlanItem(
    val title: String,
    val startAt: LocalDateTime,
    val endAt: LocalDateTime,
    val reason: String = ""
)

/** AI 规划结果：items 可能为空（此时 note 说明原因） */
data class PlanSuggestion(
    val items: List<PlanItem> = emptyList(),
    val note: String = ""
)

// 内部 DTO（internal，M7 复用）
@Serializable
internal data class ChatMessage(val role: String, val content: String)

@Serializable
internal data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double = 0.2
)

@Serializable
internal data class ChatResponse(val choices: List<ChatChoice> = emptyList())

@Serializable
internal data class ChatChoice(val message: ChatMessage? = null)

@Serializable
internal data class ParsedTaskDto(
    val title: String? = null,
    val description: String? = null,
    val category: String? = null,
    val priority: String? = null,
    val dueAt: String? = null,
    val remindAt: String? = null,
    val needsConfirmation: Boolean = false,
    val clarification: String? = null
)

@Serializable
internal data class PlanItemDto(
    val title: String? = null,
    val startAt: String? = null,
    val endAt: String? = null,
    val reason: String? = null
)

@Serializable
internal data class PlanDto(
    val items: List<PlanItemDto> = emptyList(),
    val note: String? = null
)

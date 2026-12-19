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

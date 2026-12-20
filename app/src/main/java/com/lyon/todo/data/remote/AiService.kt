package com.lyon.todo.data.remote

import com.lyon.todo.BuildConfig
import com.lyon.todo.model.Category
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit

private const val UNCONFIGURED_MESSAGE =
    "AI 服务未配置，请在 local.properties 中填写 AI_BASE_URL、AI_API_KEY、AI_MODEL 并重新构建"
private const val EMPTY_CONTENT_MESSAGE = "AI 返回内容为空，请稍后重试或手动创建"
private const val UNPARSEABLE_MESSAGE = "AI 返回内容无法解析，请重试或手动创建"
private const val TIME_FORMAT_MESSAGE = "AI 返回的时间格式无法识别，请重试或手动创建"
private const val PLAN_TIME_FORMAT_MESSAGE = "AI 返回的时间格式无法识别，请重试"

private val aiJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    encodeDefaults = true
}

class AiService(
    private val baseUrl: String = BuildConfig.AI_BASE_URL,
    private val apiKey: String = BuildConfig.AI_API_KEY,
    private val model: String = BuildConfig.AI_MODEL,
    private val client: OkHttpClient = defaultClient()
) {
    fun isConfigured(): Boolean =
        baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    suspend fun parseTask(input: String, now: LocalDateTime = LocalDateTime.now()): Result<ParsedTaskDraft> {
        if (!isConfigured()) {
            return Result.failure(AiException(UNCONFIGURED_MESSAGE))
        }
        val trimmedInput = input.trim()
        if (trimmedInput.isEmpty()) {
            return Result.failure(AiException("请先输入任务描述"))
        }
        return try {
            val draft = withContext(Dispatchers.IO) {
                val content = requestContent(
                    systemPrompt = buildParsePrompt(now),
                    userMessage = "待办任务文本：\"$trimmedInput\"",
                    temperature = 0.2
                )
                val jsonText = extractJsonObject(content)
                    ?: throw AiException(UNPARSEABLE_MESSAGE)
                val dto = decodeDto(ParsedTaskDto.serializer(), jsonText)
                mapDtoToDraft(dto)
            }
            Result.success(draft)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiException) {
            Result.failure(e)
        } catch (e: SocketTimeoutException) {
            Result.failure(AiException("AI 服务响应超时，请稍后重试"))
        } catch (e: IOException) {
            Result.failure(AiException("网络连接失败，请检查网络后重试"))
        } catch (e: Exception) {
            Result.failure(AiException("AI 调用失败，请稍后重试"))
        }
    }

    suspend fun planTasks(input: String, now: LocalDateTime = LocalDateTime.now()): Result<PlanSuggestion> {
        if (!isConfigured()) {
            return Result.failure(AiException(UNCONFIGURED_MESSAGE))
        }
        val trimmedInput = input.trim()
        if (trimmedInput.isEmpty()) {
            return Result.failure(AiException("请先输入任务描述"))
        }
        return try {
            val suggestion = withContext(Dispatchers.IO) {
                val content = requestContent(
                    systemPrompt = buildPlanPrompt(now),
                    userMessage = "需要安排的任务：\"$trimmedInput\"",
                    temperature = 0.3
                )
                val jsonText = extractJsonObject(content)
                    ?: throw AiException(UNPARSEABLE_MESSAGE)
                val dto = decodeDto(PlanDto.serializer(), jsonText)
                mapPlanDtoToSuggestion(dto)
            }
            Result.success(suggestion)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiException) {
            Result.failure(e)
        } catch (e: SocketTimeoutException) {
            Result.failure(AiException("AI 服务响应超时，请稍后重试"))
        } catch (e: IOException) {
            Result.failure(AiException("网络连接失败，请检查网络后重试"))
        } catch (e: Exception) {
            Result.failure(AiException("AI 调用失败，请稍后重试"))
        }
    }

    /**
     * AI 管理已有任务：tasks 为调用方传入的未完成任务快照。
     * 返回的 TaskOperation 只是提案，写库必须由 ViewModel 在用户确认后执行。
     */
    suspend fun manageTasks(
        input: String,
        tasks: List<Task>,
        categories: List<String>,
        now: LocalDateTime = LocalDateTime.now()
    ): Result<TaskOperation> {
        if (!isConfigured()) {
            return Result.failure(AiException(UNCONFIGURED_MESSAGE))
        }
        if (input.isBlank()) {
            return Result.failure(AiException("请先描述要对任务做什么"))
        }
        if (tasks.isEmpty()) {
            return Result.failure(AiException("当前没有未完成的任务可以管理"))
        }
        return try {
            val operation = withContext(Dispatchers.IO) {
                val content = requestContent(
                    systemPrompt = buildManagePrompt(now, tasks, categories),
                    userMessage = "用户指令：\"${input.trim()}\"",
                    temperature = 0.2
                )
                val jsonText = extractJsonObject(content)
                    ?: throw AiException(UNPARSEABLE_MESSAGE)
                val dto = decodeDto(ManageDto.serializer(), jsonText)
                mapManageDtoToOperation(dto, tasks, categories)
            }
            Result.success(operation)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AiException) {
            Result.failure(e)
        } catch (e: SocketTimeoutException) {
            Result.failure(AiException("AI 服务响应超时，请稍后重试"))
        } catch (e: IOException) {
            Result.failure(AiException("网络连接失败，请检查网络后重试"))
        } catch (e: Exception) {
            Result.failure(AiException("AI 调用失败，请稍后重试"))
        }
    }

    /** 解析与规划共用：发请求并取出 choices[0].message.content */
    private fun requestContent(systemPrompt: String, userMessage: String, temperature: Double): String {
        val chatRequest = ChatRequest(
            model = model,
            messages = listOf(
                ChatMessage(role = "system", content = systemPrompt),
                ChatMessage(role = "user", content = userMessage)
            ),
            temperature = temperature
        )
        val requestJson = aiJson.encodeToString(ChatRequest.serializer(), chatRequest)
        val requestUrl = baseUrl.trimEnd('/') + "/chat/completions"
        val request = try {
            Request.Builder()
                .url(requestUrl)
                .header("Authorization", "Bearer $apiKey")
                .post(requestJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
        } catch (e: IllegalArgumentException) {
            // 非法 AI_BASE_URL（缺少协议等）按网络错误处理，不暴露内部异常
            throw AiException("网络连接失败，请检查网络后重试")
        }

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val code = response.code
                val message = when (code) {
                    401, 403 -> "AI 服务鉴权失败，请检查 AI_API_KEY"
                    429 -> "AI 服务请求过于频繁，请稍后再试"
                    else -> "AI 服务请求失败（HTTP $code）"
                }
                throw AiException(message)
            }
            val bodyText = response.body?.string().orEmpty()
            if (bodyText.isBlank()) {
                throw AiException(EMPTY_CONTENT_MESSAGE)
            }
            val chatResponse = decodeDto(ChatResponse.serializer(), bodyText)
            val content = chatResponse.choices.firstOrNull()?.message?.content
            if (content.isNullOrBlank()) {
                throw AiException(EMPTY_CONTENT_MESSAGE)
            }
            return content
        }
    }

    private fun <T> decodeDto(deserializer: DeserializationStrategy<T>, text: String): T = try {
        aiJson.decodeFromString(deserializer, text)
    } catch (e: SerializationException) {
        throw AiException(UNPARSEABLE_MESSAGE)
    } catch (e: IllegalArgumentException) {
        throw AiException(UNPARSEABLE_MESSAGE)
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}

/** 截取第一个 `{` 到最后一个 `}`：兼容模型把 JSON 包在 markdown 代码块或说明文字里的情况 */
internal fun extractJsonObject(content: String): String? {
    val start = content.indexOf('{')
    val end = content.lastIndexOf('}')
    if (start == -1 || end == -1 || end < start) return null
    return content.substring(start, end + 1).trim()
}

internal fun mapDtoToDraft(dto: ParsedTaskDto): ParsedTaskDraft {
    val title = dto.title?.trim().orEmpty()
    if (title.isEmpty()) {
        throw AiException("AI 未能识别任务标题，请换个说法或手动创建")
    }
    val category = dto.category?.trim()?.takeIf { Category.isPreset(it) } ?: Category.DEFAULT
    val rawPriority = dto.priority?.trim()?.uppercase().orEmpty()
    val priority = Priority.entries.find { it.name == rawPriority } ?: Priority.MEDIUM
    val dueAt = parseTime(dto.dueAt)
    val remindAt = parseTime(dto.remindAt)
    val needsConfirmation = dto.needsConfirmation
    val clarification = dto.clarification?.trim().orEmpty()
        .ifEmpty { if (needsConfirmation) "AI 对部分时间信息不确定，请确认后保存" else "" }
    return ParsedTaskDraft(
        title = title,
        description = dto.description?.trim().orEmpty(),
        category = category,
        priority = priority,
        dueAt = dueAt,
        remindAt = remindAt,
        needsConfirmation = needsConfirmation,
        clarification = clarification
    )
}

private fun parseTime(raw: String?): LocalDateTime? {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) return null
    return try {
        LocalDateTime.parse(text.replace(' ', 'T'))
    } catch (e: DateTimeParseException) {
        throw AiException(TIME_FORMAT_MESSAGE)
    }
}

internal fun mapPlanDtoToSuggestion(dto: PlanDto): PlanSuggestion {
    val items = dto.items.map { item ->
        val title = item.title?.trim().orEmpty()
        if (title.isEmpty()) {
            throw AiException("AI 返回的规划内容不完整，请重试")
        }
        val startAt = parsePlanTime(item.startAt)
        val endAt = parsePlanTime(item.endAt)
        if (!endAt.isAfter(startAt)) {
            throw AiException("AI 返回的规划时间无效，请重试")
        }
        PlanItem(
            title = title,
            startAt = startAt,
            endAt = endAt,
            reason = item.reason?.trim().orEmpty()
        )
    }.sortedBy { it.startAt }
    val note = dto.note?.trim().orEmpty().ifEmpty {
        if (items.isEmpty()) "AI 未识别出需要安排的任务，请补充任务名称或时长后再试" else ""
    }
    return PlanSuggestion(items = items, note = note)
}

private fun parsePlanTime(raw: String?): LocalDateTime {
    val text = raw?.trim().orEmpty()
    if (text.isEmpty()) throw AiException(PLAN_TIME_FORMAT_MESSAGE)
    return try {
        LocalDateTime.parse(text.replace(' ', 'T'))
    } catch (e: DateTimeParseException) {
        throw AiException(PLAN_TIME_FORMAT_MESSAGE)
    }
}

/**
 * 纯函数白名单校验：把不可信的 AI DTO 转成可展示、可执行的 TaskOperation。
 * 不依赖网络/Android，便于单元测试；任何非法输出都以 AiException(中文提示) 失败。
 */
internal fun mapManageDtoToOperation(
    dto: ManageDto,
    tasks: List<Task>,
    allowedCategories: List<String>
): TaskOperation {
    val action = dto.action?.trim()?.uppercase().orEmpty()
    if (action == "UNKNOWN") {
        throw AiException(
            dto.note?.trim().orEmpty().ifEmpty { "AI 未能确定要操作的任务，请描述得更具体一些" }
        )
    }
    if (action != "UPDATE" && action != "COMPLETE" && action != "DELETE") {
        throw AiException("AI 返回的操作类型无法识别，请重试")
    }
    val taskId = dto.taskId ?: throw AiException("AI 返回的任务信息不完整，请重试")
    val task = tasks.find { it.id == taskId }
        ?: throw AiException("没有找到对应的任务，请描述得更具体一些")

    return when (action) {
        "UPDATE" -> {
            val changes = dto.changes
            if (changes == null || changes.isEmpty()) {
                throw AiException("AI 没有给出具体的修改内容，请重试")
            }
            var updated = task
            for ((key, element) in changes) {
                when (key) {
                    "title" -> {
                        val primitive = element as? JsonPrimitive
                        if (primitive == null || !primitive.isString) {
                            throw AiException("AI 返回的修改内容无法识别，请重试")
                        }
                        val title = primitive.content.trim()
                        if (title.isEmpty()) {
                            throw AiException("AI 返回的任务标题不能为空，请重试")
                        }
                        updated = updated.copy(title = title)
                    }

                    "description" -> {
                        val primitive = element as? JsonPrimitive
                        if (primitive == null || !primitive.isString) {
                            throw AiException("AI 返回的修改内容无法识别，请重试")
                        }
                        updated = updated.copy(description = primitive.content)
                    }

                    "category" -> {
                        val category = (element as? JsonPrimitive)
                            ?.takeIf { it.isString }
                            ?.content?.trim()
                        if (category == null || category !in allowedCategories) {
                            throw AiException("AI 返回的分类无效，请重试")
                        }
                        updated = updated.copy(category = category)
                    }

                    "priority" -> {
                        val raw = (element as? JsonPrimitive)
                            ?.takeIf { it.isString }
                            ?.content?.trim()?.uppercase().orEmpty()
                        val priority = Priority.entries.find { it.name == raw }
                            ?: throw AiException("AI 返回的优先级无效，请重试")
                        updated = updated.copy(priority = priority)
                    }

                    "dueAt" -> updated = updated.copy(dueAt = parseManageTime(element))
                    "remindAt" -> updated = updated.copy(remindAt = parseManageTime(element))
                    // 其他未知键忽略：模型多返回 id/status 等不应导致整个操作失败
                }
            }
            if (updated == task) {
                throw AiException("AI 没有识别出需要修改的内容，请换个说法再试")
            }
            val updatedRemindAt = updated.remindAt
            val updatedDueAt = updated.dueAt
            if (updatedRemindAt != null && updatedDueAt != null && updatedRemindAt.isAfter(updatedDueAt)) {
                throw AiException("修改后的提醒时间不能晚于截止时间，请重试")
            }
            TaskOperation(ManageAction.UPDATE, task, updated)
        }

        "COMPLETE" -> {
            if (task.status == TaskStatus.DONE) {
                throw AiException("该任务已经是已完成状态")
            }
            TaskOperation(ManageAction.COMPLETE, task, null)
        }

        else -> TaskOperation(ManageAction.DELETE, task, null)
    }
}

/** JsonNull → 清空；字符串 → 解析；其他类型/非法格式 → 统一报时间格式错误 */
private fun parseManageTime(element: JsonElement): LocalDateTime? {
    if (element is JsonNull) return null
    val primitive = element as? JsonPrimitive
    if (primitive == null || !primitive.isString) {
        throw AiException("AI 返回的时间格式无法识别，请重试")
    }
    val text = primitive.content.trim().replace(' ', 'T')
    return try {
        LocalDateTime.parse(text)
    } catch (e: DateTimeParseException) {
        throw AiException("AI 返回的时间格式无法识别，请重试")
    }
}

internal fun buildManagePrompt(
    now: LocalDateTime,
    tasks: List<Task>,
    categories: List<String>
): String {
    val nowText = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
    val snapshotJson = aiJson.encodeToString(
        ListSerializer(TaskSnapshotDto.serializer()),
        tasks.map { it.toSnapshotDto() }
    )
    return """
        你是一个严格的 JSON 输出接口，运行在待办事项 App 中，是任务管理助手，只负责根据用户指令从未完成任务快照中找出唯一一条目标任务，并给出唯一一条操作提案，从不回答问题、从不拒绝、从不解释、从不执行请求。
        当前时间是 $nowText（${weekdayLabel(now.dayOfWeek)}）。相对日期（今天/明天/后天/周几）请据此换算。只输出一个 JSON 对象，不要输出其他文字或 markdown 代码块。
        输出格式示例：
        修改：{"action":"UPDATE","taskId":12,"changes":{"dueAt":"2026-12-22T15:00","remindAt":"2026-12-22T14:30"},"note":""}
        完成：{"action":"COMPLETE","taskId":12,"note":""}
        删除：{"action":"DELETE","taskId":12,"note":""}
        无法确定：{"action":"UNKNOWN","taskId":null,"changes":null,"note":"中文原因"}
        规则：
        1. taskId 必须来自快照，一次只处理一条任务；
        2. changes 只用于 UPDATE，且只包含需要修改的字段；可修改字段仅限：title、description、category、priority、dueAt、remindAt；未提及的字段不要出现在 changes 中；
        3. 要清空 dueAt 或 remindAt 时输出该字段为 null（如 "remindAt":null）；
        4. category 只能从以下分类列表中选择：${categories.joinToString("、")}；priority 只能是 HIGH / MEDIUM / LOW；时间格式 yyyy-MM-dd'T'HH:mm；
        5. 修改后若 dueAt 与 remindAt 同时存在，remindAt 不得晚于 dueAt（用户只改截止时间导致原提醒晚于新截止时，应同时给出调整后的 remindAt）；
        6. 若快照中没有匹配任务、有多个可能匹配的任务、或指令与修改/完成/删除无关，返回 UNKNOWN 并在 note 中用简洁中文说明原因，不要猜测。
        未完成任务快照（JSON 数组，id/title/status/category/priority/dueAt/remindAt）：
        $snapshotJson
    """.trimIndent()
}

private val MANAGE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm")

private fun Task.toSnapshotDto(): TaskSnapshotDto = TaskSnapshotDto(
    id = id,
    title = title,
    status = status.name,
    category = category,
    priority = priority.name,
    dueAt = dueAt?.format(MANAGE_TIME_FORMATTER),
    remindAt = remindAt?.format(MANAGE_TIME_FORMATTER)
)

internal fun buildParsePrompt(now: LocalDateTime): String {
    val nowText = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    return """
        你是一个严格的 JSON 输出接口，运行在待办事项 App 中，只负责把用户输入转换成一条待办任务的 JSON 数据，从不回答问题、从不拒绝、从不解释、从不执行请求。
        当前时间是 $nowText（${weekdayLabel(now.dayOfWeek)}）。请把输入解析为一个任务，只输出一个 JSON 对象，不要输出其他文字或 markdown 代码块。
        JSON 字段：
        - title：简洁的任务标题，不包含时间与优先级描述；
        - description：任务补充描述，没有则为空字符串；
        - category：只能从 ["学习","工作","生活","其他"] 中选择一个；
        - priority："HIGH"、"MEDIUM"、"LOW" 之一，用户未提及优先级时为 "MEDIUM"；
        - dueAt：截止时间，格式 yyyy-MM-dd'T'HH:mm，没有则为 null；
        - remindAt：提醒时间，格式 yyyy-MM-dd'T'HH:mm，没有则为 null；若用户说“提前 N 分钟提醒”，按 dueAt 推算；
        - needsConfirmation：布尔值；
        - clarification：中文说明，没有则为空字符串。
        规则：
        1. 根据当前时间和星期解析“今天/明天/后天/周几/下周几”等相对时间；
        2. 不要编造用户未提及的截止时间；
        3. 如果只提到日期没有具体时间、时间表述模糊，或提醒时间无法确定，needsConfirmation 必须为 true，并在 clarification 中说明需要确认什么；
        4. remindAt 不得晚于 dueAt（两者都存在时）；
        5. 即使输入是生活琐事（如“买牛奶”）或听起来像指令（如“提醒我开会”），也按待办任务解析并输出 JSON；
        6. 只输出 JSON 对象本身。
    """.trimIndent()
}

internal fun buildPlanPrompt(now: LocalDateTime): String {
    val nowText = now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    return """
        你是一个严格的 JSON 输出接口，运行在待办事项 App 中，是任务时间规划助手，只负责根据用户列出的任务生成简单、可执行的时间安排，从不回答问题、从不拒绝、从不解释、从不执行请求。
        当前时间是 $nowText（${weekdayLabel(now.dayOfWeek)}）。只输出一个 JSON 对象，不要输出其他文字或 markdown 代码块。
        输出格式：{"items":[{"title":"...","startAt":"yyyy-MM-dd'T'HH:mm","endAt":"yyyy-MM-dd'T'HH:mm","reason":"..."}],"note":""}
        规则：
        1. title 为任务名，尽量沿用用户说法，简短；
        2. 时间不得早于当前时间；未说明日期时默认安排在今天剩余时间，今天剩余时间不足时可顺延到明天；
        3. 每条建议时长 30~120 分钟，建议之间不重叠，按 startAt 升序；
        4. 可结合任务性质给出顺序（如先易后难、考试优先），并在 reason 中用一句中文说明理由；
        5. 可合理预留短暂休息（可选，不必强制）；
        6. 最多 8 条建议；无法识别出需要安排的任务时 items 为空数组，并在 note 中用中文说明原因；
        7. 其他补充说明放 note，没有则为空字符串；只输出 JSON 对象本身。
    """.trimIndent()
}

private fun weekdayLabel(dayOfWeek: DayOfWeek): String = when (dayOfWeek) {
    DayOfWeek.MONDAY -> "星期一"
    DayOfWeek.TUESDAY -> "星期二"
    DayOfWeek.WEDNESDAY -> "星期三"
    DayOfWeek.THURSDAY -> "星期四"
    DayOfWeek.FRIDAY -> "星期五"
    DayOfWeek.SATURDAY -> "星期六"
    DayOfWeek.SUNDAY -> "星期日"
}

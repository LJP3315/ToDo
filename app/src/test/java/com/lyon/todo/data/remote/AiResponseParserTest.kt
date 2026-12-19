package com.lyon.todo.data.remote

import com.lyon.todo.model.Category
import com.lyon.todo.model.Priority
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDateTime

class AiResponseParserTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Test
    fun extractJsonObject_plainJson_returnsSame() {
        val content = """{"title":"写报告","priority":"HIGH"}"""
        assertEquals(content, extractJsonObject(content))
    }

    @Test
    fun extractJsonObject_markdownWrapped_returnsInnerObject() {
        val content = """
            好的，解析结果如下：
            ```json
            {"title":"写报告","dueAt":null}
            ```
            请确认。
        """.trimIndent()
        assertEquals("""{"title":"写报告","dueAt":null}""", extractJsonObject(content))
    }

    @Test
    fun extractJsonObject_noBraces_returnsNull() {
        assertNull(extractJsonObject("抱歉，我无法解析"))
    }

    @Test
    fun extractJsonObject_missingClosingBrace_returnsNull() {
        assertNull(extractJsonObject("""{"title":"写报告""""))
    }

    @Test
    fun mapDtoToDraft_allFieldsValid_mapsAll() {
        val draft = mapDtoToDraft(
            ParsedTaskDto(
                title = "  完成 Java 实验报告  ",
                description = "  第三章  ",
                category = "学习",
                priority = "high",
                dueAt = "2026-12-20 15:00",
                remindAt = "2026-12-20T14:30",
                needsConfirmation = false,
                clarification = ""
            )
        )
        assertEquals("完成 Java 实验报告", draft.title)
        assertEquals("第三章", draft.description)
        assertEquals("学习", draft.category)
        assertEquals(Priority.HIGH, draft.priority)
        assertEquals(LocalDateTime.of(2026, 12, 20, 15, 0), draft.dueAt)
        assertEquals(LocalDateTime.of(2026, 12, 20, 14, 30), draft.remindAt)
        assertEquals(false, draft.needsConfirmation)
        assertEquals("", draft.clarification)
    }

    @Test
    fun mapDtoToDraft_emptyTitle_throwsAiException() {
        val error = assertThrows(AiException::class.java) {
            mapDtoToDraft(ParsedTaskDto(title = "   "))
        }
        assertEquals("AI 未能识别任务标题，请换个说法或手动创建", error.message)
    }

    @Test
    fun mapDtoToDraft_unknownCategoryAndPriority_fallsBackToDefaults() {
        val draft = mapDtoToDraft(
            ParsedTaskDto(
                title = "买牛奶",
                category = "运动",
                priority = "URGENT"
            )
        )
        assertEquals(Category.DEFAULT, draft.category)
        assertEquals(Priority.MEDIUM, draft.priority)
        assertNull(draft.dueAt)
        assertNull(draft.remindAt)
    }

    @Test
    fun mapDtoToDraft_blankTimes_becomeNull() {
        val draft = mapDtoToDraft(
            ParsedTaskDto(
                title = "整理桌面",
                dueAt = "  ",
                remindAt = null
            )
        )
        assertNull(draft.dueAt)
        assertNull(draft.remindAt)
    }

    @Test
    fun mapDtoToDraft_invalidTime_throwsAiException() {
        val error = assertThrows(AiException::class.java) {
            mapDtoToDraft(ParsedTaskDto(title = "开会", dueAt = "明天下午三点"))
        }
        assertEquals("AI 返回的时间格式无法识别，请重试或手动创建", error.message)
    }

    @Test
    fun mapDtoToDraft_needsConfirmationWithoutClarification_usesDefaultText() {
        val draft = mapDtoToDraft(
            ParsedTaskDto(
                title = "交报告",
                needsConfirmation = true,
                clarification = "  "
            )
        )
        assertEquals(true, draft.needsConfirmation)
        assertEquals("AI 对部分时间信息不确定，请确认后保存", draft.clarification)
    }

    @Test
    fun mapDtoToDraft_needsConfirmationWithClarification_keepsIt() {
        val draft = mapDtoToDraft(
            ParsedTaskDto(
                title = "交报告",
                needsConfirmation = true,
                clarification = " 未说明具体提交时间，请确认 "
            )
        )
        assertEquals("未说明具体提交时间，请确认", draft.clarification)
    }

    @Test
    fun decode_unknownFieldsAndNulls_areTolerated() {
        val content = """
            {
              "title": "开会",
              "dueAt": "2026-12-20T15:00",
              "remindAt": "2026-12-20T14:50",
              "category": "工作",
              "priority": "MEDIUM",
              "needsConfirmation": null,
              "extraField": {"nested": true}
            }
        """.trimIndent()
        val dto = json.decodeFromString(ParsedTaskDto.serializer(), content)
        val draft = mapDtoToDraft(dto)
        assertEquals("开会", draft.title)
        assertEquals("工作", draft.category)
        assertEquals(false, draft.needsConfirmation)
        assertEquals(LocalDateTime.of(2026, 12, 20, 15, 0), draft.dueAt)
        assertEquals(LocalDateTime.of(2026, 12, 20, 14, 50), draft.remindAt)
    }

    @Test
    fun chatRequest_serializesTemperatureAndRoles() {
        val request = ChatRequest(
            model = "test-model",
            messages = listOf(ChatMessage("system", "sys"), ChatMessage("user", "hi"))
        )
        val encoded = Json { encodeDefaults = true }.encodeToString(ChatRequest.serializer(), request)
        assertEquals(true, encoded.contains("\"temperature\":0.2"))
        assertEquals(true, encoded.contains("\"role\":\"system\""))
        assertEquals(true, encoded.contains("\"content\":\"hi\""))
        assertEquals(true, encoded.contains("\"model\":\"test-model\""))
    }

    @Test
    fun buildParsePrompt_containsNowAndWeekday() {
        val prompt = buildParsePrompt(LocalDateTime.of(2026, 12, 19, 10, 30))
        assertEquals(true, prompt.contains("2026-12-19 10:30"))
        assertEquals(true, prompt.contains("星期六"))
    }
}

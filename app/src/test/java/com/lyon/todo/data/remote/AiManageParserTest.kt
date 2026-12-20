package com.lyon.todo.data.remote

import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.LocalDateTime

class AiManageParserTest {

    private val categories = listOf("学习", "工作", "生活", "其他", "运动")

    private val original = Task(
        id = 12L,
        title = "Java 实验",
        description = "完成第三章",
        category = "学习",
        priority = Priority.MEDIUM,
        createdAt = LocalDateTime.of(2026, 12, 20, 9, 0),
        dueAt = LocalDateTime.of(2026, 12, 21, 15, 0),
        remindAt = LocalDateTime.of(2026, 12, 21, 14, 30),
        status = TaskStatus.TODO
    )

    private val tasks = listOf(
        original,
        Task(id = 13L, title = "英语作业", category = "学习", status = TaskStatus.IN_PROGRESS),
        Task(id = 14L, title = "复习", category = "学习", status = TaskStatus.DONE)
    )

    private fun dto(
        action: String? = "UPDATE",
        taskId: Long? = original.id,
        changes: kotlinx.serialization.json.JsonObject? = null,
        note: String? = null
    ) = ManageDto(action = action, taskId = taskId, changes = changes, note = note)

    @Test
    fun update_dueAtOnly_appliesAndKeepsOtherFields() {
        val operation = mapManageDtoToOperation(
            dto(changes = buildJsonObject { put("dueAt", "2026-12-22 15:00") }),
            tasks,
            categories
        )
        assertEquals(ManageAction.UPDATE, operation.action)
        assertEquals(original, operation.original)
        val updated = operation.updated!!
        assertEquals(LocalDateTime.of(2026, 12, 22, 15, 0), updated.dueAt)
        assertEquals(original.title, updated.title)
        assertEquals(original.remindAt, updated.remindAt)
    }

    @Test
    fun update_allSixFields_appliesAllAndPreservesIdentityFields() {
        val operation = mapManageDtoToOperation(
            dto(
                changes = buildJsonObject {
                    put("title", "Java 实验报告")
                    put("description", "完成第四章")
                    put("category", "工作")
                    put("priority", "HIGH")
                    put("dueAt", "2026-12-22T16:00")
                    put("remindAt", "2026-12-22T15:30")
                }
            ),
            tasks,
            categories
        )
        val updated = operation.updated!!
        assertEquals("Java 实验报告", updated.title)
        assertEquals("完成第四章", updated.description)
        assertEquals("工作", updated.category)
        assertEquals(Priority.HIGH, updated.priority)
        assertEquals(LocalDateTime.of(2026, 12, 22, 16, 0), updated.dueAt)
        assertEquals(LocalDateTime.of(2026, 12, 22, 15, 30), updated.remindAt)
        assertEquals(original.id, updated.id)
        assertEquals(original.status, updated.status)
        assertEquals(original.createdAt, updated.createdAt)
        assertEquals(original.completedAt, updated.completedAt)
    }

    @Test
    fun update_remindAtJsonNull_clearsReminder() {
        val operation = mapManageDtoToOperation(
            dto(changes = buildJsonObject { put("remindAt", JsonNull) }),
            tasks,
            categories
        )
        assertNull(operation.updated!!.remindAt)
        assertEquals(original.dueAt, operation.updated.dueAt)
    }

    @Test
    fun update_missingOrEmptyChanges_throws() {
        val missing = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(dto(changes = null), tasks, categories)
        }
        assertEquals("AI 没有给出具体的修改内容，请重试", missing.message)

        val empty = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(dto(changes = buildJsonObject { }), tasks, categories)
        }
        assertEquals("AI 没有给出具体的修改内容，请重试", empty.message)
    }

    @Test
    fun update_sameValue_throwsNoChange() {
        val error = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(
                dto(changes = buildJsonObject { put("title", original.title) }),
                tasks,
                categories
            )
        }
        assertEquals("AI 没有识别出需要修改的内容，请换个说法再试", error.message)
    }

    @Test
    fun update_unknownKeyWithKnownKey_ignoresUnknownAndAppliesKnown() {
        val operation = mapManageDtoToOperation(
            dto(
                changes = buildJsonObject {
                    put("id", 999L)
                    put("status", "DONE")
                    put("title", "Java 实验（改）")
                }
            ),
            tasks,
            categories
        )
        val updated = operation.updated!!
        assertEquals("Java 实验（改）", updated.title)
        assertEquals(original.id, updated.id)
        assertEquals(original.status, updated.status)
    }

    @Test
    fun update_blankOrNonStringTitle_throws() {
        val blank = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(
                dto(changes = buildJsonObject { put("title", "   ") }),
                tasks,
                categories
            )
        }
        assertEquals("AI 返回的任务标题不能为空，请重试", blank.message)

        val nonString = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(
                dto(changes = buildJsonObject { put("title", 123) }),
                tasks,
                categories
            )
        }
        assertEquals("AI 返回的修改内容无法识别，请重试", nonString.message)
    }

    @Test
    fun update_unknownCategory_throws() {
        val error = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(
                dto(changes = buildJsonObject { put("category", "运动") }),
                tasks,
                listOf("学习", "工作", "生活", "其他")
            )
        }
        assertEquals("AI 返回的分类无效，请重试", error.message)
    }

    @Test
    fun update_priorityInvalidOrLowercase_handlesBoth() {
        val invalid = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(
                dto(changes = buildJsonObject { put("priority", "URGENT") }),
                tasks,
                categories
            )
        }
        assertEquals("AI 返回的优先级无效，请重试", invalid.message)

        val lower = mapManageDtoToOperation(
            dto(changes = buildJsonObject { put("priority", "high") }),
            tasks,
            categories
        )
        assertEquals(Priority.HIGH, lower.updated!!.priority)
    }

    @Test
    fun update_invalidTimeFormat_throws() {
        val error = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(
                dto(changes = buildJsonObject { put("dueAt", "明天下午三点") }),
                tasks,
                categories
            )
        }
        assertEquals("AI 返回的时间格式无法识别，请重试", error.message)
    }

    @Test
    fun update_remindAfterDue_throws() {
        val error = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(
                dto(changes = buildJsonObject { put("dueAt", "2026-12-21T14:00") }),
                tasks,
                categories
            )
        }
        assertEquals("修改后的提醒时间不能晚于截止时间，请重试", error.message)
    }

    @Test
    fun complete_normalAndAlreadyDone_handlesBoth() {
        val operation = mapManageDtoToOperation(
            dto(action = "complete", taskId = 13L),
            tasks,
            categories
        )
        assertEquals(ManageAction.COMPLETE, operation.action)
        assertNull(operation.updated)
        assertEquals(13L, operation.original.id)

        val error = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(dto(action = "COMPLETE", taskId = 14L), tasks, categories)
        }
        assertEquals("该任务已经是已完成状态", error.message)
    }

    @Test
    fun delete_normal_returnsDeleteWithNoUpdated() {
        val operation = mapManageDtoToOperation(
            dto(action = "DELETE", taskId = 13L),
            tasks,
            categories
        )
        assertEquals(ManageAction.DELETE, operation.action)
        assertNull(operation.updated)
        assertEquals("英语作业", operation.original.title)
    }

    @Test
    fun unknown_withNoteOrBlank_throwsWithNoteOrDefault() {
        val withNote = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(
                dto(action = "UNKNOWN", taskId = null, note = " 匹配到多条任务，请说明是哪一条 "),
                tasks,
                categories
            )
        }
        assertEquals("匹配到多条任务，请说明是哪一条", withNote.message)

        val blankNote = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(
                dto(action = "UNKNOWN", taskId = null, note = "  "),
                tasks,
                categories
            )
        }
        assertEquals("AI 未能确定要操作的任务，请描述得更具体一些", blankNote.message)
    }

    @Test
    fun invalidTaskIdOrAction_throwsMatchingMessage() {
        val missingId = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(dto(action = "DELETE", taskId = null), tasks, categories)
        }
        assertEquals("AI 返回的任务信息不完整，请重试", missingId.message)

        val notFound = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(dto(action = "DELETE", taskId = 999L), tasks, categories)
        }
        assertEquals("没有找到对应的任务，请描述得更具体一些", notFound.message)

        val invalidAction = assertThrows(AiException::class.java) {
            mapManageDtoToOperation(dto(action = "ARCHIVE", taskId = 12L), tasks, categories)
        }
        assertEquals("AI 返回的操作类型无法识别，请重试", invalidAction.message)
    }
}

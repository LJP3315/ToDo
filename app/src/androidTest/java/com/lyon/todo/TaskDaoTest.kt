package com.lyon.todo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.lyon.todo.data.local.AppDatabase
import com.lyon.todo.data.local.TaskDao
import com.lyon.todo.model.Priority
import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class TaskDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: TaskDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.taskDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun insertAutoGeneratesIdsAndRoundTripsAllFields() = runBlocking {
        val dueAt = LocalDateTime.of(2028, 2, 29, 12, 0)
        val remindAt = LocalDateTime.of(2028, 2, 29, 11, 30)
        val original = Task(
            title = "完成 Java 实验报告",
            description = "第三、四章",
            category = "学习",
            priority = Priority.HIGH,
            createdAt = LocalDateTime.of(2026, 12, 19, 10, 0),
            dueAt = dueAt,
            remindAt = remindAt
        )

        val id1 = dao.insert(original)
        val id2 = dao.insert(original.copy(title = "第二个任务"))

        assertEquals(1L, id1)
        assertEquals(2L, id2)
        assertEquals(original.copy(id = id1), dao.getById(id1))
    }

    @Test
    fun observeAllOrdersByCreatedAtDescThenIdDesc() = runBlocking {
        val earlier = LocalDateTime.of(2026, 12, 19, 9, 0)
        val later = LocalDateTime.of(2026, 12, 19, 10, 0)
        val a = dao.insert(Task(title = "A", createdAt = earlier))
        val b = dao.insert(Task(title = "B", createdAt = later))
        val c = dao.insert(Task(title = "C", createdAt = later))

        assertEquals(listOf(c, b, a), dao.observeAll().first().map { it.id })
    }

    @Test
    fun updateChangesFieldsAndIgnoresMissingId() = runBlocking {
        val id = dao.insert(Task(title = "原标题"))
        val saved = dao.getById(id)!!

        dao.update(
            saved.copy(
                title = "新标题",
                priority = Priority.LOW,
                status = TaskStatus.DONE,
                completedAt = LocalDateTime.of(2026, 12, 19, 18, 0)
            )
        )
        val updated = dao.getById(id)!!
        assertEquals("新标题", updated.title)
        assertEquals(Priority.LOW, updated.priority)
        assertEquals(TaskStatus.DONE, updated.status)
        assertEquals(LocalDateTime.of(2026, 12, 19, 18, 0), updated.completedAt)

        // 不存在的 id：静默影响 0 行，不抛异常
        dao.update(Task(id = 999L, title = "不存在"))
        assertNull(dao.getById(999L))
    }

    @Test
    fun deleteByIdRemovesOnlyTarget() = runBlocking {
        val id1 = dao.insert(Task(title = "保留"))
        val id2 = dao.insert(Task(title = "删除"))

        dao.deleteById(id2)

        assertNull(dao.getById(id2))
        assertEquals(listOf(id1), dao.observeAll().first().map { it.id })
        assertTrue(dao.getById(id1) != null)
    }
}

package com.lyon.todo.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.lyon.todo.model.Task
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: Long): Task?

    /** 全量快照（非 Flow），应用启动/开机时重排提醒用 */
    @Query("SELECT * FROM tasks")
    suspend fun getAllOnce(): List<Task>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: Task): Long        // 返回自增主键

    @Update
    suspend fun update(task: Task)              // 返回受影响行数，可在实现里忽略

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** 删除自定义分类时将受影响任务批量改到默认分类，避免出现无主分类 */
    @Query("UPDATE tasks SET category = :newCategory WHERE category = :oldCategory")
    suspend fun reassignCategory(oldCategory: String, newCategory: String)
}

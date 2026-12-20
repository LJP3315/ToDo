package com.lyon.todo.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM custom_categories ORDER BY name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    /** 主键冲突时静默忽略，重复添加同名分类不会报错也不会产生重复行 */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CategoryEntity)

    @Query("DELETE FROM custom_categories WHERE name = :name")
    suspend fun deleteByName(name: String)
}

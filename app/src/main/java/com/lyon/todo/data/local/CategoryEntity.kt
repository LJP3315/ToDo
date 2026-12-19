package com.lyon.todo.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 自定义分类表；分类名即主键，天然保证不重复 */
@Entity(tableName = "custom_categories")
data class CategoryEntity(
    @PrimaryKey val name: String
)

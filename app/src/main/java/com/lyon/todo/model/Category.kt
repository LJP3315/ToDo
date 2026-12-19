package com.lyon.todo.model

object Category {
    const val DEFAULT = "其他"
    val PRESETS: List<String> = listOf("学习", "工作", "生活", "其他")

    fun isPreset(name: String): Boolean = name in PRESETS
}

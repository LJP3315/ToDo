package com.lyon.todo.ui.home

import com.lyon.todo.model.Task
import com.lyon.todo.model.TaskStatus
import java.time.LocalDateTime

enum class TaskGroup(val label: String) {
    OVERDUE("已逾期"),
    TODAY("今日待办"),
    IN_PROGRESS("进行中"),
    TODO("待开始"),
    DONE("已完成")
}

enum class StatusFilter(val label: String) {
    ALL("全部"),
    TODO("待开始"),
    IN_PROGRESS("进行中"),
    DONE("已完成"),
    OVERDUE("已逾期")
}

/**
 * 互斥分组，判断顺序决定归属：
 * 已完成永远不进逾期；今日待办优先于进行中。
 */
fun Task.groupFor(now: LocalDateTime = LocalDateTime.now()): TaskGroup = when {
    status == TaskStatus.DONE -> TaskGroup.DONE
    isOverdue(now) -> TaskGroup.OVERDUE
    dueAt?.toLocalDate() == now.toLocalDate() -> TaskGroup.TODAY
    status == TaskStatus.IN_PROGRESS -> TaskGroup.IN_PROGRESS
    else -> TaskGroup.TODO
}

/** 非已完成分组与平铺筛选列表：按 dueAt 升序，null 排最后 */
val dueAtAscending: Comparator<Task> =
    compareBy<Task> { it.dueAt == null }.thenBy { it.dueAt }

/** 已完成分组与"已完成"筛选：按 completedAt 降序，null 排最后 */
val completedAtDescending: Comparator<Task> =
    compareBy<Task> { it.completedAt == null }.thenByDescending { it.completedAt }

/** 分组内排序规则：DONE 按完成时间倒序，其余按截止时间正序 */
fun TaskGroup.taskComparator(): Comparator<Task> =
    if (this == TaskGroup.DONE) completedAtDescending else dueAtAscending

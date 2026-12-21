package com.lyon.todo.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** 间距规范：页面左右 16dp，模块之间 24dp，组内 8dp */
object AppSpacing {
    val pageHorizontal = 16.dp
    val section = 24.dp
    /** 卡片内边距 */
    val cardPadding = 16.dp
    val group = 8.dp
    val tight = 4.dp
    /** 最紧凑档位：关联最紧密的文本行之间 */
    val micro = 2.dp
    val itemPadding = 12.dp
}

/** 尺寸规范 */
object AppSizes {
    val minTouchTarget = 48.dp
    val priorityDot = 6.dp
    /** 列表底部留白：避免最后一张卡片被右下角 FAB 遮挡 */
    val fabClearance = 96.dp
    val borderWidth = 1.dp
    val iconSmall = 18.dp
    /** 底部导航栏图标 */
    val navIcon = 24.dp
    /** 输入区加载指示器 */
    val progressSize = 20.dp
    val progressStroke = 2.dp
}

/** 圆角规范：卡片与输入框 12dp，标签 8dp；主按钮胶囊形由 Material3 Button 默认提供 */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp), // OutlinedTextField 默认使用 extraSmall
    small = RoundedCornerShape(8.dp),       // FilterChip 等标签
    medium = RoundedCornerShape(12.dp),     // Card 卡片
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp)  // 56dp FAB 使用 28dp 圆角即为正圆
)

# M1 · 任务模型与基础 UI（task-model-ui）

> 前置里程碑：M0 ｜ 后续里程碑：M2 ｜ 文档状态：已验收（2026-12-19）
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 3、4、7 节

---

## 0. 一页速览

- **一句话目标**：定义完整的 `Task` 数据模型，并用 ViewModel + Compose 把一组示例任务展示成首页列表。
- **前置条件**：M0 已验收（工程可构建运行，`MainActivity` 显示启动占位页）。
- **交付物**：`Task` / `Priority` / `TaskStatus` / `Category` 模型；`TimeUtils` 及其单元测试；`HomeViewModel`（示例数据）；`HomeScreen` + `TaskItem`；`MainActivity` 改为显示首页。
- **不做什么**：不做增删改、不做导航、不接数据库、不加 Room 注解、不做分类筛选/状态管理/提醒/AI。

---

## 1. 开发目标

### 1.1 要解决的问题

1. 后续所有功能都围绕"任务"，需要一个**一次定义完整**的数据模型（字段覆盖整个需求文档，后续阶段不再改结构）。
2. 需要一个统一的时间格式化工具，避免每个页面各写一套日期格式。
3. 需要把"数据 → ViewModel → Compose UI"这条最基本的 MVVM 链路跑通（先用示例数据，不接存储）。
4. 需要搭出首页列表的基本视觉：任务标题、分类、优先级、截止时间、完成状态。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F1-1 | 引入 lifecycle 的 Compose 支持依赖（见 1.3） |
| F1-2 | 创建 `model/Task.kt`：`Priority`、`TaskStatus`、`Task`（全部字段） |
| F1-3 | 创建 `model/Category.kt`：预设分类与默认分类常量 |
| F1-4 | 创建 `util/TimeUtils.kt`：`formatDateTime`、`formatFull` |
| F1-5 | 创建 `TimeUtilsTest.kt` 单元测试并全部通过 |
| F1-6 | 创建 `HomeViewModel`：用 4 条示例任务暴露 `StateFlow<List<Task>>` |
| F1-7 | 创建 `TaskItem` 与 `HomeScreen`：列表展示、完成态样式、空列表状态 |
| F1-8 | 修改 `MainActivity`：首页取代 M0 占位页 |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 修改 | `gradle/libs.versions.toml`（新增 lifecycle compose 两个库，`lifecycleRuntimeKtx` 升到 2.9.0） |
| 修改 | `app/build.gradle.kts`（加两个 `implementation`） |
| 新增 | `app/src/main/java/com/lyon/todo/model/Task.kt` |
| 新增 | `app/src/main/java/com/lyon/todo/model/Category.kt` |
| 新增 | `app/src/main/java/com/lyon/todo/util/TimeUtils.kt` |
| 新增 | `app/src/main/java/com/lyon/todo/ui/home/HomeViewModel.kt` |
| 新增 | `app/src/main/java/com/lyon/todo/ui/home/TaskItem.kt` |
| 新增 | `app/src/main/java/com/lyon/todo/ui/home/HomeScreen.kt` |
| 新增 | `app/src/test/java/com/lyon/todo/util/TimeUtilsTest.kt` |
| 修改 | `app/src/main/java/com/lyon/todo/MainActivity.kt` |
| 只读 | `ui/theme/*`、`AndroidManifest.xml`、`res/*` |

### 1.4 本阶段不涉及

- 不创建 `TaskRepository`、`TodoApplication`、任何 DAO/数据库文件。
- 不添加 `@Entity` / `@PrimaryKey` 等 Room 注解（M3 才加）。
- 不做导航、不做编辑页/详情页、不实现任何按钮点击的写操作（Checkbox 为只读展示）。
- 不做首页分组、状态筛选、分类筛选、逾期高亮（M4）。
- 不涉及提醒与 AI。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| `data class`、`copy`、默认参数、命名参数 | 任务对象需要不可变、易复制、字段多 | `Task` 的 10 个字段全部带默认值（除 `title`），后续 `copy` 修改字段 |
| `enum class` 带属性 | 优先级/状态是有限集合，还要显示中文标签 | `Priority(val label)`、`TaskStatus(val label)` |
| Kotlin `object` 单例 | 无状态工具与常量集合 | `Category`、`TimeUtils` |
| `java.time.LocalDateTime` 与 `DateTimeFormatter` | 现代日期时间 API，可读、可运算 | 所有时间字段类型；格式化输出 |
| ViewModel | 跨重组保存页面状态，隔离 UI 与数据 | `HomeViewModel` 持有任务列表 |
| `StateFlow` / `MutableStateFlow` / `asStateFlow` | 可观察的状态容器，UI 自动刷新 | `HomeViewModel.tasks` |
| `collectAsStateWithLifecycle` | 生命周期安全地收集 Flow | `HomeScreen` 订阅 `tasks` |
| Compose 重组与 `remember` | 理解"状态变 → UI 自动更新" | 列表随 StateFlow 更新 |
| `LazyColumn` / `items(key = ...)` | 只组合可见项的高效列表 | 首页任务列表 |
| `Modifier` 与 `Scaffold` / `TopAppBar` | 页面骨架与布局修饰 | `HomeScreen` 页面结构 |
| 状态提升（state hoisting） | 组件只收数据与回调，便于复用与预览 | `TaskItem(task)` 无内部状态 |
| JUnit 单元测试 | 纯逻辑不依赖设备即可验证 | `TimeUtilsTest` |

---

## 3. 前置契约（M0 产出，不得破坏）

- 包名 `com.lyon.todo`；`ToDoTheme` 位于 `com.lyon.todo.ui.theme`。
- `MainActivity` 是唯一 LAUNCHER Activity，结构为 `setContent { ToDoTheme { ... } }`。
- 不新增 `architecture.md` 第 8 节之外的依赖。

---

## 4. 本阶段产出契约（后续阶段依赖，冻结）

### 4.1 `model/Task.kt`（字段一次定型，M2–M7 不再增删）

```kotlin
package com.lyon.todo.model

import java.time.LocalDateTime

enum class Priority(val label: String) {
    HIGH("高"), MEDIUM("中"), LOW("低")
}

enum class TaskStatus(val label: String) {
    TODO("待开始"), IN_PROGRESS("进行中"), DONE("已完成")
}

data class Task(
    val id: Long = 0L,                              // 0 = 尚未保存
    val title: String,
    val description: String = "",
    val category: String = Category.DEFAULT,
    val priority: Priority = Priority.MEDIUM,
    val createdAt: LocalDateTime = LocalDateTime.now(),
    val dueAt: LocalDateTime? = null,
    val remindAt: LocalDateTime? = null,
    val status: TaskStatus = TaskStatus.TODO,
    val completedAt: LocalDateTime? = null
)
```
> 本阶段**不加**任何 Room 注解；M3 只追加 `@Entity(tableName = "tasks")` 与 `@PrimaryKey(autoGenerate = true)`，字段与默认值不变。

### 4.2 `model/Category.kt`

```kotlin
package com.lyon.todo.model

object Category {
    const val DEFAULT = "其他"
    val PRESETS: List<String> = listOf("学习", "工作", "生活", "其他")
}
```

### 4.3 `util/TimeUtils.kt`

```kotlin
package com.lyon.todo.util

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object TimeUtils {
    /** null → "未设置"；今天 → "今天 HH:mm"；明天 → "明天 HH:mm"；其他 → "yyyy-MM-dd HH:mm" */
    fun formatDateTime(time: LocalDateTime?, now: LocalDateTime = LocalDateTime.now()): String

    /** null → "未设置"；否则 "yyyy-MM-dd HH:mm" */
    fun formatFull(time: LocalDateTime?): String
}
```
- 使用 24 小时制 `HH:mm`；`now` 参数只为可测试，UI 调用时使用默认值。

### 4.4 `ui/home/HomeViewModel.kt`

```kotlin
class HomeViewModel : ViewModel() {
    val tasks: StateFlow<List<Task>>   // M1：来自 MutableStateFlow(sampleTasks)
}
```
- 示例数据 4 条（**带注释 `// M1 示例数据，M2 接入仓库后移除`**），id 分别为 1、2、3、4：
  1. "完成 Java 实验报告"，学习，高，截止=明天 15:00，待开始
  2. "复习编译原理第三章"，学习，中，截止=今天 20:00，进行中
  3. "整理房间"，生活，低，无截止时间，待开始
  4. "提交操作系统课设文档"，工作，高，截止=昨天 18:00，已完成（`completedAt` 非空）
- M2 会把它改为 `AndroidViewModel` 并接入 `TaskRepository`；本阶段保持无参构造。

### 4.5 UI 组件签名

```kotlin
// ui/home/TaskItem.kt
@Composable
fun TaskItem(task: Task, modifier: Modifier = Modifier)

// ui/home/HomeScreen.kt
@Composable
fun HomeScreen(modifier: Modifier = Modifier, viewModel: HomeViewModel = viewModel())
```
- `HomeScreen` 在 M2 会增加导航回调参数，在 M6 会增加 `onOpenAi` 参数（扩展参数，不改变已有参数含义）。

### 4.6 `TaskItem` 展示规则（M1 版本）

| 元素 | 规则 |
|---|---|
| Checkbox | `checked = task.status == TaskStatus.DONE`，`onCheckedChange = null`（只读，M2 接交互） |
| 标题 | `task.title`；已完成时加删除线（`TextDecoration.LineThrough`）并降低透明度 |
| 标题行数 | 最多 2 行，超出省略号 |
| 信息行 | `分类 · 优先级 · 截止：{TimeUtils.formatDateTime(dueAt)}` |
| 优先级颜色 | 高 = `colorScheme.error`；中 = `colorScheme.tertiary`；低 = `colorScheme.primary` |
| 卡片 | `Card` 或 `ListItem`，整行可读即可，不做花哨装饰 |

---

## 5. 详细任务分解

### 5.1 引入依赖（F1-1）
- `gradle/libs.versions.toml`：
  - `[versions]`：`lifecycleRuntimeKtx = "2.9.0"`；新增 `lifecycleViewmodelCompose = "2.9.0"`、`lifecycleRuntimeCompose = "2.9.0"`（也可共用一个 `lifecycle = "2.9.0"` 版本引用）。
  - `[libraries]`：`androidx-lifecycle-viewmodel-compose`、`androidx-lifecycle-runtime-compose`。
- `app/build.gradle.kts`：加两个 `implementation(libs.androidx.lifecycle....)`。
- **验收**：Gradle Sync 通过；若版本不可用按 `architecture.md` 第 10 节处理并回填。

### 5.2 任务模型与分类（F1-2 / F1-3）
- 按第 4.1、4.2 节创建 `Task.kt`、`Category.kt`。
- **讲解要点**：为什么 `id` 用 `Long` 且默认 0；为什么 `category` 先用 `String`；为什么 `completedAt` 在 M1 就定义；`Priority` 的声明顺序就是 UI 展示顺序。
- **验收**：能构造 `Task(title = "x")` 且其余字段取默认值。

### 5.3 时间工具与单元测试（F1-4 / F1-5）
- 实现 `TimeUtils`（注意 `MM` 月 / `mm` 分、`HH` 24 小时制）。
- 创建 `TimeUtilsTest`，固定 `now = LocalDateTime.of(2026, 12, 19, 10, 0)`，覆盖：
  - `null` → "未设置"
  - 今天 15:30 → "今天 15:30"
  - 明天 09:05 → "明天 09:05"
  - 昨天 18:00 → "2026-12-18 18:00"
  - 跨年 2027-01-02 08:00 → "2027-01-02 08:00"
  - `formatFull` 今天/明天也输出完整日期；`null` → "未设置"
- 运行 `./gradlew :app:testDebugUnitTest`。
- **验收**：测试全绿；故意把 `mm` 写成 `MM` 观察测试失败并理解原因。

### 5.4 HomeViewModel 示例数据（F1-6）
- 按 4.4 节实现；`_tasks = MutableStateFlow(sampleTasks)`，对外 `asStateFlow()`。
- 示例时间用相对 `LocalDateTime.now()` 计算（如 `LocalDate.now().plusDays(1).atTime(15, 0)`），保证任何时候运行"今天/明天"都成立。
- **验收**：Preview 或运行时可看到 4 条数据；能说明 `MutableStateFlow` 与 `StateFlow` 的区别。

### 5.5 TaskItem（F1-7）
- 按 4.6 节实现；加 `@Preview`（直接传入一个示例 `Task`）。
- **讲解要点**：`TextDecoration.LineThrough`；`maxLines` + `overflow`；`colorScheme` 取色而非硬编码颜色；组件无内部状态、纯函数式。
- **验收**：4 种样例的样式差异清晰可辨。

### 5.6 HomeScreen 与 MainActivity 接入（F1-7 / F1-8）
- `HomeScreen`：`Scaffold` + `TopAppBar(title = "我的任务")` + 内容区：
  - `val tasks by viewModel.tasks.collectAsStateWithLifecycle()`
  - 空列表：居中 `Text("暂无任务")`
  - 非空：`LazyColumn`，`items(tasks, key = { it.id }) { TaskItem(it) }`，内容 `padding(innerPadding)`，条目间留间距。
- `MainActivity`：`setContent { ToDoTheme { HomeScreen() } }`，删除 M0 的 `StartScreen`。
- **讲解要点**：`collectAsStateWithLifecycle` 与 `collectAsState` 的区别；`key` 的作用；`viewModel()` 如何拿到 `HomeViewModel`；为什么 Preview `HomeScreen` 可能失败（ViewModel 依赖运行时）→ 预览放在 `TaskItem`。
- **验收**：运行看到 4 条示例任务，TopAppBar 标题正确。

### 5.7 空状态验证与收尾
- 临时把示例列表改为 `emptyList()` 运行确认"暂无任务"，再改回（或给 `HomeScreen` 加一个接收列表的私有内容 Composable 供预览，两种做法均可，选简单者）。
- 运行完整构建与单测；填写第 10 节。

---

## 6. 测试与验收清单

### 6.1 正常情况
- [ ] `./gradlew :app:assembleDebug` 通过，`./gradlew :app:testDebugUnitTest` 全绿
- [ ] 应用启动直接进入首页，TopAppBar 显示"我的任务"
- [ ] 列表显示 4 条示例任务，顺序与 `sampleTasks` 一致
- [ ] 每条显示：Checkbox、标题、分类、优先级、截止时间（今天/明天格式正确）
- [ ] 第 4 条已完成：Checkbox 勾选、标题带删除线、颜色变淡
- [ ] 优先级颜色区分明显（高/中/低）

### 6.2 异常情况
- [ ] 把 `TimeUtilsTest` 的期望改错 → 测试失败信息可读 → 改回
- [ ] 临时写一个非法日期格式字符串 → 理解运行时报错与单测如何提前发现

### 6.3 边界情况
- [ ] 示例列表为空时显示"暂无任务"（验证后恢复）
- [ ] 超长标题（> 2 行）被截断并显示省略号
- [ ] `dueAt = null` 显示"截止：未设置"
- [ ] 深色模式下颜色正常

### 6.4 验收标准（全部勾选才算 M1 完成）
- [ ] F1-1 ~ F1-8 全部完成
- [ ] `Task` 字段与 4.1 完全一致（没有少字段、没有多字段）
- [ ] 未新增 Repository / Room / 导航 / 写操作
- [ ] 未改动 `ui/theme/*`、`AndroidManifest.xml`

### 6.5 回归检查
- [ ] M0：工程仍可正常构建、启动；`ToDoTheme` 包裹生效

---

## 7. 易错点与常见问题

1. **`MM` 与 `mm` 混淆**：`HH:mm` 是时:分，`MM` 是月份 → 单测必抓。
2. **在 Composable 里直接改状态或用 `mutableStateOf` 存列表**：本阶段列表状态归 ViewModel 管。
3. **`collectAsStateWithLifecycle` 找不到**：忘了加 `lifecycle-runtime-compose` 依赖或没 import。
4. **`LazyColumn` 没有 `key`**：后续增删任务时会导致状态错乱，从现在养成习惯。
5. **示例任务 id 重复或为 0**：`key` 冲突崩溃；id 用 1–4。
6. **Preview 里调用 `HomeScreen()`**：`viewModel()` 在预览环境不可用会报错；预览 `TaskItem` 或把列表内容抽成纯参数 Composable。
7. **`TopAppBar` 需要 `@OptIn(ExperimentalMaterial3Api::class)`**：Material3 当前版本的正常要求。
8. **`dueAt` 用 `LocalDateTime.now().plusDays(1)` 但忘了归零秒**：显示里不显示秒，影响不大，但测试/分组时注意统一到分钟。

---

## 8. 本阶段禁止事项

- 不添加 `@Entity` / `@PrimaryKey` / Room 依赖（M3）。
- 不创建 `TaskRepository`、`TodoApplication`、任何 `data/` 下的文件（M2/M3）。
- 不实现新增/编辑/删除/切换完成状态，不添加 FAB、不做导航（M2）。
- 不实现筛选、分组、逾期逻辑（M4）；不实现提醒字段的 UI（M5）。
- 不在 `Task` 中增删字段；不改 `Category` 常量值。
- 不引入 `material-icons-extended` 或其他未列出的依赖。

---

## 9. 学习检查问题

1. 为什么 `Task` 的字段要在 M1 一次定义完，而不是用到哪个加哪个？
2. `data class` 的 `copy()` 和直接改 `var` 字段有什么区别？为什么这里字段全是 `val`？
3. `MutableStateFlow` 和 `StateFlow` 有什么区别？为什么 ViewModel 对外只暴露 `StateFlow`？
4. `collectAsStateWithLifecycle` 相比 `collectAsState` 多了什么保证？
5. `LazyColumn` 的 `key` 有什么用？不用会怎样？
6. `TimeUtils.formatDateTime` 为什么要加 `now` 参数？这体现了什么测试思想？
7. `HomeViewModel` 为什么现在可以无参构造，而 M2 就要改成 `AndroidViewModel`？

---

## 10. 阶段总结与存档（完成时填写）

```
### M1 阶段总结
- 完成的功能：F1-1 ~ F1-8
  - F1-1 `libs.versions.toml` 新增 lifecycle-viewmodel-compose / lifecycle-runtime-compose（2.9.0），`lifecycleRuntimeKtx` 升到 2.9.0；`app/build.gradle.kts` 加两个 implementation
  - F1-2 `model/Task.kt`：`Priority`（高/中/低）、`TaskStatus`（待开始/进行中/已完成）、`Task`（10 个字段，与契约 4.1 一致，无 Room 注解）
  - F1-3 `model/Category.kt`：`DEFAULT = "其他"`、`PRESETS = ["学习", "工作", "生活", "其他"]`
  - F1-4 `util/TimeUtils.kt`：`formatDateTime`（未设置/今天/明天/完整日期，24 小时制，可注入 `now`）、`formatFull`
  - F1-5 `TimeUtilsTest` 9 个用例全通过（另 ExampleUnitTest 1 个通过）
  - F1-6 `HomeViewModel`：`MutableStateFlow(sampleTasks)` → 只读 `StateFlow<List<Task>>`，4 条示例任务 id 1–4
  - F1-7 `TaskItem`（Card + Checkbox + 标题 + 带色信息行；已完成删除线/降透明；标题最多 2 行省略）与 `HomeScreen`（Scaffold + TopAppBar "我的任务" + LazyColumn + 空态"暂无任务"）
  - F1-8 `MainActivity` 改为 `ToDoTheme { HomeScreen() }`，移除 M0 的 `StartScreen`
- 新增文件：model/Task.kt、model/Category.kt、util/TimeUtils.kt、ui/home/HomeViewModel.kt、ui/home/TaskItem.kt、ui/home/HomeScreen.kt、test/.../TimeUtilsTest.kt
- 修改文件：gradle/libs.versions.toml、app/build.gradle.kts、MainActivity.kt
- 核心技术知识：data class/copy/默认与命名参数、enum class 带属性、object 单例、LocalDateTime 与 DateTimeFormatter、ViewModel、MutableStateFlow/StateFlow/asStateFlow、collectAsStateWithLifecycle、LazyColumn 与 key、Scaffold/TopAppBar、状态提升、buildAnnotatedString、JUnit 单元测试
- 重要执行流程：MainActivity → ToDoTheme → HomeScreen → viewModel() 创建 HomeViewModel → tasks(StateFlow) → collectAsStateWithLifecycle 收集为 State → tasks 为空显示"暂无任务"，非空 LazyColumn(items key=id) → TaskItem(task)
- 测试结果：`./gradlew :app:assembleDebug` BUILD SUCCESSFUL；`./gradlew :app:testDebugUnitTest` 全部通过（10/10）；Pixel_6 模拟器（Android 14 / API 34）运行验证：4 条示例任务顺序与样式正确（优先级高红/中/低蓝、已完成勾选+删除线+变淡、今天/明天/未设置/完整日期格式正确）、深色模式颜色正常、横屏正常、超长标题两行省略号、空列表显示"暂无任务"（临时改空后已恢复）、crash logcat 无记录
- 已知问题：示例数据为硬编码，M2 接入仓库后移除；模拟器 API 34 低于 targetSdk 37，仅用于运行验证
- Git Commit：feat(M1): add task model, time utils and basic home list UI
- 下一阶段目标：M2 任务创建、编辑、删除（导航、内存仓库、编辑页、详情页、共享组件）
```

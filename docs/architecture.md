# JustToDo 架构设计（Architecture）

> 本文档是整个项目的**技术契约**，所有阶段文档（M0–M7）都必须遵守这里的约定。
> 开始任何阶段前，先读本文档对应章节；如果某阶段文档与本文档冲突，以本文档为准，并在该阶段开发前修正阶段文档。

---

## 1. 技术栈与版本基线

| 项目 | 选型 | 说明 |
|---|---|---|
| 语言 | Kotlin 2.2.10 | 已在 `gradle/libs.versions.toml` 配置 |
| UI | Jetpack Compose + Material 3 | Compose BOM `2026.02.01` |
| 架构 | MVVM（单 Activity + Navigation Compose） | 不引入 Hilt、UseCase、多模块 |
| 本地存储 | Room（SQLite） | M3 引入 |
| 异步 | Coroutines + Flow | `StateFlow` 驱动 UI |
| 提醒 | AlarmManager + BroadcastReceiver + NotificationManager | M5 引入，不依赖任何第三方库 |
| 网络 | OkHttp + kotlinx.serialization | M6 引入，仅用于调用大模型 API |
| 构建 | AGP 9.5.3 / Gradle 9.6.0 / KSP | 版本目录统一在 `gradle/libs.versions.toml` |

**版本策略**：文档里给出的新增依赖版本号是基线建议。若 Gradle Sync 提示不可用，改用当前可解析的最新稳定版，并把实际版本回填到本文档第 10 节。

**应用标识**：`namespace` / `applicationId` = `com.lyon.todo`，`minSdk = 30`，`targetSdk = 37`。不修改。

---

## 2. 总体架构（MVVM）

```
┌──────────────────────────────────────────────────────────┐
│  UI 层（Compose Screen）                                  │
│  HomeScreen / TaskEditorScreen / TaskDetailScreen /      │
│  AiAssistantScreen                                       │
│  - 只负责展示与收集用户输入，不写业务规则                    │
└───────────────▲──────────────────────────┬───────────────┘
                │ StateFlow（只读状态）      │ 事件函数调用
┌───────────────┴──────────────────────────▼───────────────┐
│  ViewModel 层（AndroidViewModel）                         │
│  HomeViewModel / TaskEditorViewModel /                   │
│  TaskDetailViewModel / AiViewModel                       │
│  - 持有页面状态（UiState），调用 Repository                │
│  - 不直接接触 DAO / OkHttp                                │
└───────────────▲──────────────────────────┬───────────────┘
                │ Flow<List<Task>>          │ suspend 方法
┌───────────────┴──────────────────────────▼───────────────┐
│  Repository 层（TaskRepository）                          │
│  - 唯一的业务数据入口，统一维护业务规则：                    │
│    completedAt 规则、提醒同步规则（M5）                     │
│  - M2 内存实现 → M3 Room 实现，公开 API 不变               │
└───────┬───────────────────────┬──────────────────────────┘
        │                       │
┌───────▼────────┐   ┌──────────▼─────────┐   ┌─────────────┐
│ Room DAO/DB    │   │ ReminderScheduler  │   │ AiService   │
│ (M3/M4)        │   │ (M5)               │   │ (M6/M7)     │
└────────────────┘   └────────────────────┘   └─────────────┘
```

**装配方式（手动依赖注入，不引入 Hilt）**：
- `TodoApplication`（M2 创建）是唯一的"装配中心"，持有 `TaskRepository`（以及 M5 之后的 `ReminderScheduler`）。
- 所有 ViewModel 继承 `AndroidViewModel(application)`，通过 `(application as TodoApplication).taskRepository` 取得仓库，直接使用 Compose 默认的 `viewModel()` 工厂，不写 Factory。
- `TaskRepository` 的构造函数属于内部装配细节，**只有 `TodoApplication` 可以构造它**；其他代码只调用它的公开方法。

**一次典型数据流（以"完成任务"为例）**：
```
用户点击 Checkbox
  → TaskItem 回调 onToggleComplete(task)
  → HomeViewModel.toggleComplete(task)   （viewModelScope 启动协程）
  → TaskRepository.updateStatus(id, DONE) （写入 completedAt）
  → TaskDao.update(task) 写入 Room
  → Room 表变化 → observeAll() 的 Flow 重新发射
  → HomeViewModel.tasks 更新 → HomeScreen 重组 → 界面刷新
```

---

## 3. 包结构蓝图（M7 完成时的最终形态）

`app/src/main/java/com/lyon/todo/` 下：

```
com.lyon.todo/
├── MainActivity.kt                 入口 Activity；申请通知权限（M5）
├── TodoApplication.kt              装配中心（M2 创建，M3/M5 修改）
├── model/
│   ├── Task.kt                     Task / Priority / TaskStatus（M1 创建）
│   └── Category.kt                 预设分类常量（M1 创建）
├── data/
│   ├── TaskRepository.kt           唯一数据入口（M2 创建）
│   ├── local/
│   │   ├── TaskDao.kt              (M3)
│   │   ├── AppDatabase.kt          (M3，M4 升级到 version 2)
│   │   ├── Converters.kt           (M3) LocalDateTime ↔ Long
│   │   ├── CategoryEntity.kt       (M4) 自定义分类表
│   │   └── CategoryDao.kt          (M4)
│   └── remote/
│       ├── AiModels.kt             (M6，M7 扩展) AI DTO 与结果模型
│       └── AiService.kt            (M6，M7 扩展) OpenAI 兼容接口调用
├── reminder/
│   ├── ReminderScheduler.kt        (M5) 安排/取消闹钟
│   ├── ReminderReceiver.kt         (M5) 到点发通知
│   ├── BootReceiver.kt             (M5) 开机后恢复提醒
│   └── NotificationHelper.kt       (M5) 渠道、通知构建、取消
├── ui/
│   ├── theme/                      (已有) 不随意修改
│   ├── navigation/AppNavHost.kt    (M2，M6 增加 ai 路由)
│   ├── components/
│   │   ├── DateTimeField.kt        (M2) 日期+时间选择组件
│   │   ├── PrioritySelector.kt     (M2) 优先级单选
│   │   └── CategorySelector.kt     (M4) 分类选择 + 新建
│   ├── home/
│   │   ├── HomeScreen.kt           (M1，M2/M4/M6 修改)
│   │   ├── HomeViewModel.kt        (M1，M2/M4 修改)
│   │   ├── TaskItem.kt             (M1，M4 修改)
│   │   └── TaskGroup.kt            (M4) 首页分组规则
│   ├── editor/
│   │   ├── TaskEditorScreen.kt     (M2，M4/M5 修改)
│   │   └── TaskEditorViewModel.kt  (M2，M4 修改)
│   ├── detail/
│   │   ├── TaskDetailScreen.kt     (M2，M4 修改)
│   │   └── TaskDetailViewModel.kt  (M2，M4 修改)
│   └── ai/
│       ├── AiAssistantScreen.kt    (M6，M7 修改)
│       └── AiViewModel.kt          (M6，M7 修改)
└── util/
    └── TimeUtils.kt                (M1) 时间格式化
```

测试文件（`app/src/test/java/com/lyon/todo/`）：
- `util/TimeUtilsTest.kt`（M1）
- 其他阶段的单元测试为可选项，写在各阶段文档中。

### 3.1 文件所有权表（防互相影响的核心约定）

| 文件 | 创建于 | 允许修改的阶段 | 公开契约（其他阶段依赖的部分） |
|---|---|---|---|
| `model/Task.kt` | M1 | M3（加 Room 注解）、M4（加 `isOverdue`） | 字段集合、枚举定义（见第 4 节） |
| `model/Category.kt` | M1 | M4（可加辅助函数） | `Category.DEFAULT`、`Category.PRESETS` |
| `util/TimeUtils.kt` | M1 | M4（如确需） | `formatDateTime` / `formatFull` 等签名 |
| `ui/home/*` | M1 | M2、M4、M6 | `HomeScreen(onAddTask, onTaskClick, onOpenAi)` |
| `data/TaskRepository.kt` | M2 | M3、M4、M5 | 公开方法与 `tasks` Flow（见第 5 节） |
| `TodoApplication.kt` | M2 | M3、M5 | `val taskRepository: TaskRepository` |
| `ui/navigation/AppNavHost.kt` | M2 | M6 | 路由名与参数（见第 7 节） |
| `ui/components/*` | M2/M4 | 对应创建阶段 | 组件函数签名 |
| `ui/editor/*` | M2 | M4、M5 | `TaskEditorScreen(onBack, viewModel)` |
| `ui/detail/*` | M2 | M4 | `TaskDetailScreen(onBack, onEdit, viewModel)` |
| `reminder/*` | M5 | 无 | `ReminderScheduler` 三个公开方法 |
| `data/remote/*` | M6 | M7 | `AiService.parseTask` / `planTasks` |
| `ui/ai/*` | M6 | M7 | 仅页面内部使用 |
| `ui/theme/*`、`AndroidManifest.xml`、`build.gradle.kts`、`libs.versions.toml` | 已有/按需 | 见各阶段文档"涉及文件" | — |

**规则**：开发某阶段时，只允许修改该阶段文档"涉及文件"里列出的文件。发现需要改其他文件，先在阶段文档登记并说明原因。

---

## 4. 核心数据契约（M1 一次性定义，后续阶段不再改结构）

> 关键设计：**`Task` 的全部字段在 M1 就定义完整**，包括 M2–M5 才会用到的 `remindAt`、`completedAt`、`category`。
> 这样后续阶段只是"使用"或"展示"这些字段，不会反复改模型导致连锁修改。

```kotlin
package com.lyon.todo.model

enum class Priority(val label: String) {
    HIGH("高"), MEDIUM("中"), LOW("低")
}

enum class TaskStatus(val label: String) {
    TODO("待开始"), IN_PROGRESS("进行中"), DONE("已完成")
}

data class Task(
    val id: Long = 0L,                              // 0 表示尚未保存；M3 后由 Room 自增生成
    val title: String,                              // 必填
    val description: String = "",                   // 选填
    val category: String = Category.DEFAULT,        // 分类名称，默认 "其他"
    val priority: Priority = Priority.MEDIUM,
    val createdAt: LocalDateTime = LocalDateTime.now(),
    val dueAt: LocalDateTime? = null,               // 截止时间，可空
    val remindAt: LocalDateTime? = null,            // 提醒时间，可空
    val status: TaskStatus = TaskStatus.TODO,
    val completedAt: LocalDateTime? = null          // 完成时间；仅 status == DONE 时非空
)
```

```kotlin
package com.lyon.todo.model

object Category {
    const val DEFAULT = "其他"
    val PRESETS: List<String> = listOf("学习", "工作", "生活", "其他")
}
```

**M3 在 `Task.kt` 上追加的 Room 注解**（不改变字段）：
```kotlin
@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    // ...其余字段不变
)
```

**M4 在 `Task` 上追加的成员函数**：
```kotlin
fun isOverdue(now: LocalDateTime = LocalDateTime.now()): Boolean =
    dueAt != null && status != TaskStatus.DONE && dueAt.isBefore(now)
```

### 4.1 业务规则（写在 Repository，不写在 UI）

| 规则 | 定义 | 生效阶段 |
|---|---|---|
| 完成时间 | `updateStatus` 变为 `DONE` 时：`completedAt = 原值 ?: now`；从 `DONE` 变为其他状态时：`completedAt = null` | M2 起 |
| 逾期 | `dueAt != null && status != DONE && dueAt < now` | M4 |
| 提醒同步 | `remindAt != null && status != DONE && remindAt > now` → 安排闹钟；否则取消闹钟并清除通知 | M5 |
| 标题校验 | 去空白后非空才能保存 | M2 |
| 分类校验 | 去空白；空名、与预设重名、已存在的自定义分类都忽略 | M4 |

### 4.2 时间约定

- 模型层统一使用 `java.time.LocalDateTime`（设备本地时区），**不用时间戳 Long 做业务运算**。
- Room 通过 `Converters` 存为 epoch millis（`Long`）；AlarmManager 使用时转毫秒。
- AI 返回的时间字符串格式固定为 ISO 本地时间 `yyyy-MM-dd'T'HH:mm`。
- 时间格式化统一走 `TimeUtils`，UI 不手写 `DateTimeFormatter`。
- Material 3 `DatePicker` 的 `selectedDateMillis` 是 **UTC 午夜**，与本地日期互转必须用 `ZoneOffset.UTC`，不能直接 `atZone(systemDefault)`（M2 重点易错点）。

---

## 5. 数据层契约

### 5.1 `TaskRepository` 公开 API（按阶段演进，只增不改）

| 成员 | 引入阶段 | 语义 |
|---|---|---|
| `val tasks: Flow<List<Task>>` | M2 | 全部任务，按 `createdAt DESC` 排序 |
| `suspend fun getTask(id: Long): Task?` | M2 | 按 id 查询 |
| `suspend fun addTask(task: Task): Long` | M2 | 新增，忽略传入 id，返回新 id |
| `suspend fun updateTask(task: Task)` | M2 | 按 id 全量更新 |
| `suspend fun deleteTask(id: Long)` | M2 | 删除 |
| `suspend fun updateStatus(id: Long, status: TaskStatus)` | M2 | 改状态并维护 `completedAt` |
| `val allCategories: Flow<List<String>>` | M4 | 预设分类 + 自定义分类（去重，预设在前） |
| `suspend fun addCustomCategory(name: String)` | M4 | 新增自定义分类（校验见 4.1） |
| `suspend fun rescheduleAllReminders()` | M5 | 重新安排所有有效提醒（应用启动、开机时调用） |

**实现演进**：
- M2：内存 `MutableStateFlow<List<Task>>` + 自增 id。
- M3：`TaskRepository(private val taskDao: TaskDao)`，全部委托 DAO；API 不变。
- M4：构造增加 `categoryDao: CategoryDao`。
- M5：构造增加 `reminderScheduler: ReminderScheduler`；在 `addTask` / `updateTask` / `updateStatus` / `deleteTask` 内部调用提醒同步（已完成或提醒时间已过则取消，否则安排）。

### 5.2 Room 表结构

**`tasks` 表**（M3，version 1）：由 `Task` 实体直接生成。`Priority`、`TaskStatus` 枚举由 Room 自动存为枚举名（`"HIGH"`、`"TODO"` 等），无需额外 Converter；只有 `LocalDateTime` 需要 `Converters`。

**`custom_categories` 表**（M4，version 2，迁移 `MIGRATION_1_2`）：
```sql
CREATE TABLE IF NOT EXISTS `custom_categories` (`name` TEXT NOT NULL, PRIMARY KEY(`name`))
```
数据库名 `todo.db`，`exportSchema = false`（个人项目简化处理，取舍见第 11 节）。

### 5.3 AI 模块契约（M6 / M7）

- 协议：**OpenAI 兼容的 Chat Completions**：`POST {AI_BASE_URL}/chat/completions`，`Authorization: Bearer {AI_API_KEY}`，请求体 `{model, messages, temperature}`。
- 配置：`local.properties` 中 `AI_BASE_URL` / `AI_API_KEY` / `AI_MODEL` → 编译期写入 `BuildConfig`（`local.properties` 已在 `.gitignore` 中，密钥不入库）。
- 响应解析：取 `choices[0].message.content`，先截取第一个 `{` 到最后一个 `}` 再反序列化（容忍模型输出 markdown 代码块）。
- 失败一律返回 `Result.failure(AiException(中文用户提示))`，不向 UI 抛原始异常。
- AI 只负责"生成草稿/建议"，**保存必须经过用户显式确认**；AI 模块不可用时不影响任何非 AI 功能。

---

## 6. 提醒模块契约（M5）

```kotlin
class ReminderScheduler(private val context: Context) {
    fun schedule(taskId: Long, title: String, remindAt: LocalDateTime)
    fun cancel(taskId: Long)                 // 取消闹钟 + 取消已发出的通知
    fun canScheduleExactAlarms(): Boolean    // API 31+ 检查精确闹钟权限
}
```
- 闹钟请求码 / 通知 id 统一用 `taskId.toInt()`。
- `ReminderReceiver`：`exported = false`，收到广播后用 `NotificationHelper` 发通知（标题 = 任务标题，正文包含提醒时间）。
- `BootReceiver`：监听 `BOOT_COMPLETED`，用 `goAsync()` + 协程调用 `taskRepository.rescheduleAllReminders()`。
- 通知渠道：id `"task_reminder"`，名称"任务提醒"，重要性 `IMPORTANCE_HIGH`，在 `TodoApplication.onCreate` 创建。
- 权限：`POST_NOTIFICATIONS`（API 33+ 运行时申请，MainActivity 负责）、`SCHEDULE_EXACT_ALARM`（特殊权限，无权限时降级为非精确闹钟并在编辑器提示）、`RECEIVE_BOOT_COMPLETED`。
- 通知点击：打开 `MainActivity` 回到应用（不做深链跳转，保持简单）。

---

## 7. UI 层约定

### 7.1 导航路由（`AppNavHost.kt`）

| 路由 | 参数 | 引入 | 说明 |
|---|---|---|---|
| `home` | 无 | M2 | 首页 |
| `editor?taskId={taskId}` | `taskId: Long = -1L` | M2 | `-1` 为新建，否则编辑 |
| `detail/{taskId}` | `taskId: Long` | M2 | 任务详情 |
| `ai` | 无 | M6 | AI 助手页（M7 内部加两个 Tab） |

### 7.2 ViewModel 约定

- 每个页面一个 ViewModel，继承 `AndroidViewModel`。
- 对外只暴露 `StateFlow`（只读）+ 普通事件函数；不在 Composable 里直接调用 Repository。
- 一次性提示（如"已保存""已创建 N 个任务"）用 `UiState` 中的 `message: String?` 字段 + `consumeMessage()` 清除，不用 Toast。
- 协程统一 `viewModelScope.launch`；耗时操作（AI 请求）在 `AiService` 内部切 `Dispatchers.IO`。

### 7.3 共享 UI 组件（跨阶段复用，避免重复实现）

```kotlin
// M2 创建
@Composable fun DateTimeField(
    label: String,
    value: LocalDateTime?,
    onChange: (LocalDateTime?) -> Unit,
    modifier: Modifier = Modifier
)   // 点击弹出日期选择 → 时间选择；有值时显示"清除"

@Composable fun PrioritySelector(
    selected: Priority,
    onSelect: (Priority) -> Unit,
    modifier: Modifier = Modifier
)

// M4 创建
@Composable fun CategorySelector(
    categories: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onCreateCategory: (String) -> Unit,
    modifier: Modifier = Modifier
)
```

### 7.4 文案与资源

- 本应用为中文单语言应用，**界面文案直接写在 Compose 代码中**；仅 `app_name` 等系统级文本放 `strings.xml`。
- 图标只用 Material 自带 `Icons.Default.*`，**不引入 `material-icons-extended`**（体积大）。入口按钮用文字（如 TopAppBar 的 "AI 助手" TextButton）。

### 7.5 首页任务分组（M4 引入，实现于 `ui/home/TaskGroup.kt`）

互斥分组，按以下优先级判定：

| 顺序 | 分组 | 条件 |
|---|---|---|
| 1 | 已完成 | `status == DONE` |
| 2 | 已逾期 | 未完成 且 `dueAt != null && dueAt < now` |
| 3 | 今日待办 | 未完成 且 `dueAt` 是今天（且未逾期） |
| 4 | 进行中 | 未完成 且 `status == IN_PROGRESS`（不属于上面） |
| 5 | 待开始 | 其余未完成任务（未来截止或无截止时间的 TODO） |

> 说明：需求文档列出四类（今日待办、进行中、已完成、已逾期），第 5 组"待开始"用于承载未来/无期限任务，避免任务"消失"。此规则在 M4 文档中标为**待确认事项**，开始 M4 前与用户确认。

---

## 8. 依赖与权限清单（按阶段）

| 阶段 | 新增依赖（`libs.versions.toml`） | Manifest 变更 |
|---|---|---|
| M0 | 无 | 无 |
| M1 | `androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0`、`androidx.lifecycle:lifecycle-runtime-compose:2.9.0`（并把 `lifecycle-runtime-ktx` 升到 2.9.0） | 无 |
| M2 | `androidx.navigation:navigation-compose:2.9.0`；`androidx.compose.material:material-icons-core`（BOM 管理，1.7.8；Material3 1.4.0 不再传递依赖它，而 `Icons.Default.*` 需要它） | `android:name=".TodoApplication"` |
| M3 | 插件 `com.google.devtools.ksp`（基线 `2.2.10-2.0.2`，实际使用 `2.3.15`，见第 10 节）；`androidx.room:room-runtime:2.7.2`、`room-ktx:2.7.2`、`ksp(room-compiler:2.7.2)` | 无 |
| M4 | 无 | 无 |
| M5 | 无 | `POST_NOTIFICATIONS`、`SCHEDULE_EXACT_ALARM`、`RECEIVE_BOOT_COMPLETED`；注册 `ReminderReceiver`、`BootReceiver` |
| M6 | 插件 `org.jetbrains.kotlin.plugin.serialization`（版本 = kotlin）；`com.squareup.okhttp3:okhttp:4.12.0`、`org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1`；`buildFeatures { buildConfig = true }` | `INTERNET` |
| M7 | 无 | 无 |

---

## 9. 关键设计决策与取舍

| 决策 | 理由 | 代价 / 注意 |
|---|---|---|
| `Task` 同时作为领域模型和 Room 实体（直接加 `@Entity`） | 字段少、项目小，避免重复定义 + 映射层 | 模型与存储耦合；字段多了以后再拆 Entity + Mapper |
| M1 一次性定义全部字段 | 避免后续阶段反复改模型造成连锁修改 | M1 的 UI 只展示部分字段，剩余字段在后续阶段启用 |
| 不引入 Hilt，用 `TodoApplication` 手动装配 | 依赖少、易理解、易调试 | 组件多了需要自己维护构造关系 |
| 不写 UseCase / Repository 接口 | 规则明确禁止无意义封装；内存→Room 通过"同 API 换实现"完成 | 教学上要讲清楚"为什么这里不需要接口" |
| 时间用 `LocalDateTime` + Room TypeConverter | 可读、日期运算方便；TypeConverter 是 Room 标准知识点 | 与 DatePicker（UTC）和 AlarmManager（毫秒）转换时易错 |
| 自定义分类独立表 `custom_categories` | 分类不依赖任务存在，可先建后用；同时是 Room 迁移的教学点 | 需要 `MIGRATION_1_2`；不支持删除/重命名自定义分类（需求未要求） |
| `exportSchema = false` | 省去 schema 目录与 KSP 参数配置 | 没有 schema 历史文件；迁移需手写并自行测试 |
| AI 配置走 `local.properties` → `BuildConfig` | 密钥不入库；无需设置页 | 改密钥要重新构建；未配置时 AI 页给出明确提示 |
| AI 协议选 OpenAI 兼容格式 | DeepSeek、通义、OpenAI 等均兼容，换服务商只改配置 | 各家 JSON mode 细节不同，解析时做容错截取 |
| 通知点击只回到应用 | 需求只要求通知展示标题和时间 | 不做深链到详情页 |

---

## 10. 实际依赖版本记录（开发时回填）

| 依赖 | 文档基线 | 实际使用版本 | 备注 |
|---|---|---|---|
| navigation-compose | 2.9.0 | 2.9.0 | M2 验证解析正常 |
| material-icons-core | BOM 管理 | 1.7.8（BOM 2026.02.01） | M2 显式引入（Material3 1.4.0 不再传递依赖） |
| lifecycle-* | 2.9.0 | 2.9.0 | M1 已使用 |
| KSP | 2.2.10-2.0.2 | 2.3.15 | M3：基线在 AGP 9.5.3 内置 Kotlin 下报 `kotlin.sourceSets DSL` 错误，改用兼容版本 |
| Room | 2.7.2 | 2.7.2 | M3 验证解析正常 |
| OkHttp | 4.12.0 | 4.12.0 | M6 引入，M7 复用请求基础设施并验证 |
| kotlinx-serialization-json | 1.8.1 | 1.8.1 | M6 引入，M7 新增规划 DTO 编解码并验证 |

---

## 11. 跨阶段编码规范（所有阶段通用）

1. 命名：类 `PascalCase`，函数/变量 `camelCase`，常量 `UPPER_SNAKE_CASE`；文件内私有辅助函数加 `private`。
2. 注释：只写"为什么"，不写"是什么"；关键业务规则（如 `completedAt`、提醒同步）必须有简短注释。
3. 不提前实现后续阶段的功能，不预留"以后可能用"的抽象。
4. 不新增第三方库（除第 8 节列出的），不引入新框架。
5. 每次只做一个阶段文档里的内容；改动其他阶段文件必须在该阶段文档的"涉及文件"里。
6. 代码必须能通过 `./gradlew :app:assembleDebug`；完成前跑一遍之前阶段的冒烟测试。
7. 发现需求歧义：在对应阶段文档的"待确认事项"里记录，先问用户再实现。

## 12. 契约变更流程

如果某阶段确实需要修改已冻结的契约（字段、方法签名、路由、分组规则）：
1. 先停下，说明为什么必须改、影响哪些阶段。
2. 在 `docs/development-plan.md` 的"变更记录"表登记（日期、变更内容、影响文档）。
3. 同步更新本文件与所有受影响阶段文档。
4. 经用户确认后再改代码。

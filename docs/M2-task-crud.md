# M2 · 任务创建、编辑和删除（task-crud）

> 前置里程碑：M1 ｜ 后续里程碑：M3 ｜ 文档状态：待验收（2026-12-19）
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 3、4、5、7 节

---

## 0. 一页速览

- **一句话目标**：用内存仓库 + Navigation Compose 跑通任务的增、删、改、查、标记完成与恢复，形成完整的首页 → 编辑页 → 详情页闭环。
- **前置条件**：M1 已验收（`Task` 模型、`TimeUtils`、`HomeScreen` 示例列表、`HomeViewModel`）。
- **交付物**：`TodoApplication`、`TaskRepository`（内存实现）、`AppNavHost`、编辑页/详情页（含 ViewModel）、共享组件 `DateTimeField` / `PrioritySelector`；首页接入真实数据与交互。
- **不做什么**：不接 Room（数据重启丢失是本阶段的预期）、不做分类选择/筛选/分组/状态管理、不实现提醒调度、不做 AI。

---

## 1. 开发目标

### 1.1 要解决的问题

1. 示例数据无法增删改 → 需要一个**仓库**统一管理任务列表，并提供与 M3 Room 版本**完全一致的公开 API**。
2. 页面从一个变多个 → 需要导航（首页 ↔ 编辑页 ↔ 详情页）。
3. 用户要能：新建任务（标题必填、描述/优先级/截止时间/提醒时间选填）、编辑任务、删除任务（需确认）、查看详情、标记完成、恢复未完成。
4. 日期时间选择是后续阶段（M4 分类、M5 提醒、M6 AI 确认卡片）都要复用的能力 → 抽成共享组件。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F2-1 | 引入 `navigation-compose` 依赖 |
| F2-2 | 创建 `TodoApplication` 并在 Manifest 注册，持有 `TaskRepository` |
| F2-3 | 创建 `data/TaskRepository.kt`（内存实现，API 见第 4 节） |
| F2-4 | 创建 `AppNavHost`，配置 `home` / `editor?taskId={taskId}` / `detail/{taskId}` 三条路由 |
| F2-5 | 创建共享组件 `DateTimeField`、`PrioritySelector` |
| F2-6 | 创建编辑页 `TaskEditorScreen` + `TaskEditorViewModel`（新建/编辑复用，标题必填校验） |
| F2-7 | 创建详情页 `TaskDetailScreen` + `TaskDetailViewModel`（展示全部字段、切换完成状态、删除确认） |
| F2-8 | 改造 `HomeViewModel`：接入仓库，移除示例数据，提供 `toggleComplete` |
| F2-9 | 改造 `HomeScreen` / `TaskItem`：FAB 新建、点击进详情、Checkbox 切换完成 |
| F2-10 | 改造 `MainActivity`：`setContent { ToDoTheme { AppNavHost() } }` |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 修改 | `gradle/libs.versions.toml`、`app/build.gradle.kts`（navigation-compose） |
| 修改 | `app/src/main/AndroidManifest.xml`（`android:name=".TodoApplication"`） |
| 修改 | `MainActivity.kt` |
| 新增 | `TodoApplication.kt` |
| 新增 | `data/TaskRepository.kt` |
| 新增 | `ui/navigation/AppNavHost.kt` |
| 新增 | `ui/components/DateTimeField.kt`、`ui/components/PrioritySelector.kt` |
| 新增 | `ui/editor/TaskEditorScreen.kt`、`ui/editor/TaskEditorViewModel.kt` |
| 新增 | `ui/detail/TaskDetailScreen.kt`、`ui/detail/TaskDetailViewModel.kt` |
| 修改 | `ui/home/HomeViewModel.kt`、`ui/home/HomeScreen.kt`、`ui/home/TaskItem.kt` |
| 只读 | `model/Task.kt`、`model/Category.kt`、`util/TimeUtils.kt`、`ui/theme/*` |

### 1.4 本阶段不涉及

- 不引入 Room / KSP / 数据库；**应用被杀掉后数据丢失是预期行为**（M3 解决）。
- 编辑页不提供分类选择（M4 加 `CategorySelector`）与状态选择（M4 加到详情页）。
- 首页不做分组、不做筛选、不显示逾期（M4）。
- `remindAt` 只做"能设置、能保存、能展示"，**不安排闹钟、不发通知、不申请权限**（M5）。
- 不引入 `material-icons-extended`；图标只用 `Icons.Default.Add`、`Icons.AutoMirrored.Filled.ArrowBack` 等自带图标。
- 不写 `TaskRepository` 接口，不写 UseCase，不引入 Hilt。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| `Application` 类与 Manifest 注册 | 应用级单例的宿主，生命周期最长 | `TodoApplication` 持有唯一 `TaskRepository` |
| `AndroidViewModel` | ViewModel 需要 Context/Application 拿仓库 | 所有 ViewModel 通过 `application as TodoApplication` 取仓库 |
| `stateIn` / `SharingStarted.WhileSubscribed` | 把冷 Flow 转成可共享的 StateFlow | ViewModel 把 `repository.tasks` 转成 UI 状态 |
| `viewModelScope` 与挂起函数 | ViewModel 内安全地启动协程 | 调用仓库的 `suspend` 方法 |
| 单一数据源与单向数据流 | UI 只读状态、只发事件 | Screen 收集 UiState，调用 ViewModel 事件函数 |
| Navigation Compose | 多页面切换与参数传递 | `NavHost`、`composable`、`navArgument`、`NavType` |
| 路由参数与 `SavedStateHandle` | 页面需要知道"编辑哪个任务" | `taskId` 从路由传到 ViewModel |
| 返回栈与 ViewModel 作用域 | 理解 ViewModel 何时创建/销毁 | 每个路由条目一个 ViewModel 实例 |
| Material 3 对话框 | 删除确认、日期/时间选择 | `AlertDialog`、`DatePickerDialog`、`TimePicker` |
| `DatePicker` 的 UTC 毫秒语义 | 日期选择最常见的时区坑 | `DateTimeField` 中与 `LocalDate` 互转 |
| 表单状态与校验 | 非法输入不能落库 | 标题 `trim()` 后非空才能保存 |
| 状态提升与回调参数 | 组件可复用、可预览 | `TaskItem(task, onToggleComplete, onClick)` |

---

## 3. 前置契约（M1 产出，不得破坏）

- `Task` / `Priority` / `TaskStatus` / `Category` 字段与默认值（architecture.md 第 4 节）。
- `TimeUtils.formatDateTime(time, now)` / `formatFull(time)` 签名与输出规则。
- `TaskItem` 的展示规则（M2 在其上增加交互，不改视觉规则）。
- `Task` **不加** Room 注解；模型字段不改。

---

## 4. 本阶段产出契约（后续阶段依赖，冻结）

### 4.1 `TodoApplication.kt`

```kotlin
class TodoApplication : Application() {
    val taskRepository: TaskRepository by lazy { TaskRepository() }
}
```
- Manifest `<application android:name=".TodoApplication" ...>`。
- M3/M5 只改这里的构造逻辑，`taskRepository` 属性名不变。

### 4.2 `data/TaskRepository.kt`（内存实现；M3 换 Room 实现但 API 不变）

```kotlin
class TaskRepository {
    val tasks: Flow<List<Task>>                       // 按 createdAt 降序（相同则 id 降序）
    suspend fun getTask(id: Long): Task?
    suspend fun addTask(task: Task): Long             // 忽略传入 id，分配新 id 并返回
    suspend fun updateTask(task: Task)                // 按 id 全量替换；不存在则忽略
    suspend fun deleteTask(id: Long)
    suspend fun updateStatus(id: Long, status: TaskStatus)  // 维护 completedAt（见下）
}
```
- `updateStatus` 规则（**写在 Repository，所有页面共用**）：
  - `status == DONE`：`completedAt = task.completedAt ?: LocalDateTime.now()`
  - 其他状态：`completedAt = null`
  - 内部通过 `updateTask` 完成写入。
- 内存实现要点：`MutableStateFlow<List<Task>>` + 自增 `nextId`（从 1 开始）；每次变更后按 `createdAt DESC, id DESC` 排序；`tasks` 对外暴露为 `Flow<List<Task>>`（`asStateFlow()`）。
- **M3 要求**：Room 版本的 `TaskRepository` 必须保持以上签名与语义完全一致。

### 4.3 导航（`ui/navigation/AppNavHost.kt`）

```kotlin
object Routes {
    const val HOME = "home"
    const val EDITOR = "editor?taskId={taskId}"
    fun editor(taskId: Long = -1L) = "editor?taskId=$taskId"   // -1 = 新建
    const val DETAIL = "detail/{taskId}"
    fun detail(taskId: Long) = "detail/$taskId"
}

@Composable
fun AppNavHost(navController: NavHostController = rememberNavController())
```
- `editor` 路由参数：`navArgument("taskId") { type = NavType.LongType; defaultValue = -1L }`。
- `detail` 路由参数：`navArgument("taskId") { type = NavType.LongType }`。
- 页面跳转关系：
  - Home → `Routes.editor()`（FAB）、`Routes.detail(id)`（点击条目）
  - Detail → `Routes.editor(id)`（编辑）、`popBackStack()`（返回/删除后）
  - Editor → `popBackStack()`（返回/保存成功后）
- M6 在此文件新增 `ai` 路由。

### 4.4 共享组件（签名冻结）

```kotlin
// ui/components/DateTimeField.kt
@Composable
fun DateTimeField(
    label: String,
    value: LocalDateTime?,
    onChange: (LocalDateTime?) -> Unit,
    modifier: Modifier = Modifier
)
```
交互规则：
- 显示当前值（`TimeUtils.formatFull(value)`）与标签；`value != null` 时显示"清除"按钮（回调 `onChange(null)`）。
- 点击字段：先弹 `DatePickerDialog`，确认日期后弹时间选择对话框（`TimePicker`，24 小时制），确认后回调 `onChange(LocalDateTime)`。
- 首次设置（`value == null`）：默认日期 = 今天，默认时间 = 当前时刻（秒归零）。
- 日期互转必须用 UTC：
  - `LocalDate → DatePicker millis`：`date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()`
  - `DatePicker millis → LocalDate`：`Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()`
- 不使用 `readOnly` 的 `TextField` 直接监听点击（收不到点击事件），用可点击的 `Surface` / `OutlinedCard` 样式行或 `Box` 覆盖层实现。

```kotlin
// ui/components/PrioritySelector.kt
@Composable
fun PrioritySelector(
    selected: Priority,
    onSelect: (Priority) -> Unit,
    modifier: Modifier = Modifier
)
```
- 横向排列三个 `FilterChip`（高/中/低，文本取 `Priority.label`），单选。

### 4.5 ViewModel 与 Screen 签名

```kotlin
// Home
class HomeViewModel(application: Application) : AndroidViewModel(application) {
    val tasks: StateFlow<List<Task>>
    fun toggleComplete(task: Task)   // DONE → TODO（恢复）；其他 → DONE（完成）
}
@Composable
fun HomeScreen(
    onAddTask: () -> Unit,
    onTaskClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel()
)
@Composable
fun TaskItem(
    task: Task,
    onToggleComplete: (Task) -> Unit,
    onClick: (Task) -> Unit,
    modifier: Modifier = Modifier
)

// Editor
class TaskEditorViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application) {
    val uiState: StateFlow<TaskEditorUiState>
    fun onTitleChange(value: String)
    fun onDescriptionChange(value: String)
    fun onPriorityChange(value: Priority)
    fun onDueAtChange(value: LocalDateTime?)
    fun onRemindAtChange(value: LocalDateTime?)
    fun save()
    fun consumeError()   // 或 clearError()，名称二选一，保持文件内一致
}
data class TaskEditorUiState(
    val isEditMode: Boolean = false,
    val title: String = "",
    val description: String = "",
    val priority: Priority = Priority.MEDIUM,
    val dueAt: LocalDateTime? = null,
    val remindAt: LocalDateTime? = null,
    val error: String? = null,
    val saved: Boolean = false
)
@Composable
fun TaskEditorScreen(onBack: () -> Unit, viewModel: TaskEditorViewModel = viewModel())

// Detail
class TaskDetailViewModel(application: Application, savedStateHandle: SavedStateHandle) : AndroidViewModel(application) {
    val task: StateFlow<Task?>       // 仓库中按 taskId 查找，任务被删除后变为 null
    val deleted: StateFlow<Boolean>
    fun toggleComplete()
    fun delete()
}
@Composable
fun TaskDetailScreen(onBack: () -> Unit, onEdit: (Long) -> Unit, viewModel: TaskDetailViewModel = viewModel())
```

**编辑页字段范围（M2）**：标题、描述、优先级、截止时间、提醒时间。分类新建时用 `Category.DEFAULT`，编辑时保留原值（M4 才提供选择器）。状态不在编辑页修改（由详情页/首页 Checkbox 管理）。

**保存规则**：
- 新建：`addTask(Task(title = title.trim(), description = description.trim(), priority = ..., dueAt = ..., remindAt = ...))`。
- 编辑：先 `getTask(taskId)`，存在则 `updateTask(existing.copy(title = ..., description = ..., priority = ..., dueAt = ..., remindAt = ...))`，保留 `category / status / createdAt / completedAt`。
- 标题 `trim()` 后为空 → 不保存，设置 `error = "任务标题不能为空"`。
- 编辑模式下 `getTask` 返回 null（任务已不存在）→ `error = "任务不存在或已被删除"`，不保存。
- 保存成功 → `saved = true`，Screen 用 `LaunchedEffect(uiState.saved)` 调用 `onBack()`。

---

## 5. 详细任务分解

### 5.1 依赖与装配（F2-1 / F2-2）
- `libs.versions.toml`：`navigationCompose = "2.9.0"`，`androidx-navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version.ref = "navigationCompose" }`。
- `app/build.gradle.kts`：`implementation(libs.androidx.navigation.compose)`。
- 创建 `TodoApplication`，Manifest 的 `<application>` 加 `android:name=".TodoApplication"`。
- **验收**：Sync 通过；能说明 `by lazy` 为什么保证只有一个仓库实例。

### 5.2 内存版 TaskRepository（F2-3）
- 按 4.2 节实现；重点讲 `update {}` 的原子更新、`nextId` 自增、排序规则、`updateStatus` 的 `completedAt` 规则。
- **讲解要点**：为什么仓库方法都是 `suspend`（为 M3 的数据库操作预留同签名）；为什么 UI 不应该自己算 `completedAt`。
- **验收**：能口述"新增 → 列表 Flow 重新发射 → 首页刷新"的链路。

### 5.3 共享组件（F2-5）
- 先实现 `PrioritySelector`（简单），再实现 `DateTimeField`（含 UTC 转换与两级对话框）。
- **讲解要点**：`rememberDatePickerState` / `rememberTimePickerState`；`@OptIn(ExperimentalMaterial3Api::class)`；为什么 `DatePicker` 的毫秒是 UTC 午夜；`showDialog` 状态由谁持有（组件内部 `remember` 即可）。
- **验收**：在 Preview 或临时页面里能选日期 + 时间并显示 `yyyy-MM-dd HH:mm`；点"清除"变回"未设置"。

### 5.4 编辑页（F2-6）
- `TaskEditorViewModel`：
  - `taskId = savedStateHandle.get<Long>("taskId") ?: -1L`；`isEditMode = taskId != -1L`。
  - `init` 中若编辑模式则加载任务并填充 UiState。
  - 各 `onXxxChange` 用 `_uiState.update { it.copy(...) }`；`save()` 在 `viewModelScope.launch` 中校验并调用仓库；成功后 `saved = true`。
- `TaskEditorScreen`：`Scaffold` + `TopAppBar`（返回箭头 `Icons.AutoMirrored.Filled.ArrowBack`，标题"新建任务"/"编辑任务"）+ 可滚动 `Column`：
  - 标题 `OutlinedTextField`（`singleLine = true`，`isError = error != null`，`supportingText` 显示错误）
  - 描述 `OutlinedTextField`（`minLines = 3`）
  - `PrioritySelector`
  - `DateTimeField("截止时间", ...)`、`DateTimeField("提醒时间", ...)`
  - 全宽 `Button("保存")`
  - `LaunchedEffect(uiState.saved) { if (uiState.saved) onBack() }`
- **验收**：新建空标题点保存 → 提示且不返回；填标题保存 → 返回首页且新任务在列表顶部；编辑保存 → 详情与首页同步更新；返回键不保存。

### 5.5 详情页（F2-7）
- `TaskDetailViewModel`：`task = repository.tasks.map { list -> list.firstOrNull { it.id == taskId } }.stateIn(viewModelScope, WhileSubscribed(5000), null)`；`toggleComplete()` 按当前状态调 `updateStatus`；`delete()` 调 `deleteTask` 后置 `deleted = true`。
- `TaskDetailScreen`：
  - `task == null` → 显示"任务不存在或已被删除" + 返回按钮（注意：`deleted == true` 触发返回要优先处理，避免闪一下空态）。
  - 展示：标题、状态（`status.label`）、优先级（`priority.label`）、分类、描述（空则"无描述"）、创建时间、截止时间、提醒时间（`TimeUtils.formatFull`，null 显示"未设置"）、完成时间（仅 `completedAt != null` 时显示）。
  - 操作区："标记完成 / 恢复为未完成"按钮（按状态切换文案）、"编辑"按钮、`TextButton` "删除"（点击弹 `AlertDialog` 确认，确认后调用 `delete()`）。
  - `LaunchedEffect(uiState.deleted)` 为 true 时 `onBack()`。
- **验收**：详情数据完整；完成/恢复与首页联动；删除有确认弹窗，确认后返回首页且任务消失。

### 5.6 首页改造与导航接入（F2-4 / F2-8 / F2-9 / F2-10）
- `HomeViewModel` 改为 `AndroidViewModel`：移除示例数据；`tasks = repository.tasks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())`；`toggleComplete(task)` 在 `viewModelScope` 中调用 `repository.updateStatus(task.id, if (task.status == DONE) TODO else DONE)`。
- `TaskItem`：加 `onToggleComplete`、`onClick`；Checkbox `onCheckedChange = { onToggleComplete(task) }`；整卡 `clickable { onClick(task) }`。
- `HomeScreen`：签名加 `onAddTask`、`onTaskClick`；`Scaffold` 加 `floatingActionButton = { FloatingActionButton(onClick = onAddTask) { Icon(Icons.Default.Add, contentDescription = "新建任务") } }`；列表项传回调。
- `AppNavHost` 组装三条路由；`MainActivity` 改为 `setContent { ToDoTheme { AppNavHost() } }`。
- **验收**：完整闭环可走通（见第 6 节）。

---

## 6. 测试与验收清单

### 6.1 正常情况
- [x] 首页显示空状态"暂无任务"（首次启动，无示例数据）
- [x] 点 FAB 进入"新建任务"；输入标题、描述，选优先级"高"，设置截止时间与提醒时间，保存 → 返回首页，任务出现
- [x] 首页点击任务 → 详情页显示全部字段且与输入一致（时间格式 `yyyy-MM-dd HH:mm`）
- [x] 详情页点"编辑" → 编辑页带出原有内容 → 修改标题与优先级 → 保存 → 详情页和首页同步更新
- [x] 首页勾选 Checkbox → 任务变为已完成样式（删除线、变淡）；再点一次恢复为待开始
- [x] 详情页"标记完成" → 首页同步勾选；"恢复为未完成" → 首页同步取消
- [x] 详情页"删除" → 弹出确认框；点"取消"不删除；点"确认"返回首页且任务消失

### 6.2 异常情况
- [x] 新建任务标题为空或全是空格 → 点保存提示"任务标题不能为空"，停留在编辑页
- [x] 编辑页直接按返回 → 不保存修改
- [x] 首页连续新建 3 个任务 → id 不冲突、列表按创建时间倒序
- [x] 杀掉应用进程重新打开 → 任务清空（**预期行为**，M3 解决；记录在总结中）

### 6.3 边界情况
- [x] 只填标题保存 → 其余字段为默认值（描述空、优先级中、分类其他、待开始、时间未设置）
- [x] 长描述可滚动；小屏/横屏下保存按钮可点（内容可滚动）
- [x] 时间选择：跨天/跨年日期显示正确；点"清除"后保存 → 该时间变回"未设置"
- [x] 日期选择器选"今天"、时间选 00:00 → 显示为 `今天 00:00` 或 `yyyy-MM-dd 00:00`，无时区偏移（重点验证 UTC 转换）
- [x] 在详情页删除后不出现"任务不存在"闪屏
- [x] 旋转屏幕后编辑页已填内容不丢失（ViewModel 存活）

### 6.4 验收标准（全部勾选才算 M2 完成）
- [x] F2-1 ~ F2-10 全部完成
- [x] `TaskRepository` 公开签名与 4.2 节完全一致
- [x] 路由名/参数与 4.3 节一致；`DateTimeField` / `PrioritySelector` 签名与 4.4 节一致
- [x] `HomeViewModel` 中示例数据已删除，无硬编码任务
- [x] 未引入 Room、未实现分类选择/筛选/分组/提醒调度/AI
- [x] `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 通过

### 6.5 回归检查
- [x] M1：`TimeUtilsTest` 仍全部通过；首页已完成任务的删除线/变淡样式仍生效；空状态正常
- [x] M0：应用入口仍为 `MainActivity` + `ToDoTheme`

---

## 7. 易错点与常见问题

1. **路由模板与跳转字符串不一致**：`"editor?taskId={taskId}"` 是模板，跳转用 `"editor?taskId=$id"`；参数名 `taskId` 必须与 `SavedStateHandle.get<Long>("taskId")` 完全一致。
2. **`navArgument` 类型错误**：`taskId` 用 `NavType.LongType`，默认值 `-1L`（写成 `-1` 会类型不匹配）。
3. **在 `composable("editor?taskId={taskId}")` 之外拿 ViewModel**：`viewModel()` 放在 `composable` 的内容 lambda 里，才会绑定到该路由条目并拿到路由参数。
4. **DatePicker UTC 坑**：`selectedDateMillis` 按 UTC 午夜解释；用系统时区转换在东八区会得到前一天或奇怪的偏移。
5. **`readOnly = true` 的 `TextField` 点击无反应**：改用 `Surface`/`OutlinedCard` + `clickable`，或 `Box` 覆盖透明点击层。
6. **`TimePicker` 需要 `@OptIn(ExperimentalMaterial3Api::class)`**，`rememberTimePickerState` 的 `is24Hour` 要显式传 `true`。
7. **`stateIn` 的初始值**：传 `emptyList()`，否则首页首帧可能显示"暂无任务"闪烁或需要 `null` 处理。
8. **在 Composable 里直接调 `repository`**：必须经过 ViewModel。
9. **`saved` 一直为 true 导致返回后再次进入异常**：`LaunchedEffect(uiState.saved)` 只在 false→true 时触发；不要把它放进会重复执行的位置。
10. **`updateStatus` 绕过 `updateTask`**：必须走同一个写入口，保证 `completedAt` 规则唯一。
11. **删除确认对话框状态放在 ViewModel**：纯 UI 的弹窗显示状态可以放在 Screen 的 `remember`，但"是否已删除"属于业务状态放 ViewModel。

---

## 8. 本阶段禁止事项

- 不引入 Room / KSP / 数据库相关代码与依赖（M3）。
- 不修改 `Task` / `Category` / `TimeUtils` 的既有签名与字段。
- 不在编辑页加分类选择器、不在首页做分组/筛选/逾期、不实现"进行中"的入口（M4）。
- 不实现任何闹钟、通知、权限申请（M5）。
- 不引入 Hilt、Repository 接口、UseCase 类。
- 不引入 `material-icons-extended` 或其他未列依赖。
- 不提前创建 `ai/`、`reminder/`、`data/local/`、`data/remote/` 目录与文件。

---

## 9. 学习检查问题

1. 为什么 `TaskRepository` 的方法设计成 `suspend`？M3 换成 Room 后签名为什么可以不变？
2. `TodoApplication` 里为什么用 `by lazy`？如果不用会出现什么问题？
3. `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())` 三个参数分别是什么意思？
4. 编辑页和详情页的 ViewModel 怎么知道当前操作的是哪个任务？`SavedStateHandle` 的数据从哪里来？
5. 为什么 `completedAt` 的维护放在 Repository 而不是首页或详情页各自计算？
6. `DatePicker` 返回的毫秒为什么不能直接用 `atZone(ZoneId.systemDefault())` 转成日期？
7. 为什么删除确认弹窗的"显示与否"可以放 Screen，而"是否已删除"要放 ViewModel？
8. 本阶段数据为什么重启会丢？M3 需要改动哪些文件才能补上？（预期只动数据层与装配处）

---

## 10. 阶段总结与存档（完成时填写）

```
### M2 阶段总结
- 完成的功能：F2-1 ~ F2-10
- 新增文件：TodoApplication.kt、data/TaskRepository.kt、ui/navigation/AppNavHost.kt、ui/components/DateTimeField.kt、ui/components/PrioritySelector.kt、ui/editor/TaskEditorScreen.kt、ui/editor/TaskEditorViewModel.kt、ui/detail/TaskDetailScreen.kt、ui/detail/TaskDetailViewModel.kt
- 修改文件：libs.versions.toml、app/build.gradle.kts、AndroidManifest.xml、MainActivity.kt、ui/home/HomeViewModel.kt、ui/home/HomeScreen.kt、ui/home/TaskItem.kt
- 核心技术知识：Navigation Compose（NavHost / composable / navArgument / NavType / popBackStack）、AndroidViewModel + TodoApplication、stateIn(WhileSubscribed)、SavedStateHandle 路由参数、MutableStateFlow.update、DatePicker UTC 毫秒与时间选择、AlertDialog 确认、表单校验与单向数据流
- 重要执行流程：HomeScreen 点击 FAB → Routes.editor() → TaskEditorViewModel.save() → TaskRepository.addTask → tasks Flow 发射 → HomeScreen 重组
- 已知问题：数据仅存内存，进程重启丢失（M3 解决）
- 依赖偏差：Material3 1.4.0（Compose BOM 2026.02.01）不再传递依赖 material-icons-core，导致 Icons.Default.* 无法解析；已在 libs.versions.toml + app/build.gradle.kts 显式引入 `androidx.compose.material:material-icons-core`（BOM 管理，1.7.8），并同步记录在 docs/architecture.md §8/§10
- Git Commit：feat(M2): add task CRUD with in-memory repository and navigation
- 下一阶段目标：M3 Room 数据库与数据持久化（TaskDao、AppDatabase、Converters、Repository 换实现）
```

# M4 · 任务分类与进度管理（task-management）

> 前置里程碑：M3 ｜ 后续里程碑：M5 ｜ 文档状态：已验收（2026-12-19）
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 4、5、7 节

---

## 0. 一页速览

- **一句话目标**：补齐"分类 + 进度"两条主线：预设/自定义分类与筛选、三状态管理、逾期识别、首页分组展示。
- **前置条件**：M3 已验收（Room 持久化正常）。
- **交付物**：自定义分类表 + 数据库迁移；`Task.isOverdue`；首页分组/状态筛选/分类筛选；`CategorySelector`；编辑页分类选择与新建分类；详情页三状态切换。
- **不做什么**：不做提醒调度（M5）、不做 AI（M6/M7）、不做统计报表/甘特图、不做自定义分类的删除与重命名。

---

## ⚠ 开始前必须确认的事项（对应 development-plan.md Q1、Q2）

| 编号 | 问题 | 本文档默认方案 |
|---|---|---|
| Q1 | "今日待办"如何定义？未来截止/无截止时间的任务放哪？ | 采用 `architecture.md` 7.5 的五组互斥分组：已逾期 → 今日待办 → 进行中 → 待开始 → 已完成；额外增加"待开始"组承载未来/无期限的未完成任务 |
| Q2 | 自定义分类是否需要删除/重命名？ | 不支持，仅支持新增与选择（需求未要求） |

> 用户确认后再开始编码；若选择不同方案，先更新 `architecture.md` 7.5 与本文档。

---

## 1. 开发目标

### 1.1 要解决的问题

1. 需求要求"每个任务有分类"，预设 学习/工作/生活/其他，支持自定义分类并按分类筛选 → 目前分类字段存在但不可选、不可筛。
2. 需求要求任务状态有三种（待开始/进行中/已完成），已完成可恢复，逾期自动识别 → 目前只有"完成/未完成"切换。
3. 需求要求首页展示 今日待办、进行中、已完成、已逾期，并提供状态筛选查看历史已完成任务 → 目前首页是单一平铺列表。
4. 自定义分类需要持久化 → 需要第二张表，同时学习 Room 数据库升级与迁移。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F4-1 | `Task` 增加 `isOverdue(now)` 成员函数（M4 契约） |
| F4-2 | 新增 `CategoryEntity`、`CategoryDao`；`AppDatabase` 升级到 version 2 并编写 `MIGRATION_1_2` |
| F4-3 | `TaskRepository` 新增 `allCategories`、`addCustomCategory(name)`；`TodoApplication` 注入 `categoryDao` |
| F4-4 | 新增共享组件 `CategorySelector`（预设 + 自定义 + "+ 新建分类"弹窗） |
| F4-5 | 编辑页支持选择/新建分类（新建与编辑都生效） |
| F4-6 | 详情页状态改为三态选择（待开始/进行中/已完成），保留删除与编辑 |
| F4-7 | 新增 `TaskGroup`（分组规则 + 排序）与 `StatusFilter` |
| F4-8 | `HomeViewModel` 升级为 `uiState`：分组视图 + 平铺筛选视图 + 状态/分类筛选组合 |
| F4-9 | `HomeScreen` 展示筛选栏与分组标题；`TaskItem` 增加状态标签与逾期样式 |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 修改 | `model/Task.kt`（只加 `isOverdue`） |
| 修改 | `model/Category.kt`（可加 `fun isPreset(name: String): Boolean`） |
| 新增 | `data/local/CategoryEntity.kt`、`data/local/CategoryDao.kt` |
| 修改 | `data/local/AppDatabase.kt`（version 2、新实体、`categoryDao()`、`MIGRATION_1_2`） |
| 修改 | `data/TaskRepository.kt`（构造加 `categoryDao`，新增两个成员） |
| 修改 | `TodoApplication.kt`（注入 `categoryDao`） |
| 新增 | `ui/components/CategorySelector.kt` |
| 新增 | `ui/home/TaskGroup.kt` |
| 修改 | `ui/home/HomeViewModel.kt`、`ui/home/HomeScreen.kt`、`ui/home/TaskItem.kt` |
| 修改 | `ui/editor/TaskEditorScreen.kt`、`ui/editor/TaskEditorViewModel.kt` |
| 修改 | `ui/detail/TaskDetailScreen.kt`、`ui/detail/TaskDetailViewModel.kt` |
| 只读 | `util/TimeUtils.kt`、`ui/navigation/AppNavHost.kt`、`ui/components/DateTimeField.kt`、`ui/components/PrioritySelector.kt`、`MainActivity.kt` |

### 1.4 本阶段不涉及

- 不修改 `Task` 字段；不修改既有 Repository 方法签名与语义。
- 不实现自定义分类的删除、重命名、排序。
- 不做提醒调度、权限、通知（M5）；不做 AI（M6）。
- 不做统计报表、甘特图、多维度分析（需求明确不做）。
- 不改导航路由（仍为 home / editor / detail）。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| Room 数据库版本与 `Migration` | 已安装用户的表结构升级不能丢数据 | `MIGRATION_1_2` 创建 `custom_categories` 表 |
| `@Insert(onConflict = IGNORE)` | 自定义分类名为主键，重复插入静默忽略 | `CategoryDao.insert` |
| Flow 的 `map` / `combine` | 把多个数据源与筛选状态合成为 UI 状态 | `allCategories`；`HomeViewModel.uiState` |
| 派生状态与筛选逻辑放 ViewModel | UI 只负责渲染，规则集中可测 | 分组、排序、过滤 |
| 枚举 + 扩展函数表达业务分组 | 把"任务属于哪一组"变成纯函数 | `Task.groupFor(now)` |
| `LocalDate` 比较与时间边界 | "今天"按日期比较；`isBefore` 严格小于 | 今日待办、逾期判定 |
| 时间参数 `now` 默认值 | 纯函数便于测试与推理 | `groupFor(now)`、`isOverdue(now)` |
| `FilterChip` / `FlowRow` | 横向可换行的单选筛选条 | 状态筛选、分类筛选、`CategorySelector` |
| `AlertDialog` + 输入校验 | 新建分类需要输入并防止非法值 | `CategorySelector` 的新建分类弹窗 |
| 三态状态机 | 状态切换集中在一个入口维护 `completedAt` | 详情页 `setStatus` |

---

## 3. 前置契约（M1–M3 产出，不得破坏）

- `Task` 字段集合与默认值（architecture.md 第 4 节）；Room `tasks` 表结构不变。
- `TaskRepository` 既有方法签名与语义不变；`updateStatus` 的 `completedAt` 规则不变。
- `TodoApplication.taskRepository` 属性名不变。
- 导航路由、`HomeScreen` 已有回调参数、`TaskEditorScreen(onBack)`、`TaskDetailScreen(onBack, onEdit)` 签名不破坏（只允许追加带默认值的参数或内部状态升级）。
- 首页 Checkbox 行为不变：未完成 → 完成；已完成 → 恢复为待开始。

---

## 4. 本阶段产出契约（后续阶段依赖，冻结）

### 4.1 `model/Task.kt` 追加

```kotlin
fun isOverdue(now: LocalDateTime = LocalDateTime.now()): Boolean =
    dueAt != null && status != TaskStatus.DONE && dueAt.isBefore(now)
```

### 4.2 `model/Category.kt` 追加（可选）

```kotlin
fun isPreset(name: String): Boolean = name in PRESETS
```

### 4.3 分类表与 DAO

```kotlin
// data/local/CategoryEntity.kt
@Entity(tableName = "custom_categories")
data class CategoryEntity(
    @PrimaryKey val name: String
)

// data/local/CategoryDao.kt
@Dao
interface CategoryDao {
    @Query("SELECT * FROM custom_categories ORDER BY name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CategoryEntity)
}
```

### 4.4 `AppDatabase`（version 2）

```kotlin
@Database(entities = [Task::class, CategoryEntity::class], version = 2, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_categories` (`name` TEXT NOT NULL, PRIMARY KEY(`name`))"
                )
            }
        }
        // getInstance 中 .addMigrations(MIGRATION_1_2)
    }
}
```
- 迁移 SQL 必须与 Room 期望的建表语句一致（列类型、NOT NULL、主键），否则运行时报 schema 校验失败。

### 4.5 `TaskRepository` 新增

```kotlin
class TaskRepository(
    private val taskDao: TaskDao,
    private val categoryDao: CategoryDao
) {
    val allCategories: Flow<List<String>>   // 预设在前 + 自定义（过滤掉与预设同名的，去重）

    suspend fun addCustomCategory(name: String)
    // trim 后：空、长度 > 10、属于预设 → 忽略；已存在由 IGNORE 处理
}
```
- `allCategories` 实现参考：`categoryDao.observeAll().map { entities -> Category.PRESETS + entities.map { it.name }.filterNot { it in Category.PRESETS } }`。
- 其余既有方法不变。

### 4.6 `ui/home/TaskGroup.kt`

```kotlin
enum class TaskGroup(val label: String) {
    OVERDUE("已逾期"), TODAY("今日待办"), IN_PROGRESS("进行中"), TODO("待开始"), DONE("已完成")
}

enum class StatusFilter(val label: String) {
    ALL("全部"), TODO("待开始"), IN_PROGRESS("进行中"), DONE("已完成"), OVERDUE("已逾期")
}

fun Task.groupFor(now: LocalDateTime = LocalDateTime.now()): TaskGroup {
    // 1. status == DONE                         → DONE
    // 2. isOverdue(now)                          → OVERDUE
    // 3. dueAt?.toLocalDate() == now.toLocalDate() → TODAY
    // 4. status == IN_PROGRESS                   → IN_PROGRESS
    // 5. 其余                                     → TODO
}
```
**排序规则**：各分组内按 `dueAt` 升序（`null` 排最后）；`DONE` 组按 `completedAt` 降序（`null` 排最后）。平铺筛选列表同样按此规则（`DONE` 按 `completedAt` 降序，其余按 `dueAt` 升序 null 最后）。

### 4.7 `HomeViewModel` / `HomeScreen` / `TaskItem`

```kotlin
data class TaskSection(val group: TaskGroup, val tasks: List<Task>)

data class HomeUiState(
    val sections: List<TaskSection> = emptyList(),  // statusFilter == ALL 时使用（不显示空分组）
    val flatTasks: List<Task> = emptyList(),        // statusFilter != ALL 时使用
    val statusFilter: StatusFilter = StatusFilter.ALL,
    val categoryFilter: String? = null,             // null 表示"全部分类"
    val categories: List<String> = emptyList(),     // 预设 + 自定义
    val hasAnyTask: Boolean = false                 // 用于区分"暂无任务"与"没有符合条件的任务"
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    val uiState: StateFlow<HomeUiState>             // 替代 M2 的 tasks（仅 HomeScreen 使用）
    fun setStatusFilter(filter: StatusFilter)
    fun setCategoryFilter(category: String?)        // null = 全部
    fun toggleComplete(task: Task)                  // 行为不变
}
```
- 筛选语义（状态与分类同时生效，AND）：
  - 分类筛选：`categoryFilter == null || task.category == categoryFilter`。
  - 状态筛选：`ALL` 分组展示；`TODO` → `status == TODO`；`IN_PROGRESS` → `status == IN_PROGRESS`；`DONE` → `status == DONE`；`OVERDUE` → `task.isOverdue(now)`。非 ALL 时用平铺列表展示，不显示分组标题。
- `HomeScreen(onAddTask, onTaskClick, modifier, viewModel)` 签名不变（M6 再加 `onOpenAi`）。
  - TopAppBar 下方：分类筛选 `LazyRow`/`FlowRow`（"全部" + `categories`）；状态筛选 `LazyRow`/`FlowRow`（`StatusFilter.entries`）。
  - 内容区：空状态文案区分 `hasAnyTask`（"暂无任务" / "没有符合条件的任务"）；分组视图每组显示组标题（含任务数，如"已逾期（2）"）；平铺视图直接列出。
- `TaskItem(task, onToggleComplete, onClick, modifier)` 签名不变；展示规则追加：
  - 信息行改为：`分类 · 优先级 · 状态 · 截止：{时间}`。
  - 逾期任务（`task.isOverdue()`）：截止时间文字用 `colorScheme.error`，并在前面加"已逾期"标识；已完成任务即使过期也不显示逾期样式。
  - 已完成样式（删除线、变淡）保持 M1 规则。

### 4.8 `CategorySelector`

```kotlin
// ui/components/CategorySelector.kt
@Composable
fun CategorySelector(
    categories: List<String>,
    selected: String,
    onSelect: (String) -> Unit,
    onCreateCategory: (String) -> Unit,
    modifier: Modifier = Modifier
)
```
- 用 `FlowRow` 展示分类 `FilterChip`（单选，选中高亮），末尾一个 `"+ 新建分类"` `FilterChip`。
- 点击"新建分类"弹 `AlertDialog`：`OutlinedTextField` 输入名称；确认时校验：去空白后为空 → 提示"分类名称不能为空"；长度 > 10 → 提示"分类名称不能超过 10 个字"；已存在于 `categories` → 提示"该分类已存在"（或直接选中，二选一，保持简单）；校验通过 → 调用 `onCreateCategory(trimmed)` 并关闭弹窗。

### 4.9 编辑页与详情页变更

```kotlin
// TaskEditorViewModel 追加
data class TaskEditorUiState(
    // ...M2 字段不变，追加：
    val category: String = Category.DEFAULT
)
// 追加函数：
fun onCategoryChange(category: String)
fun onCreateCategory(name: String)      // 调用 repository.addCustomCategory(name)，随后选中该分类
// 追加只读状态：
val categories: StateFlow<List<String>> // repository.allCategories.stateIn(...)
```
- 编辑页表单顺序：标题 → 描述 → 分类（`CategorySelector`）→ 优先级 → 截止时间 → 提醒时间 → 保存。
- 保存时把 `category` 写入新建的 `Task` 或 `existing.copy(category = ...)`。

```kotlin
// TaskDetailViewModel 变更
fun setStatus(status: TaskStatus)       // 替代 M2 的 toggleComplete()，调用 repository.updateStatus
fun delete()                            // 不变
```
- 详情页：状态区显示当前状态，并提供三个 `FilterChip`（待开始/进行中/已完成）调用 `setStatus`；其余展示与删除确认不变。首页 Checkbox 仍走 `HomeViewModel.toggleComplete`。

---

## 5. 详细任务分解

### 5.1 模型与分组纯函数（F4-1 / F4-7）
- `Task.isOverdue(now)`；`TaskGroup.kt`（枚举、`groupFor`、排序比较器）。
- **讲解要点**：为什么判断顺序决定互斥性（已完成永远不进逾期）；`isBefore` 与"等于当前时刻"的边界；`now` 参数让规则可单测。
- **验收**：能用 M1 的示例任务口头推演分组结果。

### 5.2 分类表、DAO 与迁移（F4-2）
- 创建 `CategoryEntity`、`CategoryDao`；`AppDatabase` 升 version 2、注册实体、`MIGRATION_1_2`、`addMigrations`。
- **讲解要点**：不写迁移直接升级会发生什么（`IllegalStateException: A migration from 1 to 2 was required`）；迁移 SQL 必须和 Room 生成的建表语句一致；`exportSchema = false` 的代价。
- **验收**：先安装 M3 版本并建一条任务，再覆盖安装 M4 版本：不崩溃、原任务仍在、能新增自定义分类。

### 5.3 仓库与装配（F4-3）
- `TaskRepository` 构造加 `categoryDao`；实现 `allCategories`、`addCustomCategory`；`TodoApplication` 传入 `database.categoryDao()`。
- **验收**：能说明 `allCategories` 如何组合预设与自定义、为何要过滤同名。

### 5.4 CategorySelector 与编辑页（F4-4 / F4-5）
- 实现 `CategorySelector`（`FlowRow` 可能需要 `@OptIn(ExperimentalLayoutApi::class)`）。
- 编辑页加分类区：收集 `categories`，`onSelect`/`onCreateCategory` 接到 ViewModel；新建分类后自动选中。
- **验收**：新建任务时能选预设；能新建自定义分类并立即选中；保存后详情页分类正确；重启后自定义分类仍在。

### 5.5 详情页三状态（F4-6）
- `TaskDetailViewModel.setStatus`；详情页状态 `FilterChip` 组。
- **验收**：待开始 → 进行中 → 已完成 → 待开始，首页分组与 Checkbox 同步；`completedAt` 显示/清空正确。

### 5.6 首页分组与筛选（F4-8 / F4-9）
- `HomeViewModel`：`_statusFilter`、`_categoryFilter` 两个 `MutableStateFlow`；用 `combine(repository.tasks, repository.allCategories, _statusFilter, _categoryFilter)` 生成 `HomeUiState`（在 `stateIn` 前完成过滤/分组/排序）。
- `HomeScreen`：两条筛选栏 + 内容区（分组/平铺/空状态）；`TaskItem` 状态与逾期样式。
- **讲解要点**：`combine` 的触发时机；筛选状态为什么放 ViewModel 而不是 Composable 的 `remember`（旋转屏幕后保留）。
- **验收**：见第 6 节。

---

## 6. 测试与验收清单

### 6.1 正常情况
- [x] 新建任务：可选 学习/工作/生活/其他；可点"+ 新建分类"输入"运动" → 立即选中并保存；首页分类筛选栏出现"运动"
- [x] 编辑已有任务：带出原分类；改分类保存后详情与筛选结果同步
- [x] 重启应用：自定义分类与任务分类仍在
- [x] 详情页切换 待开始 → 进行中：首页"进行中"组出现该任务
- [x] 详情页切到 已完成：首页"已完成"组出现、Checkbox 勾选、显示完成时间；恢复 待开始：回到对应分组、完成时间消失
- [x] 创建一个截止时间为昨天的未完成任务 → 首页"已逾期"组，截止时间红色并标"已逾期"
- [x] 完成一个逾期任务 → 从"已逾期"移到"已完成"，不再显示逾期样式
- [x] 状态筛选"已完成"：平铺展示全部已完成任务，按完成时间倒序（查看历史）
- [x] 分类筛选"学习"：只显示学习分类；再叠加状态筛选"进行中"：两个条件同时生效
- [x] 分类筛选"全部"恢复显示所有；状态"全部"恢复分组视图

### 6.2 异常情况
- [x] 新建分类：空/全空格 → 提示不能为空；超过 10 字 → 提示过长；输入"学习"（预设）或已存在的自定义 → 提示已存在；均不产生重复项
- [x] 未做迁移直接升级（模拟：临时删掉 `addMigrations`）→ 观察崩溃日志并理解原因 → 恢复迁移
- [x] 从 M3 版本覆盖安装 M4 版本：已有任务保留，不崩溃

### 6.3 边界情况
- [x] 截止时间正好是当前分钟/刚过去几秒的任务：按 `dueAt.isBefore(now)` 归入已逾期
- [x] 截止时间为今天 23:59 的待开始任务 → "今日待办"；为明天 → "待开始"
- [x] 状态为进行中且截止时间是今天 → "今日待办"（分组顺序优先于进行中）
- [x] 无截止时间的进行中任务 → "进行中"组
- [x] 已完成但截止时间已过 → "已完成"组，不显示逾期
- [x] 所有分组为空 + 无筛选 → "暂无任务"；有任务但筛选无结果 → "没有符合条件的任务"
- [x] 只有一个分类筛选结果为空时同样显示"没有符合条件的任务"
- [x] 旋转屏幕后筛选条件保留（状态在 ViewModel）

### 6.4 验收标准（全部勾选才算 M4 完成）
- [x] F4-1 ~ F4-9 全部完成
- [x] Q1、Q2 已与用户确认且实现一致
- [x] 数据库 version = 2，`MIGRATION_1_2` 生效；`custom_categories` 表结构正确
- [x] `TaskRepository` 既有方法签名未变；`Task` 字段未变
- [x] `CategorySelector` 签名与 4.8 节一致；`HomeScreen`/`TaskItem` 签名未破坏
- [x] 未实现提醒、AI、自定义分类删除/重命名、统计报表
- [x] `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 通过

### 6.5 回归检查
- [x] M3：新建/编辑/删除/完成/恢复/详情/标题校验 + 重启持久化正常
- [x] M2：导航往返、返回不保存、删除确认弹窗正常
- [x] M1：`TimeUtilsTest` 通过；已完成样式、空标题样式正常

---

## 7. 易错点与常见问题

1. **升级版本号但没写迁移**：运行即崩溃 `A migration from 1 to 2 was required`；只改 version 不写 migration 不行。
2. **迁移 SQL 与实体定义不一致**：例如漏了 `NOT NULL` 或主键声明 → Room 打开数据库时 schema 校验失败。
3. **分组判断顺序写反**：先判逾期会把已完成的过期任务放进"已逾期"；必须 `DONE` 最先判断。
4. **"今天"用 `dueAt.toLocalDate() == LocalDate.now()` 却与传入的 `now` 不一致**：`groupFor(now)` 内部必须用同一个 `now`。
5. **逾期边界**：用 `!dueAt.isAfter(now)` 会把"正好等于当前时刻"也算逾期，与 `isOverdue` 定义不一致；统一用 `isBefore`。
6. **自定义分类重复**：只靠 UI 校验不够，DAO 用 `IGNORE` + 仓库过滤保证幂等。
7. **`FlowRow` 需要 opt-in**：`@OptIn(ExperimentalLayoutApi::class)`。
8. **筛选状态放在 Composable 的 `remember`**：旋转后丢失；放 ViewModel。
9. **`combine` 里直接 `LocalDateTime.now()`**：每次数据变化时间都在变，排序/分组在边界时刻可能抖动；可以在 combine 内取一次 `now` 供本次计算使用即可。
10. **编辑页保存时把分类弄丢**：新建用 `uiState.category`，编辑用 `existing.copy(category = uiState.category)`，不要重新构造丢掉其他字段。
11. **详情页还留着 M2 的"标记完成"按钮**：M4 起由三态选择器取代，避免两套入口状态不一致（首页 Checkbox 仍保留）。

---

## 8. 本阶段禁止事项

- 不新增/删除 `Task` 字段；不改变 `tasks` 表结构。
- 不修改 `TaskRepository` 既有方法签名与语义。
- 不实现自定义分类删除/重命名/排序。
- 不实现提醒、权限、通知（M5）；不实现 AI（M6/M7）。
- 不做统计图表、甘特图、多维度分析。
- 不引入新依赖（本阶段不需要任何新库）。
- 不改导航路由与 `DateTimeField` / `PrioritySelector` 的签名。

---

## 9. 学习检查问题

1. 为什么数据库从 version 1 升到 2 必须写 `Migration`？不写会发生什么？迁移 SQL 为什么要和 Room 的建表语句一致？
2. `Task.groupFor(now)` 的判断顺序为什么不能调整？举一个顺序错误导致 bug 的例子。
3. `isOverdue` 为什么要求 `status != DONE`？如果首页分组和 `isOverdue` 各自写一套判断会有什么风险？
4. `HomeViewModel.uiState` 是怎么由四个数据源合成的？`combine` 什么时候会重新计算？
5. 筛选状态为什么放在 ViewModel 里？旋转屏幕时发生了什么？
6. 自定义分类的"去重"在哪些层做了保护？为什么不能只靠 UI 校验？
7. 为什么"今日待办"包含"进行中且今天截止"的任务？这个优先级体现了什么产品考虑？
8. 详情页为什么改成三态选择器而不是再加一个"开始任务"按钮？

---

## 10. 阶段总结与存档（完成时填写）

```
### M4 阶段总结
- 完成功能：F4-1 ~ F4-9 全部完成
- 新增文件：data/local/CategoryEntity.kt、data/local/CategoryDao.kt、ui/components/CategorySelector.kt、ui/home/TaskGroup.kt
- 修改文件：model/Task.kt、model/Category.kt、data/local/AppDatabase.kt、data/TaskRepository.kt、TodoApplication.kt、ui/home/HomeViewModel.kt、ui/home/HomeScreen.kt、ui/home/TaskItem.kt、ui/editor/TaskEditorScreen.kt、ui/editor/TaskEditorViewModel.kt、ui/detail/TaskDetailScreen.kt、ui/detail/TaskDetailViewModel.kt
- 核心技术知识：Room 版本升级与 Migration；@Insert(onConflict = IGNORE) 幂等写入；Flow 的 map/combine 合成 UI 状态；分组规则写成纯函数 groupFor(now)；FilterChip/FlowRow 筛选条；三态状态机统一维护 completedAt
- 重要执行流程：HomeViewModel.uiState = combine(repository.tasks, repository.allCategories, statusFilter, categoryFilter) → 先按分类过滤 → 再按状态分流（ALL 分组 / 其他平铺）→ 分组内排序 → HomeScreen 渲染筛选栏与分组标题
- 测试结论：第 6 节正常 10 项、异常 3 项、边界 8 项、验收 7 项、回归 3 项全部通过；assembleDebug 与 testDebugUnitTest 通过；M3→M4 真实覆盖安装验证迁移成功（user_version 1 → 2，原任务保留，custom_categories 建表成功）
- 已知问题：无；自定义分类按设计不支持删除/重命名（Q2 已确认）
- Git Commit 建议：feat(M4): add categories, home grouping, filters and task status management
- 下一阶段目标：M5 Android 定时提醒（ReminderScheduler、Receiver、通知渠道、权限、开机恢复）
```

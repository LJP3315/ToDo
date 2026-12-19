# M3 · Room 数据库与数据持久化（room-database）

> 前置里程碑：M2 ｜ 后续里程碑：M4 ｜ 文档状态：待验收（2026-12-19）
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 4、5 节

---

## 0. 一页速览

- **一句话目标**：用 Room 替换内存仓库，让任务数据在应用重启后不丢失，同时 **UI 与 ViewModel 基本零改动**。
- **前置条件**：M2 已验收（内存版 `TaskRepository` 及完整 CRUD 闭环可用）。
- **交付物**：KSP + Room 依赖；`Task` 加 Room 注解；`Converters`、`TaskDao`、`AppDatabase`；`TaskRepository` 换为 Room 实现；`TodoApplication` 装配数据库。
- **不做什么**：不改 UI、不改 ViewModel、不加新功能、不做分类表与迁移（M4）、不做提醒与 AI。

---

## 1. 开发目标

### 1.1 要解决的问题

1. M2 的数据只在内存里，进程被杀就丢失 → 需要本地数据库持久化。
2. 需要学习 Room 的基本组成（Entity / DAO / Database / TypeConverter）与 Kotlin 注解处理（KSP）。
3. 验证 M2 留下的架构设计：**只改数据层与装配处，UI / ViewModel 不动**（体会"同 API 换实现"）。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F3-1 | 配置 KSP 插件与 Room 依赖（版本目录 + 根/模块 Gradle） |
| F3-2 | 给 `Task` 添加 `@Entity`、`@PrimaryKey(autoGenerate = true)`（字段不变） |
| F3-3 | 创建 `data/local/Converters.kt`（`LocalDateTime` ↔ `Long`） |
| F3-4 | 创建 `data/local/TaskDao.kt` |
| F3-5 | 创建 `data/local/AppDatabase.kt`（version 1，单例） |
| F3-6 | 重写 `TaskRepository` 为 Room 实现（公开 API 完全不变） |
| F3-7 | 修改 `TodoApplication`：构造数据库与 DAO 并注入仓库 |
| F3-8 | 验证重启后数据持久化；检查 Room 生成的代码（`TaskDao_Impl`） |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 修改 | `gradle/libs.versions.toml`（ksp 插件、room 库） |
| 修改 | `build.gradle.kts`（根：`alias(libs.plugins.ksp) apply false`） |
| 修改 | `app/build.gradle.kts`（应用 ksp 插件、room 依赖） |
| 修改 | `app/src/main/java/com/lyon/todo/model/Task.kt`（仅加注解与 import） |
| 新增 | `app/src/main/java/com/lyon/todo/data/local/Converters.kt` |
| 新增 | `app/src/main/java/com/lyon/todo/data/local/TaskDao.kt` |
| 新增 | `app/src/main/java/com/lyon/todo/data/local/AppDatabase.kt` |
| 修改 | `app/src/main/java/com/lyon/todo/data/TaskRepository.kt`（换实现） |
| 修改 | `app/src/main/java/com/lyon/todo/TodoApplication.kt`（装配） |
| 可选新增 | `app/src/androidTest/java/com/lyon/todo/TaskDaoTest.kt`（可选 DAO 仪器测试） |
| 只读 | 所有 `ui/**`、`util/**`、`model/Category.kt`、`AndroidManifest.xml` |

### 1.4 本阶段不涉及

- 不修改任何 Screen / ViewModel / 导航（如果发现必须改，说明契约被破坏，先停下排查）。
- 不新增/删除 `Task` 字段，不改 `Task` 默认值。
- 不创建自定义分类表，不做数据库升级/迁移（M4 会升到 version 2 并写 `MIGRATION_1_2`）。
- 不涉及提醒（M5）与 AI（M6）。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| Room 是什么 / 与 SQLite 的关系 | 官方 ORM，编译期校验 SQL | 替代手写 SQLiteOpenHelper |
| 注解处理与 KSP | 编译期生成 `TaskDao_Impl` 等代码 | `ksp(room-compiler)`；版本必须与 Kotlin 匹配 |
| `@Entity` / `@PrimaryKey(autoGenerate)` | 类 ↔ 表、字段 ↔ 列、主键自增 | `Task` 即 `tasks` 表；`id = 0` 时自增 |
| `@Dao` / `@Query` / `@Insert` / `@Update` | 声明式数据访问 | `TaskDao` |
| `Flow<List<Task>>` 返回值 | 表变化时自动重新发射查询结果 | 首页自动刷新，无需手动通知 |
| `suspend` DAO 方法 | Room 自动在后台线程执行 | `insert/update/getById/deleteById` |
| `@TypeConverters` | Room 不认识的类型需要转换器 | `LocalDateTime` ↔ epoch millis |
| 枚举的存储 | Room 自动把枚举存为名称字符串 | `Priority` / `TaskStatus` 无需 Converter |
| 数据库单例 | 避免重复创建连接、保证唯一实例 | `AppDatabase.getInstance` |
| `applicationContext` | 避免持有 Activity 引用导致泄漏 | 构造数据库时使用 |

---

## 3. 前置契约（M2 产出，不得破坏）

- `TaskRepository` 公开 API（architecture.md 5.1）：`tasks`、`getTask`、`addTask`、`updateTask`、`deleteTask`、`updateStatus`，签名与语义完全一致。
- `updateStatus` 的 `completedAt` 规则不变。
- `TodoApplication.taskRepository` 属性名不变。
- `Task` 字段集合与默认值不变（只允许追加注解）。

---

## 4. 本阶段产出契约（后续阶段依赖，冻结）

### 4.1 `model/Task.kt` 的注解（只增不改）

```kotlin
@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    // ...其余字段保持 M1 定义不变
)
```
- `Priority`、`TaskStatus` 由 Room 自动按枚举名（`"HIGH"`、`"TODO"` 等）存为 TEXT，不加 Converter。

### 4.2 `data/local/Converters.kt`

```kotlin
package com.lyon.todo.data.local

class Converters {
    @TypeConverter
    fun fromLocalDateTime(value: LocalDateTime?): Long? =
        value?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()

    @TypeConverter
    fun toLocalDateTime(value: Long?): LocalDateTime? =
        value?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }
}
```

### 4.3 `data/local/TaskDao.kt`

```kotlin
@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: Long): Task?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: Task): Long        // 返回自增主键

    @Update
    suspend fun update(task: Task)              // 返回受影响行数，可在实现里忽略

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: Long)
}
```
- M5 会在此接口追加 `getAllOnce(): List<Task>`（`@Query("SELECT * FROM tasks")`），其他方法不改。

### 4.4 `data/local/AppDatabase.kt`

```kotlin
@Database(entities = [Task::class], version = 1, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao

    companion object {
        private const val DB_NAME = "todo.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                ).build().also { INSTANCE = it }
            }
    }
}
```
- 数据库文件：`todo.db`。M4 将升为 `version = 2`，新增 `CategoryEntity` 与 `MIGRATION_1_2`。

### 4.5 `TaskRepository`（Room 实现）

```kotlin
class TaskRepository(private val taskDao: TaskDao) {
    val tasks: Flow<List<Task>> = taskDao.observeAll()

    suspend fun getTask(id: Long): Task? = taskDao.getById(id)

    suspend fun addTask(task: Task): Long = taskDao.insert(task.copy(id = 0))

    suspend fun updateTask(task: Task) {
        taskDao.update(task)
    }

    suspend fun deleteTask(id: Long) {
        taskDao.deleteById(id)
    }

    suspend fun updateStatus(id: Long, status: TaskStatus) {
        val task = getTask(id) ?: return
        val completedAt = if (status == TaskStatus.DONE) task.completedAt ?: LocalDateTime.now() else null
        updateTask(task.copy(status = status, completedAt = completedAt))
    }
}
```
- 排序由 SQL 的 `ORDER BY createdAt DESC, id DESC` 保证（与 M2 内存实现一致）。
- 构造参数属于内部装配细节，仅 `TodoApplication` 调用。

### 4.6 `TodoApplication`

```kotlin
class TodoApplication : Application() {
    private val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val taskRepository: TaskRepository by lazy { TaskRepository(database.taskDao()) }
}
```

---

## 5. 详细任务分解

### 5.1 配置 KSP 与 Room（F3-1）
- `gradle/libs.versions.toml`：
  - `[versions]`：`ksp = "2.2.10-2.0.2"`（前缀必须与 Kotlin 版本一致）、`room = "2.7.2"`。
  - `[libraries]`：`androidx-room-runtime`、`androidx-room-ktx`（均 `version.ref = "room"`）、`androidx-room-compiler`（`version.ref = "room"`，仅用于 `ksp(...)`）。
  - `[plugins]`：`ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }`。
- 根 `build.gradle.kts`：`alias(libs.plugins.ksp) apply false`。
- `app/build.gradle.kts`：plugins 加 `alias(libs.plugins.ksp)`；dependencies 加 `implementation(libs.androidx.room.runtime)`、`implementation(libs.androidx.room.ktx)`、`ksp(libs.androidx.room.compiler)`。
- **讲解要点**：为什么 Room 用 `ksp(...)` 而不是 `implementation(...)`；KSP 版本为什么必须匹配 Kotlin 版本。
- **验收**：Sync 通过；若版本解析失败按 architecture.md 第 10 节处理并回填。

### 5.2 实体与转换器（F3-2 / F3-3）
- 给 `Task` 加 `@Entity(tableName = "tasks")` 与 `@PrimaryKey(autoGenerate = true)`，仅加 import 与两行注解。
- 实现 `Converters`（注意使用 `ZoneId.systemDefault()`，可空输入输出）。
- **验收**：编译时 Room 不再报 "Cannot figure out how to save this field into database"。

### 5.3 TaskDao 与 AppDatabase（F3-4 / F3-5）
- 按 4.3、4.4 节实现。
- **讲解要点**：`@Query` 的 SQL 在编译期校验（故意写错列名看报错）；`Flow` 返回值的查询由 Room 在后台线程执行、表变化自动重发；`suspend` 方法不能在主线程直接调用；`@Volatile` + `synchronized` 双检锁单例；`exportSchema = false` 的取舍。
- **验收**：`./gradlew :app:assembleDebug` 成功；在 `app/build/generated/ksp/debug/java/com/lyon/todo/data/local/` 下能看到 `TaskDao_Impl`（路径以实际为准），读懂它如何实现 `insert`（`id == 0` 时用 `SQLiteStatement` 自增并回填 `lastInsertRowId`）。

### 5.4 仓库换实现与装配（F3-6 / F3-7）
- 按 4.5 节重写 `TaskRepository`；按 4.6 节修改 `TodoApplication`。
- 确认 **没有改动** 任何 `ui/**` 文件（`git status` / diff 自查）。
- **验收**：首页、编辑页、详情页行为与 M2 完全一致，但重启应用后数据保留。

### 5.5 验证生成代码与数据文件（F3-8）
- Android Studio Device Explorer 查看 `/data/data/com.lyon.todo/databases/todo.db`（需 debug 包、真机或模拟器）。
- 可选：用 `adb shell` 检查数据库文件存在；理解 `-wal`/`-shm` 是 WAL 模式文件。
- 可选：编写 `TaskDaoTest`（androidTest，内存数据库 `Room.inMemoryDatabaseBuilder(...).allowMainThreadQueries()`）验证 insert/update/delete/observeAll。
- 收尾：跑构建、单测、回归清单，填写第 10 节。

---

## 6. 测试与验收清单

### 6.1 正常情况
- [x] `./gradlew :app:assembleDebug` 成功，KSP 生成 `TaskDao_Impl`（实际路径：`app/build/generated/ksp/debug/kotlin/com/lyon/todo/data/local/TaskDao_Impl.kt`）
- [x] 首次启动：首页空状态"暂无任务"
- [x] 新建 2 个任务 → 杀掉进程（最近任务划掉/`adb shell am force-stop com.lyon.todo`）→ 重新打开 → 2 个任务仍在，顺序与创建时间倒序一致
- [x] 编辑任务标题/优先级/截止时间/提醒时间 → 杀进程重开 → 修改保留（时间无偏移；标题、优先级、提醒时间、截止时间均经 UI 端到端验证，全部字段经 `TaskDaoTest` 往返验证）
- [x] 勾选完成 → 杀进程重开 → 仍是已完成（`completedAt` 保留，详情页显示完成时间）
- [x] 恢复未完成 → 重开 → `completedAt` 清空（详情页不再显示完成时间）
- [x] 删除任务 → 重开 → 不再出现
- [x] 详情页显示创建时间与设置的时间完全一致（证明 Converter 往返无损）

### 6.2 异常情况
- [x] 编辑不存在的任务（若可构造）不崩溃：`update` 影响 0 行被忽略（`TaskDaoTest.updateChangesFieldsAndIgnoresMissingId`）
- [x] 数据库写入发生在后台线程：主线程无 `IllegalStateException`（Room 默认禁止主线程查询；生产代码未使用 `allowMainThreadQueries()`）
- [x] 把 `TaskDao` 某条 SQL 列名写错 → 编译期报错并读懂信息 → 改回（临时改成 `WHERE idx = :id`，KSP 报 `no such column: idx`）

### 6.3 边界情况
- [x] 空标题校验、返回不保存、删除确认弹窗等 M2 行为不变
- [x] 连续快速新建多个任务 → id 连续自增、无重复（`TaskDaoTest.insertAutoGeneratesIdsAndRoundTripsAllFields` 断言 id 为 1、2）
- [x] 完成 → 恢复 → 再完成：`completedAt` 取最新一次完成时间（10:44 → 清空 → 10:45）
- [x] 时间跨年/闰年日期（如 2028-02-29 12:00）保存后重开显示不变（闰日在 `TaskDaoTest` 验证往返；跨年日期 2026-12-25 在模拟器真实数据库 UI 端到端验证）
- [x] 旋转屏幕、切后台再回来数据不丢

### 6.4 验收标准（全部勾选才算 M3 完成）
- [x] F3-1 ~ F3-8 全部完成
- [x] `ui/**` 没有任何改动；`Task` 字段与默认值未变
- [x] `TaskRepository` 公开签名与 M2 完全一致；`updateStatus` 规则未变
- [x] 数据库为 `todo.db`、`version = 1`、`exportSchema = false`
- [x] 未创建分类表、未做迁移（M4 范围）
- [x] `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 通过

### 6.5 回归检查
- [x] M2：新建/编辑/删除/完成/恢复/详情/标题校验全部正常
- [x] M1：`TimeUtilsTest` 通过；列表样式、空状态正常
- [x] M0：应用可启动

---

## 7. 易错点与常见问题

1. **KSP 版本与 Kotlin 不匹配**：报 "ksp-xxx is too old for kotlin-yyy" 或插件解析失败 → 换与 Kotlin 2.2.10 匹配的 KSP 版本并回填。
2. **忘记在 `AppDatabase` 上加 `@TypeConverters(Converters::class)`**：编译报无法保存 `LocalDateTime`。
3. **Converter 方法参数/返回值用了非空类型**：可空字段（`dueAt`、`remindAt`、`completedAt`）需要可空 Converter（或 Room 自动包装，但显式可空最清晰）。
4. **`@Insert` 的 id 处理**：新增时 `id = 0` 才能触发自增；若把外部传入的非 0 id 直接插入会变成更新/覆盖 → `addTask` 中 `task.copy(id = 0)`。
5. **`@Update` 用不存在的 id**：静默更新 0 行，不抛异常（与内存版"不存在则忽略"一致）。
6. **主线程访问数据库**：`suspend`/`Flow` 由 Room 调度到后台；不要写 `runBlocking` 在主线程调 DAO。
7. **数据库单例用了 Activity Context**：必须 `context.applicationContext`，否则内存泄漏。
8. **在 ViewModel 里 new `AppDatabase`**：只能由 `TodoApplication` 装配，否则多实例、数据不一致。
9. **改了 `Task` 字段却忘了这会要求升级数据库版本**：本阶段不改字段；若确需改，属于契约变更（走 architecture.md 第 12 节）。
10. **`allowMainThreadQueries()` 只用于测试**：不要加到生产数据库构建里。

---

## 8. 本阶段禁止事项

- 不修改任何 `ui/**` 文件、导航、ViewModel。
- 不新增/删除/重命名 `Task` 字段；不改变 `Task` 默认值。
- 不引入 `CategoryEntity`、不做 `version = 2`、不写迁移（M4）。
- 不实现提醒、权限、通知（M5）；不实现 AI（M6）。
- 不引入 Hilt、不使用 `fallbackToDestructiveMigration`（M4 要用真实迁移）。
- 不在生产代码使用 `allowMainThreadQueries()`。

---

## 9. 学习检查问题

1. Room 的 Entity、DAO、Database 三者各自对应代码里的什么？KSP 在构建中做了什么？
2. 为什么 `observeAll()` 返回 `Flow` 后，首页不需要任何"手动刷新"代码？
3. `Converters` 为什么必须挂在 `AppDatabase` 上？如果去掉会怎样？
4. `@PrimaryKey(autoGenerate = true)` 下，为什么新增时 id 要传 0？`insert` 返回的 `Long` 是什么？
5. 为什么 `TaskRepository` 换成 Room 后 UI 和 ViewModel 不用改？这说明了什么设计原则？
6. 单例为什么要 `@Volatile` + `synchronized` + `applicationContext`？
7. `todo.db-wal`、`todo.db-shm` 是什么？为什么会有它们？
8. M4 要加一张表时，为什么不能直接删库重建？Room 迁移大致要做什么？

---

## 10. 阶段总结与存档（完成时填写）

```
### M3 阶段总结
- 完成的功能：F3-1 ~ F3-8
- 新增文件：data/local/Converters.kt、data/local/TaskDao.kt、data/local/AppDatabase.kt、androidTest/TaskDaoTest.kt（可选 DAO 仪器测试）
- 修改文件：libs.versions.toml、build.gradle.kts、app/build.gradle.kts、model/Task.kt、data/TaskRepository.kt、TodoApplication.kt
- 核心技术知识：Room Entity/DAO/Database、KSP 注解处理、TypeConverter（LocalDateTime ↔ epoch millis）、Flow 查询自动刷新、suspend DAO 后台执行、@Volatile + synchronized 双检锁单例、Room 编译期 SQL 校验
- 重要执行流程：Repository.addTask → TaskDao.insert → Room 写入 SQLite → 表变化 → observeAll Flow 重发 → HomeViewModel.tasks → HomeScreen 重组
- 验证结果：
  - `./gradlew :app:assembleDebug` 成功；KSP 生成 `app/build/generated/ksp/debug/kotlin/com/lyon/todo/data/local/TaskDao_Impl.kt`（insert 为 `VALUES (nullif(?, 0), ...)` 以触发自增）与 `AppDatabase_Impl.kt`（`CREATE TABLE IF NOT EXISTS tasks (... id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL ...)`）
  - `./gradlew :app:testDebugUnitTest` 通过（ExampleUnitTest 1 项 + TimeUtilsTest 9 项，0 失败）
  - `./gradlew :app:connectedDebugAndroidTest` 通过（TaskDaoTest 4 项，0 失败）
  - 模拟器（Pixel_6 AVD，API 34）端到端：新建/编辑（标题、优先级、截止时间、提醒时间）/完成/恢复/再完成/删除，force-stop 重启后数据均保留；详情页创建时间、完成时间与设置时间完全一致；旋转屏幕数据不丢；空标题校验与返回不保存正常
  - 负向验证：临时把 `TaskDao.getById` 的 SQL 改成 `WHERE idx = :id`，KSP 编译报错 `no such column: idx`，改回后构建恢复成功
- 已知问题：`exportSchema = false`，无 schema 历史文件；M4 迁移 `MIGRATION_1_2` 需手写并自行测试（见 architecture.md §9 取舍）
- 依赖偏差：KSP 基线 `2.2.10-2.0.2` 在 AGP 9.5.3 内置 Kotlin 下报错 `Using kotlin.sourceSets DSL to add Kotlin sources is not allowed with built-in Kotlin`，改用兼容 AGP 9 内置 Kotlin 的 KSP `2.3.15`；Room 使用基线 `2.7.2`。已同步记录在 docs/architecture.md §8/§10
- Git Commit：feat(M3): persist tasks with Room database
- 下一阶段目标：M4 任务分类与进度管理（自定义分类表与迁移、首页分组与筛选、三状态、逾期识别）
```

# M5 · Android 定时提醒（reminder）

> 前置里程碑：M4 ｜ 后续里程碑：M6 ｜ 文档状态：已验收
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 5、6、8 节

---

## 0. 一页速览

- **一句话目标**：任务设置了提醒时间后，到点由系统闹钟触发本地通知；修改/完成/删除任务时同步取消或重排；重启手机后提醒不丢。
- **前置条件**：M4 已验收（分类、状态、`updateStatus` 正常）。
- **交付物**：`reminder/` 四个文件；Manifest 权限与两个 Receiver；Repository 提醒同步与 `rescheduleAllReminders()`；编辑器权限提示与"去授权"入口；启动时通知权限申请与提醒重排。
- **不做什么**：不做重复提醒/稍后提醒/自定义铃声、不做深链跳转、不引入 WorkManager 或第三方通知库、不做 AI（M6）。

---

## ⚠ 开始前必须确认的事项（对应 development-plan.md Q3、Q4）

| 编号 | 问题 | 本文档默认方案 |
|---|---|---|
| Q3 | 用户拒绝精确闹钟权限时怎么办？ | 降级为非精确闹钟（可能延迟几分钟），编辑器内提示并提供"去授权"入口 |
| Q4 | 通知点击后的行为？ | 打开应用首页（`MainActivity`），不做深链到任务详情 |

> 用户确认后再开始编码；若选择不同方案，先更新 `architecture.md` 第 6 节与本文档。

---

## 1. 开发目标

### 1.1 要解决的问题

1. 需求要求"任务支持设置提醒时间，到点通过系统通知提醒用户" → 需要 `AlarmManager` + `BroadcastReceiver` + `NotificationManager` 三件套。
2. 提醒必须跟着任务生命周期走：新建/修改时间要重排，删除/完成/清空提醒时间要取消，否则会出现"任务已删但通知还弹"的错误。
3. 手机重启、应用被强制停止后系统会清空已注册的闹钟 → 需要开机广播 + 应用启动时重排。
4. Android 12+ 的精确闹钟特殊权限与 Android 13+ 的通知运行时权限会让"没权限"成为常态 → 必须降级可用、明确提示，不能静默失败或崩溃。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F5-1 | `NotificationHelper`：创建通知渠道 `task_reminder`；构建/展示提醒通知；取消通知 |
| F5-2 | `ReminderScheduler`：`schedule` / `cancel` / `canScheduleExactAlarms` |
| F5-3 | `ReminderReceiver`：到点接收广播并发出通知 |
| F5-4 | `BootReceiver`：开机后 `goAsync()` + 协程重排全部提醒 |
| F5-5 | `TaskDao` 追加 `getAllOnce(): List<Task>` |
| F5-6 | `TaskRepository` 构造注入 `ReminderScheduler`；`addTask`/`updateTask`/`updateStatus`/`deleteTask` 内同步提醒；实现 `rescheduleAllReminders()` |
| F5-7 | `TodoApplication`：创建通知渠道、装配 `ReminderScheduler`、启动时后台调用 `rescheduleAllReminders()` |
| F5-8 | `AndroidManifest.xml`：声明 3 个权限、注册 2 个 Receiver |
| F5-9 | `MainActivity`：Android 13+ 首次启动请求 `POST_NOTIFICATIONS` |
| F5-10 | 编辑器：显示提醒时间已过/无精确闹钟权限提示，提供"去授权"按钮；从系统设置返回后刷新权限状态 |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 新增 | `reminder/NotificationHelper.kt`、`reminder/ReminderScheduler.kt`、`reminder/ReminderReceiver.kt`、`reminder/BootReceiver.kt` |
| 修改 | `data/local/TaskDao.kt`（只追加 `getAllOnce()`） |
| 修改 | `data/TaskRepository.kt`（构造加 `reminderScheduler`；写操作内同步；新增 `rescheduleAllReminders()`） |
| 修改 | `TodoApplication.kt`（渠道、调度器、启动重排） |
| 修改 | `app/src/main/AndroidManifest.xml`（权限 + 两个 Receiver） |
| 修改 | `MainActivity.kt`（通知权限请求） |
| 修改 | `ui/editor/TaskEditorScreen.kt`、`ui/editor/TaskEditorViewModel.kt`（权限状态与提示） |
| 只读 | `model/Task.kt`、`util/TimeUtils.kt`、`data/local/AppDatabase.kt`、`ui/home/*`、`ui/detail/*`、`ui/navigation/*`、Gradle 文件 |

### 1.4 本阶段不涉及

- 不新增任何 Gradle 依赖（`NotificationCompat`、`ContextCompat`、`ActivityCompat` 均来自已有的 `androidx.core:core-ktx`；`LifecycleResumeEffect` 来自已有的 `lifecycle-runtime-compose`）。
- 不修改 `Task` 字段、Room 表结构（数据库仍为 version 2，无迁移）。
- 不修改 `TaskRepository` 既有方法签名与返回值；不修改首页、详情页、导航。
- 不做重复提醒、稍后提醒（Snooze）、自定义铃声/震动、通知深链、通知内操作按钮。
- 不做 AI（M6）。
- 不在编辑器里直接安排闹钟——调度只能通过 Repository。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| `AlarmManager` | 应用不在前台时也要在指定时刻被唤醒 | `ReminderScheduler` 注册一次性闹钟 |
| `RTC_WAKEUP` 类型 | 按"墙上时间"触发并唤醒设备 | 提醒时间基于 `LocalDateTime`，必须用 RTC 系 |
| `setExactAndAllowWhileIdle` vs `setAndAllowWhileIdle` | 精确触发需要特殊权限；Doze 下普通 `set` 会被推迟很久 | 有权限用精确版，无权限降级为非精确版 |
| `SCHEDULE_EXACT_ALARM` 特殊权限 | Android 12+ 精确闹钟需要用户单独授予 | `canScheduleExactAlarms()` + `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`；Android 14+ 新装应用默认不授予 |
| `PendingIntent` | 让系统以本应用身份在之后触发 Intent | 闹钟到点触发 `ReminderReceiver`；通知点击打开 `MainActivity` |
| `FLAG_IMMUTABLE` / `FLAG_UPDATE_CURRENT` | Android 12+ 必须显式指定可变性；更新 extras | 所有 PendingIntent 都加 `FLAG_IMMUTABLE`，闹钟与通知用 `FLAG_UPDATE_CURRENT` |
| `BroadcastReceiver`（静态注册）与 `android:exported` | 系统在应用未运行时也能投递广播 | `ReminderReceiver`、`BootReceiver` 在 Manifest 注册；均 `exported="false"`（系统广播仍可送达） |
| `goAsync()` | 广播接收器默认在 `onReceive` 返回后即结束，异步工作需延长生命周期 | `BootReceiver` 用协程查库重排，`finally` 中 `finish()` |
| `NotificationChannel` | Android 8+ 通知必须归属渠道，重要性在渠道上设定 | `task_reminder` / "任务提醒" / `IMPORTANCE_HIGH`，在 `Application.onCreate` 创建 |
| `POST_NOTIFICATIONS` 运行时权限 | Android 13+ 不授权则通知静默不显示 | `MainActivity` 首次启动申请；`NotificationHelper` 发送前检查 |
| 通知 id 与请求码 | 同一任务的通知/闹钟应可被覆盖和取消 | 统一用 `taskId.toInt()` |
| 闹钟不持久 | 重启、强停、覆盖安装后系统清空闹钟 | `BootReceiver` + 应用启动 `rescheduleAllReminders()` 双保险 |
| 通知渠道创建幂等 | `createNotificationChannel` 重复调用无副作用 | 放 `Application.onCreate` 最省心 |

---

## 3. 前置契约（M1–M4 产出，不得破坏）

- `Task.remindAt: LocalDateTime?`（M1 定义）——M5 起正式生效；`status == DONE` 的任务不应再提醒。
- `TaskRepository` 既有方法签名（M2–M4）与 `completedAt` 维护规则不变。
- `TaskDao` 既有方法与 `AppDatabase` version 2 不变；`TodoApplication.taskRepository` 属性名不变。
- `TaskEditorScreen(onBack, viewModel)` 签名不变（内部追加提示区）；`TaskEditorUiState` 既有字段不变（只追加）。
- 时间约定（architecture.md 4.2）：`LocalDateTime` ↔ epoch millis 一律 `ZoneId.systemDefault()`。
- 首页、详情页、导航、`CategorySelector`、`DateTimeField`、`PrioritySelector` 不改。

---

## 4. 本阶段产出契约（冻结）

### 4.1 `reminder/NotificationHelper.kt`

```kotlin
object NotificationHelper {
    const val CHANNEL_ID = "task_reminder"
    private const val CHANNEL_NAME = "任务提醒"

    fun createChannel(context: Context)                       // 幂等；IMPORTANCE_HIGH
    fun showReminder(context: Context, taskId: Long, title: String, remindAtText: String)
    fun cancel(context: Context, taskId: Long)                // 取消已发出的通知
}
```
- `showReminder`：API 33+ 先检查 `POST_NOTIFICATIONS`，未授权直接返回；用 `NotificationCompat.Builder`：
  - `setSmallIcon(R.drawable.ic_notification)`（24dp 纯白单色、透明背景的专用通知小图标；收尾阶段由临时的 `android.R.drawable.ic_dialog_info` 替换而来）
  - `setColor(ContextCompat.getColor(context, R.color.notification_color))`（通知栏图标强调色 `#445E91`）
  - `setContentTitle(title.ifBlank { "任务提醒" })`，`setContentText("提醒时间：$remindAtText")`
  - `setPriority(NotificationCompat.PRIORITY_HIGH)`、`setCategory(NotificationCompat.CATEGORY_REMINDER)`、`setAutoCancel(true)`
  - `setContentIntent(...)`：显式 `Intent(context, MainActivity::class.java)`，flags `FLAG_ACTIVITY_SINGLE_TOP or FLAG_ACTIVITY_CLEAR_TOP`，PendingIntent flags `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`，requestCode = `taskId.toInt()`
  - `NotificationManagerCompat.from(context).notify(taskId.toInt(), notification)`
- `cancel`：`NotificationManagerCompat.from(context).cancel(taskId.toInt())`。

### 4.2 `reminder/ReminderScheduler.kt`

```kotlin
class ReminderScheduler(private val context: Context) {
    fun schedule(taskId: Long, title: String, remindAt: LocalDateTime)
    fun cancel(taskId: Long)                 // 取消闹钟 + 调用 NotificationHelper.cancel
    fun canScheduleExactAlarms(): Boolean    // API 31+ 用 alarmManager.canScheduleExactAlarms()；以下恒 true

    companion object {
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_REMIND_AT = "extra_remind_at"   // ISO 字符串 remindAt.toString()
    }
}
```
- `schedule`：
  1. `triggerAtMillis = remindAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()`。
  2. 构造显式 `Intent(context, ReminderReceiver::class.java)` 并放入三个 extra。
  3. `PendingIntent.getBroadcast(context, taskId.toInt(), intent, FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE)`。
  4. `canScheduleExactAlarms()` 为 true → `alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)`；否则 → `alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)`；调用精确版时捕获 `SecurityException` 并降级为非精确版。
- `cancel`：用与 `schedule` **完全相同的 Intent 与 requestCode** 构造 PendingIntent（extras 可省略，`filterEquals` 不比较 extras，但组件/action 必须一致），`alarmManager.cancel(pi)` → `pi.cancel()` → `NotificationHelper.cancel(context, taskId)`。
- 同一 `taskId` 再次 `schedule` 会覆盖旧闹钟（`FLAG_UPDATE_CURRENT` + 相同 requestCode）。

### 4.3 `reminder/ReminderReceiver.kt`

```kotlin
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // 取 taskId / title / remindAt；taskId 缺失则 return
        // remindAtText = TimeUtils.formatFull(LocalDateTime.parse(remindAtStr))（解析失败用 "未知时间" 兜底）
        // NotificationHelper.showReminder(context, taskId, title, remindAtText)
    }
}
```
- Manifest：`<receiver android:name=".reminder.ReminderReceiver" android:exported="false" />`（显式 Intent，无需 intent-filter）。

### 4.4 `reminder/BootReceiver.kt`

```kotlin
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                (context.applicationContext as TodoApplication).taskRepository.rescheduleAllReminders()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
```
- Manifest：`exported="false"` + `<intent-filter><action android:name="android.intent.action.BOOT_COMPLETED" /></intent-filter>`。

### 4.5 `TaskDao` 追加

```kotlin
@Query("SELECT * FROM tasks")
suspend fun getAllOnce(): List<Task>
```

### 4.6 `TaskRepository` 变更

```kotlin
class TaskRepository(
    private val taskDao: TaskDao,
    private val categoryDao: CategoryDao,
    private val reminderScheduler: ReminderScheduler
) {
    suspend fun rescheduleAllReminders()   // 新增
}
```
**提醒同步规则（私有函数 `syncReminder(task: Task?, now: LocalDateTime = LocalDateTime.now())`）**：

| 条件 | 动作 |
|---|---|
| `task == null` 或 `task.remindAt == null` 或 `task.status == TaskStatus.DONE` 或 `!task.remindAt.isAfter(now)` | `reminderScheduler.cancel(taskId)`（`task == null` 时由调用方传入已知 id） |
| 其余（有提醒时间、未完成、时间在未来） | `reminderScheduler.schedule(task.id, task.title, task.remindAt)` |

**调用点**（方法签名与返回值不变）：
- `addTask`：插入拿到新 `id` 后，用 `task.copy(id = newId)` 同步提醒，再返回 `newId`。
- `updateTask`：更新后 `syncReminder(task)`（改时间 → 重排；清空 → 取消；已完成 → 取消）。
- `updateStatus`：更新后取最新任务 `syncReminder(updated)`（切到已完成 → 取消；从已完成恢复且 `remindAt` 在未来 → 重新安排）。
- `deleteTask`：删除后 `reminderScheduler.cancel(id)`。
- `rescheduleAllReminders`：`val now = LocalDateTime.now(); taskDao.getAllOnce().forEach { syncReminder(it, now) }`。

> 说明：architecture.md 5.1 已约定"M5 在写操作内部调用提醒同步"；本文件明确 `updateStatus` 也属于同步点（否则已完成任务仍会弹提醒）。

### 4.7 `TodoApplication` 变更

```kotlin
class TodoApplication : Application() {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val reminderScheduler: ReminderScheduler by lazy { ReminderScheduler(this) }
    val taskRepository: TaskRepository by lazy {
        TaskRepository(database.taskDao(), database.categoryDao(), reminderScheduler)
    }
    override fun onCreate() {
        super.onCreate()
        NotificationHelper.createChannel(this)
        applicationScope.launch { taskRepository.rescheduleAllReminders() }
    }
}
```

### 4.8 `AndroidManifest.xml` 变更

```xml
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
```
- `<application>` 内注册 `ReminderReceiver` 与 `BootReceiver`（见 4.3、4.4）。

### 4.9 `MainActivity` 变更

- 增加 `registerForActivityResult(ActivityResultContracts.RequestPermission())`，在 `onCreate` 中：`Build.VERSION.SDK_INT >= 33` 且未授予 `POST_NOTIFICATIONS` 时启动请求一次。
- 拒绝后不重复弹窗、不阻塞使用；用户可在系统设置中开启。

### 4.10 编辑器变更（`ui/editor/*`）

- `TaskEditorViewModel` 追加：
  ```kotlin
  val exactAlarmAllowed: StateFlow<Boolean>          // 默认 true，refreshPermissionState 时更新
  fun refreshPermissionState()                        // exactAlarmAllowed.value = reminderScheduler.canScheduleExactAlarms()
  ```
  通过 `(application as TodoApplication).reminderScheduler` 获取调度器。
- `TaskEditorScreen`：
  - 用 `LifecycleResumeEffect(Unit)` 在每次页面回到前台（含从系统设置返回）时调用 `refreshPermissionState()`。
  - 提醒时间区域下方按条件显示支持文案（`Text` 小字 + 可选 `TextButton`）：
    1. `remindAt != null && remindAt.isBefore(LocalDateTime.now())` → "提醒时间已过，保存后不会触发提醒"。
    2. `remindAt != null && !exactAlarmAllowed` → "未授予精确闹钟权限，提醒可能延迟几分钟" + `TextButton("去授权")`：用 `Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))` 启动（`try/catch ActivityNotFoundException` 兜底）。
  - 保存逻辑不变：仍只是把 `remindAt` 交给 Repository，由 Repository 决定是否/如何安排。

---

## 5. 详细任务分解

### 5.1 通知层（F5-1）
- 写 `NotificationHelper`；先用临时按钮或日志验证渠道创建与通知展示（也可直接等 5.2 联调）。
- **讲解要点**：为什么渠道必须在 `Application.onCreate` 创建；`IMPORTANCE_HIGH` 才会横幅弹出；通知 id 的意义；通知小图标为什么必须是单色、透明底、24dp 的专用矢量图（状态栏只取 alpha 通道）。

### 5.2 调度器与到点接收（F5-2 / F5-3）
- 写 `ReminderScheduler`、`ReminderReceiver`，Manifest 注册 Receiver。
- **讲解要点**：`AlarmManager` 触发的是"一个 PendingIntent"，不是"一段代码"；`PendingIntent` 如何让系统以本应用身份启动 `ReminderReceiver`；`FLAG_IMMUTABLE` 的必要性；为什么 `cancel` 必须构造同组件的 Intent；精确/非精确降级。
- **验收**：可临时在编辑器保存后手动调 `schedule` 验证（完成后删除临时代码，正式入口走 Repository）。

### 5.3 仓库同步与启动重排（F5-5 / F5-6 / F5-7）
- `TaskDao.getAllOnce`；`TaskRepository` 构造注入 + `syncReminder` + 五个调用点；`TodoApplication` 装配与启动重排。
- **讲解要点**：为什么同步逻辑放 Repository 而不是 ViewModel（任何写入口都自动生效，包括 M6/M7 的 AI 创建任务）；为什么"应用启动也要重排"（强制停止/覆盖安装会清空闹钟）。
- **验收**：新建带提醒任务 → `adb shell dumpsys alarm | grep lyon` 能看到对应闹钟；删除/完成/清空提醒后消失。

### 5.4 开机恢复（F5-4 / F5-8）
- `BootReceiver` + Manifest 权限与注册。
- **讲解要点**：`goAsync()` 的作用与 10 秒限制；`finish()` 必须放 `finally`；`BOOT_COMPLETED` 在用户解锁后送达，所以数据库可访问；应用安装后从未启动过则收不到开机广播（stopped state）。

### 5.5 权限与编辑器提示（F5-9 / F5-10）
- `MainActivity` 通知权限请求；编辑器 `exactAlarmAllowed` + `LifecycleResumeEffect` + 两条提示 + 去授权按钮。
- **讲解要点**：运行时权限 vs 特殊权限的区别（`SCHEDULE_EXACT_ALARM` 不能 `requestPermissions`）；Android 14+ 默认不授予；从设置返回后必须主动刷新状态（`onResume` 时机）。
- **验收**：见第 6 节。

---

## 6. 测试与验收清单

> 测试建议用模拟器 + 系统时钟；提醒时间精度到分钟（`DateTimeField` 产出秒为 0），把提醒设在当前时间的下一分钟即可。模拟器需确认时区与宿主机一致。

### 6.1 正常情况
- [ ] 新建任务，提醒时间设为 1 分钟后 → 到点弹出通知，标题为任务标题，正文为"提醒时间：yyyy-MM-dd HH:mm"
- [ ] 点击通知 → 打开应用首页（已在后台时回到前台，不新建第二个 MainActivity）
- [ ] 通知展示后下拉/点击后自动消失（`autoCancel`）
- [ ] 编辑任务把提醒改到新的未来时间 → 原时间不再弹，新时间弹且只弹一次
- [ ] 编辑任务清空提醒时间并保存 → 到点不弹
- [ ] 删除带未来提醒的任务 → 到点不弹
- [ ] 有未来提醒的任务在详情页切到"已完成" → 到点不弹；恢复为"待开始" → 若提醒时间仍在未来，到点会弹
- [ ] 任务已有提醒时间，修改标题 → 通知标题为新标题
- [ ] 重启模拟器（`adb reboot`），解锁后等待 → 之前安排在未来时间的提醒仍会触发
- [ ] 强停应用（`adb shell am force-stop com.lyon.todo`）后重新打开应用 → 启动时自动重排，到点提醒恢复

### 6.2 异常情况
- [ ] 撤销精确闹钟权限（设置 → 应用 → 特殊权限 → 闹钟和提醒，或 `adb shell appops set com.lyon.todo SCHEDULE_EXACT_ALARM ignore`）后进入编辑器：设置未来提醒时间时显示"未授予精确闹钟权限…"与"去授权"；点"去授权"跳到系统页面；授权返回后提示消失
- [ ] 无精确闹钟权限时保存带提醒任务：不崩溃，`dumpsys alarm` 显示为非精确闹钟（`setAndAllowWhileIdle` 路径），到点仍会提醒（可能延迟）
- [ ] 拒绝通知权限（Android 13+）：保存带提醒任务不崩溃；到点无通知；去系统设置开启通知后，后续提醒正常显示
- [ ] 已过期的提醒时间（如设为昨天）保存：编辑器显示"提醒时间已过，保存后不会触发提醒"；保存后不立即弹通知、不注册闹钟
- [ ] 应用安装后未启动过 → 重启手机不会触发 BootReceiver（系统 stopped state 限制），属预期；打开一次应用后恢复
- [ ] `ReminderReceiver` 收到缺少 extra 的 Intent（可用 `adb shell am broadcast -n com.lyon.todo/.reminder.ReminderReceiver` 尝试，exported=false 会被系统拒绝属预期）不崩溃

### 6.3 边界情况
- [ ] 提醒时间正好在当前分钟（已过几秒）→ 视为已过，不调度
- [ ] 连续快速保存同一任务多次（不同时间）→ 只有最后一次生效（`FLAG_UPDATE_CURRENT` + 相同 requestCode 覆盖）
- [ ] 同一时间多个任务提醒 → 各弹各的通知（不同通知 id）
- [ ] 任务处于"已逾期"但 `remindAt` 在未来 → 仍正常提醒（逾期只影响首页分组，不影响提醒）
- [ ] 两个任务：一个完成、一个未完成且同一时间 → 只弹未完成的
- [ ] 修改系统时区后（应用未重启）：已安排闹钟按绝对时刻触发，不自动重算；重新打开应用或重启后按新时区重排（记录为已知限制）
- [ ] 旋转屏幕/切后台/锁屏 → 到点通知仍正常（`RTC_WAKEUP`）

### 6.4 验收标准（全部勾选才算 M5 完成）
- [ ] F5-1 ~ F5-10 全部完成
- [ ] Q3、Q4 已与用户确认且实现一致
- [ ] `ReminderScheduler` 三个公开方法签名与 architecture.md 第 6 节一致
- [ ] `TaskRepository` 既有方法签名未变；`Task` 字段与数据库版本未变
- [ ] 未引入任何新依赖；Manifest 仅新增 3 个权限与 2 个 Receiver
- [ ] 未实现重复提醒/稍后提醒/深链/通知按钮/WorkManager
- [ ] `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 通过

### 6.5 回归检查
- [ ] M4：分组、状态筛选、分类筛选、自定义分类、三状态切换正常；详情页切换已完成仍会取消/恢复提醒
- [ ] M3：重启后任务与分类数据完整；覆盖安装后数据保留
- [ ] M2：新建/编辑/删除/返回不保存/删除确认弹窗正常
- [ ] M1：`TimeUtilsTest` 通过

---

## 7. 易错点与常见问题

1. **PendingIntent 没加 `FLAG_IMMUTABLE`**：targetSdk 31+ 直接抛 `IllegalArgumentException` 崩溃。
2. **`cancel` 与 `schedule` 的 Intent 不一致**：例如一边加了 action 一边没加，`PendingIntent` 匹配不上，旧闹钟取消不掉。两者必须用同一套构造逻辑（建议抽出私有 `buildPendingIntent`）。
3. **把 `taskId.toInt()` 只用于闹钟忘了通知**：取消任务后已展示的通知仍在通知栏；`cancel` 必须同时取消闹钟和通知。
4. **`SCHEDULE_EXACT_ALARM` 当运行时权限申请**：`requestPermissions` 对它无效，必须跳 `Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM`；Android 14+ 默认拒绝。
5. **只判断 `canScheduleExactAlarms()` 没 catch `SecurityException`**：权限在检查与调用之间被撤销时会崩溃。
6. **Doze 下用普通 `set()`**：提醒可能延迟几十分钟；非精确降级也要用 `setAndAllowWhileIdle`。
7. **在 ViewModel/编辑器里直接调 `schedule`**：绕过 Repository 后，AI 创建任务（M6/M7）或状态变更不会同步提醒；调度入口只能有一个。
8. **忘记处理 `updateStatus`**：已完成任务到点仍弹提醒。
9. **`BootReceiver` 忘记 `goAsync()` 或忘记 `finish()`**：协程被系统提前杀掉，或广播占用超时。
10. **`NotificationChannel` 在 `notify` 时才创建或没创建**：Android 8+ 通知不显示。
11. **通知小图标用了彩色/自适应图标**：状态栏只取 alpha 通道，会显示为白色方块；必须用单色、透明底、24dp 的专用 drawable（如 `R.drawable.ic_notification`），不要直接用 `ic_launcher` 或系统 `android.R.drawable.ic_dialog_info`（会显示成圆圈 i / 惊叹号）。
12. **从系统设置返回编辑器后提示不消失**：只在 `LaunchedEffect(Unit)` 刷新一次不够，要用 `LifecycleResumeEffect` 在回到前台时刷新。
13. **`LocalDateTime` 转毫秒用了 UTC**：提醒时间整体偏移时区差；必须与 `Converters` 一样用 `ZoneId.systemDefault()`。
14. **提醒时间正好等于现在**：`isAfter(now)` 为 false 不调度；别用 `>=`。
15. **测试时忘了应用被强停/覆盖安装后闹钟被清空**：不是 bug，是系统行为；靠应用启动重排 + 开机广播兜底，并在文档中说明。
16. **`LifecycleResumeEffect` 导入路径**：`androidx.lifecycle.compose.LifecycleResumeEffect`（`lifecycle-runtime-compose` 提供），不是 `lifecycle-runtime-ktx`。

---

## 8. 本阶段禁止事项

- 不引入新依赖（不用 WorkManager、不用第三方通知库、不加 `USE_EXACT_ALARM`）。
- 不修改 `Task` 字段、Room 表结构与版本号。
- 不修改 `TaskRepository` 既有方法签名与返回值；不改变 `updateStatus` 的 `completedAt` 规则。
- 不在 Repository 之外的地方调用 `ReminderScheduler.schedule/cancel`（`BootReceiver` 只调 `rescheduleAllReminders()`）。
- 不做重复提醒、稍后提醒、自定义铃声、通知内操作按钮、点击通知深链到详情页。
- 不做 AI（M6）。
- 不修改首页、详情页、导航、`DateTimeField`、`PrioritySelector`、`CategorySelector`。
- 不使用 `POST_NOTIFICATIONS` 以外的运行时权限弹窗骚扰用户；拒绝后不循环申请。

---

## 9. 学习检查问题

1. `AlarmManager` 到点后到底发生了什么？为什么说它触发的是 `PendingIntent` 而不是直接调用你的代码？
2. `setExactAndAllowWhileIdle` 和 `setAndAllowWhileIdle` 有什么区别？为什么无精确闹钟权限时仍要选后者而不是 `set()`？
3. `PendingIntent` 的 `FLAG_IMMUTABLE`、`FLAG_UPDATE_CURRENT` 各自解决什么问题？为什么 `cancel` 时 extras 不同也能匹配？
4. 为什么提醒同步要放在 Repository 的写操作里，而不是编辑页保存成功后？这对 M6/M7 有什么好处？
5. 为什么应用启动时要调用 `rescheduleAllReminders()`？只靠 `BootReceiver` 不够吗？
6. `BootReceiver` 里 `goAsync()` 和 `finish()` 的作用是什么？如果不调用会怎样？
7. `POST_NOTIFICATIONS` 和 `SCHEDULE_EXACT_ALARM` 的申请方式有何本质不同？Android 14 对后者做了什么变化？
8. 已完成的任务为什么必须取消提醒？如果只在 `deleteTask` 里取消，会出什么问题？
9. 修改系统时区后已安排的闹钟会怎样？为什么 `ZoneId.systemDefault()` 必须与 `Converters` 保持一致？

---

## 10. 阶段总结与存档（完成时填写）

```
### M5 阶段总结
- 完成的功能：F5-1 ~ F5-10
- 新增文件：reminder/NotificationHelper.kt、reminder/ReminderScheduler.kt、reminder/ReminderReceiver.kt、reminder/BootReceiver.kt
- 修改文件：data/local/TaskDao.kt、data/TaskRepository.kt、TodoApplication.kt、app/src/main/AndroidManifest.xml、MainActivity.kt、ui/editor/TaskEditorScreen.kt、ui/editor/TaskEditorViewModel.kt
- 核心技术知识：（AlarmManager 精确/非精确与 Doze、PendingIntent 标志、静态注册 BroadcastReceiver、goAsync、NotificationChannel、POST_NOTIFICATIONS 与 SCHEDULE_EXACT_ALARM 的差异、启动重排与开机恢复）
- 重要执行流程：addTask/updateTask/updateStatus/deleteTask → syncReminder → ReminderScheduler.schedule/cancel → AlarmManager → (到点) ReminderReceiver → NotificationHelper.showReminder → 点击 → MainActivity；BootReceiver/应用启动 → rescheduleAllReminders
- 已知问题：（如无可填"无"；已知限制：强停/覆盖安装后闹钟丢失，靠应用启动重排恢复；修改时区后需重开应用才重算）
- Git Commit：feat(M5): add local task reminders with AlarmManager and notifications
- 下一阶段目标：M6 AI 自然语言创建任务（AiModels、AiService.parseTask、AI 助手页解析 Tab、确认后保存）
```

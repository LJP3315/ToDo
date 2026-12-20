# M8 · 通知内操作与提醒闭环（notification-actions）

> 前置里程碑：M7（v1.0） ｜ 后续里程碑：M9 ｜ 文档状态：进行中（代码完成，待设备测试）
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 5.1、6、8 节

---

## 0. 一页速览

- **一句话目标**：提醒通知弹出时直接提供"完成 / 稍后 10 分钟 / 查看"三个操作按钮；点通知正文或"查看"直达对应任务详情页，把"收到提醒 → 处理任务"的闭环绕完。
- **前置条件**：M7 已验收并打 `v1.0` 标签；M5 提醒模块与 M7 AI 功能正常。
- **交付物**：`NotificationActionReceiver`；`NotificationHelper` 增加 3 个 action 与深链 Intent；`TaskRepository.snoozeReminder`；`MainActivity` 与 `AppNavHost` 处理通知点击直达详情；Manifest 注册新 Receiver。
- **不做什么**：不在通知里放"删除"按钮；不做自定义稍后时长、通知内输入/快捷回复、通知分组与摘要、点通知回到首页以外的复杂路由；不新增依赖、不改数据库与 `Task` 模型；不做底部导航（M9）与 AI 管理任务（M10）。

---

## ⚠ 开始前必须确认的事项（对应 development-plan.md Q7、Q8）

| 编号 | 问题 | 本文档默认方案 |
|---|---|---|
| Q7 | 通知上放哪 3 个操作按钮？各自行为是什么？ | **完成**：任务标记为已完成并清除通知与闹钟；**稍后 10 分钟**：把任务的 `remindAt` 推迟 10 分钟并重排闹钟、清除当前通知；**查看**：打开该任务详情页。**不放"删除"**（不可逆、横幅上易误触；删除仍在详情页二次确认后进行） |
| Q8 | 点击通知正文 / "查看"跳到哪里？ | 直达对应任务详情页（`detail/{taskId}`），**变更 M5 的 Q4**（原为只回首页）；任务已被删除时详情页显示"任务不存在或已被删除" |

> 用户确认后再开始编码；若选择不同方案，先更新 `architecture.md` 第 6 节与本文档。

---

## 1. 开发目标

### 1.1 要解决的问题

1. 现在提醒弹出后，用户只有"点通知 → 回首页 → 在列表里找到任务 → 点详情 → 点完成/改时间"一条长路径；提醒类应用最高频的两个动作（做完了、等会儿再做）都需要多次跳转 → 用通知 action 一步完成。
2. M5 的通知点击只回到首页（Q4 旧决定），任务多时找不到对应任务 → 改为直达任务详情。
3. 处理通知操作时应用可能完全不在前台 → 处理逻辑必须放在 `BroadcastReceiver` 中，用 `goAsync()` + 协程访问仓库；且写操作必须走 `TaskRepository`，复用 M5 的提醒同步规则（唯一调度点）。
4. "稍后提醒"本质是把 `remindAt` 往后推并重排闹钟，属于业务规则 → 放在 Repository 中作为新方法，不在 Receiver 里直接操作调度器。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F8-1 | `NotificationHelper`：通知正文与"查看"按钮携带 taskId 打开 `MainActivity`；新增 `EXTRA_TASK_ID` 常量；`addAction` 添加"完成""稍后 10 分钟""查看"三个按钮（"完成""稍后"指向 `NotificationActionReceiver`） |
| F8-2 | 新增 `reminder/NotificationActionReceiver.kt`：处理 `ACTION_COMPLETE` / `ACTION_SNOOZE`；`goAsync()` + `Dispatchers.IO` 协程调用 Repository，`finally` 中 `finish()`；定义 action 常量 |
| F8-3 | `TaskRepository` 追加 `snoozeReminder(id, minutes = DEFAULT_SNOOZE_MINUTES): Boolean` 与 `DEFAULT_SNOOZE_MINUTES = 10L` |
| F8-4 | `MainActivity`：解析 Intent 中的 taskId；重写 `onNewIntent` 处理应用已在运行时再次点通知；把 `pendingTaskId` 传给 `AppNavHost` |
| F8-5 | `AppNavHost`：追加带默认值的参数 `pendingTaskId: Long? = null`、`onPendingTaskHandled: () -> Unit = {}`；用 `LaunchedEffect` 导航到 `Routes.detail(taskId)` 后回调清除 |
| F8-6 | `AndroidManifest.xml`：注册 `NotificationActionReceiver`（`exported="false"`） |
| F8-7 | 文档同步：`architecture.md` 第 3/5/6/8/9 节、`development-plan.md`、`README.md` |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 新增 | `reminder/NotificationActionReceiver.kt` |
| 修改 | `reminder/NotificationHelper.kt`（通知 action、点击 Intent、常量） |
| 修改 | `data/TaskRepository.kt`（只追加 `snoozeReminder` 与常量；不改既有方法） |
| 修改 | `MainActivity.kt`（Intent 解析、`onNewIntent`、传参） |
| 修改 | `ui/navigation/AppNavHost.kt`（只追加两个带默认值的参数与一个 `LaunchedEffect`；路由表不变） |
| 修改 | `app/src/main/AndroidManifest.xml`（只注册 1 个 Receiver） |
| 修改 | `docs/architecture.md`、`docs/development-plan.md`、`README.md` |
| 只读 | 其余全部代码（`Task`/Room/`ReminderScheduler`/`ReminderReceiver`/`BootReceiver`/全部 UI 页面/共享组件/Gradle 文件） |

### 1.4 本阶段不涉及

- 不新增任何 Gradle 依赖、权限；不改数据库版本、表结构、`Task` 字段。
- 不修改 `ReminderScheduler` 的公开方法与闹钟/通知的 PendingIntent 匹配方式（`taskId.toInt()` 请求码不变）。
- 不修改 `HomeScreen`、`TaskEditorScreen`、`TaskDetailScreen`、`AiAssistantScreen` 与各 ViewModel（M9/M10 再改）。
- 不新增通知内"删除"按钮；不做自定义稍后时长（如 30 分钟/1 小时的选择弹窗）；不做通知快捷回复（RemoteInput）、通知分组、通知渠道细分。
- 不修改 `MainActivity` 已启动模式（保持默认标准模式，靠 PendingIntent 的 `SINGLE_TOP | CLEAR_TOP` 标志复用实例）。
- 不做底部导航（M9）、AI 管理已有任务（M10）。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| 通知操作按钮（`NotificationCompat.Builder.addAction`） | 让用户在通知横幅/通知栏直接处理任务，无需进入应用 | 最多 3 个：完成 / 稍后 10 分钟 / 查看 |
| 通知 Action 的 `PendingIntent.getBroadcast` | 点击按钮时应用可能未运行，需要系统代发广播 | 携带 action 字符串 + taskId 发给 `NotificationActionReceiver` |
| `PendingIntent` 匹配规则（`filterEquals`） | 同 requestCode 下 extras 不同不会区分；action/组件才会区分 | 两个广播按钮用不同 Intent action 区分；`FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE` 仍需携带 |
| `goAsync()` 在通知操作 Receiver 中的复用 | 操作需要查库/改库，不能阻塞主线程也不能提前结束广播 | 与 `BootReceiver` 同一写法；`finish()` 放 `finally` |
| 仓库作为唯一调度入口 | 稍后提醒=改 `remindAt`，必须触发 M5 的 `syncReminder` | `snoozeReminder` 在 Repository 内调用 `cancel` + `updateTask` |
| 通知点击直达详情（深链的轻量实现） | 单 Activity + Navigation Compose 没有独立深链页面，只需把 target taskId 交给 `AppNavHost` | `MainActivity` 解析 Intent extra → Compose 状态 → `AppNavHost` 的 `LaunchedEffect` → `navigate(detail/{id})` |
| `onNewIntent` 与 `SINGLE_TOP | CLEAR_TOP` | 应用已在后台时点通知不会重新创建 Activity，而是回调 `onNewIntent` | 重写 `onNewIntent` 更新 `pendingTaskId` 状态 |
| 冷启动与热启动两条路径 | 冷启动时 `onCreate` 的 Intent 就带 taskId；热启动走 `onNewIntent` | 两条路径都写入同一个 `pendingTaskId`，由 `AppNavHost` 统一消费 |

---

## 3. 前置契约（M1–M7 产出，不得破坏）

- `ReminderScheduler` 公开方法签名与 `taskId.toInt()` 请求码规则不变；`ReminderReceiver` 只负责到点弹通知，不改其职责。
- `ReminderReceiver` 的闹钟 PendingIntent requestCode = `taskId.toInt()`；通知 id = `taskId.toInt()`；`ReminderScheduler.cancel` 同时取消闹钟与通知的行为不变。
- `NotificationHelper.showReminder(context, taskId, title, remindAtText)` 与 `cancel(context, taskId)` 签名不变（只扩展内部实现）。
- `TaskRepository` 既有方法签名与语义不变；`updateStatus` 维护 `completedAt`、`updateTask` 内调用 `syncReminder` 的规则不变。
- `AppNavHost(navController: NavHostController = rememberNavController())` 现有调用方式（无参）仍可用；路由名与参数不变（`detail/{taskId}`）。
- `MainActivity` 的通知权限申请逻辑不变。

---

## 4. 本阶段产出契约（冻结）

### 4.1 `reminder/NotificationHelper.kt`

```kotlin
object NotificationHelper {
    const val CHANNEL_ID = "task_reminder"
    const val EXTRA_TASK_ID = "extra_open_task_id"   // 新增：通知点击/查看 传给 MainActivity

    fun createChannel(context: Context)              // 不变
    fun showReminder(context: Context, taskId: Long, title: String, remindAtText: String)
    fun cancel(context: Context, taskId: Long)       // 不变
}
```
`showReminder` 内部（权限检查、标题/正文、`autoCancel`、`notify(taskId.toInt(), ...)` 均保持 M5 行为，只改/增 Intent 与 actions）：
1. `contentIntent`：显式 `Intent(context, MainActivity::class.java)`，`flags = FLAG_ACTIVITY_SINGLE_TOP or FLAG_ACTIVITY_CLEAR_TOP`，`putExtra(EXTRA_TASK_ID, taskId)`；`PendingIntent.getActivity(context, taskId.toInt(), intent, FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE)`。用于**通知正文点击**与**"查看"按钮**。
2. 两个广播按钮：私有辅助函数 `actionPendingIntent(context, action: String, taskId: Long)`：
   ```kotlin
   Intent(context, NotificationActionReceiver::class.java).apply {
       this.action = action
       putExtra(ReminderScheduler.EXTRA_TASK_ID, taskId)
   }
   PendingIntent.getBroadcast(context, taskId.toInt(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
   ```
   - 两个 action 的 requestCode 相同（`taskId.toInt()`），靠不同的 `Intent.action` 区分，不会互相覆盖，也不影响 `ReminderReceiver` 的闹钟 PendingIntent（组件不同）。
3. `NotificationCompat.Builder` 追加：
   ```kotlin
   .addAction(0, "完成", actionPendingIntent(context, NotificationActionReceiver.ACTION_COMPLETE, taskId))
   .addAction(0, "稍后 10 分钟", actionPendingIntent(context, NotificationActionReceiver.ACTION_SNOOZE, taskId))
   .addAction(0, "查看", contentIntent)
   ```
   - 图标参数传 0：Android 7+ 通知操作不展示图标，避免为按钮新增 drawable 资源。
4. `cancel` 不变。

### 4.2 `reminder/NotificationActionReceiver.kt`（新增）

```kotlin
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(ReminderScheduler.EXTRA_TASK_ID, -1L)
        if (taskId == -1L) return
        val action = intent.action
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = (context.applicationContext as TodoApplication).taskRepository
                when (action) {
                    ACTION_COMPLETE -> repository.updateStatus(taskId, TaskStatus.DONE)
                    ACTION_SNOOZE -> repository.snoozeReminder(taskId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_COMPLETE = "com.lyon.todo.action.COMPLETE_TASK"
        const val ACTION_SNOOZE = "com.lyon.todo.action.SNOOZE_TASK"
    }
}
```
- `ACTION_COMPLETE` → `updateStatus(id, DONE)` → `updateTask` → `syncReminder` 因 `status == DONE` 调 `reminderScheduler.cancel(id)`，同时取消闹钟与通知。
- `ACTION_SNOOZE` → `snoozeReminder(id)`（见 4.3），内部先 `cancel` 清掉当前通知/闹钟，再更新 `remindAt` 并重排未来闹钟。
- 未知 action 或任务不存在/已完成：Repository 内是安全的空操作（`updateStatus` 对不存在 id 直接返回；`snoozeReminder` 返回 `false`），不崩溃。
- Manifest：`<receiver android:name=".reminder.NotificationActionReceiver" android:exported="false" />`（显式 Intent，无需 intent-filter）。

### 4.3 `data/TaskRepository.kt` 追加

```kotlin
suspend fun snoozeReminder(id: Long, minutes: Long = DEFAULT_SNOOZE_MINUTES): Boolean

companion object {
    const val DEFAULT_SNOOZE_MINUTES = 10L
}
```
行为：
1. `if (minutes <= 0) return false`。
2. `val task = getTask(id) ?: return false`；`if (task.status == TaskStatus.DONE) return false`。
3. `reminderScheduler.cancel(id)`：清除已展示的通知和旧闹钟（`cancel` 幂等）。
4. `updateTask(task.copy(remindAt = LocalDateTime.now().plusMinutes(minutes)))`：`updateTask` 内 `syncReminder` 发现 `remindAt` 在未来且未完成 → `schedule` 新闹钟。
5. `return true`。

> `snoozeReminder` 只改 `remindAt`，不改 `dueAt`/`status`/`completedAt`/`updatedAt`（无此字段）；首页分组按新 `remindAt` 不参与分组，无额外影响。

### 4.4 `MainActivity.kt` 变更

```kotlin
private val pendingTaskId = mutableStateOf<Long?>(null)

override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    pendingTaskId.value = readTaskId(intent)
    requestNotificationPermissionIfNeeded()
    enableEdgeToEdge()
    setContent {
        ToDoTheme {
            AppNavHost(
                pendingTaskId = pendingTaskId.value,
                onPendingTaskHandled = { pendingTaskId.value = null }
            )
        }
    }
}

override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    pendingTaskId.value = readTaskId(intent)
}

private fun readTaskId(intent: Intent?): Long? =
    intent?.getLongExtra(NotificationHelper.EXTRA_TASK_ID, -1L)?.takeIf { it != -1L }
```
- `mutableStateOf` 是 Compose 运行时状态：`setContent` 中读取 `pendingTaskId.value` 后，`onNewIntent` 更新它会触发重组并把新值传给 `AppNavHost`。
- 注意使用 `pendingTaskId.value = ...`（不是 `by` 委托，避免额外导入）。

### 4.5 `ui/navigation/AppNavHost.kt` 变更

```kotlin
@Composable
fun AppNavHost(
    pendingTaskId: Long? = null,
    onPendingTaskHandled: () -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    LaunchedEffect(pendingTaskId) {
        val taskId = pendingTaskId ?: return@LaunchedEffect
        navController.navigate(Routes.detail(taskId)) { launchSingleTop = true }
        onPendingTaskHandled()
    }
    NavHost(navController = navController, startDestination = Routes.HOME) {
        // 四个 composable 路由与 M7 完全一致
    }
}
```
- 冷启动：先进入 `home`，`LaunchedEffect` 再把 `detail/{id}` 压栈；按返回键回到首页。
- 热启动：应用已在前台/后台时点通知，`pendingTaskId` 变化触发 `LaunchedEffect` 导航；已存在同一详情页时 `launchSingleTop` 避免重复压栈。
- 处理完立即 `onPendingTaskHandled()` 清空，防止后续重组重复导航。

### 4.6 `AndroidManifest.xml` 变更

```xml
<receiver
    android:name=".reminder.NotificationActionReceiver"
    android:exported="false" />
```
- 不新增权限。

---

## 5. 详细任务分解

### 5.1 Repository 稍后提醒（F8-3）
- 在 `TaskRepository` 追加 `snoozeReminder` 与常量；`ReminderScheduler` 不改。
- **讲解要点**：为什么"稍后"不直接在 Receiver 里调用 `schedule`（绕过唯一调度点、不更新数据库 `remindAt`、首页/详情页看到的提醒时间仍是旧值）；为什么先 `cancel` 再 `updateTask`（清除已展示的通知；`updateTask` 的 `syncReminder` 负责安排新闹钟）。
- **验收**：`snoozeReminder` 对已完成/不存在任务返回 `false`；对正常任务修改 `remindAt` 并在 `dumpsys alarm` 中看到新闹钟。

### 5.2 通知按钮与 Action Receiver（F8-1 / F8-2 / F8-6）
- 扩展 `NotificationHelper.showReminder`；新增 `NotificationActionReceiver`；Manifest 注册。
- **讲解要点**：`addAction` 的 3 个按钮如何对应 3 个 PendingIntent；为什么两个广播按钮靠 action 区分而不用两个 requestCode；`goAsync()` + `finish()` 在通知操作 Receiver 中与 `BootReceiver` 的一致性；点击"完成"时通知为什么会自动消失（`updateStatus` → `syncReminder` → `cancel` → `NotificationHelper.cancel`）。
- **验收**：见第 6 节正常情况 1–5。

### 5.3 通知点击直达详情（F8-4 / F8-5）
- 修改 `MainActivity` 与 `AppNavHost`；通知正文与"查看"共用 `contentIntent`。
- **讲解要点**：`PendingIntent.getActivity` 的 `SINGLE_TOP | CLEAR_TOP` 如何复用已有 `MainActivity`、从而触发 `onNewIntent` 而不是新建实例；冷启动/热启动两条路径；为什么用 `mutableStateOf` 而不是 `startActivity` 或直接持有 NavController；`LaunchedEffect(pendingTaskId)` 的消费-清空模式。
- **验收**：见第 6 节正常情况 6–8。

### 5.4 文档与回归（F8-7）
- 更新 `architecture.md`（3.1 文件所有权、5.1 追加 `snoozeReminder`、第 6 节提醒契约、第 8 节 M8 行、第 9 节决策表）、`development-plan.md`（M8 行、Q7/Q8、进度、提交信息）、`README.md`（功能特性、文档索引、进度表、已知限制中移除"稍后提醒/深链"相关条目）。
- 跑 `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest`。

---

## 6. 测试与验收清单

> 测试前把设备通知权限授予应用，并在编辑器中把提醒时间设在下一分钟。

### 6.1 正常情况
- [ ] 到点通知以横幅（heads-up）弹出，展开/下拉后显示 3 个按钮："完成""稍后 10 分钟""查看"
- [ ] 点"完成" → 通知消失；首页该任务进入"已完成"分组、`completedAt` 有值；`dumpsys alarm | grep lyon` 中该任务的闹钟消失
- [ ] 到点通知点"稍后 10 分钟" → 当前通知消失；任务详情/编辑页显示 `remindAt` 变为约 10 分钟后；`dumpsys alarm` 出现新的闹钟；到点再次弹出通知
- [ ] 到点通知点"查看"或直接点通知正文 → 打开对应任务详情页（冷启动：先显示首页再跳到详情；热启动：直接进入详情）
- [ ] 在详情页按返回键 → 回到首页（冷启动与热启动一致）
- [ ] 通知触发后不点任何按钮，到点后点通知正文 → 直达该任务详情；通知自动消失（`autoCancel`）
- [ ] 应用在后台（Home 键）时点通知 → 回到应用并显示详情页，不新建第二个 `MainActivity`（可用 `adb shell dumpsys activity activities | grep lyon` 确认只有一个实例）
- [ ] 同一时刻两个任务都到点 → 两条通知各自有按钮；点其中一条的"完成"只影响对应任务，另一条通知仍在
- [ ] "稍后 10 分钟"后再点"完成" → 任务已完成，不会在 10 分钟后再弹提醒

### 6.2 异常情况
- [ ] 任务到点并弹出通知后，先在详情页把它删除，再点通知上的"完成"/"稍后 10 分钟" → 不崩溃（操作对不存在任务为空操作；若通知已被取消则按钮不可点）
- [ ] 通知弹出后、点击前任务被标记完成（例如从通知操作）→ 再点残留按钮不崩溃（`snoozeReminder` 返回 `false`）
- [ ] 拒绝/关闭通知权限 → 不弹出通知，其余功能不变（M5 行为回归）
- [ ] 强停应用后点通知（如通知栏仍残留）→ 能正常拉起应用并进入对应详情（或通知已随强停清除，属系统行为，记录即可）
- [ ] 通知按钮对应的任务 id 不存在时（可临时用 `adb shell am broadcast` 调试后删除临时代码）→ Receiver 不崩溃

### 6.3 边界情况
- [ ] "稍后 10 分钟"跨越午夜/跨天 → 新提醒时间正确（如 23:55 → 次日 00:05）
- [ ] 连续两次点"稍后 10 分钟"（第二次需等下一次通知弹出）→ 每次都在当前时间上再推迟 10 分钟，而非累加成 20 分钟
- [ ] 23:59 到点任务点"稍后 10 分钟" → 首页按新 `remindAt` 展示正常，不影响 `dueAt` 逾期判定
- [ ] 任务状态为"进行中"时点通知"完成" → 状态变为已完成，`completedAt` 正确
- [ ] 任务无 `dueAt` 只有 `remindAt` 时点"稍后 10 分钟" → 正常
- [ ] 从通知打开详情后旋转屏幕 → 停留或恢复到详情页，不崩溃
- [ ] 通知到达时应用在前台且停留在 AI 助手页 → 点通知/查看 → 进入详情页；按返回回到 AI 助手页
- [ ] 无精确闹钟权限（非精确闹钟路径）下通知按钮与点击行为完全正常

### 6.4 验收标准（全部勾选才算 M8 完成）
- [ ] F8-1 ~ F8-7 全部完成；Q7、Q8 已与用户确认且实现一致
- [ ] 通知恰好 3 个按钮（系统上限），无"删除"按钮
- [ ] `NotificationHelper`、`NotificationActionReceiver`、`TaskRepository`、`MainActivity`、`AppNavHost` 签名与第 4 节一致
- [ ] `ReminderScheduler` / `ReminderReceiver` / `BootReceiver` 未被修改；`Task` 模型、数据库版本、路由表未变
- [ ] 未新增依赖与权限；Manifest 仅新增 1 个 Receiver
- [ ] `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 通过

### 6.5 回归检查
- [ ] M7/M6：AI 创建任务（含确认后保存）与任务规划（采纳/忽略）正常；AI 创建的任务到点通知按钮正常
- [ ] M5：编辑提醒时间重排、清空/删除/完成取消提醒、重启恢复、强停后重开恢复、无精确闹钟权限降级、通知权限拒绝均正常
- [ ] M4：分组、状态筛选、分类筛选、自定义分类、三状态切换正常
- [ ] M3：重启后数据完整；M2/M1：新建/编辑/删除/详情与 `TimeUtilsTest` 正常

---

## 7. 易错点与常见问题

1. **两个广播按钮用同一个 Intent 只靠 extras 区分**：`PendingIntent.filterEquals` 不比较 extras，后创建的会覆盖前一个，两个按钮都变成同一个动作 → 必须用不同 `Intent.action`（或不同 requestCode）。
2. **action PendingIntent 用 `FLAG_CANCEL_CURRENT`**：可能影响正在展示的通知；统一用 `FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`。
3. **忘记给点击 Intent 加 `FLAG_IMMUTABLE`**：targetSdk 31+ 直接抛 `IllegalArgumentException` 崩溃。
4. **点"完成"后通知不消失**：只在 Receiver 里改了状态，没经过 `TaskRepository.updateStatus` / `updateTask` → `syncReminder` 没执行；必须走 Repository。
5. **"稍后"直接调 `ReminderScheduler.schedule`**：绕过了 Repository 的同步规则、数据库 `remindAt` 不更新、当前通知不消失；必须走 `snoozeReminder`。
6. **"稍后"在旧 `remindAt` 上加 10 分钟**：应基于 `LocalDateTime.now()` 加 10 分钟，否则连续稍后或到点后延迟点击会立刻再次触发。
7. **Receiver 里同步查库/改库**：主线程阻塞或广播提前结束；必须 `goAsync()` + 协程 + `finally { finish() }`。
8. **Activity 未重写 `onNewIntent`**：应用已在运行时点通知，`onCreate` 不会再次调用，target taskId 永远收不到 → 重写 `onNewIntent` 并 `setIntent(intent)`。
9. **`pendingTaskId` 处理完不清空**：每次重组或旋转都会再次导航回详情页 → 导航后立即 `onPendingTaskHandled()`。
10. **冷启动时直接 `startDestination = detail`**：返回键会直接退出应用而不是回首页；应保持 `startDestination = home` 再压栈详情。
11. **在 Composable 外部持有 `NavController` 去导航**：`rememberNavController()` 的生命周期在 Compose 内；MainActivity 只传数据，导航动作留在 `AppNavHost` 内。
12. **Manifest 忘记注册 `NotificationActionReceiver`**：点按钮无反应、日志提示 Receiver 未找到。
13. **`readTaskId` 对缺失 extra 返回 0 而非 null**：`getLongExtra` 默认值要用 `-1L` 再 `takeIf { it != -1L }`，避免误导航到 `detail/0`。
14. **同时修改了 `ReminderReceiver` 或 `ReminderScheduler`**：超出本阶段范围，可能导致闹钟 PendingIntent 匹配变化；本阶段只动通知构建方。

---

## 8. 本阶段禁止事项

- 不新增依赖、权限、数据库版本、`Task` 字段、路由。
- 不修改 `ReminderScheduler`、`ReminderReceiver`、`BootReceiver` 的行为与签名。
- 不修改除 `MainActivity`、`AppNavHost` 外的 UI 文件；不改 `HomeScreen`、`AiAssistantScreen` 等页面。
- 不添加"删除"通知按钮；不做自定义稍后时长、通知回复、通知分组/摘要。
- 不把写库逻辑写在 Receiver 里直接操作 DAO 或调度器。
- 不自动执行 `git commit`、`git tag`、`git push`。

---

## 9. 学习检查问题

1. 通知上的 3 个按钮各自对应什么 `PendingIntent`？为什么"完成"和"稍后"不能共用同一个不带 action 的 Intent？
2. `PendingIntent.filterEquals` 比较哪些内容？为什么相同 requestCode 下两个 action 不会互相覆盖？
3. 点通知"完成"后，通知为什么消失了？请沿着 `NotificationActionReceiver → TaskRepository → syncReminder → ReminderScheduler.cancel` 说明调用链。
4. `snoozeReminder` 为什么先 `cancel` 再 `updateTask`？如果直接 `updateTask` 会有什么现象？
5. 为什么"稍后 10 分钟"必须基于 `now` 而不是旧的 `remindAt`？
6. 冷启动和热启动点通知分别走哪条代码路径？`onNewIntent` 在什么条件下才会被调用？
7. 为什么 `AppNavHost` 不直接把 `startDestination` 设为详情页？`LaunchedEffect` 消费 `pendingTaskId` 后为什么要回调清空？
8. 为什么要在 `NotificationActionReceiver` 中使用 `goAsync()`？如果不调用 `finish()` 会怎样？
9. M8 把通知点击从"回首页"改为"直达详情"，这属于修改旧契约吗？在项目的哪里登记了这项变更？

---

## 10. 阶段总结与存档（完成时填写）

```
### M8 阶段总结
- 完成的功能：F8-1 ~ F8-7
- 新增文件：reminder/NotificationActionReceiver.kt
- 修改文件：reminder/NotificationHelper.kt、data/TaskRepository.kt、MainActivity.kt、ui/navigation/AppNavHost.kt、app/src/main/AndroidManifest.xml、docs/architecture.md、docs/development-plan.md、README.md
- 核心技术知识：（NotificationCompat action、PendingIntent filterEquals 与 action 区分、goAsync Receiver、仓库唯一调度点 snoozeReminder、MainActivity onNewIntent + Compose 状态传递、LaunchedEffect 消费一次性导航事件）
- 重要执行流程：到点 → ReminderReceiver → showReminder（3 actions）；点完成 → NotificationActionReceiver → updateStatus(DONE) → syncReminder → cancel（清闹钟+通知）；点稍后 → snoozeReminder → cancel → updateTask(remindAt=now+10m) → schedule；点通知/查看 → MainActivity（onCreate/onNewIntent）→ pendingTaskId → AppNavHost LaunchedEffect → detail/{id}
- 已知问题：`./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 已通过；第 6 节设备端功能测试（通知按钮、稍后重排、点击直达详情、冷/热启动、异常与边界情况）待用户在模拟器/真机执行后逐项确认
- Git Commit：feat(M8): add notification actions (complete, snooze) and deep link to task detail
- 下一阶段目标：M9 底部导航栏（首页 / 中间新建按钮 / AI 助手）
```

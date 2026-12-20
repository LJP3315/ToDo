# M10 · AI 管理已有任务（ai-manage-tasks）

> 前置里程碑：M9 ｜ 后续里程碑：无（功能收尾） ｜ 文档状态：已完成（用户验证通过，待提交）
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 5.1、5.3、7.1 节

---

## 0. 一页速览

- **一句话目标**：给 AI 助手加第三个 Tab"管理任务"——用户用自然语言说一句（如"把明天的 Java 实验改到后天下午三点""删除英语作业""把复习标记为完成"），AI 从当前未完成任务快照中找出唯一目标任务并给出**一条**操作提案；界面展示变更前后对比，用户点击确认后才真正写库。
- **前置条件**：M9 已验收；M6/M7 的 AI 服务层（OkHttp + `requestContent` + `extractJsonObject` + `decodeDto`）与 M8 通知操作正常。
- **交付物**：`AiTab.MANAGE`；`ManageAction` / `TaskOperation` / `ManageDto` / `TaskSnapshotDto`；`AiService.manageTasks` + `buildManagePrompt` + 纯函数 `mapManageDtoToOperation`；`TaskRepository.getAllTasksOnce()`；`AiViewModel` 管理相关状态与 `manage / confirmOperation / dismissOperation / dismissManageError`；`AiAssistantScreen` 的"管理任务"Tab 与确认卡片；`AiManageParserTest` 单元测试。
- **不做什么**：不做批量操作（一次一句只操作一条任务）；不新增/拆分/合并任务（创建仍走"创建任务"Tab）；不操作已完成任务；不做候选任务列表点选/多轮对话追问；不改数据库、路由、Manifest、提醒模块；不新增依赖。

---

## ⚠ 开始前必须确认的事项（对应 development-plan.md Q11–Q14）

| 编号 | 问题 | 本文档默认方案 |
|---|---|---|
| Q11 | "管理任务"支持哪些操作、作用在哪些任务上？ | 只支持 **修改 / 标记完成 / 删除** 三种操作，**一次只操作一条任务**；只匹配**未完成**任务（待开始、进行中）；已完成任务不进入 AI 上下文 |
| Q12 | 未完成任务较多时如何截取？ | 按截止时间升序（无截止时间排最后），**最多取前 30 条**传入 AI 作为快照；超出部分不参与匹配 |
| Q13 | 写库前如何确认？ | **操作卡片本身就是确认步骤**：卡片展示"字段：原值 → 新值"对比（删除时显示"确认后无法恢复"），点击"确认修改 / 确认完成 / 确认删除"才调用 Repository 写库；点"取消"或离开页面不写库；**不额外弹二次 AlertDialog**（与"创建任务"草稿卡片"草稿即确认"的交互一致） |
| Q14 | AI 无法确定目标（匹配多条 / 找不到 / 指令与增删改无关）时怎么办？ | AI 返回 `{"action":"UNKNOWN","note":"中文原因"}`，App 以错误卡片展示该说明，用户换更具体的说法重试；**不做候选任务点选列表**，也不让 AI 猜测 |

> 用户于 2026-12-21 确认 Q11–Q14 全部采用默认方案，按上述契约实现。
> 若后续变更操作集合或确认方式，先更新 `architecture.md` 5.3 节与本文档。

---

## 1. 开发目标

### 1.1 要解决的问题

1. M6 的 AI 只能**创建**任务，M7 只能**规划**新任务；用户通过自然语言创建任务后，若想"把会议改到 4 点""删掉英语作业""把复习标记完成"，仍要手动进入详情页逐项修改 → 让 AI 覆盖"改/完/删"。
2. AI 操作已有数据属于**有副作用的写操作**：必须保证"先提案、后确认、再写库"，AI 返回的 taskId、字段、时间都不可信，必须由本地代码做白名单校验（字段白名单、分类白名单、优先级枚举、时间格式、提醒 ≤ 截止、taskId 必须存在于快照）。
3. 区分"字段缺失"（保持不变）与"字段显式为 null"（清空截止/提醒时间）需要保留 JSON 原始结构 → 解析 DTO 的 `changes` 用 `JsonObject` 而不是普通 data class。
4. 确认之后任务可能已被别处修改或删除（例如在详情页删除，或通知"完成"）→ 写库前重新读取当前任务，仅覆盖允许修改的 6 个字段，保留最新 `status`/`completedAt`/`createdAt`，任务不存在时给出明确提示。
5. 现有 AI 解析/规划的请求与错误映射逻辑已成型 → 复用 `requestContent`、`decodeDto`、`extractJsonObject` 与统一错误文案，不重复造轮子。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F10-1 | `data/remote/AiModels.kt`：追加 `enum class ManageAction(label)`、`data class TaskOperation(action, original, updated)`、`@Serializable internal data class ManageDto(action, taskId, changes: JsonObject?, note)`、`@Serializable internal data class TaskSnapshotDto(...)` |
| F10-2 | `data/remote/AiService.kt`：追加 `suspend fun manageTasks(input, tasks, categories, now = LocalDateTime.now()): Result<TaskOperation>`；私有 `buildManagePrompt(now, tasks, categories)`；顶层 `internal fun mapManageDtoToOperation(dto, tasks, allowedCategories): TaskOperation`；复用 `requestContent` / `decodeDto` / `extractJsonObject` 与 M6/M7 错误映射 |
| F10-3 | `data/TaskRepository.kt`：`suspend fun getAllTasksOnce(): List<Task> = taskDao.getAllOnce()` |
| F10-4 | `ui/ai/AiViewModel.kt`：`AiTab` 追加 `MANAGE("管理任务")`；`AiUiState` 追加 `manageInput`、`isManaging`、`operation`、`manageError`；追加 `onManageInputChange`、`manage()`、`dismissManageError()`、`confirmOperation()`、`dismissOperation()`；复用 `message` + `consumeMessage()` 显示操作结果提示 |
| F10-5 | `ui/ai/AiAssistantScreen.kt`：`TabRow` 第三页 `ManageTab`（输入卡片、处理中提示、错误卡片 + 重试、操作确认卡片 + 取消/确认）；私有 `buildDiffRows` 生成变更对比行 |
| F10-6 | 新增单元测试 `app/src/test/java/com/lyon/todo/data/remote/AiManageParserTest.kt`：覆盖 `mapManageDtoToOperation` 的正常/异常/边界分支（≥ 12 个用例） |
| F10-7 | 文档同步：`architecture.md` 第 3.1/5.1/5.3/7.1/8/9 节、`development-plan.md`、`README.md` |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 修改 | `data/remote/AiModels.kt`（只追加模型） |
| 修改 | `data/remote/AiService.kt`（只追加管理任务方法、提示词、映射函数；`parseTask`/`planTasks`/`requestContent`/`decodeDto`/错误映射不改语义） |
| 修改 | `data/TaskRepository.kt`（只追加 `getAllTasksOnce`；`snoozeReminder` 等既有方法不变） |
| 修改 | `ui/ai/AiViewModel.kt`（追加 Tab、状态字段与 5 个函数；既有创建/规划逻辑不变） |
| 修改 | `ui/ai/AiAssistantScreen.kt`（`when` 增加 `MANAGE` 分支与 `ManageTab`；创建/规划 Tab UI 不变） |
| 新增 | `app/src/test/java/com/lyon/todo/data/remote/AiManageParserTest.kt` |
| 修改 | `docs/architecture.md`、`docs/development-plan.md`、`README.md` |
| 只读 | 其余全部代码（`Task`/`Category`/`Priority`/`TaskStatus`、`TaskDao`、`AppDatabase`、`TimeUtils`、`TaskEditorScreen`/`TaskDetailScreen`/`HomeScreen`、导航与底栏、提醒模块、`MainActivity`、Manifest、Gradle、`AiResponseParserTest`） |

### 1.4 本阶段不涉及

- 不新增依赖、权限、数据库版本/字段、路由、页面；不改 Manifest、导航与底栏、提醒模块、`MainActivity`。
- 不修改 `AiService.parseTask`、`planTasks`、`requestContent`、`decodeDto`、`extractJsonObject`、`AiException` 的既有语义与文案；不修改 `AiViewModel` 既有创建/规划字段与函数。
- 不支持批量操作、多轮追问、候选任务点选列表、操作撤销、AI 新增任务（创建走"创建任务"Tab）。
- 不修改 `Task` 模型与 `TaskEditorScreen`/`TaskDetailScreen`。
- 不自动执行 `git commit`、`git tag`、`git push`。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| 结构化操作提案（`TaskOperation`） | AI 返回的是"意图"，写库必须由本地代码在用户确认后执行 | `action` + `original`（快照中的原任务）+ `updated`（仅 UPDATE 有值） |
| `JsonObject` + `JsonNull` 区分"没有这个键"与"键的值为 null" | `changes` 里没写 `remindAt` = 保持原提醒；写 `"remindAt": null` = 清空提醒 | DTO 的 `changes: JsonObject?` 保留原始 JSON；映射时 `JsonNull` → 清空字段，缺失键 → 不动 |
| 纯函数映射校验 `mapManageDtoToOperation` | 把不可信的 AI 输出转成可信提案，并且能脱离网络/Android 做单元测试 | 白名单字段、taskId 存在性、分类/优先级/时间格式校验、提醒 ≤ 截止校验、空变更/无变化校验 |
| 上下文注入（任务快照 + 分类列表） | 模型不知道数据库里有什么任务、哪些分类可用 | 把未完成任务压缩成 `TaskSnapshotDto` 列表 JSON 与分类列表写入 prompt |
| `UNKNOWN` 协议 | 模型找不到唯一目标时不应硬猜 | 返回 `{"action":"UNKNOWN","note":"..."}`，App 原样展示为错误提示 |
| 确认前不写库、确认时重读当前任务 | 防止覆盖确认期间发生的其他修改（状态/删除/通知"完成"） | `confirmOperation()` 先 `getTask(id)`；UPDATE 只 copy 6 个可编辑字段 |
| 一次性状态 + Snackbar | 与 M7 规划采纳的结果反馈方式一致 | 写入成功设置 `message`，`AiAssistantScreen` 既有 Snackbar 效果消费 |
| 协程并发保护 | 防止重复点击"执行"/"确认"导致重复请求或重复写库 | 入口判断 `isManaging` / `operation` 并置位状态 |
| `kotlinx.serialization.json.JsonObject` / `buildJsonObject` | 构造测试用 `changes`；把任务快照序列化为 JSON | 在 `AiService` 与 `AiManageParserTest` 中使用（依赖已存在） |

---

## 3. 前置契约（M6–M9 产出，不得破坏）

- `AiException(message)` 与 `AiService` 常量 `UNCONFIGURED_MESSAGE`、`UNPARSEABLE_MESSAGE`、`EMPTY_CONTENT_MESSAGE` 等保持原样，`manageTasks` 复用同一套错误文案与捕获顺序（`CancellationException` 重抛 → `AiException` → `SocketTimeoutException` → `IOException` → 其他 `Exception`）。
- `extractJsonObject` / `decodeDto`（`Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true; encodeDefaults = true }`）与 `requestContent(systemPrompt, userMessage, temperature)` 私有签名与行为不变。
- 时间字符串协议 `yyyy-MM-dd'T'HH:mm`、解析容错（`replace(' ', 'T')`）与 `buildParsePrompt` / `buildPlanPrompt` 中"当前时间 + 星期"的写法保持一致。
- `AiService.isConfigured()` 未配置时的失败行为不变（`UNCONFIGURED_MESSAGE`）。
- `AiTab` 既有枚举项顺序 `CREATE`、`PLAN` 不变（`MANAGE` 追加在最后）；`AiAssistantScreen` 既有两个 Tab 的 UI/交互不变（M9 的 `onSaved`/`consumeSaved` 不变）。
- `TaskRepository` 既有方法不变；`TaskDao.getAllOnce()` 已存在（suspend，返回 `List<Task>`），不新增 DAO 方法。
- 底栏只在 `HOME`/`AI` 显示不变；AI 页新增第三个 Tab 不改变导航结构。

---

## 4. 本阶段产出契约（冻结）

### 4.1 `data/remote/AiModels.kt` 追加

```kotlin
enum class ManageAction(val label: String) {
    UPDATE("修改"),
    COMPLETE("完成"),
    DELETE("删除")
}

/** AI 针对一条已有任务给出的操作提案；在用户确认前不写库 */
data class TaskOperation(
    val action: ManageAction,
    val original: Task,            // 快照中被操作的任务（展示原值与执行时核对）
    val updated: Task? = null      // 仅 UPDATE：应用变更后的任务；COMPLETE / DELETE 为 null
)

@Serializable
internal data class ManageDto(
    val action: String? = null,    // "UPDATE" / "COMPLETE" / "DELETE" / "UNKNOWN"
    val taskId: Long? = null,
    val changes: JsonObject? = null,
    val note: String? = null
)

@Serializable
internal data class TaskSnapshotDto(
    val id: Long,
    val title: String,
    val status: String,
    val category: String,
    val priority: String,
    val dueAt: String? = null,
    val remindAt: String? = null
)
```
- 新增导入：`com.lyon.todo.model.Task`、`kotlinx.serialization.json.JsonObject`。

### 4.2 `data/remote/AiService.kt` 追加

```kotlin
suspend fun manageTasks(
    input: String,
    tasks: List<Task>,
    categories: List<String>,
    now: LocalDateTime = LocalDateTime.now()
): Result<TaskOperation>
```
流程（与 `parseTask`/`planTasks` 同构）：
1. `if (!isConfigured()) return Result.failure(AiException(UNCONFIGURED_MESSAGE))`；`if (input.isBlank()) return Result.failure(AiException("请先描述要对任务做什么"))`；`if (tasks.isEmpty()) return Result.failure(AiException("当前没有未完成的任务可以管理"))`。
2. `withContext(Dispatchers.IO)`：`content = requestContent(buildManagePrompt(now, tasks, categories), "用户指令：\"${input.trim()}\"", temperature = 0.2)` → `extractJsonObject(content) ?: throw AiException(UNPARSEABLE_MESSAGE)` → `decodeDto(ManageDto.serializer(), jsonText)` → `mapManageDtoToOperation(dto, tasks, categories)`。
3. `catch` 顺序与 `parseTask` 完全一致，返回 `Result.failure(...)`。

**`buildManagePrompt(now, tasks, categories)`（`internal`）**：
- 系统提示词要点：
  - 角色：待办任务管理助手，根据用户指令从"未完成任务快照"中找出**唯一**目标任务并给出**一条**操作；只输出一个 JSON 对象，不要输出解释、Markdown 或代码块。
  - 当前时间：`当前时间是 ${now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))}（${weekdayLabel(now.dayOfWeek)}）`，相对日期（今天/明天/后天/周几）据此换算。
  - 输出格式示例：
    ```
    修改：{"action":"UPDATE","taskId":12,"changes":{"dueAt":"2026-12-22T15:00","remindAt":"2026-12-22T14:30"},"note":""}
    完成：{"action":"COMPLETE","taskId":12,"note":""}
    删除：{"action":"DELETE","taskId":12,"note":""}
    无法确定：{"action":"UNKNOWN","taskId":null,"changes":null,"note":"中文原因"}
    ```
  - 规则：
    1. `taskId` 必须来自快照，一次只处理一条任务；
    2. `changes` 只用于 `UPDATE`，且**只包含需要修改的字段**；可修改字段仅限：`title`、`description`、`category`、`priority`、`dueAt`、`remindAt`；未提及的字段不要出现在 `changes` 中；
    3. 要清空 `dueAt` 或 `remindAt` 时输出该字段为 `null`（如 `"remindAt":null`）；
    4. `category` 只能从以下分类列表中选择：`${categories.joinToString("、")}`；`priority` 只能是 `HIGH` / `MEDIUM` / `LOW`；时间格式 `yyyy-MM-dd'T'HH:mm`；
    5. 修改后若 `dueAt` 与 `remindAt` 同时存在，`remindAt` 不得晚于 `dueAt`（用户只改截止时间导致原提醒晚于新截止时，应同时给出调整后的 `remindAt`）；
    6. 若快照中没有匹配任务、有多个可能匹配的任务、或指令与修改/完成/删除无关，返回 `UNKNOWN` 并在 `note` 中用简洁中文说明原因，**不要猜测**。
  - 快照嵌入：系统提示词中包含 `未完成任务快照（JSON 数组，id/title/status/category/priority/dueAt/remindAt）：` + `json.encodeToString(ListSerializer(TaskSnapshotDto.serializer()), tasks.map { it.toSnapshotDto() })`；`status`/`category`/`priority` 传枚举的 `name`，时间为 `yyyy-MM-dd'T'HH:mm` 或 `null`。用户消息仅为 `用户指令："$input"`。
  - 注意：提示词用 `json` 实例编码（沿用 `decodeDto` 中的 `Json` 配置），不引入新依赖。

**`mapManageDtoToOperation`（顶层 `internal` 纯函数）**：
```kotlin
internal fun mapManageDtoToOperation(
    dto: ManageDto,
    tasks: List<Task>,
    allowedCategories: List<String>
): TaskOperation
```
校验顺序与文案（全部以 `AiException` 抛出）：
1. `action = dto.action?.trim()?.uppercase().orEmpty()`。
2. `action == "UNKNOWN"` → `throw AiException(dto.note?.trim().orEmpty().ifEmpty { "AI 未能确定要操作的任务，请描述得更具体一些" })`。
3. `action` 不是 `UPDATE` / `COMPLETE` / `DELETE` → `"AI 返回的操作类型无法识别，请重试"`。
4. `dto.taskId == null` → `"AI 返回的任务信息不完整，请重试"`；`tasks.find { it.id == dto.taskId } ?: throw AiException("没有找到对应的任务，请描述得更具体一些")`。
5. `UPDATE`：
   - `dto.changes == null || dto.changes.isEmpty()` → `"AI 没有给出具体的修改内容，请重试"`。
   - 从 `task` 复制出 `updated`，遍历 `changes` 的键（**其他未知键忽略**）：
     - `"title"`：必须为字符串原始值（`JsonPrimitive` 且 `isString`），`trim()` 后非空，否则 `"AI 返回的任务标题不能为空，请重试"`；其他类型 → `"AI 返回的修改内容无法识别，请重试"`。
     - `"description"`：必须为字符串原始值（允许空串），否则 `"AI 返回的修改内容无法识别，请重试"`。
     - `"category"`：必须为字符串且 `in allowedCategories`，否则 `"AI 返回的分类无效，请重试"`。
     - `"priority"`：必须为字符串（忽略大小写/首尾空格）且可映射为 `Priority`（`HIGH`/`MEDIUM`/`LOW`），否则 `"AI 返回的优先级无效，请重试"`。
     - `"dueAt"` / `"remindAt"`：`JsonNull` → 置 `null`；字符串原始值 → `trim().replace(' ', 'T')` 后 `LocalDateTime.parse(...)`，失败（含非字符串类型）→ `"AI 返回的时间格式无法识别，请重试"`。
   - `updated == task`（所有键都未产生实际变化，或只有未知键）→ `"AI 没有识别出需要修改的内容，请换个说法再试"`。
   - `updated.remindAt != null && updated.dueAt != null && updated.remindAt.isAfter(updated.dueAt)` → `"修改后的提醒时间不能晚于截止时间，请重试"`。
   - 返回 `TaskOperation(ManageAction.UPDATE, task, updated)`（`id`、`status`、`createdAt`、`completedAt` 保持与 `task` 一致）。
6. `COMPLETE`：`task.status == TaskStatus.DONE` → `"该任务已经是已完成状态"`；否则 `TaskOperation(ManageAction.COMPLETE, task, null)`。
7. `DELETE`：`TaskOperation(ManageAction.DELETE, task, null)`。

> 说明：`tasks` 由调用方传入未完成任务快照，`COMPLETE` 的已完成校验是防御性处理；`JsonPrimitive.isString` 用于区分 `"12"` 与 `12` 这类非字符串值。

### 4.3 `data/TaskRepository.kt` 追加

```kotlin
suspend fun getAllTasksOnce(): List<Task> = taskDao.getAllOnce()
```
- 只做转发，不做排序/过滤（排序与截取在 ViewModel 中完成，便于测试与调整阈值）。

### 4.4 `ui/ai/AiViewModel.kt` 变更

```kotlin
enum class AiTab(val label: String) {
    CREATE("创建任务"),
    PLAN("任务规划"),
    MANAGE("管理任务")
}

data class AiUiState(
    // ...既有字段不变...
    val manageInput: String = "",
    val isManaging: Boolean = false,
    val operation: TaskOperation? = null,
    val manageError: String? = null
)

fun onManageInputChange(value: String)
fun manage()
fun dismissManageError()
fun confirmOperation()
fun dismissOperation()
```
- 文件内私有常量 `private const val MAX_MANAGE_TASKS = 30`。
- `onManageInputChange(value)`：`_uiState.update { it.copy(manageInput = value) }`（不改写 `isLoading`/`isPlanning`）。
- `manage()`：
  1. `if (uiState.value.isManaging) return`；`val input = uiState.value.manageInput.trim()`；若 `input.isBlank()` → `manageError = "请先描述要对任务做什么"` 并返回。
  2. `_uiState.update { it.copy(isManaging = true, manageError = null, operation = null) }`。
  3. `viewModelScope.launch`：
     - `val activeTasks = repository.getAllTasksOnce().filter { it.status != TaskStatus.DONE }.sortedWith(compareBy<Task> { it.dueAt == null }.thenBy { it.dueAt }).take(MAX_MANAGE_TASKS)`。
     - 若 `activeTasks.isEmpty()` → `isManaging = false, manageError = "当前没有未完成的任务可以管理"`，返回。
     - `val categories = repository.allCategories.first()`（导入 `kotlinx.coroutines.flow.first`）。
     - `aiService.manageTasks(input, activeTasks, categories)` `fold`：成功 → `isManaging = false, operation = it`；失败 → `isManaging = false, manageError = (it as? AiException)?.message ?: "AI 调用失败，请稍后重试"`（`CancellationException` 不在 `fold` 中吞掉；若 `manageTasks` 被取消应继续抛出，沿用现有 `parse/plan` 的写法）。
- `dismissManageError()`：`_uiState.update { it.copy(manageError = null) }`。
- `dismissOperation()`：`_uiState.update { it.copy(operation = null) }`（保留 `manageInput`，方便用户改说法）。
- `confirmOperation()`：
  1. `val operation = uiState.value.operation ?: return`。
  2. `viewModelScope.launch`：
     - `val current = repository.getTask(operation.original.id)`；`if (current == null)` → `operation = null, manageError = "任务不存在或已被删除，请重新描述"`，返回。
     - `when (operation.action)`：
       - `UPDATE`：`val updated = operation.updated ?: return@launch`；`repository.updateTask(current.copy(title = updated.title, description = updated.description, category = updated.category, priority = updated.priority, dueAt = updated.dueAt, remindAt = updated.remindAt))`；`resultMessage = "已修改任务「${updated.title}」"`。
       - `COMPLETE`：`repository.updateStatus(current.id, TaskStatus.DONE)`；`resultMessage = "已完成任务「${current.title}」"`。
       - `DELETE`：`repository.deleteTask(current.id)`；`resultMessage = "已删除任务「${current.title}」"`。
     - 成功：`_uiState.update { it.copy(operation = null, manageInput = "", manageError = null, message = resultMessage) }`。
     - 异常（`CancellationException` 重抛，其余 `Exception`）：`_uiState.update { it.copy(manageError = "操作失败，请重试") }`，保留 `operation` 供重试。
- 复用既有 `message` 与 `consumeMessage()` 显示结果；不新增成功提示字段。

### 4.5 `ui/ai/AiAssistantScreen.kt` 变更

- 现有 `TabRow(selectedTabIndex = uiState.tab.ordinal)` 配合 `AiTab.entries` 自动变为 3 个 Tab（"创建任务 / 任务规划 / 管理任务"）。
- `when (uiState.tab)` 追加：
  ```kotlin
  AiTab.MANAGE -> ManageTab(
      uiState = uiState,
      onManageInputChange = viewModel::onManageInputChange,
      onManage = viewModel::manage,
      onDismissManageError = viewModel::dismissManageError,
      onConfirmOperation = viewModel::confirmOperation,
      onDismissOperation = viewModel::dismissOperation
  )
  ```
- `ManageTab` 卡片布局（复用现有 `Card`/`OutlinedTextField`/`Button`/`CircularProgressIndicator` 样式）：
  1. **输入卡片**：标题"AI 管理已有任务"；`OutlinedTextField`（`label = "描述要对任务做什么"`，`placeholder = "把明天的 Java 实验改到后天下午三点，或删除英语作业，或把复习标记为完成。"`，多行）；`Button(onClick = onManage, enabled = uiState.manageInput.isNotBlank() && !uiState.isManaging)` 文案"执行"；`isManaging` 时显示 `CircularProgressIndicator` + "AI 正在处理…"。
  2. **错误卡片**（`manageError != null`）：显示错误文案；`TextButton("重试")` → `onManage`；`TextButton("关闭")` → `onDismissManageError`（或复用既有 `ErrorCard` 样式，含重试/手动创建的操作中"手动创建"不需要）。
  3. **操作确认卡片**（`operation != null`）：
     - 卡片标题："待确认操作（确认后才会修改任务）"。
     - `UPDATE`：副标题"修改任务：${original.title}"；逐行展示变更：`字段名：原值 → 新值`，只展示实际变化的字段。字段名与取值：
       - 标题：字符串
       - 描述：空串显示"（空）"
       - 分类：字符串
       - 优先级：`Priority.label`（高/中/低）
       - 截止时间 / 提醒时间：`TimeUtils.formatFull(value)`，`null` 显示"未设置"
       - 私有纯函数 `buildDiffRows(original: Task, updated: Task): List<Pair<String, String>>`（`Pair(label, "原值 → 新值")`）放在 `AiAssistantScreen.kt` 内，便于阅读与复用。
     - `COMPLETE`：显示"将任务标记为已完成：${original.title}"。
     - `DELETE`：显示"将删除任务：${original.title}"，下方 `MaterialTheme.colorScheme.error` 小字"确认后任务将被删除，无法恢复"。
     - 按钮行：`TextButton(onClick = onDismissOperation)` "取消"；`Button(onClick = onConfirmOperation)` 按 `action` 显示"确认修改" / "确认完成" / "确认删除"（`DELETE` 可用 `ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)`）。
- 不新增 `AlertDialog`：卡片本身即确认步骤。
- 既有 `CreateTaskTab`、`PlanTab` 与顶部未配置卡片、Snackbar 逻辑不变。

### 4.6 单元测试 `AiManageParserTest.kt`

只测纯函数 `mapManageDtoToOperation`（不触网、不依赖 Android）。构造 `changes` 用 `buildJsonObject { put("dueAt", "2026-12-22 15:00") }`、`put("remindAt", JsonNull)` 等。用例：

| # | 场景 | 期望 |
|---|---|---|
| 1 | UPDATE 只改 `dueAt`（空格分隔时间） | 返回 UPDATE；`updated.dueAt` 正确；其余字段与 `original` 相同 |
| 2 | UPDATE 同时改 title/description/category/priority/dueAt/remindAt | 六个字段全部应用；`id/status/createdAt/completedAt` 不变 |
| 3 | UPDATE `"remindAt": null` | `updated.remindAt == null`，其他字段不变 |
| 4 | UPDATE `changes` 缺失 / 空对象 | 抛 `AiException`（没有具体修改内容） |
| 5 | UPDATE 改成与原值相同的值 | 抛 `AiException`（没有识别出需要修改的内容） |
| 6 | UPDATE 含未知键 + 已知键 | 未知键忽略，已知键生效 |
| 7 | UPDATE title 为空串 / 非字符串 | 抛 `AiException` |
| 8 | UPDATE category 不在允许列表 | 抛 `AiException`（分类无效） |
| 9 | UPDATE priority 非法 / 小写 `high` | 非法抛异常；小写可接受映射为 HIGH |
| 10 | UPDATE 时间格式非法（"明天下午三点"） | 抛 `AiException`（时间格式无法识别） |
| 11 | UPDATE 后 `remindAt` 晚于 `dueAt` | 抛 `AiException`（提醒不能晚于截止） |
| 12 | COMPLETE 正常 / 对已完成任务 COMPLETE | 正常返回 COMPLETE 且 `updated == null`；已完成抛 `AiException` |
| 13 | DELETE 正常 | 返回 DELETE 且 `updated == null` |
| 14 | UNKNOWN + note / UNKNOWN + 空 note | 抛 `AiException`，message 等于 note / 默认"AI 未能确定要操作的任务，请描述得更具体一些" |
| 15 | taskId 不存在 / taskId 为 null / action 非法字符串 | 分别抛对应 `AiException` |

> 断言异常文案时使用 `assertEquals` 与第 4.2 节约定文案一致；请求失败/网络相关分支不在此文件测试（沿用 M6/M7 的人工测试清单）。

---

## 5. 详细任务分解

### 5.1 模型与仓库转发（F10-1 / F10-3）
- `AiModels.kt` 追加 4 个类型；`TaskRepository` 追加 `getAllTasksOnce()`。
- **讲解要点**：`TaskOperation` 为什么保留 `original`（展示原值 + 确认时核对 id）和 `updated`（UPDATE 专用）；为什么 `changes` 用 `JsonObject` 而不是 `Map<String, String?>`（要保留 `null` 与"缺失"的区别、以及字符串/数字等原始类型）；`TaskDao.getAllOnce()` 已存在为何不新加方法。
- **验收**：编译通过；`AiModels` 新增类型与第 4.1 节一致。

### 5.2 AI 管理请求与纯函数映射（F10-2 / F10-6）
- 先写 `mapManageDtoToOperation` 与单元测试，再写 `manageTasks` 与 `buildManagePrompt`。
- **讲解要点**：提示词中如何把任务快照与分类列表喂给模型；为什么校验放在本地纯函数（模型输出不可信）；`JsonPrimitive.isString` 与 `JsonNull` 的区别；错误提示如何尽量引导用户换说法；复用 `requestContent`/`decodeDto`/错误映射的收益。
- **验收**：`./gradlew :app:testDebugUnitTest` 全部通过（含新增 ≥ 12 个用例）；真机/模拟器配置 AI 后"把 X 改到 …"返回正确提案。

### 5.3 ViewModel 管理流程（F10-4）
- 追加 `AiTab.MANAGE`、状态字段与函数；实现 `manage()`、`confirmOperation()` 及两个 dismiss。
- **讲解要点**：为什么从仓库一次性读取任务再排序截取（AI 需要当前快照，Flow 首值也可但 `getAllOnce` 更直接）；为什么确认时要重新 `getTask` 并只 copy 6 个字段；`COMPLETE` 走 `updateStatus` 而非 `updateTask`（复用 `completedAt` 与提醒取消规则）；成功后清空 `manageInput` 让下一次从空白开始；失败时保留 `operation` 便于重试。
- **验收**：见第 6 节正常情况 1–8。

### 5.4 管理 Tab 界面（F10-5）
- 实现 `ManageTab` 与 `buildDiffRows`；接入 `when` 分支。
- **讲解要点**：操作确认卡片的三种形态（UPDATE 字段对比 / COMPLETE / DELETE 警告）；为什么没有二次弹窗；删除确认按钮的警示色；输入与执行按钮的禁用条件；Snackbar 结果提示复用。
- **验收**：见第 6 节 UI 与交互项。

### 5.5 文档与回归（F10-7）
- 更新 `architecture.md`（3.1 文件所有权追加 M10；5.1 加 `getAllTasksOnce`；5.3 加 AI 管理任务契约；7.1 补充 AI 页三 Tab；第 8 节 M10 行；第 9 节决策）；`development-plan.md`；`README.md`（功能特性：AI 管理已有任务；文档索引；进度）。
- 跑 `./gradlew :app:assembleDebug`、`:app:testDebugUnitTest`。

---

## 6. 测试与验收清单

> 测试前确保 `local.properties` 已配置 `AI_BASE_URL`、`AI_API_KEY`、`AI_MODEL`，库中有若干未完成任务（含截止/提醒时间、不同分类），以及至少一条已完成任务。

### 6.1 正常情况
- [ ] AI 助手页 TabRow 显示 3 个 Tab："创建任务 / 任务规划 / 管理任务"，第三个可正常切换
- [ ] 管理 Tab 占位提示可见；输入为空时"执行"按钮禁用
- [ ] 输入"把明天下午三点的 Java 实验改到后天下午四点" → 点击执行 → 出现加载提示 → 显示操作确认卡片："修改任务：Java 实验"及"截止时间：… → …"对比行；此时**任务列表尚未变化**
- [ ] 点"取消" → 卡片消失、输入保留；任务未被修改
- [ ] 再次执行后点"确认修改" → Snackbar 显示"已修改任务「…」"；卡片消失、输入清空；切到首页看到该任务截止时间已更新，若原提醒晚于新截止也按提示词调整
- [ ] 输入"把提醒时间清空" / "去掉提醒"（针对某任务）→ 确认卡片显示"提醒时间：… → 未设置" → 确认后详情页提醒时间为空且闹钟已取消
- [ ] 输入"删除英语作业" → 确认卡片显示"将删除任务：英语作业"与红色提示"确认后任务将被删除，无法恢复" → 确认后 Snackbar"已删除任务「英语作业」"；首页该任务消失、其闹钟/通知被取消（M5 行为）
- [ ] 输入"把复习标记为完成" → 确认卡片显示"将任务标记为已完成：复习" → 确认后 Snackbar"已完成任务「复习」"；首页任务进入"已完成"分组、`completedAt` 有值、闹钟/通知取消
- [ ] 输入"把复习任务的状态改为进行中"这类不支持的状态修改 → AI 返回 UNKNOWN 或只改可修改字段，不会把任务状态改成非法值（若返回 UNKNOWN 则在错误卡片说明）
- [ ] 输入"把标题改成 xxx"修改标题 → 确认卡片"标题：原值 → xxx" → 确认后首页列表标题更新

### 6.2 异常情况
- [ ] 未配置 AI 时切到管理 Tab → 显示未配置卡片（既有逻辑），无法执行
- [ ] 网络断开时点"执行" → 错误卡片显示网络错误文案，可重试
- [ ] AI 返回非 JSON / 空内容 → 错误卡片显示"AI 返回内容无法解析…"或对应错误
- [ ] 输入一条快照中不存在的任务（如"删除不存在的任务 XYZ"）→ 错误卡片显示 AI 的说明（UNKNOWN）或"没有找到对应的任务…"，不崩溃
- [ ] 输入模糊指令（如"把任务改到明天"对应多条候选）→ AI 返回 UNKNOWN 并在错误卡片说明需要更具体，不猜测、不修改任何任务
- [ ] 在已有确认卡片（未确认）时，切到首页在详情页删除该任务，再切回管理 Tab 点"确认删除/确认修改" → 提示"任务不存在或已被删除，请重新描述"，卡片消失，不崩溃
- [ ] 在已有确认卡片时，在详情页把任务标记完成，再点"确认修改" → 修改生效且任务仍为已完成（`status`/`completedAt` 不被覆盖）；点"确认删除"也可正常删除；若原先提案是 COMPLETE 而任务已完成 → 仍正常执行且不报错
- [ ] 新开详情页把任务的分类删除（或 AI 返回的分类型不在现有分类）→ 映射阶段抛出"AI 返回的分类无效"或执行时按现有 `Task` 校验处理，不崩溃（`updateTask` 不校验分类存在性，UI 显示原分类名）
- [ ] AI 返回的变更使提醒晚于截止 → 错误卡片"修改后的提醒时间不能晚于截止时间，请重试"
- [ ] AI 返回与当前完全相同的值 → 错误卡片"AI 没有识别出需要修改的内容，请换个说法再试"
- [ ] 连点"执行"或"确认"多次 → 只触发一次请求/一次写库（`isManaging`/`operation` 置位保护）；确认后卡片消失无法再点
- [ ] 请求进行中切到其他 Tab 再切回 → 加载状态正确结束并显示结果或错误；不崩溃
- [ ] AI 服务地址错误 / 超时 → 显示对应错误文案（沿用 M6/M7 映射）

### 6.3 边界情况
- [ ] 库里没有未完成任务 → 点"执行"后错误卡片"当前没有未完成的任务可以管理"（不调用 AI）
- [ ] 库里只有已完成任务 → 同上（AI 上下文不含已完成任务；指令"把已完成的任务删除"不会匹配到它们）
- [ ] 未完成任务超过 30 条 → 只有前 30 条（按截止时间升序、无截止时间在后）参与匹配；第 31 条之后的指令返回 UNKNOWN/找不到
- [ ] 任务只有 `remindAt`、无 `dueAt`，修改 `remindAt` → 不做"晚于截止"校验；修改 `dueAt` 为空（`"dueAt": null`）→ 可清空截止时间
- [ ] 同时清空 `dueAt` 与 `remindAt` → 两者都变 null，通过
- [ ] 只修改 `remindAt` 且原 `dueAt` 更早 → 校验提醒不晚于截止（若用户是"提前"提醒则通过）
- [ ] 指令同时包含两个操作（如"删除英语作业并完成复习"）→ AI 只返回一条操作或 UNKNOWN；App 只处理一条，不批量
- [ ] 中文/英文引号、大小写 action（`update`）、时间用空格分隔（`"2026-12-22 15:00"`）→ 分别容错解析
- [ ] `description` 改为空串 → 正常允许（界面不展示描述对比行的"（空）"应正确）
- [ ] 标题含「」等特殊字符 → 确认卡片与 Snackbar 正常显示
- [ ] 三个 Tab 在窄屏/大字体下 TabRow 正常，不遮挡 Snackbar

### 6.4 验收标准（全部勾选才算 M10 完成）
- [ ] F10-1 ~ F10-7 全部完成；Q11–Q14 已与用户确认且实现一致
- [ ] 只有用户在操作确认卡片点击确认后才写库；取消/离开不改数据
- [ ] `TaskOperation`、`ManageAction`、`ManageDto`、`TaskSnapshotDto`、`manageTasks`、`mapManageDtoToOperation`、`getAllTasksOnce`、`AiTab`、`AiUiState` 与第 4 节一致
- [ ] `AiService.parseTask`/`planTasks` 行为不变；M9 创建/规划 Tab UI 不变；无新增依赖、权限、数据库变更、路由变更
- [ ] 新增单元测试全部通过；`./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 通过

### 6.5 回归检查
- [ ] M9：底栏三项显示与切换正常；AI 页无返回箭头；AI 创建任务保存后回首页；手动创建保存后回 AI 页；Tab 状态保留
- [ ] M8：通知 3 按钮、稍后 10 分钟、点通知直达详情正常；通知"完成"与 AI"标记完成"对同一任务行为一致
- [ ] M7/M6：AI 创建任务（解析、草稿编辑、分类新建、确认保存、错误重试）与任务规划（采纳/忽略/AlertDialog 确认）正常；`AiResponseParserTest` 通过
- [ ] M5/M4/M3/M2/M1：提醒重排与取消、分组筛选、分类管理、编辑/删除/详情、重启恢复、`TimeUtilsTest` 正常
- [ ] AI 修改任务的截止/提醒时间后，提醒闹钟按新时间重排（走 `updateTask → syncReminder`）；AI 删除/完成任务后对应闹钟与通知取消

---

## 7. 易错点与常见问题

1. **`changes` 用 `Map<String, String?>` 反序列化**：无法区分"键不存在"和"键值为 null"（`kotlinx.serialization` 对缺失键用默认值，但 `Map` 中的 null 与缺失处理容易出错，且数字/布尔会被转成字符串）→ 用 `JsonObject` 逐键检查 `JsonNull` / `JsonPrimitive`。
2. **不检查 `JsonPrimitive.isString`**：模型返回 `"title": 123` 或 `"dueAt": 20261222` 会被 `content` 读成 `"123"`，产生错误结果 → 字符串字段必须要求 `isString`。
3. **未知键直接报错**：模型多返回 `"id": 12` 或 `"status": "DONE"` 会导致整个操作失败；契约是**忽略未知键**（只处理 6 个白名单字段），但至少要产生一个实际变化，否则"无变化"报错。
4. **把 `status` 放进可修改字段**：可能绕过 `updateStatus` 的 `completedAt` 规则 → 状态只能通过 `COMPLETE` → `updateStatus` 修改。
5. **宣布完成任务用 `updateTask(copy(status = DONE))`**：会绕过 `updateStatus` 的 `completedAt` 赋值 → 必须调用 `repository.updateStatus(id, TaskStatus.DONE)`。
6. **确认时直接 `updateTask(operation.updated)`**：会用快照中的旧 `status`/`completedAt` 覆盖确认期间发生的变化（如通知里点了"完成"）→ 必须重新 `getTask(id)` 再只 copy 6 个可编辑字段。
7. **确认 UPDATE 前不重读任务**：任务已被删除时 `updateTask` 会写回一条已删除任务（或返回 0 无提示）→ 先 `getTask` 判空。
8. **`updated == task` 漏判**：AI 返回空 changes 或原值相同的修改时，仍展示一张"前后一样"的卡片让用户确认 → 映射阶段直接报错。
9. **`remindAt > dueAt` 漏判**：只在其中一个字段被显式修改时才校验是不够的，要对 `updated` 的两个最终值一起判断（只改 `dueAt` 也可能使原提醒晚于新截止）。
10. **`manage()` 未过滤已完成任务**：已完成任务进入快照，AI 可能对它们返回 COMPLETE/UPDATE；ViewModel 必须 `filter { status != DONE }`（映射里的已完成检查是第二道防线）。
11. **快照未排序/未截断**：任务多时 prompt 过长、结果不稳定；按截止时间升序（无截止时间在后）取前 30 条。
12. **`isManaging` 只在成功时复位**：异常分支忘记 `isManaging = false` 会让"执行"永远禁用 → 用 `fold` 或 `try/finally` 保证两条分支都复位。
13. **`confirmOperation()` 异常时把 `operation` 清空**：用户无法直接重试；失败时保留 `operation`，只设置 `manageError`。
14. **在 `AiAssistantScreen` 里直接调用 Repository/AiService**：破坏 MVVM 边界；界面只回调 ViewModel 方法。
15. **复用 `isLoading`/`isPlanning` 状态字段**：三个 Tab 互斥但字段应独立，避免切 Tab 时错误显示其他 Tab 的加载状态 → 新增加 `isManaging`、`manageError`。
16. **成功提示复用了 `planError`/`error`**：会串到别的 Tab 的错误卡片；结果提示用既有 `message` + Snackbar。
17. **添加 `material-icons-extended` 或新图标资源**：本阶段不需要任何新 UI 依赖。
18. **修改 `AiTab` 枚举顺序或插入到中间**：`TabRow(selectedTabIndex = uiState.tab.ordinal)` 依赖顺序；`MANAGE` 只能追加在 `PLAN` 之后，既有 Tab 顺序不变。
19. **`categories` 取错来源**：必须传 `repository.allCategories.first()`（含自定义分类），而不是写死 `Category.PRESETS`，否则 AI 无法使用自定义分类，映射也会拒绝。
20. **忘记在提示词里告知"提醒不得晚于截止"**：模型可能只改 `dueAt` 不调 `remindAt`，导致本地校验必然失败；提示词第 5 条要求模型同时调整 `remindAt`。

---

## 8. 本阶段禁止事项

- 不新增依赖、权限、数据库版本/字段、路由、页面、Manifest 项、底栏项。
- 不修改 `AiService.parseTask`/`planTasks`/`requestContent`/`decodeDto`/`extractJsonObject` 的签名与既有语义；不修改 `AiResponseParserTest`。
- 不修改 `AiViewModel` 既有创建/规划字段与函数语义；不修改 `AiAssistantScreen` 既有两个 Tab 的 UI 与 `onSaved`/`consumeSaved` 逻辑。
- 不做批量操作、多轮对话追问、候选任务列表、撤销操作（undo）、AI 新建任务。
- 不修改 `Task`、`TaskEditorScreen`、`TaskDetailScreen`、`HomeScreen`、导航、提醒模块、`MainActivity`、Gradle 配置。
- 不自动执行 `git commit`、`git tag`、`git push`。

---

## 9. 学习检查问题

1. 为什么 `changes` 用 `JsonObject` 而不是 `Map<String, String?>`？请举例说明"缺失键"与"值为 null"在业务上分别代表什么。
2. `JsonNull`、`JsonPrimitive`（`isString`）在映射函数里分别承担什么校验职责？
3. 为什么 `mapManageDtoToOperation` 要做成不依赖网络的顶层 `internal` 纯函数？它给测试带来了什么好处？
4. 任务快照中为什么要包含 `id`、并且要求模型只能返回快照里的 `taskId`？如果模型返回一个不存在的 id，映射函数怎么处理？
5. `manage()` 为什么要过滤掉已完成任务并按截止时间排序截取 30 条？排序键为什么把空 `dueAt` 排最后？
6. 为什么"标记完成"必须调用 `updateStatus` 而不是 `updateTask`？
7. 确认修改时为什么要重新 `getTask` 并只 copy 6 个可编辑字段？如果不这样做，在"确认卡片展示期间通知里点了完成"的场景下会发生什么？
8. 为什么 `remindAt > dueAt` 的校验要针对 `updated` 的最终值而不是仅针对 `changes` 里出现的字段？
9. UNKNOWN 协议解决了什么问题？在"匹配多条"和"找不到"两种情况下，前端分别展示什么？
10. 为什么管理 Tab 的操作确认不需要再弹一次 `AlertDialog`？它与"创建任务"草稿卡片的交互有什么一致性？
11. AI 返回非法分类/非法优先级/非法时间时，哪一层负责拦截？为什么不信任模型输出？
12. `AiTab` 的枚举顺序为什么不能随意调整？`TabRow` 的选中逻辑依赖了什么？

---

## 10. 阶段总结与存档（完成时填写）

```
### M10 阶段总结
- 完成的功能：F10-1 ~ F10-7
- 新增文件：app/src/test/java/com/lyon/todo/data/remote/AiManageParserTest.kt
- 修改文件：data/remote/AiModels.kt、data/remote/AiService.kt、data/TaskRepository.kt、ui/ai/AiViewModel.kt、ui/ai/AiAssistantScreen.kt、docs/architecture.md、docs/development-plan.md、README.md、docs/M10-ai-manage-tasks.md
- 核心技术知识：结构化操作提案 `TaskOperation(action, original, updated)`；`JsonObject` + `JsonNull` 区分"清空字段"与"缺失即保持"；`JsonPrimitive.isString` 拒绝非字符串原始值；纯函数 `mapManageDtoToOperation` 做白名单校验（taskId 存在性、分类/优先级/时间格式、提醒 ≤ 截止、必须有实际变化）；任务快照上下文注入（`TaskSnapshotDto` 列表 JSON + 分类列表）；`UNKNOWN` 协议；确认前不写库 + 确认时 `getTask` 重读 + 仅覆盖 6 个可编辑字段；`isManaging`/`operation` 并发保护；复用 `message` + `consumeMessage()` 的 Snackbar
- 重要执行流程：输入指令 → `manage()`（`getAllTasksOnce()` → 过滤已完成 → 按 dueAt 升序（null 在后）取前 30 条 → `allCategories.first()` → `aiService.manageTasks`）→ `mapManageDtoToOperation` 校验 → `operation` 提案卡片（UPDATE 显示"原值 → 新值"、COMPLETE/DELETE 显示任务名）→ `confirmOperation()`（`getTask` 重读 → UPDATE 仅 copy 6 字段 / COMPLETE 走 `updateStatus(DONE)` / DELETE 走 `deleteTask`）→ `message` → Snackbar；UNKNOWN / 网络 / 校验错误 → `manageError` 错误卡片（重试 / 关闭）
- 测试结果：
  · 单元测试：`:app:testDebugUnitTest` 全部通过（`AiManageParserTest` 15 个用例覆盖第 4.6 节表格全部 15 行；`AiResponseParserTest`、`TimeUtilsTest` 等既有测试不受影响）
  · 构建：`./gradlew.bat :app:assembleDebug :app:testDebugUnitTest` BUILD SUCCESSFUL（仅 `AiAssistantScreen.kt` 既有 `TabRow` deprecation 提示）
  · 模拟器（Pixel_6）功能测试：由用户按提供步骤自行验证 UPDATE / COMPLETE / UNKNOWN 三个分支，全部通过；开发者已实测 DELETE 全流程（新建英文任务 `testalpha` → 管理 Tab 输入英文指令 → 加载态 → 删除确认卡片含红色"确认后任务将被删除，无法恢复" → 取消不删除、输入保留 → 再次执行并确认 → Snackbar"已删除任务「testalpha」"、输入清空 → 首页该任务消失）；三个 Tab 展示、占位提示、空输入禁用"执行"、底栏显示均正常
  · 说明：模拟器 ADB 不支持中文输入，端到端指令使用英文等义描述；中文指令的场景由纯函数单测与用户实机验证覆盖
- 已知问题：
  · 不支持批量操作、多轮追问、候选任务点选、操作撤销（本阶段明确范围）
  · 模型若返回快照外 taskId / 非法分类 / 非法优先级 / 非法时间，本地映射会拒绝并提示重试，不会写库
  · AI 可用性依赖网络与 `local.properties` 配置；离线时按 M6/M7 的统一错误映射提示
- Git Commit：feat(M10): let AI manage existing tasks with confirmation
- 下一阶段目标：全部计划功能完成（M0–M10 全流程收尾）
```

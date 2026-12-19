# M6 · AI 自然语言创建任务（ai-parsing）

> 前置里程碑：M5 ｜ 后续里程碑：M7 ｜ 文档状态：已验收
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 5.3、7 节

---

## 0. 一页速览

- **一句话目标**：用户输入一句自然语言（如"明天下午三点完成 Java 实验报告，优先级高，提前半小时提醒我"），调用大模型解析成任务草稿，展示可编辑的确认卡片，用户点"确认保存"后才写入数据库。
- **前置条件**：M5 已验收（提醒同步生效，AI 保存的任务会自动接入提醒）。
- **交付物**：Gradle 接入 OkHttp + kotlinx.serialization + BuildConfig 配置；`AiModels`/`AiService.parseTask`；`AiAssistantScreen`/`AiViewModel`；首页"AI 助手"入口与 `ai` 路由；`INTERNET` 权限。
- **不做什么**：不做 AI 任务规划（M7）；不做多轮对话、流式输出、设置页、自动创建/自动修改任务；不修改任何既有业务模块。

---

## ⚠ 开始前必须确认的事项（对应 development-plan.md Q5）

| 编号 | 问题 | 本文档默认方案 |
|---|---|---|
| Q5 | AI 服务商与配置方式？ | OpenAI 兼容 Chat Completions 接口；`local.properties` 配置 `AI_BASE_URL` / `AI_API_KEY` / `AI_MODEL` → 编译期写入 `BuildConfig`；未配置时页面给出明确提示，不影响手动功能 |

> 用户确认后再开始编码；若选择不同方案，先更新 `architecture.md` 5.3 与本文档。

---

## 1. 开发目标

### 1.1 要解决的问题

1. 需求要求"允许用户通过自然语言描述创建任务，AI 解析后展示给用户，用户确认后才保存" → 需要一个独立于手动编辑页的 AI 助手页与"解析 → 确认卡片 → 保存"流程。
2. 需求要求"日期和时间存在歧义时应提示用户确认" → AI 返回 `needsConfirmation` + `clarification`，UI 醒目提示，保存必须由用户点击。
3. 需求要求"AI 不可用时普通手动创建功能仍然正常" → 未配置、网络失败、返回格式错误都只影响 AI 页，并提供"手动创建任务"兜底入口。
4. 需要学习网络请求（OkHttp）、JSON 序列化（kotlinx.serialization）、密钥与配置隔离（`local.properties` → `BuildConfig`）、以及"AI 只生成草稿、不直接写库"的安全边界。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F6-1 | Gradle：serialization 插件、OkHttp、kotlinx-serialization-json、`buildConfig = true`、从 `local.properties` 读取三项 AI 配置生成 `BuildConfig` 字段 |
| F6-2 | `AndroidManifest.xml` 增加 `INTERNET` 权限 |
| F6-3 | `data/remote/AiModels.kt`：`ParsedTaskDraft`、`AiException` 及内部 DTO |
| F6-4 | `data/remote/AiService.kt`：`isConfigured()`、`parseTask(input, now)`；系统提示词；响应截取与解析；统一中文错误 |
| F6-5 | `ui/ai/AiViewModel.kt`：输入、加载、草稿、草稿字段编辑、放弃、确认保存、错误 |
| F6-6 | `ui/ai/AiAssistantScreen.kt`：输入区、加载态、错误卡片（含"手动创建任务"）、可编辑确认卡片（复用 `CategorySelector` / `PrioritySelector` / `DateTimeField`） |
| F6-7 | `ui/navigation/AppNavHost.kt` 新增 `ai` 路由；`ui/home/HomeScreen.kt` 增加 `onOpenAi` 参数与 TopAppBar"AI 助手"文字按钮 |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 修改 | `gradle/libs.versions.toml`、根 `build.gradle.kts`、`app/build.gradle.kts` |
| 修改（本地、不入库） | `local.properties`（追加 `AI_BASE_URL` / `AI_API_KEY` / `AI_MODEL`） |
| 修改 | `app/src/main/AndroidManifest.xml`（只加 `INTERNET`） |
| 新增 | `data/remote/AiModels.kt`、`data/remote/AiService.kt` |
| 新增 | `ui/ai/AiViewModel.kt`、`ui/ai/AiAssistantScreen.kt` |
| 修改 | `ui/navigation/AppNavHost.kt`（加 `Routes.AI` 与路由） |
| 修改 | `ui/home/HomeScreen.kt`（加 `onOpenAi` 参数与入口按钮；`HomeViewModel`、`TaskItem` 不改） |
| 可选新增 | `app/src/test/java/com/lyon/todo/data/remote/AiResponseParserTest.kt`（纯函数解析测试） |
| 只读 | `TodoApplication.kt`、`data/TaskRepository.kt`、`data/local/*`、`reminder/*`、`model/*`、`ui/editor/*`、`ui/detail/*`、`ui/components/*`、`util/TimeUtils.kt` |

### 1.4 本阶段不涉及

- 不修改 `TodoApplication`（`AiViewModel` 内部直接构造 `AiService()`；所有权表未授权 M6 修改 `TodoApplication`）。
- 不修改 `Task`、Repository、Room、提醒模块、编辑页、详情页、共享组件。
- 不做 `planTasks` 与规划 Tab（M7）；`AiAssistantScreen` 本阶段只有一个"创建任务"内容区，不搭空 Tab。
- 不做多轮对话、聊天记录持久化、流式输出、语音输入、模型/服务商选择设置页。
- 不做"AI 自动创建任务"或"AI 自动修改已有任务"（需求明确禁止）。
- 不引入 OkHttp 以外的网络库（不用 Retrofit、Ktor、Gson、Moshi）。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| OpenAI 兼容 Chat Completions 协议 | 一套协议兼容 DeepSeek/通义/OpenAI 等服务商 | `POST {baseUrl}/chat/completions`，`messages` + `model` + `temperature` |
| 系统提示词（system prompt） | 约束模型只输出 JSON 并注入"当前时间" | `buildParsePrompt(now)`，包含日期、星期、字段定义、歧义规则 |
| OkHttp 同步调用 + `Dispatchers.IO` | 网络请求不能在主线程 | `AiService` 内 `withContext(Dispatchers.IO)` + `execute()` |
| kotlinx.serialization | 编译期生成 JSON 编解码器，支持 `@Serializable` | 请求体、响应体、AI 输出 DTO 的序列化 |
| `Json { ignoreUnknownKeys = true }` | 模型可能多返回字段 | 提高解析容错 |
| 容错截取 `{...}` | 模型常把 JSON 包在 markdown 代码块或说明文字里 | 取第一个 `{` 到最后一个 `}` 再解析 |
| `local.properties` → `BuildConfig` | 密钥不提交到 Git，编译期注入 | `AI_BASE_URL` / `AI_API_KEY` / `AI_MODEL` |
| `Result<T>` + `AiException` | 把失败变成可展示的中文提示 | UI 不接触原始异常/堆栈 |
| 草稿模型 `ParsedTaskDraft` | AI 输出与 `Task` 解耦，可编辑、可放弃、不落库 | 确认卡片直接绑定草稿字段 |
| "人类确认"边界 | 需求：不允许 AI 未经确认直接创建任务 | 只有"确认保存"按钮调用 `repository.addTask` |
| 复用共享组件 | 确认卡片与编辑页表单一致，减少重复实现 | `CategorySelector` / `PrioritySelector` / `DateTimeField` |
| 降级与兜底 | AI 不可用时基础功能不受影响 | 未配置提示 + 错误卡片 + "手动创建任务"入口 |

---

## 3. 前置契约（M1–M5 产出，不得破坏）

- `Task` 字段与默认值、`TaskRepository` 公开 API（含 `addTask`、`allCategories`、`addCustomCategory`、提醒同步）不变。
- `TodoApplication.taskRepository` 属性名不变；`TaskRepository` 构造签名不变。
- 共享组件签名不变（只调用，不修改）。
- 路由 `home` / `editor?taskId={taskId}` / `detail/{taskId}` 名称与参数不变；`HomeScreen` 已有参数 `onAddTask`、`onTaskClick`、`modifier`、`viewModel` 不变（只在 `onTaskClick` 之后追加 `onOpenAi`）。
- 文案规范：界面文案直接写在 Compose 中；图标只用 `Icons.AutoMirrored.Filled.ArrowBack` 等已有图标，不引入 `material-icons-extended`。
- 时间格式：AI 返回的时间字符串固定为 ISO 本地时间 `yyyy-MM-dd'T'HH:mm`（architecture.md 4.2）。

---

## 4. 本阶段产出契约（M7 依赖，冻结）

### 4.1 Gradle 配置

`gradle/libs.versions.toml` 追加：
```toml
[versions]
okhttp = "4.12.0"
kotlinxSerializationJson = "1.8.1"

[libraries]
okhttp = { group = "com.squareup.okhttp3", name = "okhttp", version.ref = "okhttp" }
kotlinx-serialization-json = { group = "org.jetbrains.kotlinx", name = "kotlinx-serialization-json", version.ref = "kotlinxSerializationJson" }

[plugins]
kotlin-serialization = { id = "org.jetbrains.kotlin.plugin.serialization", version.ref = "kotlin" }
```
- 根 `build.gradle.kts`：`alias(libs.plugins.kotlin.serialization) apply false`。
- `app/build.gradle.kts`：应用 `alias(libs.plugins.kotlin.serialization)`；依赖 `implementation(libs.okhttp)`、`implementation(libs.kotlinx.serialization.json)`；`buildFeatures { buildConfig = true }`；读取 `local.properties` 并写入：
  ```kotlin
  buildConfigField("String", "AI_BASE_URL", "\"${escape(aiBaseUrl)}\"")
  buildConfigField("String", "AI_API_KEY", "\"${escape(aiApiKey)}\"")
  buildConfigField("String", "AI_MODEL", "\"${escape(aiModel)}\"")
  ```
  缺失的键按空字符串处理（不报错，由 `isConfigured()` 兜底）；值需转义 `\` 与 `"`。
- `local.properties`（已在 `.gitignore`，追加，不入库）：
  ```properties
  AI_BASE_URL=https://api.deepseek.com/v1
  AI_API_KEY=sk-xxxxxxxx
  AI_MODEL=deepseek-chat
  ```
  `AI_BASE_URL` 需包含版本路径（如 `/v1`），代码只追加 `/chat/completions`。

### 4.2 `data/remote/AiModels.kt`

```kotlin
package com.lyon.todo.data.remote

/** AI 解析出的任务草稿：可编辑、可放弃，不落库 */
data class ParsedTaskDraft(
    val title: String,
    val description: String = "",
    val category: String = Category.DEFAULT,
    val priority: Priority = Priority.MEDIUM,
    val dueAt: LocalDateTime? = null,
    val remindAt: LocalDateTime? = null,
    val needsConfirmation: Boolean = false,
    val clarification: String = ""
)

class AiException(message: String) : Exception(message)

// 内部 DTO（internal，M7 复用）
@Serializable internal data class ChatMessage(val role: String, val content: String)
@Serializable internal data class ChatRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double = 0.2
)
@Serializable internal data class ChatResponse(val choices: List<ChatChoice> = emptyList())
@Serializable internal data class ChatChoice(val message: ChatMessage? = null)
@Serializable internal data class ParsedTaskDto(
    val title: String? = null,
    val description: String? = null,
    val category: String? = null,
    val priority: String? = null,
    val dueAt: String? = null,
    val remindAt: String? = null,
    val needsConfirmation: Boolean = false,
    val clarification: String? = null
)
```

### 4.3 `data/remote/AiService.kt`

```kotlin
class AiService(
    private val baseUrl: String = BuildConfig.AI_BASE_URL,
    private val apiKey: String = BuildConfig.AI_API_KEY,
    private val model: String = BuildConfig.AI_MODEL,
    private val client: OkHttpClient = defaultClient()
) {
    fun isConfigured(): Boolean =
        baseUrl.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    suspend fun parseTask(input: String, now: LocalDateTime = LocalDateTime.now()): Result<ParsedTaskDraft>
    // M7 在此追加 suspend fun planTasks(...)

    companion object {
        fun defaultClient(): OkHttpClient   // connect 15s / read 60s / write 15s / call 60s
    }
}
```
**请求**：
- URL：`baseUrl.trimEnd('/') + "/chat/completions"`；Header `Authorization: Bearer $apiKey`；Body `application/json`。
- `messages = [system: 解析提示词(now), user: input]`，`temperature = 0.2`。
- 解析提示词要点（中文）：
  - 说明当前时间 `now.format("yyyy-MM-dd HH:mm")` 与星期（用于解析"明天/周五/下周三"等相对时间）。
  - 只输出一个 JSON 对象，不要输出其他文字或代码块。
  - 字段：`title`（简洁任务标题，不含时间/优先级描述）、`description`、`category`（`["学习","工作","生活","其他"]` 中选一）、`priority`（`"HIGH"|"MEDIUM"|"LOW"`，未提及为 `"MEDIUM"`）、`dueAt`（`yyyy-MM-dd'T'HH:mm` 或 `null`）、`remindAt`（`yyyy-MM-dd'T'HH:mm` 或 `null`，"提前 N 分钟提醒"按 `dueAt` 推算）、`needsConfirmation`（布尔）、`clarification`（中文说明，无则为 `""`）。
  - 规则：不要编造用户未提及的截止时间；只提到日期没有具体时间、时间表述模糊、提醒时间无法确定时，`needsConfirmation` 必须为 `true` 并在 `clarification` 说明需要确认什么；`remindAt` 不得晚于 `dueAt`（若两者都有）。

**响应解析（纯函数，可单测）**：
- `extractJsonObject(content: String): String?`：取第一个 `{` 到最后一个 `}`；找不到返回 null。
- `mapDtoToDraft(dto: ParsedTaskDto): ParsedTaskDraft`：
  - `title = dto.title?.trim().orEmpty()`；为空 → 抛 `AiException("AI 未能识别任务标题，请换个说法或手动创建")`。
  - `category`：在 `Category.PRESETS` 中则采用，否则 `Category.DEFAULT`。
  - `priority`：`Priority.entries.find { it.name == raw.trim().uppercase() } ?: Priority.MEDIUM`。
  - `dueAt` / `remindAt`：`null` 或空白 → `null`；否则 `LocalDateTime.parse(raw.trim().replace(' ', 'T'))`，失败 → 抛 `AiException("AI 返回的时间格式无法识别，请重试或手动创建")`。
  - `needsConfirmation = dto.needsConfirmation`；`clarification = dto.clarification?.trim().orEmpty()`，当 `needsConfirmation` 为 true 且 `clarification` 为空时填 `"AI 对部分时间信息不确定，请确认后保存"`。

**失败提示（一律 `Result.failure(AiException(中文提示))`）**：

| 场景 | 提示 |
|---|---|
| 未配置 | `AI 服务未配置，请在 local.properties 中填写 AI_BASE_URL、AI_API_KEY、AI_MODEL 并重新构建` |
| 输入为空/空白 | `请先输入任务描述` |
| HTTP 401 / 403 | `AI 服务鉴权失败，请检查 AI_API_KEY` |
| HTTP 429 | `AI 服务请求过于频繁，请稍后再试` |
| 其他非 2xx | `AI 服务请求失败（HTTP 状态码）` |
| `SocketTimeoutException` | `AI 服务响应超时，请稍后重试` |
| 其他 `IOException` | `网络连接失败，请检查网络后重试` |
| 响应为空 / 无 JSON / 反序列化失败 / 字段非法 | 见上（`AI 返回内容为空…` / `AI 返回内容无法解析，请重试或手动创建` / 字段级提示） |
| 其他异常 | `AI 调用失败，请稍后重试` |

> 捕获异常时 `CancellationException` 必须重新抛出，不得吞掉。

### 4.4 `ui/ai/AiViewModel.kt`

```kotlin
data class AiUiState(
    val input: String = "",
    val isLoading: Boolean = false,
    val draft: ParsedTaskDraft? = null,
    val error: String? = null,
    val saved: Boolean = false,
    val isConfigured: Boolean = true
)

class AiViewModel(application: Application) : AndroidViewModel(application) {
    val uiState: StateFlow<AiUiState>
    val categories: StateFlow<List<String>>           // repository.allCategories

    fun onInputChange(value: String)
    fun parse()                                        // 调用 aiService.parseTask(input)
    fun dismissError()
    fun onDraftTitleChange(value: String)
    fun onDraftDescriptionChange(value: String)
    fun onDraftCategoryChange(category: String)
    fun onDraftPriorityChange(priority: Priority)
    fun onDraftDueAtChange(value: LocalDateTime?)
    fun onDraftRemindAtChange(value: LocalDateTime?)
    fun onCreateDraftCategory(name: String)            // repository.addCustomCategory(name) 后把草稿分类设为 trim 后的 name
    fun dismissDraft()                                 // draft = null
    fun saveDraft()                                    // 校验并 repository.addTask；成功置 draft = null、saved = true
}
```
- 构造内：`repository = (application as TodoApplication).taskRepository`，`aiService = AiService()`；`init` 中设置 `isConfigured = aiService.isConfigured()`。
- `parse()`：输入空白 → `error = "请先输入任务描述"`；否则 `isLoading = true, error = null, draft = null`，协程内调用 `parseTask`，成功写 `draft`，失败写 `error`（取 `AiException.message`，否则兜底文案），结束 `isLoading = false`。
- `saveDraft()`：`draft` 为 null 直接返回；`title.trim()` 为空 → `error = "任务标题不能为空"`；否则构造 `Task(title = title.trim(), description = description.trim(), category = category, priority = priority, dueAt = dueAt, remindAt = remindAt)`（其余字段用默认值，`status = TODO`，`createdAt` 默认当前时间）→ `repository.addTask(task)` → `draft = null, saved = true, error = null`。提醒由 Repository 自动同步（M5），ViewModel 不直接调调度器。
- `saved` 置 true 后由页面触发返回，不提供重置（页面即将销毁）。

### 4.5 `ui/ai/AiAssistantScreen.kt`

```kotlin
@Composable
fun AiAssistantScreen(
    onBack: () -> Unit,
    onManualCreate: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AiViewModel = viewModel()
)
```
布局（`Scaffold` + TopAppBar 标题"AI 助手" + 返回图标；内容 `Column` 可 `verticalScroll`）：
1. **未配置卡片**（`!isConfigured`）：说明"AI 服务未配置：请在 local.properties 中填写 AI_BASE_URL、AI_API_KEY、AI_MODEL 后重新构建。你仍然可以手动创建任务。" + `Button("手动创建任务")`（`onManualCreate`）。
2. **输入卡片**：`OutlinedTextField`（多行，label "用自然语言描述任务"，placeholder 使用需求示例"明天下午三点完成 Java 实验报告，优先级高，提前半小时提醒我。"）+ `Button("解析")`（`enabled = input.isNotBlank() && !isLoading`）；`isLoading` 时按钮区域显示 `CircularProgressIndicator` + "AI 正在解析…"。
3. **错误卡片**（`error != null`）：错误文字（`colorScheme.error`）+ `TextButton("手动创建任务")` + `TextButton("重试")`（调用 `parse()`）。
4. **确认卡片**（`draft != null`）：
   - 标题"解析结果（请确认后保存）"。
   - `draft.needsConfirmation` 为 true 时，显示醒目提示块（`errorContainer`/`tertiaryContainer` 背景）："需要确认：{clarification}"。
   - 可编辑字段（自上而下）：任务标题 `OutlinedTextField`、描述 `OutlinedTextField`、分类 `CategorySelector(categories, draft.category, onSelect = onDraftCategoryChange, onCreateCategory = onCreateDraftCategory)`、优先级 `PrioritySelector(draft.priority, onDraftPriorityChange)`、截止时间 `DateTimeField("截止时间", draft.dueAt, onDraftDueAtChange)`、提醒时间 `DateTimeField("提醒时间", draft.remindAt, onDraftRemindAtChange)`。
   - 按钮行：`TextButton("放弃")` → `dismissDraft()`；`Button("确认保存")` → `saveDraft()`。**这是唯一写入数据库的入口。**
5. `LaunchedEffect(uiState.saved) { if (uiState.saved) onBack() }`。
- 页面只渲染 `uiState` 并转发事件；不直接调用 `AiService` 或 Repository。

### 4.6 导航与首页入口

```kotlin
// AppNavHost.kt
object Routes {
    // ...M2 已有路由不变
    const val AI = "ai"
}
// composable(Routes.AI) {
//     AiAssistantScreen(
//         onBack = { navController.popBackStack() },
//         onManualCreate = { navController.navigate(Routes.editor()) }
//     )
// }
// HomeScreen(..., onOpenAi = { navController.navigate(Routes.AI) })

// HomeScreen.kt（最终签名）
@Composable
fun HomeScreen(
    onAddTask: () -> Unit,
    onTaskClick: (Long) -> Unit,
    onOpenAi: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel()
)
```
- 首页 TopAppBar `actions` 增加 `TextButton(onClick = onOpenAi) { Text("AI 助手") }`（文字按钮，不引入扩展图标库）。
- AI 页保存成功或按返回 → `popBackStack()` 回到首页；首页通过 Flow 自动刷新出新任务。

---

## 5. 详细任务分解

### 5.1 Gradle 与配置（F6-1 / F6-2）
- 修改 `libs.versions.toml`、根 `build.gradle.kts`、`app/build.gradle.kts`；在 `local.properties` 填入真实配置；Manifest 加 `INTERNET`。
- **讲解要点**：`local.properties` 为什么不入库；`buildConfigField` 生成的 `BuildConfig` 字段何时确定（配置阶段，改值需 Sync/重新构建）；`buildConfig = true` 为什么必须显式打开；字符串值为什么要加外层引号并转义。
- **验收**：Sync 成功；`BuildConfig.AI_BASE_URL` 等可在代码中引用；未填配置时也能编译通过。

### 5.2 模型与解析纯函数（F6-3）
- 写 `AiModels.kt`（草稿、异常、DTO）。
- **讲解要点**：为什么草稿和 `Task` 分开（未确认前不产生真实任务；可编辑）；DTO 字段全部可空 + 默认值的原因（模型输出不可信）。
- **验收**：能说明每个字段的来源与默认值。

### 5.3 AiService 请求与解析（F6-4）
- 写 `buildParsePrompt(now)`、`extractJsonObject`、`mapDtoToDraft`、`parseTask` 及错误映射。
- **讲解要点**：OkHttp 请求构建与 `execute().use`；`withContext(Dispatchers.IO)`；`Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }`；为什么取第一个 `{` 到最后一个 `}`；为什么系统提示词必须带"当前时间 + 星期"；`Result.failure` 统一出口；`CancellationException` 不吞。
- **验收**：可先在 ViewModel 之前用单元测试验证 `extractJsonObject` / `mapDtoToDraft`（可选 `AiResponseParserTest`）。

### 5.4 AiViewModel（F6-5）
- 写状态、输入/解析/草稿编辑/新建分类/放弃/保存。
- **讲解要点**：一次性 `saved` 事件驱动返回；草稿编辑全部 `draft = draft?.copy(...)`；保存走 `repository.addTask` 自动获得提醒同步（M5 价值体现）；错误与草稿并存的处理（解析失败清空旧草稿）。
- **验收**：不点"确认保存"时数据库无新任务。

### 5.5 AI 助手页（F6-6）
- 写 `AiAssistantScreen`：四种卡片状态 + 复用共享组件 + 返回处理。
- **讲解要点**：确认卡片为什么直接复用编辑页组件（行为一致、少写代码）；`needsConfirmation` 提示的视觉层级；`verticalScroll` 与键盘遮挡；不用 `remember` 保存表单状态。
- **验收**：见第 6 节。

### 5.6 导航与首页入口（F6-7）
- 修改 `AppNavHost`（`Routes.AI`、composable、Home 的 `onOpenAi`）；修改 `HomeScreen` 参数与 TopAppBar 按钮。
- **验收**：首页 → AI 助手 → 返回；AI 助手 → 手动创建 → 编辑页 → 返回 AI 助手 → 返回首页。

---

## 6. 测试与验收清单

> 测试前确认：设备联网；`local.properties` 已填有效配置并完成 Sync/构建。若使用模拟器，先用浏览器或 curl 验证服务可达。

### 6.1 正常情况
- [x] 首页 TopAppBar 出现"AI 助手"，点击进入 AI 助手页；返回键/TopAppBar 返回图标回到首页
- [x] 输入需求示例"明天下午三点完成 Java 实验报告，优先级高，提前半小时提醒我。"→ 点"解析" → 加载态出现 → 显示确认卡片：标题"完成 Java 实验报告"、优先级"高"、截止时间=明天 15:00、提醒时间=明天 14:30、分类合理（学习/工作）
- [x] 确认卡片显示期间，首页/数据库中没有新任务（未点确认前不落库）
- [x] 点"确认保存" → 自动返回首页 → 新任务出现（分组正确、状态"待开始"、优先级/分类/时间正确）
- [x] 该任务带未来提醒时间 → 提醒已调度（`dumpsys alarm` 可见 `RTC_WAKEUP origWhen=2026-12-20 14:30:00 ... com.lyon.todo/.reminder.ReminderReceiver`；到点弹通知的完整链路由 M5 已验收机制保证）
- [x] 重启应用后 AI 创建的任务仍在
- [x] 在确认卡片中修改标题/描述/优先级/截止时间/提醒时间/分类后再保存 → 以修改后的值为准
- [x] 在确认卡片中通过 `CategorySelector` 新建自定义分类 → 分类保存成功并立即选中
- [x] 点"放弃" → 卡片消失，无新任务
- [x] 解析成功后再次修改输入再点"解析" → 旧草稿清除，显示新结果
- [x] 输入"今天下午三点开会，提前十分钟提醒" → 截止今天 15:00、提醒今天 14:50

### 6.2 异常情况
- [x] 输入为空/全空格："解析"按钮禁用（或点击提示"请先输入任务描述"），不发请求
- [x] 飞行模式/断网 → 提示"网络连接失败，请检查网络后重试"，错误卡片有"重试"与"手动创建任务"；点"手动创建任务"进入编辑页，可正常创建
- [x] 错误的 `AI_API_KEY`（临时改 local.properties 重新构建）→ 提示"AI 服务鉴权失败，请检查 AI_API_KEY"
- [x] 错误的 `AI_MODEL` 或 `AI_BASE_URL` → 提示"AI 服务请求失败（HTTP 4xx）"或网络错误，不崩溃
- [x] 三项配置留空重新构建 → AI 页显示"AI 服务未配置…"卡片 + "手动创建任务"按钮；首页手动增删改查完全正常
- [x] 服务端返回非 JSON 内容（如把 `AI_BASE_URL` 指向任意返回 HTML 的地址）→ 提示"AI 返回内容无法解析，请重试或手动创建"，不崩溃
- [x] 请求过程中按返回退出 AI 页 → 不崩溃、无泄漏（协程随 ViewModel 取消；`CancellationException` 不被当成错误提示）
- [x] 解析失败后点"重试" → 重新请求

### 6.3 边界情况
- [x] 歧义输入："明天要交报告"（无具体时间）→ `needsConfirmation = true`，卡片顶部显示"需要确认：…"；不点保存不会创建任务；用户补充/修改时间后点"确认保存"生效
- [x] 模糊时间："下午开会" / "下周找个时间复习" → 显示需要确认提示
- [x] 无时间输入："买牛奶" → 截止/提醒为空，分类"其他"或合理分类，优先级"中"；可保存
- [x] 提醒时间晚于截止时间的描述（如"三点截止，四点提醒"）→ AI 应提示确认或调整；保存前用户可在卡片中修正
- [x] AI 输出带 markdown 代码块（```json ... ```）或前后有说明文字 → 仍能截取解析
- [x] AI 输出多余字段 → `ignoreUnknownKeys` 忽略，不崩溃
- [x] AI 输出未知分类（如"运动"）→ 回退为"其他"
- [x] 输入很长的一段话（几百字）→ 正常解析或给出错误提示，不崩溃
- [x] 旋转屏幕：输入内容、加载状态、草稿保留（状态在 ViewModel）
- [x] 连续快速点击"解析" → 按钮在加载中禁用，不会发出并发请求

### 6.4 验收标准（全部勾选才算 M6 完成）
- [x] F6-1 ~ F6-7 全部完成
- [x] Q5 已与用户确认且实现一致
- [x] `AiService.parseTask` 签名与 4.3 节一致；`ParsedTaskDraft` 字段与 4.2 节一致；`AiException` 定义一致
- [x] 未点"确认保存"时绝不写库；AI 模块未配置/不可用时基础功能完全正常
- [x] `TodoApplication`、Repository、Room、提醒模块、编辑页、详情页、共享组件未被修改
- [x] `HomeScreen` 最终签名与 4.6 节一致；路由名 `ai` 正确
- [x] 未引入 OkHttp、kotlinx-serialization-json 之外的依赖；未引入 `material-icons-extended`
- [x] `AI_API_KEY` 未写入任何提交文件、日志或错误提示
- [x] `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 通过

### 6.5 回归检查
- [x] M5：手动创建带提醒任务、完成/删除取消提醒、重启后提醒恢复仍正常
- [x] M4：分组、筛选、自定义分类、三状态切换正常
- [x] M3：重启后数据完整；覆盖安装数据保留
- [x] M2：手动新建/编辑/删除/详情正常
- [x] M1：`TimeUtilsTest` 通过

---

## 7. 易错点与常见问题

1. **忘记 `buildFeatures { buildConfig = true }`**：AGP 8+ 默认不生成 `BuildConfig`，编译报 `Unresolved reference: BuildConfig`。
2. **`buildConfigField` 值没加引号或没转义**：生成非法 Java 代码导致编译失败；值里的 `"`、`\` 必须转义，缺失键用空字符串。
3. **`AI_BASE_URL` 漏了 `/v1` 或末尾多斜杠**：404；代码统一 `trimEnd('/') + "/chat/completions"`，文档要求配置值包含版本路径。
4. **在主线程执行网络请求**：`NetworkOnMainThreadException`；`execute()` 必须在 `withContext(Dispatchers.IO)` 内。
5. **用 `runCatching` 把 `CancellationException` 也吞了**：页面退出时显示"调用失败"；捕获后先 `if (e is CancellationException) throw e`。
6. **直接 `LocalDateTime.parse` 模型返回的带空格时间**：如 `2026-12-20 15:00` 会抛异常；先 `replace(' ', 'T')`，并捕获异常转成中文提示。
7. **模型输出被 markdown 代码块包裹**：直接 `decodeFromString` 失败；必须截取第一个 `{` 到最后一个 `}`。
8. **DTO 字段设为非空**：模型漏字段即整体解析失败；全部可空 + 默认值 + 映射时兜底。
9. **提示词里没给当前时间和星期**："明天""下周三"无法正确解析或解析成错误日期；`now` 必须来自 `parseTask(input, now)` 参数。
10. **解析成功就直接 `addTask`**：违反"未经确认不得创建"的需求；只有"确认保存"按钮能写库。
11. **忽略 `needsConfirmation`**：歧义时间被悄悄保存；UI 必须显示醒目提示块。
12. **在确认卡片里忘记处理新建分类**：`CategorySelector` 的 `onCreateCategory` 只调 `addCustomCategory` 而不更新草稿分类，用户以为已选中；`onCreateDraftCategory` 要同时更新 `draft.category`。
13. **`saved` 后页面不返回**：忘记 `LaunchedEffect(uiState.saved)`；或返回后再次重组重复触发（`popBackStack` 幂等无碍）。
14. **把 API Key 打印到日志/错误提示/提交到 Git**：`local.properties` 必须保持被忽略；错误提示只写"鉴权失败"，不回显 key。
15. **`HomeScreen` 参数顺序插错位置**：`onOpenAi` 必须追加在 `onTaskClick` 之后、`modifier` 之前，并同步修改 `AppNavHost` 调用处。
16. **超时太短**：大模型首 token 可能 10 秒以上；读超时 60 秒、连接 15 秒。
17. **忘记 `INTERNET` 权限**：所有请求抛 `SecurityException`/`IOException` 被包装成网络错误，排查半天；Manifest 先加。
18. **`AiViewModel` 在 `init` 之外读取 `isConfigured` 造成首帧闪烁**：默认值应直接用 `aiService.isConfigured()` 初始化。

---

## 8. 本阶段禁止事项

- 不允许 AI 未经用户点击"确认保存"直接创建任务；不允许 AI 修改/删除已有任务。
- 不实现 `planTasks`、规划 Tab、多轮对话、流式输出、聊天历史、语音输入、设置页。
- 不修改 `TodoApplication`、`TaskRepository`、`Task`、Room、`reminder/*`、`ui/editor/*`、`ui/detail/*`、`ui/components/*`、`HomeViewModel`、`TaskItem`。
- 不引入 OkHttp、kotlinx-serialization-json 之外的依赖；不引入 `material-icons-extended`。
- 不把 `AI_API_KEY` 写入代码、日志、错误提示或任何会被提交的文件。
- 不修改既有路由名与参数；不删除/重命名 `HomeScreen` 已有参数。
- 不做本地规则解析替代 AI（需求要求调用大模型 API）。

---

## 9. 学习检查问题

1. `local.properties` → `BuildConfig` 的配置链路是怎样的？为什么密钥不能直接写在 Kotlin 代码里？改配置后为什么必须重新构建？
2. `buildConfigField` 的值为什么要手动转义和加引号？
3. 为什么网络请求要放在 `Dispatchers.IO`？`execute()` 是同步还是异步？
4. AI 的回复为什么不能直接 `decodeFromString`？"截取第一个 `{` 到最后一个 `}`"解决什么问题，又有什么局限？
5. 系统提示词里为什么要注入当前时间和星期？如果不注入，"明天下午三点"会被解析成什么？
6. `ParsedTaskDraft` 与 `Task` 为什么要分开？如果解析完直接构造 `Task` 并保存，会违反哪条需求？
7. `needsConfirmation` 与 `clarification` 如何配合实现"歧义时提示用户确认"？UI 上如何保证用户确实看到了？
8. 为什么 `AiViewModel` 保存时只调 `repository.addTask` 就够了？M5 的哪条设计在这里发挥了作用？
9. 为什么捕获异常时要特别处理 `CancellationException`？
10. AI 服务不可用时，应用哪些功能仍然可用？页面如何把用户引导回手动流程？

---

## 10. 阶段总结与存档（完成时填写）

```
### M6 阶段总结（2026-12-20 验收）
- 完成的功能：F6-1 ~ F6-7 全部完成
  1. F6-1 Gradle：serialization 插件、OkHttp 4.12.0、kotlinx-serialization-json 1.8.1、buildConfig = true、从 local.properties 读取 AI_BASE_URL / AI_API_KEY / AI_MODEL 生成 BuildConfig 字段
  2. F6-2 Manifest 增加 INTERNET 权限（仅此一项）
  3. F6-3 data/remote/AiModels.kt：ParsedTaskDraft、AiException、ChatMessage/ChatRequest/ChatResponse/ChatChoice/ParsedTaskDto
  4. F6-4 data/remote/AiService.kt：isConfigured()、parseTask(input, now)、buildParsePrompt、extractJsonObject、mapDtoToDraft、统一中文错误
  5. F6-5 ui/ai/AiViewModel.kt：输入/解析/加载/草稿编辑/新建分类/放弃/确认保存/错误
  6. F6-6 ui/ai/AiAssistantScreen.kt：未配置卡片、输入卡片、错误卡片（重试 + 手动创建任务）、可编辑确认卡片（复用 CategorySelector / PrioritySelector / DateTimeField）
  7. F6-7 AppNavHost 增加 ai 路由；HomeScreen 增加 onOpenAi 与 TopAppBar "AI 助手"入口
- 新增文件：data/remote/AiModels.kt、data/remote/AiService.kt、ui/ai/AiViewModel.kt、ui/ai/AiAssistantScreen.kt、test/.../data/remote/AiResponseParserTest.kt
- 修改文件：gradle/libs.versions.toml、根 build.gradle.kts、app/build.gradle.kts、app/src/main/AndroidManifest.xml、ui/navigation/AppNavHost.kt、ui/home/HomeScreen.kt（local.properties 本地修改不入库）
- 核心技术知识：
  · OpenAI 兼容 Chat Completions（POST /chat/completions、Bearer 鉴权、messages + model + temperature）
  · OkHttp 同步请求 + withContext(Dispatchers.IO)（connect 15s / read 60s / write 15s / call 60s）
  · kotlinx.serialization（@Serializable DTO、ignoreUnknownKeys / isLenient / coerceInputValues / encodeDefaults）
  · local.properties → BuildConfig 的编译期配置注入与转义
  · 系统提示词注入当前时间 + 中文星期；"严格 JSON 输出接口"人设避免模型以工程助手身份拒答生活类文本
  · 容错解析：截取第一个 { 到最后一个 }、DTO 全可空、未知分类/优先级回退
  · Result<T> + AiException 统一中文错误；CancellationException 必须重抛
  · 人类确认边界：草稿 ParsedTaskDraft 与 Task 分离，只有"确认保存"调用 repository.addTask
- 重要执行流程：AiAssistantScreen 输入 → AiViewModel.parse() → AiService.parseTask → OkHttp POST /chat/completions → 截取 JSON → mapDtoToDraft → ParsedTaskDraft → 确认卡片（可编辑）→ saveDraft() → TaskRepository.addTask → Room 落库 + M5 提醒同步 → 首页 Flow 刷新
- 测试结果：
  · 单元测试：AiResponseParserTest 14 个（JSON 截取、DTO 映射、时间解析、未知分类/优先级回退、空标题、序列化、提示词时间注入）+ TimeUtilsTest 9 个 + ExampleUnitTest 1 个，共 24 个全部通过
  · `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` BUILD SUCCESSFUL
  · 模拟器（Android 14）功能测试：正常流程（解析示例 → 确认卡片字段正确 → 保存 → 首页出现任务，学习/高/明天 15:00/提醒 14:30）；未确认前数据库无新任务；确认保存后才落库；草稿编辑（标题/描述/分类/优先级/时间）与自定义分类；放弃不落库；重复解析清空旧草稿；歧义输入（"明天要交报告"、"下午开会"、"下周找个时间复习"、"提醒时间晚于截止"）均显示 needsConfirmation；无时间输入（"买牛奶"）可正常保存；长文本、旋转屏幕、快速连点均正常；异常流程（空输入、飞行模式、错误 API Key/Model/BaseURL、非 JSON 响应、空配置、请求中返回）全部给出预期中文提示且不崩溃；回归 M1~M5 通过（提醒同步：完成/恢复任务时闹钟正确取消/重排，dumpsys alarm 可见 8 个 ReminderReceiver 闹钟）
  · 说明：模拟器 adb input 不支持中文，界面端到端用英文等价输入验证；需求中的中文示例通过直接 API 调用与单测覆盖（返回字段与预期一致）
- 已知问题与限制：
  · 单轮解析，不支持多轮对话/流式输出（M6 范围外）
  · 密钥经 BuildConfig 写入 APK，可被反编译提取，仅适合个人项目；生产环境应改用服务端代理
  · 所配置的 deepseek-v4.1-flash-1017 模型有较强"工程师助手"人设，已通过"严格 JSON 输出接口"系统提示词缓解；仍可能出现少量非 JSON 响应，由 UNPARSEABLE 错误提示兜底
  · AI 解析结果依赖模型能力，时间表达歧义时依赖 needsConfirmation 兜底，不保证 100% 准确
- Git Commit：feat(M6): add AI natural language task parsing with confirmation（待用户确认后提交）
- 下一阶段目标：M7 AI 任务规划与项目整合（AiService.planTasks、规划 Tab、全量回归、发布构建、README 定稿、打标签）
```

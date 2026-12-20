# M7 · AI 任务规划与项目整合（ai-planning）

> 前置里程碑：M6 ｜ 后续里程碑：无（收尾阶段） ｜ 文档状态：未开始
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 5.3、7 节；最终验收：`docs/development-plan.md` 第 10 节

---

## 0. 一页速览

- **一句话目标**：用户描述手头要做的事（如"我今天有英语作业、Java 实验和编译原理复习，帮我安排一下时间"），AI 生成带时间段的安排建议；用户"采纳"（确认后为每条建议新建任务）或"忽略"；随后完成全项目回归、发布构建检查与文档定稿。
- **前置条件**：M6 已验收（`AiService` 请求基础设施与 AI 助手页可用）。
- **交付物**：`AiService.planTasks` 与规划模型；AI 页两个 Tab（创建任务 / 任务规划）；采纳确认弹窗与批量新建；全量回归；`assembleRelease` 通过；`README.md` 与进度表定稿；`v1.0` 标签。
- **不做什么**：不做多轮规划对话、拖拽调整、自动修改已有任务、日历视图、复杂 Agent/自动调度；不改动任何非 AI 模块的功能。

---

## ⚠ 开始前必须确认的事项（对应 development-plan.md Q6）

| 编号 | 问题 | 本文档默认方案 |
|---|---|---|
| Q6 | "采纳"AI 规划的具体含义？ | 弹出确认后，为每条规划建议**新建一个任务**：`dueAt` = 建议的结束时间，`remindAt` = 建议的开始时间，`category` = `Category.DEFAULT`（"其他"），`priority` = `Priority.MEDIUM`，`description` = 建议理由（`reason`）；**不修改、不删除任何已有任务** |

> 用户确认后再开始编码；若选择不同方案，先更新 `architecture.md` 5.3 与本文档。

---

## 1. 开发目标

### 1.1 要解决的问题

1. 需求要求"用户向 AI 提出任务安排需求，AI 生成简单、合理的时间安排建议，用户可选择采纳或忽略" → 在已有 AI 页上扩展第二个能力，复用 M6 的 `AiService` 请求与解析设施。
2. 需求明确"不需要实现复杂的自主 Agent、多轮任务调度系统和自动修改用户任务的能力" → 采纳只做"确认后批量新建任务"，并且必须先经过确认弹窗。
3. 采纳新建的任务要通过 M5 的提醒同步自动生效（`remindAt` = 开始时间），通过 M4 的首页分组自动展示 → 这是对前面所有阶段契约的整合检验。
4. 项目收尾：全量回归、发布构建检查、文档与进度表定稿、打标签。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F7-1 | `AiModels.kt` 追加 `PlanItem`、`PlanSuggestion`、`PlanItemDto`、`PlanDto` |
| F7-2 | `AiService.planTasks(input, now)`：规划提示词、解析映射 `mapPlanDtoToSuggestion`、错误映射复用 M6 规则 |
| F7-3 | `AiViewModel` 追加：`AiTab` 枚举与当前 Tab、规划输入/加载/建议/错误、`plan()`、`adoptSuggestion()`、`ignoreSuggestion()`、`message` + `consumeMessage()` |
| F7-4 | `AiAssistantScreen`：`TabRow`（创建任务 / 任务规划）；规划 Tab 输入卡片、加载态、错误卡片、建议卡片（时间段、理由、备注）、采纳确认 `AlertDialog`、`SnackbarHost` 展示 `message` |
| F7-5 | 全量回归测试（对照 `development-plan.md` 第 10 节与 `需求文档.md`） |
| F7-6 | 发布构建检查：`./gradlew :app:assembleRelease`、`testDebugUnitTest` 通过；检查无临时/调试代码与密钥泄漏 |
| F7-7 | 文档定稿：`README.md` 最终版；`development-plan.md` 进度表与变更记录；`architecture.md` 第 10 节实际版本回填；各阶段文档第 10 节补全 |
| F7-8 | 经用户确认后提交最终 Commit，并打标签 `v1.0`（如各阶段已打 `m0`~`m7` 标签则一并检查） |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 修改 | `data/remote/AiModels.kt`（只追加规划相关模型与 DTO） |
| 修改 | `data/remote/AiService.kt`（只追加 `planTasks` 及私有/内部辅助函数；不改 `parseTask` 行为与签名） |
| 修改 | `ui/ai/AiViewModel.kt`（追加 Tab 与规划状态/函数；不改 M6 已有字段与函数语义） |
| 修改 | `ui/ai/AiAssistantScreen.kt`（加 Tab 与规划内容；创建任务 Tab 行为不变；函数签名不变） |
| 修改 | `README.md`、`docs/development-plan.md`、`docs/architecture.md`（第 10 节）、各阶段文档第 10 节 |
| 只读 | 除上述外的全部代码与 Gradle/Manifest 文件（本阶段**不新增依赖、不改 Manifest、不改路由、不改 Repository/Model/Room/reminder/其他 UI**） |

### 1.4 本阶段不涉及

- 不修改 `Task`、`TaskRepository`、Room、提醒模块、`TodoApplication`、首页/编辑/详情页、导航。
- 不新增 Gradle 依赖、权限、路由；不修改 `AiAssistantScreen` 函数签名（`onBack`、`onManualCreate`、`modifier`、`viewModel`）。
- 不做多轮对话、规划结果拖拽/手动改时间段（忽略后重新描述即可）、把建议保存为草稿、修改已有任务、日历/甘特图视图、Agent 自动执行。
- 不做代码混淆（release 保持模板默认 `isMinifyEnabled = false`）。
- 不自动提交 Git、不自动打标签——必须经用户确认。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| 复用请求基础设施 | 规划与解析同为"发 prompt → 解析 JSON" | 复用 `ChatRequest`/`ChatResponse`、`extractJsonObject`、错误映射、`defaultClient()` |
| 结构化时间区间 DTO | 规划结果是多条带起止时间的建议 | `PlanItemDto(title, startAt, endAt, reason)` |
| 纯函数映射与校验 | 模型输出不可信，需要校验与排序 | `mapPlanDtoToSuggestion`：标题非空、时间合法、`endAt > startAt`、按 `startAt` 升序 |
| 确认弹窗（`AlertDialog`） | 批量写库前必须让用户明确知晓后果 | "将创建 N 个新任务，不会修改已有任务" |
| 一次性消息 `message` + `consumeMessage()` | 遵循 architecture.md 7.2 约定，不用 Toast | `SnackbarHostState.showSnackbar` 展示"已创建 N 个任务" |
| `TabRow` + `Tab` | 同一页面承载两个 AI 能力 | "创建任务" / "任务规划" |
| 状态分离 | 两个 Tab 的输入与结果互不干扰 | `input/draft/error` 与 `planInput/suggestion/planError` 各自独立 |
| 批量写入与提醒联动 | 采纳后每个任务都要有提醒 | 循环调用 `repository.addTask`，自动触发 M5 的 `syncReminder` |
| 发布构建（release） | 验证非调试配置下也能编译 | `assembleRelease`（未签名 APK，仅做构建验证） |
| 回归与验收 | 收尾阶段的核心价值 | 对照需求文档逐条验证 |

---

## 3. 前置契约（M1–M6 产出，不得破坏）

- M6 的 `AiService.isConfigured()`、`parseTask(input, now)` 签名与行为不变；`ParsedTaskDraft` 字段不变；错误提示文案不变。
- M6 的 `AiViewModel` 已有状态字段（`input`、`isLoading`、`draft`、`error`、`saved`、`isConfigured`）与函数语义不变（只追加字段/函数）。
- `AiAssistantScreen(onBack, onManualCreate, modifier, viewModel)` 签名不变；"创建任务"流程（解析 → 确认卡片 → 确认保存）行为不变。
- `TaskRepository.addTask`（含 M5 提醒同步）、`Category.DEFAULT`、`Priority.MEDIUM` 语义不变。
- `HomeScreen` 签名、路由表、数据库版本 2、Manifest 权限不变。

---

## 4. 本阶段产出契约（最终形态，冻结）

### 4.1 `data/remote/AiModels.kt` 追加

```kotlin
/** AI 规划出的一条时间安排建议 */
data class PlanItem(
    val title: String,
    val startAt: LocalDateTime,
    val endAt: LocalDateTime,
    val reason: String = ""
)

/** AI 规划结果：items 可能为空（此时 note 说明原因） */
data class PlanSuggestion(
    val items: List<PlanItem> = emptyList(),
    val note: String = ""
)

@Serializable internal data class PlanItemDto(
    val title: String? = null,
    val startAt: String? = null,
    val endAt: String? = null,
    val reason: String? = null
)
@Serializable internal data class PlanDto(
    val items: List<PlanItemDto> = emptyList(),
    val note: String? = null
)
```

### 4.2 `data/remote/AiService.kt` 追加

```kotlin
suspend fun planTasks(input: String, now: LocalDateTime = LocalDateTime.now()): Result<PlanSuggestion>

// 内部纯函数（可单测）
internal fun extractJsonObject(content: String): String?          // M6 已有，M7 复用
internal fun mapPlanDtoToSuggestion(dto: PlanDto): PlanSuggestion
```
**规划提示词要点（system）**：
- 注入当前时间 `now.format("yyyy-MM-dd HH:mm")` 与星期。
- 角色：任务时间规划助手；根据用户列出的任务生成简单、可执行的时间安排；只输出一个 JSON 对象，不要输出其他文字或代码块。
- 输出格式：`{"items":[{"title":"...","startAt":"yyyy-MM-dd'T'HH:mm","endAt":"yyyy-MM-dd'T'HH:mm","reason":"..."}],"note":"..."}`。
- 规则：
  - `title` 为任务名（尽量沿用用户说法，简短）；
  - 时间不得早于当前时间；未说明日期时默认安排在**今天剩余时间**，今天剩余时间不足时可顺延到明天；
  - 每条建议时长 30~120 分钟，建议之间不重叠，按 `startAt` 升序；
  - 可结合任务性质给出顺序（如先易后难、考试优先）并在 `reason` 中用一句中文说明理由；
  - 合理预留短暂休息（可选，不必强制）；
  - 最多 8 条建议；无法识别出需要安排的任务时 `items` 为空数组，并在 `note` 中用中文说明原因；
  - 其他补充说明放 `note`，没有则为 `""`。

**请求**：与 `parseTask` 相同（同一 URL、Header、`ChatRequest(model, messages, temperature = 0.3)`）；未配置、空输入、HTTP、超时、网络、空响应、无法解析的提示文案与 M6 4.3 表格完全一致。

**`mapPlanDtoToSuggestion` 规则**：
- 逐条映射 `PlanItemDto`：
  - `title` 去空白后为空 → 抛 `AiException("AI 返回的规划内容不完整，请重试")`。
  - `startAt` / `endAt` 用与 M6 相同的方式解析（`trim().replace(' ', 'T')` → `LocalDateTime.parse`），缺失或失败 → 抛 `AiException("AI 返回的时间格式无法识别，请重试")`。
  - `!endAt.isAfter(startAt)` → 抛 `AiException("AI 返回的规划时间无效，请重试")`。
  - `reason = reason?.trim().orEmpty()`。
- 按 `startAt` 升序排序（`sortedBy { it.startAt }`）。
- `note = dto.note?.trim().orEmpty()`；`items` 为空且 `note` 为空时填 `"AI 未识别出需要安排的任务，请补充任务名称或时长后再试"`。
- 不强制过滤已过去的时段（提示词已要求不早于当前时间；若模型仍返回，用户在建议卡片中可见并选择忽略——记录为已知限制）。

### 4.3 `ui/ai/AiViewModel.kt` 追加

```kotlin
enum class AiTab(val label: String) {
    CREATE("创建任务"),
    PLAN("任务规划")
}

data class AiUiState(
    // ...M6 字段不变：input, isLoading, draft, error, saved, isConfigured
    // 追加：
    val tab: AiTab = AiTab.CREATE,
    val planInput: String = "",
    val isPlanning: Boolean = false,
    val suggestion: PlanSuggestion? = null,
    val planError: String? = null,
    val message: String? = null
)

// 追加函数
fun onTabChange(tab: AiTab)
fun onPlanInputChange(value: String)
fun plan()                              // 输入空白 → planError = "请先描述你要安排的任务"；否则调用 aiService.planTasks(planInput)
fun dismissPlanError()
fun adoptSuggestion()                   // 为每条建议 addTask；完成后清空建议与 planInput，message = "已创建 N 个任务"
fun ignoreSuggestion()                  // suggestion = null，planInput = ""
fun consumeMessage()                    // message = null
```
- `plan()`：`isPlanning = true, planError = null, suggestion = null` → `aiService.planTasks(planInput)` → 成功写 `suggestion`，失败写 `planError`（取 `AiException.message`，否则兜底"AI 规划失败，请稍后重试"）→ `isPlanning = false`。
- `adoptSuggestion()`：`val current = suggestion ?: return`；若 `current.items.isEmpty()` 直接 `ignoreSuggestion()`；否则在 `viewModelScope.launch` 中依次为每条 `item` 调用：
  ```kotlin
  repository.addTask(
      Task(
          title = item.title,
          description = item.reason,
          category = Category.DEFAULT,
          priority = Priority.MEDIUM,
          dueAt = item.endAt,
          remindAt = item.startAt
      )
  )
  ```
  全部成功后 `suggestion = null, planInput = "", message = "已创建 ${current.items.size} 个任务"`；若中途异常 → `planError = "创建任务失败，请重试"`，已创建的任务不回滚（再次采纳前会重新生成建议，不会重复创建同一次的结果——因为失败时建议仍在，用户需先"忽略"再重新规划；在已知问题中记录）。
- `ignoreSuggestion()` 不写库、不影响"创建任务"Tab 的状态。
- `saved`（M6）与规划流程无关。

### 4.4 `ui/ai/AiAssistantScreen.kt`（内部调整，签名不变）

```kotlin
@Composable
fun AiAssistantScreen(
    onBack: () -> Unit,
    onManualCreate: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AiViewModel = viewModel()
)
```
- `Scaffold` 增加 `snackbarHost = { SnackbarHost(snackbarHostState) }`；`LaunchedEffect(uiState.message)` 中 `uiState.message?.let { snackbarHostState.showSnackbar(it); viewModel.consumeMessage() }`。
- TopAppBar 下：
  - 未配置卡片（`!isConfigured`）：与 M6 相同，两个 Tab 都显示。
  - `TabRow(selectedTabIndex = uiState.tab.ordinal)`，两个 `Tab`：`创建任务`、`任务规划`，点击调用 `onTabChange`。
- **创建任务 Tab**：保持 M6 的输入卡片、加载态、错误卡片、确认卡片与保存后返回逻辑不变。
- **任务规划 Tab**（可滚动 `Column`）：
  1. 输入卡片：`OutlinedTextField`（多行，label "描述你要安排的任务"，placeholder "我今天有英语作业、Java 实验和编译原理复习，帮我安排一下时间。"）+ `Button("生成规划")`（`enabled = planInput.isNotBlank() && !isPlanning`）；`isPlanning` 时显示 `CircularProgressIndicator` + "AI 正在规划…"。
  2. 错误卡片（`planError != null`）：错误文字（`colorScheme.error`）+ `TextButton("重试")`（调用 `plan()`）。
  3. 建议卡片（`suggestion != null`）：
     - 标题"规划建议（请确认后采纳）"。
     - `note` 非空时显示为说明文字。
     - `items` 非空时逐条展示：任务标题（加粗）、时间段、理由小字。
       - 时间段显示：起止同一天 → `"HH:mm – HH:mm"`；跨天 → `"yyyy-MM-dd HH:mm – yyyy-MM-dd HH:mm"`（用 `TimeUtils.formatFull`）。
     - `items` 为空时只显示 `note`。
     - 按钮行：`TextButton("忽略")` → `ignoreSuggestion()`；`items` 非空时 `Button("采纳")` → 弹出确认 `AlertDialog`：
       - 标题"采纳规划建议"
       - 正文"将创建 N 个新任务：截止时间为各时段结束时间，提醒时间为各时段开始时间，分类为"其他"，优先级为"中"。不会修改任何已有任务。"
       - 确认按钮"确认创建" → 关闭弹窗并调用 `adoptSuggestion()`；取消按钮"取消" → 关闭弹窗。
       - 弹窗显示状态用 `rememberSaveable { mutableStateOf(false) }` 局部管理。

---

## 5. 详细任务分解

### 5.1 规划模型与 `planTasks`（F7-1 / F7-2）
- 追加模型与 DTO；写 `buildPlanPrompt(now)`、`mapPlanDtoToSuggestion`、`planTasks`（复用 M6 的请求执行与错误映射私有函数；如 M6 把"发请求取 content"写在了 `parseTask` 内部，可在本阶段抽出私有 `suspend fun requestContent(systemPrompt: String, userInput: String, temperature: Double): String`，保持 `parseTask` 行为不变）。
- **讲解要点**：为什么规划与解析能共用 80% 代码；为什么校验要放在纯函数里；`PlanSuggestion` 允许 `items` 为空而不是直接失败的设计考虑（把"没识别出任务"的原因通过 `note` 告诉用户）。
- **验收**：可选单元测试覆盖 `mapPlanDtoToSuggestion`（正常/空 items/时间非法/排序）。

### 5.2 ViewModel 规划状态（F7-3）
- 追加 `AiTab`、规划字段与四个函数；处理 `message`/`consumeMessage`。
- **讲解要点**：为什么采纳放在 ViewModel（协程 + 仓库调用 + 状态更新集中）；`addTask` 如何自动触发 M5 提醒同步与 M4 首页分组；失败时不回滚的取舍。
- **验收**：不点"确认创建"不写库；采纳后 `message` 被消费一次。

### 5.3 AI 页两个 Tab（F7-4）
- 改造 `AiAssistantScreen`：Tab 切换、规划输入/加载/错误/建议卡片、采纳确认弹窗、Snackbar。
- **讲解要点**：`TabRow` + `Tab` 的用法；`rememberSaveable` 管理弹窗显隐；两个 Tab 的状态都在 ViewModel 中所以切换不丢；`LaunchedEffect(uiState.message)` + `consumeMessage()` 的一次性消息模式。
- **验收**：见第 6 节。

### 5.4 全量回归与修复（F7-5）
- 按 `development-plan.md` 第 10 节逐条验证，并抽测每份阶段文档第 6 节的验收清单。
- 发现问题时：属于哪个阶段的文件，就按那个阶段的契约修复；不得顺手改契约。
- **验收**：最终验收清单全部勾选。

### 5.5 发布构建与代码清理（F7-6）
- 运行 `./gradlew :app:testDebugUnitTest`、`./gradlew :app:assembleDebug`、`./gradlew :app:assembleRelease`（可加 `:app:lintDebug`）。
- 清理：删除临时代码/TODO/日志中的敏感信息；确认 `local.properties` 在 `.gitignore` 中；确认仓库中没有任何 API Key；确认没有未使用的导入与文件。
- **讲解要点**：debug 与 release 构建的区别（签名、`debuggable`、BuildConfig 字段在两者中都会生成）；为什么本阶段不开启 R8（开启后 `kotlinx.serialization` 需要 keep 规则，超出范围）；未签名 release APK 只能验证编译打包，不能直接安装。
- **验收**：三个 Gradle 任务全部通过。

### 5.6 文档定稿与收尾（F7-7 / F7-8）
- 填写本文件第 10 节；检查 M0–M6 各文档第 10 节均已填写；`development-plan.md` 第 6 节进度表全部改为"✅ 已完成"并填日期与提交号；`architecture.md` 第 10 节回填实际版本；`README.md` 更新功能清单、状态表、配置说明、已知限制。
- 向用户汇报，经确认后执行最终 Commit 与 `git tag v1.0`（若用户未初始化 Git 或不同意打标签，则跳过并在总结中说明）。

---

## 6. 测试与验收清单

> 测试前确认：设备联网、`local.properties` 配置有效并已重新构建。

### 6.1 正常情况
- [ ] AI 助手页出现两个 Tab："创建任务"与"任务规划"；默认选中"创建任务"，M6 的解析流程完全不变
- [ ] 切到"任务规划"，输入需求示例"我今天有英语作业、Java 实验和编译原理复习，帮我安排一下时间。"→ 点"生成规划" → 加载态 → 显示建议卡片：3 条建议，按开始时间升序、互不重叠、开始时间不早于当前时间、每条有标题/时间段/理由
- [ ] 点"采纳" → 弹出确认弹窗，正文显示"将创建 3 个新任务…不会修改任何已有任务"；点"取消" → 不创建任何任务
- [ ] 再点"采纳" → "确认创建" → 弹出 Snackbar"已创建 3 个任务" → 建议卡片清空 → 切回首页：出现 3 个新任务，状态"待开始"、分类"其他"、优先级"中"、截止时间=各时段结束时间、提醒时间=各时段开始时间、描述=理由
- [ ] 这 3 个任务的提醒已注册（`adb shell dumpsys alarm | grep lyon` 可见 3 条）；到点通知正常弹出（M5 联动）
- [ ] 重启应用后 3 个任务仍在；首页分组正确（今天时段的任务在"今日待办"，明天时段在"待开始"）
- [ ] 点"忽略" → 建议卡片与规划输入清空，不创建任何任务
- [ ] 采纳前已有的任务（包括同一标题的任务）完全不受影响，数量只增不减
- [ ] 切换 Tab：规划结果保留；回到"创建任务"Tab，之前的输入/草稿保留；再切回规划 Tab，建议仍在
- [ ] 规划成功后修改输入再次点"生成规划" → 旧建议清除，显示新结果

### 6.2 异常情况
- [ ] 规划输入为空/全空格："生成规划"按钮禁用（或提示"请先描述你要安排的任务"）
- [ ] 断网/飞行模式点"生成规划" → 提示"网络连接失败，请检查网络后重试" + "重试"按钮；不崩溃
- [ ] 配置缺失时进入规划 Tab → 显示"AI 服务未配置…"卡片与"手动创建任务"按钮；手动流程正常
- [ ] 服务端返回非 JSON 内容 → 提示"AI 返回内容无法解析，请重试或手动创建"，不崩溃
- [ ] 输入与任务无关的内容（如"你好"）→ 不崩溃；若 `items` 为空，建议卡片只显示 `note` 说明文字，无"采纳"按钮，可点"忽略"
- [ ] 采纳确认弹窗打开时点弹窗外/按返回 → 弹窗关闭且不创建任务
- [ ] 规划请求进行中按返回退出页面 → 不崩溃

### 6.3 边界情况
- [ ] 输入跨天任务（"今晚复习高数，明天上午写实验报告"）→ 建议跨今天/明天；时间段显示为完整日期时间；采纳后任务分别落在对应首页分组
- [ ] 输入含时长信息（"英语作业大概 40 分钟"）→ 建议时长尽量匹配
- [ ] 输入 10 个以上任务 → 建议不超过 8 条，或按提示词合理合并/取舍，不崩溃
- [ ] AI 返回乱序 items → 映射后按 `startAt` 升序展示
- [ ] AI 返回 `endAt <= startAt` 或时间格式错误 → 提示对应错误，不显示建议卡片
- [ ] AI 返回的 `startAt` 早于当前时间（模型未遵守提示）→ 建议照常展示，用户可忽略（已知限制）
- [ ] 连续快速点击"生成规划" → 加载中按钮禁用，无并发请求
- [ ] 旋转屏幕：当前 Tab、规划输入、建议、Snackbar 后的状态保持（均在 ViewModel）
- [ ] 采纳后立即在首页查看：3 个任务按 M4 分组规则归入正确分组；`completedAt` 为空

### 6.4 最终验收（对照 `development-plan.md` 第 10 节与 `需求文档.md`，全部勾选）
- [ ] F7-1 ~ F7-8 全部完成；Q6 已确认且实现一致
- [ ] `planTasks` 签名与 `PlanItem`/`PlanSuggestion` 字段与 4.1/4.2 节一致；`AiAssistantScreen` 签名未变
- [ ] 未新增依赖、未改 Manifest、未改路由、未改 Repository/Model/Room/reminder/其他 UI
- [ ] 需求核心功能全部可用：任务增删改查、分类（预设+自定义）、三状态、逾期识别、首页分组与状态筛选、Room 持久化、本地提醒（含重启恢复与权限降级）
- [ ] AI 功能：自然语言解析创建（需确认）、歧义提示、规划建议（采纳/忽略）；AI 不可用时基础功能完全正常
- [ ] `./gradlew :app:testDebugUnitTest`、`:app:assembleDebug`、`:app:assembleRelease` 全部通过
- [ ] 仓库中无 API Key、无临时代码；`local.properties` 未被提交
- [ ] `README.md`、`development-plan.md`（进度表全部 ✅）、`architecture.md` 第 10 节、各阶段文档第 10 节均已定稿
- [ ] 经用户确认后完成最终提交；按约定打标签 `v1.0`

### 6.5 全量回归检查
- [ ] M6：解析创建流程（含歧义提示、放弃、手动兜底、未配置提示）正常
- [ ] M5：提醒安排/取消/通知点击/精确闹钟降级/通知权限/重启恢复/强停后重开恢复正常
- [ ] M4：分组、状态筛选、分类筛选、自定义分类、三状态切换、逾期显示正常
- [ ] M3：重启后数据完整；M3→M4 覆盖安装迁移正常
- [ ] M2：新建/编辑/删除/详情/返回不保存/标题校验正常
- [ ] M1：`TimeUtilsTest` 通过；已完成样式、空标题样式正常

---

## 7. 易错点与常见问题

1. **采纳时修改了已有任务**：需求禁止自动修改用户任务；采纳只能 `addTask`，不得 `updateTask`。
2. **`items` 为空时仍显示"采纳"按钮**：会导致空操作或困惑；`items` 为空只显示 `note` 与"忽略"。
3. **忘记确认弹窗直接采纳**：批量创建属于"较重的操作"，必须经 `AlertDialog` 二次确认；取消不得写库。
4. **`message` 消费后 Snackbar 重复弹出**：`showSnackbar` 是挂起函数，返回后必须 `consumeMessage()`；`LaunchedEffect(uiState.message)` 的 key 用 `message` 本身，避免每次重组重复触发。
5. **采纳后没有清空 `suggestion`/`planInput`**：用户可能再次点"采纳"造成重复创建；成功后必须清空。
6. **`plan()` 失败时没清空旧 `suggestion`**：页面同时显示旧建议和错误；开始时先 `suggestion = null`。
7. **复用 `extractJsonObject` 时复制粘贴两份**：应直接复用 M6 的 `internal` 函数；若 M6 未标 `internal`，在本阶段改为 `internal` 即可（同一文件）。
8. **`mapPlanDtoToSuggestion` 未校验 `endAt > startAt`**：产生零时长或倒挂的任务；必须校验并给出中文错误。
9. **把时间解析失败吞成 `null`**：规划项时间是必填，失败应整次失败并提示重试，而不是静默丢弃。
10. **Tab 切换用局部 `remember` 保存选中项**：旋转后回到默认 Tab；`tab` 放 `AiUiState`。
11. **`AlertDialog` 显示状态放 ViewModel**：显隐属于纯 UI 状态，用 `rememberSaveable` 即可。
12. **`TabRow` 下标与枚举顺序不一致**：用 `uiState.tab.ordinal` 与 `AiTab.entries` 对应，不要手写 0/1。
13. **采纳循环中某次 `addTask` 抛异常**：已创建的不回滚，`planError` 提示重试；要提醒用户"忽略当前建议后重新规划"，避免重复创建。
14. **`assembleRelease` 失败才发现问题**：release 与 debug 的 `BuildConfig` 字段都在配置阶段生成，失败通常是签名/资源/混淆问题；本阶段保持模板 release 配置不动即可通过。
15. **文档收尾遗漏**：只填了本文件第 10 节，忘记 `development-plan.md` 进度表、`README.md` 状态、`architecture.md` 第 10 节；按 5.6 节清单逐项核对。
16. **未经确认就 `git commit` / `git tag`**：违反 rules.md 的 Git 规则；必须先向用户汇报并获确认。

---

## 8. 本阶段禁止事项

- 不新增依赖、不改 Manifest、不改路由、不改 `AiAssistantScreen` 函数签名。
- 不修改 `Task`、`TaskRepository`、Room、`reminder/*`、`TodoApplication`、首页/编辑/详情页、共享组件。
- 不改变 M6 `parseTask` 的签名、行为与错误文案。
- 不实现多轮规划对话、拖拽调整时间段、日历视图、自动修改/删除已有任务、Agent 自主调度、自动重试。
- 不开启 R8/混淆；不改 release 签名配置。
- 不自动执行 `git commit`、`git tag`、`git push`。
- 不在代码、日志、文档中写入真实 API Key。

---

## 9. 学习检查问题

1. `planTasks` 与 `parseTask` 有哪些共同点？为什么可以复用请求构建、JSON 截取与错误映射？抽出私有函数后 `parseTask` 的行为为什么必须保持不变？
2. `mapPlanDtoToSuggestion` 为什么要校验"标题非空、时间合法、结束晚于开始、按开始排序"？这些校验放在纯函数里有什么好处？
3. 为什么 `PlanSuggestion` 允许 `items` 为空并用 `note` 说明原因，而不是直接当作失败？UI 如何区分这两种情况？
4. "采纳"为什么要经过确认弹窗？弹窗正文为什么明确写"不会修改任何已有任务"？
5. `adoptSuggestion()` 只调用 `repository.addTask`，M4 和 M5 分别如何自动生效？这体现了前面哪些契约设计的价值？
6. 一次性消息为什么用 `message` + `consumeMessage()` + `Snackbar`，而不是 Toast？`LaunchedEffect` 的 key 为什么用 `message`？
7. 两个 Tab 的状态为什么放在同一个 `AiUiState` 里仍能互不干扰？哪些状态必须分开？
8. 采纳中途失败为什么选择"不回滚 + 提示重试"？如果要求严格原子性，需要引入什么机制（提示：数据库事务），为什么本项目不做？
9. debug 与 release 构建有什么区别？为什么本阶段不开启 R8？开启后 `kotlinx.serialization` 可能遇到什么问题？
10. 对照需求文档，本项目哪些功能明确"不做"？这些边界在文档的哪里体现？

---

## 10. 阶段总结与存档（完成时填写）

```
### M7 阶段总结（2026-12-20 开发与测试完成）
- 完成的功能：F7-1 ~ F7-7 完成；F7-8 待用户确认后执行
  1. F7-1 AiModels.kt：PlanItem、PlanSuggestion、PlanItemDto、PlanDto
  2. F7-2 AiService.kt：抽出私有 requestContent / decodeDto；新增 planTasks(input, now)、buildPlanPrompt(now)、mapPlanDtoToSuggestion、parsePlanTime；parseTask 行为与签名不变
  3. F7-3 AiViewModel.kt：AiTab 枚举；AiUiState 追加 tab/planInput/isPlanning/suggestion/planError/message；plan()、dismissPlanError()、adoptSuggestion()、ignoreSuggestion()、consumeMessage()、onTabChange()、onPlanInputChange()
  4. F7-4 AiAssistantScreen.kt：TabRow（创建任务 / 任务规划）；规划输入卡片、加载态、错误卡片（重试）、建议卡片（备注 + 标题/时间段/理由 + 忽略/采纳）、AlertDialog 二次确认、SnackbarHost；函数签名不变
  5. F7-5 全量回归：模拟器功能测试 + M6/M5/M4/M3 关键链路回归
  6. F7-6 发布构建检查：`:app:assembleRelease`、`:app:testDebugUnitTest` 通过；无临时代码；仓库无 API Key；local.properties 被 .gitignore 忽略
  7. F7-7 文档定稿：README、development-plan 进度表、architecture 第 10 节、阶段文档第 10 节
  8. F7-8 最终 Commit 与 v1.0 标签：待用户确认后执行
- 新增文件：（无）
- 修改文件：data/remote/AiModels.kt、data/remote/AiService.kt、ui/ai/AiViewModel.kt、ui/ai/AiAssistantScreen.kt、README.md、docs/development-plan.md、docs/architecture.md（第 10 节）、docs/M7-ai-planning.md（第 10 节）
- 核心技术知识：
  · 复用请求基础设施：requestContent 统一配置校验、请求构建、HTTP 状态映射、网络/超时/取消异常处理与第一个 { 到最后一个 } 截取；decodeDto 统一 JSON 解析失败提示
  · 结构化规划 DTO 与纯函数校验：标题非空、时间可解析、endAt > startAt、按 startAt 排序、空 items 用 note 说明原因
  · TabRow 多 Tab 状态管理：同一 AiUiState 内两套独立输入/结果/错误状态，切换 Tab 互不清空
  · AlertDialog 二次确认：采纳前明确告知创建数量、字段映射与"不会修改任何已有任务"；点弹窗外/返回不创建
  · Snackbar 一次性消息：message + consumeMessage + LaunchedEffect(message)，避免重复弹出
  · 批量写入与 M4/M5 联动：逐条 repository.addTask，自动触发首页分组与提醒同步；中途失败不回滚
  · 发布构建检查：assembleRelease 验证打包（未签名、未开启 R8）；debug/release 的 BuildConfig 配置均来自 local.properties
- 重要执行流程：规划 Tab 输入 → AiViewModel.plan() → AiService.planTasks → OkHttp POST /chat/completions（temperature 0.3）→ extractJsonObject → PlanDto → mapPlanDtoToSuggestion → PlanSuggestion → 建议卡片 → 采纳 → AlertDialog 确认 → adoptSuggestion() → 逐条 TaskRepository.addTask（其他/中/待开始/dueAt=endAt/remindAt=startAt/description=reason）→ M4 分组 + M5 提醒同步 → Snackbar"已创建 N 个任务" → 首页 Flow 刷新
- 测试结果：
  · 单元测试：`:app:testDebugUnitTest` 通过（TimeUtilsTest、AiResponseParserTest 等现有测试全部通过；未新增测试文件，遵守"涉及文件"与"新增文件：（无）"约束）
  · 构建：`:app:assembleDebug`、`:app:assembleRelease` 均 BUILD SUCCESSFUL（唯一提示为 TabRow 已废弃，按文档要求保留 TabRow）
  · 模拟器（Pixel_6，Android 14）功能测试：
    - 正常流程：双 Tab 展示且默认"创建任务"；规划 Tab 输入（模拟器 adb 输入限制，使用英文等价描述）→ 加载态"AI 正在规划…" → 建议卡片显示备注、标题、时间段、理由与忽略/采纳；实时返回 2 条建议，耗时正常
    - 采纳流程：点"采纳"弹出确认弹窗，正文为"将创建 2 个新任务：截止时间为各时段结束时间，提醒时间为各时段开始时间，分类为“其他”，优先级为“中”。不会修改任何已有任务。"；点"取消"弹窗关闭、建议保留、不建任务；再点"采纳"→"确认创建"→ Snackbar"已创建 2 个任务"，建议卡片与输入清空，输入框恢复占位文字
    - 落库核对（adb pull todo.db 查询）：新增 2 条任务，description=理由、category=其他、priority=MEDIUM、status=TODO、dueAt=时段结束、remindAt=时段开始，已有任务数量与字段不变
    - 提醒联动（dumpsys alarm）：为新增任务的开始时间（13:30、14:45 等）注册了 ReminderReceiver 闹钟，精确闹钟生效
    - 首页分组：今日时段任务进入"今日待办"，显示"其他 · 中 · 待开始 · 截止：今天 HH:mm"；重启应用/模拟器后任务与分组保留
    - 忽略流程：点"忽略"后建议卡片与输入清空，数据库任务数不变（8 → 8）
    - 异常流程：空输入时"生成规划"按钮禁用；飞行模式点"生成规划"→ 约 60s 后显示错误卡片"网络连接失败，请检查网络后重试"与"重试"按钮，不崩溃；恢复网络后点"重试"成功显示建议卡片；规划中按钮禁用为"AI 正在规划…"
    - 状态保持：切换创建任务/任务规划 Tab 后输入与解析结果/规划状态均保留；旋转屏幕回到竖屏后创建任务输入与解析结果保留（状态在 ViewModel）
    - M6 回归：创建任务 Tab 解析流程正常（显示"解析结果（请确认后保存）"、歧义提示与可编辑草稿卡片），重构 requestContent / decodeDto 后 parseTask 行为不变；现有 14 个解析单测全部通过
    - 未逐项复测说明：M1~M5 的完整清单沿用各阶段验收记录，本轮回归覆盖首页分组/筛选渲染、持久化、提醒注册与 M6 解析关键链路
- 已知问题与限制：
  · 不支持多轮规划/对建议手动微调时间段（忽略后重新描述即可）
  · 模型若未遵守提示返回早于当前时间的时段，不强制过滤，用户可忽略（已知限制）
  · 采纳逐条 addTask，中途失败不回滚已创建任务，只提示"创建任务失败，请重试"；严格原子性需数据库事务，超出本阶段范围
  · 空 items 时仅显示 note 说明且无"采纳"按钮，可点"忽略"
  · release 构建未配置签名、未开启 R8（未签名 APK 仅验证编译打包，不可直接安装）
  · AI 可用性依赖网络与 local.properties 配置；离线时请求最长等待约 60s 才出现错误卡片
- Git Commit：feat(M7): add AI task planning and final integration（待用户确认后执行）
- Git Tag：v1.0（待用户确认后执行；现有 m0~m6 标签，无 m7）
- 项目总结：M0~M7 核心功能全部完成——基础任务管理（增删改查、分类、三状态、逾期、筛选、Room 持久化）、本地定时提醒（权限降级、重启恢复）与可选 AI 增强（自然语言解析创建、任务规划采纳/忽略）；AI 不可用时不阻塞基础功能；8 个阶段按"冻结契约 + 文件所有权 + 中文错误 + 用户确认"推进，debug/release 构建与现有单测均通过，文档定稿完成，待最终提交与 v1.0 标签。
```

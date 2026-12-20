# JustToDo 开发计划（Development Plan）

> 本文档是项目的**总路线图**：规定开发顺序、每个阶段的范围边界、阶段之间的衔接方式，以及如何保证"每次只专注一个阶段文档，且不影响其他阶段"。

---

## 1. 使用方式（重要）

1. **一次只开发一个阶段**。开始阶段 Mx 时，对 AI 说"开始 Mx"，AI 只依据：
   - `docs/rules.md`（教学与开发流程规范）
   - `docs/architecture.md`（技术契约）
   - `docs/Mx-*.md`（本阶段规格）
   - `docs/需求文档.md`（产品需求）
2. 严格按照 `docs/rules.md` 的六步流程推进：明确目标 → 概念讲解 → 代码实现 → 理解检查 → 功能测试 → 阶段总结。
3. 只有本阶段**验收清单全部通过**且**回归检查通过**后，才把本阶段标记为完成，并进入下一阶段。
4. 未验收不得进入下一阶段；不得在本阶段实现后续阶段的功能。
5. 每阶段完成时：填写本阶段文档第 10 节 → 更新本文档第 6 节进度表 → 更新 `README.md` 状态 → 经用户确认后执行 Git 提交。

---

## 2. 里程碑总览

| 阶段 | 文档 | 核心目标 | 依赖 | 主要产出（对外契约） |
|---|---|---|---|---|
| M0 | [M0-project-structure.md](M0-project-structure.md) | 项目初始化与工程认知 | 无 | 可运行工程；工程结构与包规划认知 |
| M1 | [M1-task-model-ui.md](M1-task-model-ui.md) | 任务模型与基础 UI | M0 | `Task`/`Priority`/`TaskStatus`/`Category` 完整模型；`TimeUtils`；首页列表（示例数据） |
| M2 | [M2-task-crud.md](M2-task-crud.md) | 任务创建、编辑、删除 | M1 | 导航；`TaskRepository`（内存版）；首页/编辑/详情页；共享组件 `DateTimeField`、`PrioritySelector` |
| M3 | [M3-room-database.md](M3-room-database.md) | Room 数据库与数据持久化 | M2 | `TaskDao`/`AppDatabase`/`Converters`；`TaskRepository` 切换为 Room 实现（API 不变） |
| M4 | [M4-task-management.md](M4-task-management.md) | 任务分类与进度管理 | M3 | 自定义分类表与迁移；首页分组/筛选；三状态管理；逾期识别；`CategorySelector` |
| M5 | [M5-reminder.md](M5-reminder.md) | Android 定时提醒 | M4 | `reminder/*` 四文件；权限处理；提醒同步与重启恢复 |
| M6 | [M6-ai-parsing.md](M6-ai-parsing.md) | AI 自然语言创建任务 | M5 | `AiModels`/`AiService.parseTask`；AI 助手页（解析 Tab）；确认后保存 |
| M7 | [M7-ai-planning.md](M7-ai-planning.md) | AI 任务规划与项目整合 | M6 | `AiService.planTasks`；规划 Tab；全量回归；发布构建检查；README 定稿 |
| M8 | [M8-notification-actions.md](M8-notification-actions.md) | 通知内操作与提醒闭环 | M7 | `NotificationActionReceiver`；通知 3 个操作按钮（完成 / 稍后 10 分钟 / 查看）；`TaskRepository.snoozeReminder`；点击通知直达详情 |
| M9 | [M9-bottom-navigation.md](M9-bottom-navigation.md) | 底部导航栏 | M8 | `MainBottomBar`（首页 / 中间＋ / AI 助手）；AI 助手成为一级页面；首页移除 FAB 与顶部 AI 按钮 |
| M10 | [M10-ai-manage-tasks.md](M10-ai-manage-tasks.md) | AI 管理已有任务 | M9 | `AiService.manageTasks`；`TaskOperation` 操作提案；管理任务 Tab；确认后才写库；`AiManageParserTest` |

**依赖链**：`M0 → M1 → M2 → M3 → M4 → M5 → M6 → M7 → M8 → M9 → M10`，严格线性，不可跳阶段、不可并行。

### 为什么必须是这个顺序

- **M1 先定模型**：`Task` 的字段一次性定义完整（含后续才用到的 `category`、`remindAt`、`completedAt`），后续阶段只"启用"字段，不改结构 → 避免模型反复变动牵连所有页面。
- **M2 先用内存仓库**：先理解 MVVM 数据流与 CRUD，不被 Room 的注解、协程、KSP 干扰。
- **M3 换实现不换 API**：`TaskRepository` 公开接口在 M2 就定好，M3 只换内部实现，UI 与 ViewModel 基本不动 → 体会"面向接口编程/封装变化"的实际价值。
- **M4 依赖持久化**：自定义分类需要新表 + 迁移，必须在 Room 之后。
- **M5 依赖完整数据与仓库**：提醒同步规则挂在 Repository 的写操作上，需要 M3 的持久化和 M4 的状态管理都就位；且提醒必须独立于 AI（先于 M6）。
- **M6 → M7**：规划复用 M6 的 `AiService` 请求基础设施与 AI 页面；AI 必须在基础功能全部稳定之后再做。
- **M7 → M8 → M9 → M10**（v1.0 之后的体验增强）：
  - **M8 先做完提醒闭环**：只动通知与提醒链路（`NotificationHelper`、`NotificationActionReceiver`、`TaskRepository`、`MainActivity`、`AppNavHost`），不依赖任何 UI 结构变化，风险最低、收益最直接。
  - **M9 再改页面结构**：底栏要求 AI 助手成为一级页面、首页去掉 FAB/顶部 AI 按钮，会改动 `HomeScreen`/`AiAssistantScreen` 签名与本阶段刚改过的 `AppNavHost`；放在 M8 之后可避免同一文件交叉改动，也保证通知直达详情在最终导航结构下回归。
  - **M10 最后做 AI 管理已有任务**：复用 M6/M7 的 `AiService` 基础设施，且新增的第三个 Tab 需要 M9 确立的底栏与一级页面结构；写操作风险最高，放在结构稳定、回归基线完整的最后阶段。

---

## 3. 防互相影响的五条机制

1. **契约冻结（architecture.md 第 4–7 节）**：数据模型字段、Repository API、路由名、共享组件签名、首页分组规则一旦在某阶段产出，后续阶段**只能扩展、不能改名或改语义**。
2. **文件所有权表（architecture.md 3.1）**：每个文件标注"创建于 / 允许修改的阶段"。开发 Mx 时只能改 `Mx` 文档"涉及文件"里列出的文件，其余文件视为只读。
3. **模型一次定义**：`Task` 字段在 M1 定型；后续阶段不新增/删除字段（除非走第 7 节变更流程）。
4. **每阶段文档自带边界**：每份 `Mx` 文档都有"本阶段不涉及"与"本阶段禁止事项"，以及"前置契约（不得破坏）"。
5. **回归检查**：每份 `Mx` 文档的测试清单末尾都有"回归检查"，必须抽测之前阶段的代表性功能，确保没被破坏。

---

## 4. 单个阶段的标准执行清单

**开始前**
- [ ] 上一阶段已验收并提交 Git
- [ ] 阅读本阶段文档的"待确认事项"，需要用户确认的先确认
- [ ] 确认本阶段"前置契约"在代码中真实存在（签名一致）

**进行中**
- [ ] 按文档"详细任务分解"的小模块顺序逐步实现，每个小模块讲清概念与调用关系
- [ ] 不修改"涉及文件"之外的文件；不提前实现后续阶段内容

**完成后**
- [ ] 本阶段文档第 6 节测试清单逐项通过（正常/异常/边界/验收/回归）
- [ ] `./gradlew :app:assembleDebug` 通过
- [ ] 填写本阶段文档第 10 节（完成功能、文件、知识点、已知问题、Commit 建议）
- [ ] 更新 `development-plan.md` 进度表与 `README.md` 状态
- [ ] 经用户确认后提交 Git

---

## 5. 待确认事项汇总（开始对应阶段前必须与用户确认）

| 编号 | 阶段 | 问题 | 文档默认方案 |
|---|---|---|---|
| Q1 | M4 | 首页"今日待办"如何定义？无截止时间/未来截止的任务放哪里？ | 采用 architecture.md 7.5 的五组互斥分组，增加"待开始"组承载其余未完成任务 |
| Q2 | M4 | 自定义分类是否支持删除/重命名？ | 不支持，仅支持新增与选择（需求未要求） |
| Q3 | M5 | 用户拒绝精确闹钟权限时怎么办？ | 降级为非精确闹钟（可能延迟几分钟），编辑器内提示并提供"去授权"入口 |
| Q4 | M5 | 通知点击后的行为？ | 打开应用首页，不做深链到任务详情（**已被 M8 的 Q8 取代**） |
| Q5 | M6 | AI 服务商与配置方式？ | OpenAI 兼容接口；`local.properties` 配置 `AI_BASE_URL/AI_API_KEY/AI_MODEL` → `BuildConfig` |
| Q6 | M7 | "采纳"AI 规划的具体含义？ | 确认后为每条规划创建一个新任务（`dueAt`=结束时间，`remindAt`=开始时间），不修改已有任务 |
| Q7 | M8 | 通知上放哪 3 个操作按钮？各自行为是什么？ | **完成**（标记已完成并清除通知/闹钟）、**稍后 10 分钟**（`remindAt` 推迟 10 分钟并重排闹钟）、**查看**（打开任务详情）；不放"删除"按钮（不可逆、易误触） |
| Q8 | M8 | 点击通知正文 / "查看"跳到哪里？ | 直达对应任务详情页（取代 Q4） |
| Q9 | M9 | 底栏结构、显隐规则与保存/取消后的去向？ | 首页（Tab）/ 中间"＋"（进新建页）/ AI 助手（Tab）；底栏只在首页与 AI 助手显示，编辑页/详情页隐藏；保存/取消后回到发起页面 |
| Q10 | M9 | AI 助手 Tab 的图标？ | `Icons.Default.Star`（不引入 `material-icons-extended`；首页 `Home`、中间 `Add`） |
| Q11 | M10 | "管理任务"支持哪些操作、作用在哪些任务上？ | 只支持修改 / 标记完成 / 删除，一次一条任务；只匹配未完成任务 |
| Q12 | M10 | 未完成任务较多时如何截取？ | 按截止时间升序（无截止时间排后），最多取前 30 条作为 AI 快照 |
| Q13 | M10 | 写库前如何确认？ | 操作确认卡片即确认步骤（展示字段原值 → 新值 / 删除警告），点"确认修改/确认完成/确认删除"才写库；不额外弹二次 `AlertDialog` |
| Q14 | M10 | AI 无法确定目标时怎么办？ | AI 返回 `UNKNOWN` + 中文 `note`，错误卡片原样展示并提示换更具体的说法；不做候选任务点选，不让 AI 猜测 |

> 若用户在对应阶段选择不同方案，先更新 `architecture.md` 与阶段文档，再开始编码。

---

## 6. 进度追踪

| 阶段 | 状态 | 开始日期 | 完成日期 | Git Commit | 备注 |
|---|---|---|---|---|---|
| M0 | ✅ 已验收 | 2026-12-19 | 2026-12-19 | 95f1142 | 已验收并提交 |
| M1 | ✅ 已验收 | 2026-12-19 | 2026-12-19 | a150044 | 已验收并提交 |
| M2 | ✅ 已验收 | 2026-12-19 | 2026-12-19 | 153378f | 已验收并提交 |
| M3 | ✅ 已验收 | 2026-12-19 | 2026-12-19 | 0dfc912 | 已验收并提交 |
| M4 | ✅ 已验收 | 2026-12-19 | 2026-12-19 | ad99e1d | 已验收并提交 |
| M5 | ✅ 已验收 | 2026-12-19 | 2026-12-19 | cfac9b4 | Q3、Q4 已确认采用默认方案；已验收并提交 |
| M6 | ✅ 已验收 | 2026-12-19 | 2026-12-20 | 538778e | Q5 已确认：OpenAI 兼容接口 + local.properties 配置；含解析纯函数单测 14 个；模拟器功能测试与 M1–M5 回归通过 |
| M7 | ✅ 已验收 | 2026-12-20 | 2026-12-20 | 72b24e6 | Q6 已确认采用默认方案（确认后为每条建议新建任务，不修改已有任务）；单测、debug/release 构建与模拟器功能测试完成；已验收并提交，已打 `v1.0` 标签（m7 标签缺失） |
| M8 | ✅ 已验收 | 2026-12-21 | 2026-12-21 | 5e2c872 | Q7、Q8 已确认采用默认方案；通知"完成 / 稍后 10 分钟 / 查看"三按钮与通知深链实现完成；已验收并提交，已打 `m8` 标签 |
| M9 | ✅ 已验收 | 2026-12-21 | 2026-12-21 | 3000004 | Q9、Q10 已确认采用默认方案；底栏（首页 / 中间＋ / AI 助手）实现完成；设备测试发现并修复底栏全屏问题；已验收并提交，已打 `m9` 标签 |
| M10 | 🟨 进行中 | 2026-12-21 | 2026-12-21（功能与测试完成） | 待提交 | Q11–Q14 已确认采用默认方案；代码、`assembleDebug`/`testDebugUnitTest`（含 `AiManageParserTest` 15 个用例）与用户设备端功能验证（UPDATE / COMPLETE / UNKNOWN，开发者实测 DELETE）全部通过；待用户确认后提交并验收 |

状态取值：⬜ 未开始 / 🟨 进行中 / ✅ 已验收

---

## 7. 变更记录（契约变更必须登记）

| 日期 | 阶段 | 变更内容 | 原因 | 影响的文档/文件 | 用户是否确认 |
|---|---|---|---|---|---|
| 2026-12-20 | M8 | 通知点击行为从"只回到应用首页"（Q4）改为直达对应任务详情页（`detail/{taskId}`） | 新增通知"查看"按钮与提醒闭环，任务多时回首页找不到对应任务 | Q4、`architecture.md` 第 6/9 节、`M5-reminder.md`、`M8-notification-actions.md` | 已确认（2026-12-21，Q7/Q8 采用默认方案） |
| 2026-12-20 | M8 | `NotificationHelper.showReminder` 增加 3 个通知 action；新增 `NotificationActionReceiver`；`MainActivity` 解析 Intent taskId 并重写 `onNewIntent`；`AppNavHost` 增加带默认值的 `pendingTaskId`/`onPendingTaskHandled` 参数；`TaskRepository` 追加 `snoozeReminder`；Manifest 注册 `NotificationActionReceiver` | M8 通知内操作与深链，只增不改既有签名/路由 | `architecture.md` 第 3/3.1/5.1/6/8/9 节、`M8-notification-actions.md` | 已确认（2026-12-21） |
| 2026-12-20 | M9 | 新增 `MainBottomBar`；`AppNavHost` 外层套底栏 `Scaffold`（仅 home/ai 显示）；`HomeScreen` 签名去掉 `onAddTask`/`onOpenAi` 并移除 FAB 与顶部"AI 助手"按钮；`AiAssistantScreen` 去掉 `onBack` 改为 `onSaved`（`AiViewModel` 追加 `consumeSaved()`） | 底部导航栏需求：首页与 AI 成为一级页面、新建入口统一上移、AI 页去返回箭头 | `architecture.md` 第 3/3.1/7.1/9 节、`M1-task-model-ui.md`、`M6-ai-parsing.md`、`M7-ai-planning.md`、`M9-bottom-navigation.md` | 已确认（2026-12-21） |
| 2026-12-20 | M10 | `AiModels` 新增 `ManageAction`/`TaskOperation`/`ManageDto`/`TaskSnapshotDto`；`AiService` 新增 `manageTasks`/`buildManagePrompt`/`mapManageDtoToOperation`；`TaskRepository` 追加 `getAllTasksOnce`；`AiTab` 追加 `MANAGE`；`AiUiState` 追加管理相关字段与函数 | M10 AI 管理已有任务，只增不改既有方法 | `architecture.md` 第 3.1/5.1/5.3/7.1/9 节、`M10-ai-manage-tasks.md` | 已确认（2026-12-21，Q11–Q14 采用默认方案） |

---

## 8. Git 提交建议（每阶段完成后一条，需用户确认后执行）

| 阶段 | 建议 Commit Message |
|---|---|
| M0 | `chore: M0 verify project setup and document engineering structure` |
| M1 | `feat(M1): add task model, time utils and basic home list UI` |
| M2 | `feat(M2): add task CRUD with in-memory repository and navigation` |
| M3 | `feat(M3): persist tasks with Room database` |
| M4 | `feat(M4): add categories, home grouping, filters and task status management` |
| M5 | `feat(M5): add local task reminders with AlarmManager and notifications` |
| M6 | `feat(M6): add AI natural language task parsing with confirmation` |
| M7 | `feat(M7): add AI task planning and final integration` |
| M8 | `feat(M8): add notification actions (complete, snooze) and deep link to task detail` |
| M9 | `feat(M9): add bottom navigation bar with center add button` |
| M10 | `feat(M10): let AI manage existing tasks with confirmation` |

建议在每阶段验收后额外打标签：`git tag m0` … `git tag m10`（M7 完成后打 `v1.0`），便于回溯。

> 仓库已初始化并关联远端 `origin/main`（初始提交 `6c23997`）；每阶段验收后按上表提交，需用户确认后执行。

---

## 9. 风险与应对

| 风险 | 表现 | 应对 |
|---|---|---|
| 依赖版本不可用 | Gradle Sync 报找不到版本 | 按提示换成可解析的稳定版，回填 architecture.md 第 10 节 |
| 阶段范围蔓延 | 开发时顺手做后续功能 | 对照阶段文档"本阶段不涉及"与"禁止事项"，超范围先停下询问 |
| 修改了旧契约 | 后续阶段编译失败或行为变化 | 走第 7 节变更流程；每次改动前查文件所有权表 |
| 模拟器时间/时区问题 | 提醒不触发或时间偏差 | 用真机或检查模拟器时区；M5 测试步骤给出设置方法 |
| AI 服务不稳定/无密钥 | AI 功能不可用 | AI 功能有独立错误提示与"手动创建"退路，不影响主流程 |
| 忘记权限导致提醒静默失败 | 到点无通知 | M5 编辑器检查权限状态并提示；测试清单覆盖拒绝权限场景 |

---

## 10. 最终验收（M7 完成时对照需求文档）

- [x] 任务增删改查、查看详情、标记完成与恢复、逾期识别全部可用，重启后数据不丢
- [x] 预设分类 + 自定义分类、按分类筛选、按状态筛选、首页四类展示（含"待开始"补充组）
- [x] 提醒：设置/修改/删除/完成时同步；应用重启与设备重启后恢复未触发提醒；权限处理正确；无网络时正常
- [x] AI 自然语言创建：解析 → 展示 → 用户确认后才保存；歧义提示；AI 不可用可手动创建
- [x] AI 任务规划：生成建议 → 采纳或忽略；不自动修改任务
- [x] 架构符合 MVVM，无冗余抽象；无未列入依赖清单的第三方库
- [x] `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 通过
- [x] README 与全部阶段文档定稿，进度表已更新（M1–M9 全部 ✅；M10 功能与测试完成，待提交后标记 ✅）

**M8–M10 增强功能验收（各阶段完成时勾选）**

- [x] M8 通知内操作：通知提供"完成 / 稍后 10 分钟 / 查看"；稍后提醒重排闹钟；点击通知/查看直达任务详情；不提供通知内删除
- [x] M9 底部导航栏：首页 / 中间＋ / AI 助手；底栏仅在首页与 AI 页显示；AI 助手成为一级页面；保存/取消后回到发起页面
- [x] M10 AI 管理已有任务：修改 / 完成 / 删除三种操作，仅未完成任务、一次一条；AI 只给提案，用户确认后才写库；无法确定目标时返回 `UNKNOWN` 并提示
- [x] 三个阶段均无新增未登记依赖与权限；`AiManageParserTest` 与既有单元测试全部通过

---

## 11. 阶段文档统一结构说明

每个 `docs/Mx-*.md` 都按同一模板编写，便于单独使用：

| 章节 | 内容 |
|---|---|
| 0. 一页速览 | 目标一句话、前置条件、交付物、不做什么 |
| 1. 开发目标 | 要解决的问题、功能清单（F-x 编号）、涉及文件、本阶段不涉及 |
| 2. 技术概念讲解清单 | 本阶段需要讲的概念、为什么需要、在本项目中的作用（供导师按 rules.md 第二步展开） |
| 3. 前置契约 | 从之前阶段继承的接口/模型/规则（禁止破坏） |
| 4. 本阶段产出契约 | 后续阶段依赖的签名/路由/规则（冻结） |
| 5. 详细任务分解 | 按小模块顺序：目标、文件、职责、关键实现要点、小步验收 |
| 6. 测试与验收清单 | 正常 / 异常 / 边界 / 验收标准 / 回归检查 |
| 7. 易错点与常见问题 | 本阶段典型坑 |
| 8. 本阶段禁止事项 | 防止影响其他阶段 |
| 9. 学习检查问题 | 导师用来检验理解的提问方向 |
| 10. 阶段总结与存档 | 完成时填写的模板、Commit 建议、下一阶段衔接 |

# JustToDo

一个基于 Kotlin + Jetpack Compose 的 Android 待办事项应用，支持任务管理、分类与进度跟踪、本地定时提醒（含通知内操作），以及可选的 AI 自然语言创建任务、任务规划与 AI 管理已有任务。

> 本项目采用"按里程碑文档逐阶段开发"的方式推进：每次只专注一份阶段文档，阶段之间通过冻结契约与文件所有权约定互不影响。详见 [docs/development-plan.md](docs/development-plan.md)。

---

## 功能特性

**基础任务管理**

- 任务的创建、编辑、删除、查看详情、完成与恢复
- 任务字段：标题、描述、分类、优先级（高/中/低）、截止时间、提醒时间、状态（待开始/进行中/已完成）、创建时间、完成时间
- 预设分类（学习/工作/生活/其他）+ 自定义分类（最多 10 个字）
- 首页互斥分组：已逾期 / 今日待办 / 进行中 / 待开始 / 已完成；按状态、按分类筛选
- 逾期自动识别与高亮；Room 本地持久化，重启不丢数据

**本地定时提醒**

- 基于 `AlarmManager` + `BroadcastReceiver` + `NotificationManager`，不依赖第三方库
- 新建/修改/完成/删除任务时自动同步提醒；已完成或提醒时间已过则取消
- 无精确闹钟权限时降级为非精确闹钟并在编辑页提示；Android 13+ 申请通知权限
- 开机后与应用启动时自动恢复未触发提醒
- **通知内操作（M8）**：提醒通知提供"完成 / 稍后 10 分钟 / 查看"三个按钮；点击通知正文或"查看"直接进入对应任务详情页（不提供"删除"按钮，避免误触）

**导航（M9）**

- 底部导航栏：左侧"首页"、中间"＋"新建任务、右侧"AI 助手"；编辑页与详情页全屏显示、隐藏底栏

**AI 智能功能（可选增强，不可用时不影响基础功能）**

- **自然语言创建任务**：输入一句话 → AI 解析为可编辑的任务草稿 → 歧义时提示确认 → 用户点击"确认保存"后才写入数据库
- **AI 任务规划**：描述要做的事 → AI 生成带时间段与理由的安排建议 → 用户"采纳"（确认后为每条建议新建任务）或"忽略"；不会自动修改已有任务
- **AI 管理已有任务（M10）**：用一句话修改、完成或删除某一条未完成任务 → AI 返回操作提案（修改项显示"原值 → 新值"）→ 用户点击"确认"后才写库；不做批量操作

---

## 技术栈

| 类别 | 选型 |
|---|---|
| 语言 / 构建 | Kotlin 2.2.10、AGP 9.5.3、Gradle 9.6.0 |
| UI | Jetpack Compose（BOM 2026.02.01）、Material3、Navigation Compose |
| 架构 | MVVM（单 Activity + Navigation Compose），`TodoApplication` 手动装配（不使用 Hilt） |
| 持久化 | Room 2.7.2（KSP），数据库 `todo.db`，当前 version 2 |
| 异步 | Kotlin Coroutines + Flow |
| 提醒 | AlarmManager + BroadcastReceiver + NotificationManager |
| 网络 / JSON（M6 起） | OkHttp 4.12.0、kotlinx-serialization-json 1.8.1 |
| 最低 / 目标 SDK | minSdk 30、targetSdk 37 |

> 实际解析到的依赖版本记录在 [docs/architecture.md](docs/architecture.md) 第 10 节。

---

## 文档索引

| 文档 | 内容 |
|---|---|
| [docs/需求文档.md](docs/需求文档.md) | 产品需求（只读输入） |
| [docs/rules.md](docs/rules.md) | 教学与开发流程规范（六步流程、编码与 Git 规则） |
| [docs/development-plan.md](docs/development-plan.md) | 总路线图：阶段顺序、使用方式、进度追踪、待确认事项 Q1–Q14、最终验收 |
| [docs/architecture.md](docs/architecture.md) | 技术契约：包结构、文件所有权表、数据/仓库/提醒/AI 契约、依赖与权限矩阵、编码规范 |
| [docs/M0-project-structure.md](docs/M0-project-structure.md) | M0 项目初始化与工程认知 |
| [docs/M1-task-model-ui.md](docs/M1-task-model-ui.md) | M1 任务模型与基础 UI |
| [docs/M2-task-crud.md](docs/M2-task-crud.md) | M2 任务创建、编辑、删除 |
| [docs/M3-room-database.md](docs/M3-room-database.md) | M3 Room 数据库与数据持久化 |
| [docs/M4-task-management.md](docs/M4-task-management.md) | M4 任务分类与进度管理 |
| [docs/M5-reminder.md](docs/M5-reminder.md) | M5 Android 定时提醒 |
| [docs/M6-ai-parsing.md](docs/M6-ai-parsing.md) | M6 AI 自然语言创建任务 |
| [docs/M7-ai-planning.md](docs/M7-ai-planning.md) | M7 AI 任务规划与项目整合 |
| [docs/M8-notification-actions.md](docs/M8-notification-actions.md) | M8 通知内操作与提醒闭环 |
| [docs/M9-bottom-navigation.md](docs/M9-bottom-navigation.md) | M9 底部导航栏 |
| [docs/M10-ai-manage-tasks.md](docs/M10-ai-manage-tasks.md) | M10 AI 管理已有任务 |

---

## 开发进度

严格线性推进：`M0 → M1 → M2 → M3 → M4 → M5 → M6 → M7 → M8 → M9 → M10`，上一阶段验收通过后才能开始下一阶段。

| 阶段 | 核心内容 | 状态 |
|---|---|---|
| M0 | 项目初始化与工程认知 | ✅ 已验收 |
| M1 | 任务模型与基础 UI | ✅ 已验收 |
| M2 | 任务创建、编辑、删除 | ✅ 已验收 |
| M3 | Room 数据库与数据持久化 | ✅ 已验收 |
| M4 | 任务分类与进度管理 | ✅ 已验收 |
| M5 | Android 定时提醒 | ✅ 已验收 |
| M6 | AI 自然语言创建任务 | ✅ 已验收 |
| M7 | AI 任务规划与项目整合 | ✅ 已验收 |
| M8 | 通知内操作与提醒闭环 | ✅ 已验收 |
| M9 | 底部导航栏 | ✅ 已验收 |
| M10 | AI 管理已有任务 | 🟨 进行中（功能与测试完成，待提交） |

状态取值：⬜ 未开始 / 🟨 进行中 / ✅ 已验收。每阶段完成后同步更新本表与 [docs/development-plan.md](docs/development-plan.md) 第 6 节。

---

## 如何按文档开发

每次只开发一个阶段，在对话中直接指定阶段即可，例如：

```text
开始 M3
```

推荐提示词模板：

```text
开始 Mx。请先阅读 docs/rules.md、docs/architecture.md、docs/Mx-*.md 和 docs/需求文档.md，
按六步流程推进本阶段；只修改 Mx 文档"涉及文件"中列出的文件，不实现后续阶段功能；
开始前如有"待确认事项"请先向我确认；完成后逐项执行测试清单并填写阶段总结，提交 Git 前先征得我同意。
```

**开发规则要点**

1. 开始阶段前：确认上一阶段已验收；确认本阶段"待确认事项"（Q1–Q14，见 development-plan.md 第 5 节）。
2. 开发中：只改本阶段文档列出的文件；发现需要改其他文件先停下登记说明；不提前实现后续阶段内容。
3. 完成后：测试清单（正常/异常/边界/验收/回归）逐项通过 → 填写阶段文档第 10 节 → 更新进度表与 README → 经用户确认后 `git commit`。

---

## 项目结构（M10 完成后的最终形态）

```text
JustToDo/
├── app/
│   └── src/
│       ├── main/java/com/lyon/todo/
│       │   ├── MainActivity.kt           入口 Activity；申请通知权限；通知点击 taskId 深链（M8）
│       │   ├── TodoApplication.kt        装配中心（数据库、仓库、提醒调度器）
│       │   ├── model/                    Task / Priority / TaskStatus / Category
│       │   ├── data/
│       │   │   ├── TaskRepository.kt     唯一数据入口
│       │   │   ├── local/                Room 实体、DAO、数据库、Converters
│       │   │   └── remote/               AiModels、AiService
│       │   ├── reminder/                 ReminderScheduler、Receiver、NotificationHelper、NotificationActionReceiver（M8）
│       │   ├── ui/
│       │   │   ├── theme/                主题
│       │   │   ├── navigation/           AppNavHost、MainBottomBar（M9）与路由
│       │   │   ├── components/           DateTimeField、PrioritySelector、CategorySelector
│       │   │   ├── home/                 首页：分组、筛选、列表项
│       │   │   ├── editor/               任务编辑页
│       │   │   ├── detail/               任务详情页
│       │   │   └── ai/                   AI 助手页（创建任务 / 任务规划 / 管理任务）
│       │   └── util/                     TimeUtils
│       └── test/java/com/lyon/todo/      单元测试（TimeUtilsTest、AiResponseParserTest、AiManageParserTest）
├── docs/                                 需求、规范、架构与 M0–M10 阶段文档
├── gradle/libs.versions.toml             依赖版本目录
└── README.md
```

> 当前进度：M1–M9 全部验收完成——M1 任务模型与单元测试、M2 任务 CRUD 与导航、M3 Room 数据库持久化、M4 任务分类与进度管理（自定义分类表与 `MIGRATION_1_2`、首页五组互斥分组与状态/分类筛选、详情页三态切换、逾期识别）、M5 本地定时提醒（AlarmManager + 通知、精确闹钟权限、重启恢复）、M6 AI 自然语言创建任务（OpenAI 兼容接口、可编辑确认卡片、确认后才保存）、M7 AI 任务规划与项目整合（规划 Tab、采纳确认弹窗、忽略、Snackbar、release 构建检查）、M8 通知内操作与提醒闭环（完成 / 稍后 10 分钟 / 查看三按钮、通知直达详情）、M9 底部导航栏（首页 / 中间＋ / AI 助手；底栏仅在首页与 AI 页显示；AI 助手成为一级页面）。M10 AI 管理已有任务（管理任务 Tab、操作提案确认卡片、修改 / 完成 / 删除、`UNKNOWN` 协议）已按确认的 Q11–Q14 默认方案完成代码实现与单元测试（`AiManageParserTest` 15 个用例），`assembleDebug` 与 `testDebugUnitTest` 通过，用户设备端功能验证（UPDATE / COMPLETE / UNKNOWN，开发者实测 DELETE）全部通过，待提交后完成最终验收。

---

## 构建与运行

**环境要求**：Android Studio（支持 AGP 9.5.3）、JDK 17+、Android SDK（compileSdk 37）、Android 11（API 30）及以上设备或模拟器。

```bash
# 编译 Debug APK
./gradlew :app:assembleDebug

# 运行单元测试
./gradlew :app:testDebugUnitTest

# 编译 Release APK（仅构建验证，未配置签名）
./gradlew :app:assembleRelease
```

Windows 下使用 `gradlew.bat`。

---

## AI 配置（M6 起）

AI 功能通过 OpenAI 兼容的 Chat Completions 接口调用大模型（DeepSeek、通义千问、OpenAI 等均可）。在项目根目录的 `local.properties` 中追加以下三项（该文件已在 `.gitignore` 中，**不会被提交**）：

```properties
AI_BASE_URL=https://api.deepseek.com/v1
AI_API_KEY=sk-xxxxxxxx
AI_MODEL=deepseek-chat
```

- `AI_BASE_URL` 需包含版本路径（如 `/v1`），代码会追加 `/chat/completions`。
- 修改配置后需要重新 Sync / 构建，配置在编译期写入 `BuildConfig`。
- 未配置或服务不可用时，AI 页会给出明确提示并提供"手动创建任务"入口，其余功能不受影响。
- 注意：写入 `BuildConfig` 的密钥可被反编译 APK 提取，仅适用于个人学习项目，不要使用重要密钥。

---

## 权限说明

| 权限 | 引入阶段 | 用途 |
|---|---|---|
| `POST_NOTIFICATIONS` | M5 | Android 13+ 展示提醒通知（运行时申请，拒绝后不阻塞使用） |
| `SCHEDULE_EXACT_ALARM` | M5 | Android 12+ 精确闹钟（特殊权限；未授予时降级为非精确闹钟并提示） |
| `RECEIVE_BOOT_COMPLETED` | M5 | 设备重启后恢复未触发的提醒 |
| `INTERNET` | M6 | 调用大模型 API |

---

## 已知限制与不做范围

- 自定义分类不支持删除、重命名、排序。
- 提醒不支持重复、自定义稍后时长（固定 10 分钟）、自定义铃声、通知内"删除"按钮（删除仍在详情页操作）。
- 应用被强制停止或覆盖安装后系统会清空闹钟，需重新打开应用（自动重排）才恢复；修改系统时区后需重新打开应用或重启才按新时区重算。
- AI 为单轮调用：不支持多轮对话、流式输出、设置页切换服务商；规划建议不支持拖拽微调；采纳中途失败不回滚已创建任务。
- AI 管理已有任务（M10）一次只操作一条未完成任务，不支持批量、多轮追问与候选点选；无论 AI 给出什么操作，都只在用户确认后才写库。
- 不做统计报表、日历/甘特图视图、多维度分析、删除撤销。
- Release 构建未配置签名、未开启代码混淆。

---

## Git 约定

- 未经用户确认不执行 `git commit` / `git push`。
- 每阶段验收后一条提交，提交信息见 [docs/development-plan.md](docs/development-plan.md) 第 8 节；建议同时打标签 `m0` … `m10`，M7 完成后打 `v1.0`。
- 仓库已初始化并关联远端 `origin/main`（初始提交 `6c23997`）；每阶段验收后一条提交，需用户确认后执行。

# M0 · 项目初始化与工程认知（project-structure）

> 前置里程碑：无 ｜ 后续里程碑：M1 ｜ 文档状态：已验收（2026-12-19）
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md`

---

## 0. 一页速览

- **一句话目标**：确认工程能构建、能运行，并能说清每个工程文件的作用，为后续阶段建立包结构共识。
- **前置条件**：本机已有 Android Studio、Android SDK（`local.properties` 已配置）、可用模拟器或真机。
- **交付物**：可运行的工程；一个替换掉模板 Greeting 的最小启动页；对 Gradle / Manifest / Compose 入口的清晰认知；Git 仓库初始化（经用户确认）。
- **不做什么**：不写任务模型、不写 ViewModel、不加任何依赖、不做导航。

---

## 1. 开发目标

### 1.1 要解决的问题

1. 模板工程目前能打开，但还不确定"构建 → 安装 → 运行"整条链路是否正常。
2. 工程里有 `settings.gradle.kts`、`build.gradle.kts`、`libs.versions.toml`、`AndroidManifest.xml`、`res/` 等文件，需要知道各自职责，后续阶段才能"改对地方"。
3. 后续阶段代码放哪里、怎么分层，需要在动手前先达成一致（见 `architecture.md` 第 3 节）。
4. 当前目录不是 Git 仓库，需要建立版本管理起点。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F0-1 | 执行 Debug 构建，确认 `BUILD SUCCESSFUL` |
| F0-2 | 在模拟器或真机上安装并启动应用 |
| F0-3 | 逐文件讲解工程结构与关键配置（只读，不改） |
| F0-4 | 把 `MainActivity` 中的模板 Greeting 替换为最小启动页（居中显示 "JustToDo" 与一行副标题） |
| F0-5 | 理解并确认 `architecture.md` 中的包结构蓝图 |
| F0-6 | 初始化 Git 仓库并完成首次提交（需用户确认） |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 修改 | `app/src/main/java/com/lyon/todo/MainActivity.kt`（替换模板 Greeting） |
| 只读讲解 | `settings.gradle.kts`、`build.gradle.kts`、`app/build.gradle.kts`、`gradle/libs.versions.toml`、`gradle.properties`、`gradle/wrapper/gradle-wrapper.properties`、`gradle/gradle-daemon-jvm.properties`、`app/src/main/AndroidManifest.xml`、`app/src/main/res/**`、`ui/theme/*`、`.gitignore` |
| 文档 | `README.md`、`docs/*`（已存在，本阶段不改） |

### 1.4 本阶段不涉及

- 不创建 `model/`、`data/`、`ui/home/` 等任何业务包与文件（蓝图写在文档里，目录在首次需要文件时由对应阶段创建）。
- 不引入任何依赖、插件、权限。
- 不修改 `applicationId`、`namespace`、`minSdk`、`targetSdk`、Compose / Kotlin / AGP 版本。
- 不写任务相关代码、不做导航、不碰数据库。

---

## 2. 技术概念讲解清单（按 rules.md 第二步展开）

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| Android 工程与 Gradle 多模块结构 | 了解代码如何被编译成 APK | 根工程 + `:app` 模块 |
| `settings.gradle.kts` | 声明插件仓库、依赖仓库、包含哪些模块 | 决定 `:app` 被纳入构建 |
| 版本目录 `gradle/libs.versions.toml` | 统一管理依赖版本 | 后续所有新增依赖都在这里登记 |
| `build.gradle.kts`（根 / app） | 根：声明插件；app：Android 配置与依赖 | 配置 `namespace`、SDK 版本、`compose = true`、依赖列表 |
| Gradle Wrapper（`gradlew` / `gradlew.bat`） | 固定 Gradle 版本，保证团队/机器一致 | 命令行构建入口 |
| `AndroidManifest.xml` | 声明应用组件、权限、Application 类 | `MainActivity` 是 LAUNCHER；M2 加 Application，M5 加权限/Receiver，M6 加 INTERNET |
| `res/` 资源与 `R` 类 | 图标、字符串、主题、备份规则等 | `strings.xml` 的 `app_name`、`Theme.ToDo` |
| Compose 入口三件套 | 理解 UI 如何启动与刷新 | `ComponentActivity` → `setContent` → `@Composable` → `ToDoTheme` |
| 声明式 UI 与重组（recomposition） | 后续所有页面的基础心智模型 | `Text` 等界面由状态驱动 |
| `@Preview` | 不运行应用也能预览 Composable | 每个页面组件都可加 Preview |
| 构建变体与常用 Gradle 任务 | 知道怎么编译、装到设备、跑测试 | `assembleDebug`、`installDebug`、`testDebugUnitTest` |

**讲解节奏建议**：先讲工程结构导览（F0-3）→ 再讲 Compose 入口（F0-4 前）→ 最后讲构建任务与运行（F0-1/F0-2 可最先操作验证）。每次只展开 1–2 个概念。

---

## 3. 前置契约

无。初始状态（已确认存在）：

- `namespace` / `applicationId` = `com.lyon.todo`；`minSdk = 30`，`targetSdk = 37`，`compileSdk = 37`
- Kotlin `2.2.10`，AGP `9.5.3`，Gradle `9.6.0`，Compose BOM `2026.02.01`
- 主题：`com.lyon.todo.ui.theme.ToDoTheme`（Material 3，支持深色与动态取色）
- `MainActivity` 当前显示模板 `Greeting("Android")`
- 测试模板：`ExampleUnitTest.kt`、`ExampleInstrumentedTest.kt`（保留，后续可删）

---

## 4. 本阶段产出契约（后续阶段依赖）

| 产出 | 内容 |
|---|---|
| 可运行工程 | `./gradlew :app:assembleDebug` 成功；应用可启动 |
| 入口约定 | `MainActivity` 仍为唯一 LAUNCHER Activity；`setContent { ToDoTheme { ... } }` 结构保留 |
| 包结构蓝图 | 以 `architecture.md` 第 3 节为准（本阶段不创建目录） |
| 依赖基线 | 不新增任何依赖；版本目录保持原样 |

---

## 5. 详细任务分解

### 5.1 构建与运行验证（F0-1 / F0-2）

- **操作**：
  1. Android Studio 打开项目，等待 Gradle Sync 完成，确认无红色报错。
  2. 命令行执行 `./gradlew :app:assembleDebug`（Windows Git Bash）或 `gradlew.bat :app:assembleDebug`（cmd）。
  3. 启动模拟器/连接真机，执行 `./gradlew :app:installDebug` 或在 Android Studio 点 Run。
- **讲解要点**：Gradle Sync 在做什么；`local.properties` 里的 `sdk.dir` 为什么不能提交；APK 输出位置 `app/build/outputs/apk/debug/`。
- **小步验收**：终端出现 `BUILD SUCCESSFUL`；应用启动后显示 "Hello Android!"。

### 5.2 工程文件导览（F0-3，只读）

按以下顺序讲解每个文件"是什么 / 什么时候会被改到"：

| 文件 | 作用 | 后续哪个阶段会改它 |
|---|---|---|
| `settings.gradle.kts` | 插件与依赖仓库、`include(":app")` | 一般不改 |
| `gradle/libs.versions.toml` | 版本目录：versions / libraries / plugins | M1、M2、M3、M6 |
| `build.gradle.kts`（根） | 声明插件（`apply false`） | M3、M6（新增插件别名） |
| `app/build.gradle.kts` | Android 配置 + 依赖 | M1、M2、M3、M6 |
| `gradle.properties` | JVM 参数、并行/缓存开关 | 一般不改 |
| `gradle/wrapper/*` | Gradle 版本固定 | 不手动改 |
| `gradle/gradle-daemon-jvm.properties` | Gradle 守护进程 JDK 要求 | 不手动改 |
| `AndroidManifest.xml` | 组件、权限、Application | M2、M5、M6 |
| `res/values/strings.xml` | `app_name` 等系统级文本 | 一般不改 |
| `res/values/themes.xml` | Activity 启动主题（NoActionBar） | 一般不改 |
| `ui/theme/*` | Compose 颜色、字体、`ToDoTheme` | 不随意改 |
| `.gitignore` | 排除 `build/`、`.gradle/`、`local.properties` 等 | 一般不改 |
| `app/src/test`、`app/src/androidTest` | 本地单测 / 仪器测试 | M1 新增单测，M2 起可选 |

- **小步验收**：用户能回答"新增一个依赖要改哪两个文件"（`libs.versions.toml` + `app/build.gradle.kts`）。

### 5.3 最小启动页（F0-4）

- **文件**：`app/src/main/java/com/lyon/todo/MainActivity.kt`
- **改动**：
  - 删除模板 `Greeting` 与 `GreetingPreview`。
  - 新建 `@Composable private fun StartScreen(modifier: Modifier = Modifier)`：`Scaffold` 内放一个居中的 `Column`（`Modifier.fillMaxSize()`，水平/垂直居中），包含两行 `Text`：
    - 主标题 "JustToDo"（`MaterialTheme.typography.headlineMedium`）
    - 副标题 "工程初始化完成"（`MaterialTheme.typography.bodyMedium`，颜色 `MaterialTheme.colorScheme.onSurfaceVariant`）
  - `MainActivity.onCreate`：`enableEdgeToEdge()`；`setContent { ToDoTheme { StartScreen() } }`。
  - 添加一个 `@Preview(showBackground = true)` 预览。
- **讲解要点**：`Modifier` 的链式调用与顺序；`Column` 的 `horizontalAlignment` / `verticalArrangement`；`Scaffold` 的 `innerPadding` 为什么必须消费（`Modifier.padding(innerPadding)` 或 `contentWindowInsets`）；`MaterialTheme.typography/colorScheme` 的作用；`@Composable` 函数为什么是普通函数（可预览、可复用）。
- **小步验收**：运行应用看到居中两行文字；预览正常；深色模式下文字颜色正常。

### 5.4 包结构蓝图确认（F0-5）

- 与用户一起过一遍 `architecture.md` 第 3 节与 3.1 文件所有权表，确认：
  - 每个后续阶段新建哪些文件、放在哪个包；
  - "为什么本阶段不先建空目录"（空目录不会进 Git，目录随首次创建文件自然出现）。
- **小步验收**：用户能说出 M1 会创建哪些文件、M3 会改哪些文件。

### 5.5 Git 初始化（F0-6，需用户确认后执行）

- **操作**（由用户确认后执行，AI 不擅自执行）：
  1. `git init`
  2. 检查 `git status`：确认 `local.properties`、`build/`、`.gradle/`、`.idea/` 被忽略（`.idea/workspace.xml` 等已在 `.gitignore`）。
  3. `git add .` → 用下方 Commit Message 提交。
- **Commit Message 建议**：`chore: M0 verify project setup and document engineering structure`
- **小步验收**：`git log --oneline` 有一条初始提交；`git status` 干净。

---

## 6. 测试与验收清单

### 6.1 正常情况
- [ ] `./gradlew :app:assembleDebug` 输出 `BUILD SUCCESSFUL`
- [ ] 应用在模拟器/真机启动，显示 "JustToDo" 与 "工程初始化完成"
- [ ] Android Studio 中 `StartScreen` 的 Preview 正常渲染

### 6.2 异常情况
- [ ] 未启动模拟器时 `installDebug` 的报错信息能看懂（`No connected devices`），启动后可正常安装
- [ ] 故意把 `StartScreen` 里一个字符串写错语法 → 构建失败并读懂报错位置 → 改回（理解编译期检查）

### 6.3 边界情况
- [ ] 系统深色模式切换后，启动页文字仍清晰可见
- [ ] 横竖屏切换不崩溃（状态无需保留）

### 6.4 验收标准（全部勾选才算 M0 完成）
- [ ] F0-1 ~ F0-6 全部完成
- [ ] 未新增任何依赖、权限、业务代码
- [ ] `architecture.md` 包结构蓝图已与用户确认
- [ ] Git 初始提交完成（或用户明确表示稍后自行提交）

### 6.5 回归检查
- [ ] 无（首个阶段）

---

## 7. 易错点与常见问题

1. **把 `local.properties` 提交到 Git**：里面有本机 SDK 路径，已在 `.gitignore`，不要 `git add -f`。
2. **在错误的 `build.gradle.kts` 里加依赖**：根文件只声明插件；依赖加在 `app/build.gradle.kts`。
3. **直接改 `gradle-wrapper.properties` 或手写依赖版本号**：版本统一走 `libs.versions.toml`。
4. **忘记 `Modifier.padding(innerPadding)`**：Scaffold 内容会被系统栏遮挡。
5. **Gradle Sync 用了不兼容的 JDK**：以 Android Studio 提示与 `gradle-daemon-jvm.properties` 为准，不随意改。
6. **Windows 下命令写法**：Git Bash 用 `./gradlew`，cmd/PowerShell 用 `gradlew.bat`。

---

## 8. 本阶段禁止事项

- 不引入任何依赖、插件、权限、Application 类。
- 不创建任务模型、ViewModel、Repository、导航、数据库、提醒、AI 相关文件。
- 不修改 SDK 版本、包名、主题文件。
- 不删除模板测试文件（留待后续阶段处理）。
- 未经用户确认不执行 `git init` / `git commit`。

---

## 9. 学习检查问题（导师按 rules.md 第四步提问）

1. `settings.gradle.kts`、根 `build.gradle.kts`、`app/build.gradle.kts` 三者各自负责什么？
2. 如果要在项目里加一个新依赖，需要改哪几个文件？`libs.versions.toml` 的 `[versions]` / `[libraries]` / `[plugins]` 分别放什么？
3. `AndroidManifest.xml` 里的 `<intent-filter>`（MAIN + LAUNCHER）决定了什么？
4. `setContent { ToDoTheme { StartScreen() } }` 这行代码执行后，界面是怎样被"画"出来的？
5. `Scaffold` 的 `innerPadding` 如果不使用会发生什么？
6. `@Preview` 和真正运行应用有什么区别？为什么 Composable 能单独预览？

---

## 10. 阶段总结与存档（完成时填写）

```
### M0 阶段总结
- 完成的功能：
  - F0-1 `./gradlew :app:assembleDebug` 输出 BUILD SUCCESSFUL
  - F0-2 在 Pixel_6 模拟器（Android 14 / API 34）上 `installDebug` 并启动，显示 "JustToDo" 与 "工程初始化完成"
  - F0-3 完成工程文件导览讲解（Gradle 三文件、版本目录、Manifest、res、theme、wrapper）
  - F0-4 `MainActivity.kt` 模板 Greeting 替换为 `StartScreen`（Scaffold + 居中 Column + 两行 Text + Preview）
  - F0-5 确认 architecture.md 第 3 节包结构蓝图与文件所有权表
  - F0-6 仓库已存在（初始提交 6c23997 "first commit" 已推送 origin/main）；M0 变更已验收，由用户手动提交
- 新增文件：无
- 修改文件：MainActivity.kt
- 核心技术知识：Gradle 多模块与版本目录、Manifest 与资源、Compose 入口三件套、声明式 UI 与重组、Modifier 链式顺序、Scaffold innerPadding、@Preview、构建任务
- 重要执行流程：MainActivity.onCreate → enableEdgeToEdge → setContent → ToDoTheme → StartScreen → Scaffold → Column（水平/垂直居中）→ 两行 Text
- 已知问题：无（模板测试文件按要求保留；模拟器 API 34 低于 targetSdk 37，仅用于运行验证）
- Git Commit：chore: M0 verify project setup and document engineering structure
- 下一阶段目标：M1 任务模型与基础 UI（Task/Priority/TaskStatus/Category、TimeUtils、HomeScreen 示例列表）
```

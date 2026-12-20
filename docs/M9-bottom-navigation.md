# M9 · 底部导航栏（bottom-navigation）

> 前置里程碑：M8 ｜ 后续里程碑：M10 ｜ 文档状态：进行中（代码完成，待设备测试）
> 对应规范：`docs/rules.md` 六步流程；技术契约：`docs/architecture.md` 第 3、7.1、8 节

---

## 0. 一页速览

- **一句话目标**：给应用加一条底部导航栏——左"首页"、中间"＋"新建任务、右"AI 助手"，首页与 AI 助手成为并列的一级页面，新建任务入口从首页右下角 FAB 上移到全局底栏中央。
- **前置条件**：M8 已验收；通知内操作与通知点击直达详情正常。
- **交付物**：`ui/navigation/MainBottomBar.kt`；`AppNavHost` 外层 `Scaffold` + 底栏显隐 + Tab 切换；`HomeScreen` 去掉 FAB 与"AI 助手"顶部按钮；`AiAssistantScreen` 去掉返回箭头并改为保存后回首页；`AiViewModel.consumeSaved()`。
- **不做什么**：不新增页面/路由/Tab；不引入 `material-icons-extended`；不改编辑页、详情页的顶部返回栏；不做"我的/设置/统计"等新栏目；不改数据库、提醒、AI 服务层（M10 再做 AI 管理任务）。

---

## ⚠ 开始前必须确认的事项（对应 development-plan.md Q9、Q10）

| 编号 | 问题 | 本文档默认方案 |
|---|---|---|
| Q9 | 底栏结构与编辑页/详情页的显示规则、保存/取消后的去向？ | 底栏 3 项：**首页**（Tab）、**中间圆形 FAB"＋"**（不是 Tab，点击进入新建任务页）、**AI 助手**（Tab）；底栏**只在首页与 AI 助手两个一级页面显示**，编辑页、详情页全屏显示且隐藏底栏；保存/取消/返回后回到**发起页面**（首页点"＋"回首页；AI 页"手动创建"回 AI 页；详情页点"编辑"回详情页） |
| Q10 | AI 助手 Tab 的图标选哪个（不引入 `material-icons-extended`）？ | `Icons.Default.Star`（`material-icons-core` 自带）。首页用 `Icons.Default.Home`，中间按钮用 `Icons.Default.Add` |

> 用户确认后再开始编码；若变更底栏结构或用其他 Tab，先更新 `architecture.md` 第 7.1 节与本文档。

---

## 1. 开发目标

### 1.1 要解决的问题

1. 目前"首页"和"AI 助手"是两个平级入口：首页右上角是文字按钮"AI 助手"，AI 页左上角是返回箭头——用户会误以为 AI 是首页的子页面，且从 AI 返回首页要多一步。
2. 新建任务是最高频操作，现在只放在首页右下角 FAB；在 AI 页需要点"返回 → FAB"或"手动创建"两条不同路径 → 底栏中央统一"＋"，任意一级页面一步新建。
3. 编辑页/详情页是"二级沉浸页"，保留顶部返回箭头、不显示底栏 → 需要明确底栏在哪里显示、在哪些页面隐藏。
4. AI 页上原有的 `saved` 一次性标记在改为常驻 Tab 后会引发重复导航问题（Tab 切换使用 `restoreState = true`，返回状态不会重建 ViewModel）→ 需要 `consumeSaved()` 显式消费。

### 1.2 功能清单

| 编号 | 内容 |
|---|---|
| F9-1 | 新增 `ui/navigation/MainBottomBar.kt`：`MainBottomBar(currentRoute, onHomeClick, onAddClick, onAiClick, modifier)`；Material3 `NavigationBar` + 2 个 `NavigationBarItem`（首页 `Icons.Default.Home` / AI 助手 `Icons.Default.Star`）+ 中间 `Box(Modifier.weight(1f))` 内的 `FloatingActionButton`（`Icons.Default.Add`，内容描述"新建任务"） |
| F9-2 | `AppNavHost`：外层 `Scaffold`（`contentWindowInsets = WindowInsets(0, 0, 0, 0)`，`bottomBar` 仅在 `HOME`/`AI` 显示 `MainBottomBar`）；`NavHost` 加 `Modifier.padding(innerPadding)`；新增私有 `navigateToTab(route)`；保持 M8 的 `pendingTaskId` 参数与深链逻辑不变 |
| F9-3 | `HomeScreen`：移除 `onAddTask`、`onOpenAi` 参数、右上角"AI 助手"文字按钮与右下角 FAB；签名改为 `HomeScreen(onTaskClick, modifier, viewModel)`；页面内其余功能（筛选、分组、分类管理、状态切换）不变 |
| F9-4 | `AiAssistantScreen`：作为一级页面去掉 TopAppBar 返回箭头与 `onBack` 参数；签名改为 `AiAssistantScreen(onManualCreate, onSaved, modifier, viewModel)`；`LaunchedEffect(uiState.saved)` 改为消费后调用 `onSaved()` |
| F9-5 | `AiViewModel`：追加 `fun consumeSaved()` |
| F9-6 | 文档同步：`architecture.md` 第 3/3.1/7.1/8/9 节、`development-plan.md`、`README.md` |

### 1.3 涉及文件

| 操作 | 文件 |
|---|---|
| 新增 | `ui/navigation/MainBottomBar.kt` |
| 修改 | `ui/navigation/AppNavHost.kt`（外层 Scaffold、底栏显隐、Tab 切换；路由表与 M8 深链参数不变） |
| 修改 | `ui/home/HomeScreen.kt`（只删除 FAB 与顶部 AI 按钮，调整签名） |
| 修改 | `ui/ai/AiAssistantScreen.kt`（只删除返回箭头，改 `onBack`→`onSaved`，`LaunchedEffect` 消费 `saved`） |
| 修改 | `ui/ai/AiViewModel.kt`（只追加 `consumeSaved()`） |
| 修改 | `docs/architecture.md`、`docs/development-plan.md`、`README.md` |
| 只读 | 其余全部代码（`HomeViewModel`、`HomeContent` 内部逻辑、`TaskEditorScreen`、`TaskDetailScreen`、`TaskGroup`、所有数据/提醒层、`MainActivity`、Gradle、Manifest） |

### 1.4 本阶段不涉及

- 不新增依赖（尤其**不引入** `material-icons-extended`）、权限、数据库版本、路由名、页面。
- 不修改 `MainActivity`、`AndroidManifest.xml`、`TaskRepository`、`ReminderScheduler`、`NotificationHelper` 等 M8 文件。
- 不修改 `AiViewModel` 既有状态字段与函数（`consumeSaved` 为纯追加）；不新增 AI Tab（M10 再加）。
- 不修改 `HomeViewModel`、`HomeContent` 的列表/筛选/分组/分类管理逻辑；不修改编辑页与详情页（保留各自 TopAppBar 返回箭头与底部按钮布局）。
- 不做底栏徽标（Badge）、未读角标、底栏动画扩展、横屏/平板 NavigationRail。
- 不做 AI 管理已有任务（M10）。

---

## 2. 技术概念讲解清单

| 概念 | 为什么需要 | 在本项目中的作用 |
|---|---|---|
| Material3 `NavigationBar` / `NavigationBarItem` | 提供标准底部导航外观、选中指示与无障碍语义 | 首页、AI 助手两个 Tab |
| `RowScope` 内容槽 | `NavigationBar` 的 `content` 是 `RowScope`，可以混排 `NavigationBarItem` 与任意内容 | 中间槽放 `Box(Modifier.weight(1f))` + `FloatingActionButton`，形成"左 Tab-中 ＋-右 Tab" |
| `currentBackStackEntryAsState()` | 需要在导航变化时决定底栏显隐与选中项 | `val backStackEntry by navController.currentBackStackEntryAsState()`，读取 `destination.route` |
| 外层 Scaffold 与内层 Scaffold 的 insets 叠加 | 每个页面自己有 `Scaffold` + `TopAppBar`（处理状态栏 inset）；外层再加底栏 Scaffold 时若默认处理系统栏 inset，顶部会出现双倍留白 | 外层 `Scaffold` 设 `contentWindowInsets = WindowInsets(0, 0, 0, 0)`，只让 `bottomBar` 自己处理导航栏 inset；内容只吃 `innerPadding` |
| Tab 切换的 `popUpTo(HOME) { saveState = true }` + `launchSingleTop = true` + `restoreState = true` | 避免反复点 Tab 把页面无限压栈，并保留 Tab 内状态（筛选条件、输入框、草稿） | `navigateToTab(route)`：首页↔AI 助手互切 |
| `restoreState` 与 ViewModel 复用 | 切回 AI 页时 `AiViewModel` 不重建、状态保留；`saved` 若仍是 `true` 会再次触发导航 | 用 `consumeSaved()` 消费一次性标记 |
| 一级页面 vs 二级页面 | 底栏只属于一级页面 | HOME、AI 显示底栏；EDITOR、DETAIL 隐藏底栏、保留顶部返回 |
| `WindowInsets`（`androidx.compose.foundation.layout.WindowInsets`） | 关闭外层 Scaffold 的默认 inset 处理 | `contentWindowInsets = WindowInsets(0, 0, 0, 0)` |

---

## 3. 前置契约（M1–M8 产出，不得破坏）

- 路由名与参数不变：`Routes.HOME`、`Routes.AI`、`Routes.EDITOR`（`taskId` 默认 `-1L`）、`Routes.DETAIL`（`taskId`）；`Routes.editor(id)`、`Routes.detail(id)` 不变。
- `AppNavHost` 的 M8 参数 `pendingTaskId: Long? = null`、`onPendingTaskHandled: () -> Unit = {}` 与通知深链的 `LaunchedEffect` 逻辑保留（外层套 Scaffold 后仍能导航到详情）。
- `AiViewModel` 既有状态字段与函数签名、AI 任务创建（创建成功 `saved = true`）与规划（采纳/忽略）行为不变；`AiAssistantScreen` 的 `onManualCreate` 仍进入新建任务页。
- `HomeViewModel` 与首页筛选/分组/状态切换/分类管理/删除分类确认对话框行为不变；`HomeScreen` 不含任何数据或提醒逻辑。
- `TaskEditorScreen`、`TaskDetailScreen` 的 `onBack`/`onEdit` 回调与顶部返回箭头不变。
- 不引入 `material-icons-extended`（`architecture.md` 7.4）；只使用 `material-icons-core` 的 `Icons.Default.Home`、`Add`、`Star`。

---

## 4. 本阶段产出契约（冻结）

### 4.1 `ui/navigation/MainBottomBar.kt`（新增）

```kotlin
@Composable
fun MainBottomBar(
    currentRoute: String?,
    onHomeClick: () -> Unit,
    onAddClick: () -> Unit,
    onAiClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(modifier = modifier) {
        NavigationBarItem(
            selected = currentRoute == Routes.HOME,
            onClick = onHomeClick,
            icon = { Icon(Icons.Default.Home, contentDescription = "首页") },
            label = { Text("首页") }
        )
        // 只用 weight 分宽度：不要加 fillMaxHeight()。Scaffold 的 bottomBar 槽位以整屏为
        // 最大高度约束测量子项，fillMaxHeight() 会把底栏撑满全屏（图标被垂直居中到屏幕中部）。
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center
        ) {
            FloatingActionButton(onClick = onAddClick) {
                Icon(Icons.Default.Add, contentDescription = "新建任务")
            }
        }
        NavigationBarItem(
            selected = currentRoute == Routes.AI,
            onClick = onAiClick,
            icon = { Icon(Icons.Default.Star, contentDescription = "AI 助手") },
            label = { Text("AI 助手") }
        )
    }
}
```
- 中间 FAB 不是 Tab：不显示选中指示、`currentRoute` 不影响它。
- FAB 默认尺寸 56dp，位于 80dp 高 `NavigationBar` 的垂直居中位置；可与上方内容轻微重叠的视觉效果可接受（不额外做 `offset`）。

### 4.2 `ui/navigation/AppNavHost.kt`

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

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute == Routes.HOME || currentRoute == Routes.AI

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                MainBottomBar(
                    currentRoute = currentRoute,
                    onHomeClick = { navigateToTab(Routes.HOME) },
                    onAddClick = { navController.navigate(Routes.editor()) },
                    onAiClick = { navigateToTab(Routes.AI) }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    onTaskClick = { id -> navController.navigate(Routes.detail(id)) }
                )
            }
            composable(Routes.AI) {
                AiAssistantScreen(
                    onManualCreate = { navController.navigate(Routes.editor()) },
                    onSaved = { navigateToTab(Routes.HOME) }
                )
            }
            composable(
                route = Routes.EDITOR,
                arguments = listOf(navArgument("taskId") { type = NavType.LongType; defaultValue = -1L })
            ) {
                TaskEditorScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = Routes.DETAIL,
                arguments = listOf(navArgument("taskId") { type = NavType.LongType })
            ) {
                TaskDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { id -> navController.navigate(Routes.editor(id)) }
                )
            }
        }
    }
}
```
- `currentRoute` 对 `detail/{taskId}` 等带参路由取到的是路由模板字符串，与 `Routes.HOME`/`Routes.AI` 不相等 → 详情/编辑页自动隐藏底栏。
- 首次进入时 `backStackEntry` 可能短暂为 `null` → `showBottomBar` 为 `false`，底栏晚一帧出现即可，不做特殊处理。
- `navigateToTab` 是 `AppNavHost` 内的局部函数，不对外暴露。

### 4.3 `ui/home/HomeScreen.kt`

```kotlin
@Composable
fun HomeScreen(
    onTaskClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = viewModel()
)
```
- `HomeContent` 同步删除 `onAddTask`、`onOpenAi` 参数。
- 删除 `TopAppBar` 的 `actions`（"AI 助手" 文字按钮）与 `Scaffold` 的 `floatingActionButton`。
- 保留首页自己的 `Scaffold` + `TopAppBar(title = { Text("我的任务") })`（承载状态栏 inset），保留全部筛选栏、分组列表、分类管理对话框与 Snackbar 行为。
- 若文件内有 `@Preview`，同步更新为 `HomeContent` 新签名。

### 4.4 `ui/ai/AiAssistantScreen.kt`

```kotlin
@Composable
fun AiAssistantScreen(
    onManualCreate: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AiViewModel = viewModel()
)
```
- `TopAppBar` 删除 `navigationIcon`（返回箭头）及 `onBack` 参数；标题"AI 助手"保留。
- 保存成功的一次性事件改为：
  ```kotlin
  LaunchedEffect(uiState.saved) {
      if (uiState.saved) {
          viewModel.consumeSaved()
          onSaved()
      }
  }
  ```
- 其余（未配置卡片、`TabRow`、`CreateTaskTab`、`PlanTab`、Snackbar `message` + `consumeMessage()`）不变。

### 4.5 `ui/ai/AiViewModel.kt` 追加

```kotlin
fun consumeSaved() = _uiState.update { it.copy(saved = false) }
```
- 不改动 `saveDraft()` 的语义（保存成功后 `saved = true`）；消费由界面层负责。

---

## 5. 详细任务分解

### 5.1 底栏组件（F9-1）
- 新建 `MainBottomBar.kt`；先单独写 `@Preview` 或用现有页面验证布局。
- **讲解要点**：`NavigationBar` 的 `content: @Composable RowScope.() -> Unit` 为什么能放自定义 `Box`；`Modifier.weight(1f)` 只有 `RowScope` 才可用；中间 FAB 与左右 Tab 的视觉对齐。
- **验收**：底栏显示"首页 / ＋ / AI 助手"三项；当前 Tab 有选中指示；点击回调分别触发。

### 5.2 AppNavHost 外层 Scaffold 与 Tab 切换（F9-2）
- 按 4.2 改写 `AppNavHost`；确认 M8 深链逻辑在新结构下仍工作。
- **讲解要点**：为什么外层 Scaffold 要 `contentWindowInsets = WindowInsets(0, 0, 0, 0)`（内层页面自带 TopAppBar 处理状态栏；若外层也加顶部 inset 会出现双倍空白）；`innerPadding` 只应加到 `NavHost` 上；`popUpTo(HOME){saveState}` + `restoreState` 如何保存/恢复 Tab 状态与返回栈；`navigateToTab` 在 `HOME` 与 `AI` 之间互切的栈变化。
- **验收**：首页↔AI 切换不堆叠返回栈（AI 页按系统返回键回首页，首页按返回退出）；切回首页/切回 AI 时筛选条件与 AI 输入/草稿保留；"+"/"手动创建"进入编辑页时底栏消失，返回后底栏恢复且回到发起页。

### 5.3 首页精简（F9-3）
- 改 `HomeScreen` 签名并删除 FAB、顶部 AI 按钮及相关导入。
- **讲解要点**：为什么把"新建任务"上移到全局底栏后，首页不应再保留第二个入口（入口唯一、避免误以为 AI 是首页子页）；首页保留自己的 Scaffold 用于 TopAppBar。
- **验收**：首页右上角无"AI 助手"按钮、右下角无 FAB；原有列表/筛选/分组功能回归通过。

### 5.4 AI 页改为一级页面（F9-4 / F9-5）
- 改签名、去返回箭头、`consumeSaved` 消费 `saved` 后回调 `onSaved`。
- **讲解要点**：为什么不能继续用 `LaunchedEffect(uiState.saved) { if (saved) onBack() }`（Tab 页面没有可回退的上一页；且 `restoreState` 复用 ViewModel，`saved` 不清会再次导航）；保存后应回到首页 Tab 查看新任务（`navigateToTab(Routes.HOME)`）。
- **验收**：AI 页无返回箭头；AI 创建任务确认保存后自动回到首页并看到新任务；从 AI 页手动创建保存后回到 AI 页（发起页面）；AI 页规划采纳/忽略正常。

### 5.5 文档与回归（F9-6）
- 更新 `architecture.md`（3 节目录树加 `MainBottomBar.kt`；3.1 文件所有权给相关文件追加 M9；7.1 路由表补充底栏显隐与 Tab 切换约定；第 9 节决策）；`development-plan.md`；`README.md`。
- 跑 `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest`。

---

## 6. 测试与验收清单

### 6.1 正常情况
- [ ] 启动进入首页：底栏显示"首页（选中）/ 中间＋ / AI 助手"，首页右上角无"AI 助手"文字按钮，右下角无 FAB
- [ ] 点底栏"AI 助手" → 进入 AI 助手页，底栏左侧变未选中、右侧选中，AI 页顶部无返回箭头
- [ ] 在 AI 页点系统返回键或手势返回 → 回到首页（而不是退出应用）
- [ ] 在首页点系统返回键 → 退出应用（首页是一级页面）
- [ ] 首页点底栏中间"＋" → 进入新建任务页，底栏隐藏、顶部有返回箭头；保存或取消后回到首页，底栏恢复显示
- [ ] AI 页点"手动创建" → 进入新建任务页，底栏隐藏；保存或取消后回到 **AI 助手页**（发起页面），AI 页原输入/草稿仍在
- [ ] 首页点任务 → 详情页，底栏隐藏、顶部有返回箭头；从详情页点"编辑" → 编辑页，底栏仍隐藏；保存/返回后逐级回到详情页、首页
- [ ] AI 创建任务 Tab 输入描述 → 确认保存 → 自动回到首页且新任务出现在列表中
- [ ] 在首页设置分类/状态筛选或折叠分组，切到 AI 页再切回首页 → 筛选与折叠状态保留
- [ ] 在 AI 页输入一段文字但不保存，切到首页再切回 AI 页 → 输入内容、解析草稿/规划建议保留
- [ ] 连续切换首页 ↔ AI 助手多次 → 不闪退、不重复压栈（每次按返回都只在"AI → 首页 → 退出"两步内）
- [ ] 在 AI 页或首页时点系统通知（M8）→ 进入详情页，底栏隐藏；返回回到进入前的页面且底栏恢复

### 6.2 异常情况
- [ ] 在 AI 页确认保存任务后立刻切到首页 → 只回一次首页，不出现重复导航或闪回
- [ ] 在 AI 页保存任务后、处于首页时旋转屏幕 → 不再次跳到 AI 或重复导航
- [ ] 从 AI 页手动创建任务后不保存直接返回 → 回到 AI 页，不回到首页
- [ ] 未配置 AI 时 AI 页正常显示"未配置"卡片，底栏仍可切换回首页
- [ ] 快速连点底栏"首页"/"AI 助手"/"＋" → 不崩溃、不出现两个编辑页叠加
- [ ] M8 通知冷启动直达详情时（首页尚未稳定显示）→ 正常进入详情，按返回回首页出现底栏

### 6.3 边界情况
- [ ] 深色模式下底栏、FAB、选中指示颜色正常（使用 Material3 主题默认色，不硬编码颜色）
- [ ] 系统字体放大后底栏文字不换行错位（标签为短词"首页""AI 助手"）
- [ ] 手势导航（全面屏）下底栏 FAB 不被系统手势条遮挡（`NavigationBar` 自带导航栏 inset）
- [ ] 首页与 AI 页顶部状态栏区域无多出来的双倍留白（验证外层 `contentWindowInsets = WindowInsets(0,0,0,0)` 生效）
- [ ] 首页列表滚动到底部时最后一条任务不被底栏遮挡（验证 `NavHost` 应用了 `innerPadding`）
- [ ] 详情页/编辑页底部按钮不被系统导航栏遮挡（底栏隐藏后无多余底部留白）
- [ ] AI 页有三个 Tab 时（M10 完成后回归）TabRow 仍正常显示

### 6.4 验收标准（全部勾选才算 M9 完成）
- [ ] F9-1 ~ F9-6 全部完成；Q9、Q10 已与用户确认且实现一致
- [ ] 底栏只在首页与 AI 助手页显示；中间"＋"进入新建任务页
- [ ] `MainBottomBar`、`HomeScreen`、`AiAssistantScreen`、`AiViewModel.consumeSaved` 签名与第 4 节一致
- [ ] 未新增依赖（无 `material-icons-extended`）、权限、路由、数据库变更；`MainActivity`/Manifest/数据层/提醒层未修改
- [ ] `./gradlew :app:assembleDebug` 与 `:app:testDebugUnitTest` 通过

### 6.5 回归检查
- [ ] M8：通知 3 个按钮、"稍后 10 分钟"、点通知/查看直达详情正常；通知冷/热启动进详情正常
- [ ] M7/M6：AI 创建任务（解析确认保存、分类新建、错误重试）、任务规划（采纳/忽略）正常
- [ ] M5/M4/M3/M2/M1：提醒、分组筛选、分类管理、编辑/删除/详情、重启恢复与单元测试正常

---

## 7. 易错点与常见问题

1. **外层 Scaffold 用默认 `contentWindowInsets`**：顶部状态栏 inset 被计算两次（外层 + 内层 TopAppBar），首页/AI 页顶部出现明显多出一截空白 → 必须 `contentWindowInsets = WindowInsets(0, 0, 0, 0)`。
2. **把 `innerPadding` 加在错误层级**：加在 `Scaffold` 外层或忘记加给 `NavHost`，会导致底部列表被底栏遮挡 → `Modifier.padding(innerPadding)` 加在 `NavHost` 上。
3. **Tab 切换用普通 `navigate(route)`**：反复切换会把页面一直压栈，返回键需要按很多次 → 必须 `popUpTo(HOME){saveState=true}; launchSingleTop=true; restoreState=true`。
4. **`restoreState` 后 `saved` 仍为 true**：从 AI 页保存任务回首页，再切回 AI 页（或切回时重组）会再次触发 `onSaved()` 把用户又弹回首页 → 导航前先 `consumeSaved()`。
5. **`LaunchedEffect(uiState.saved)` 内先导航后消费**：重组期间可能重复执行；先消费再回调，且 `LaunchedEffect` key 为 `uiState.saved`。
6. **在 AI 页保存后用 `popBackStack()`**：AI 已是一级页面，栈里下面是首页，`popBackStack` 虽能回首页，但语义上绕开了 Tab 切换的 `saveState`/`restoreState`，容易造成状态不一致 → 统一用 `navigateToTab(Routes.HOME)`。
7. **底栏显示条件写成 `currentRoute != EDITOR && ...`**：以后新增路由会默认显示底栏；用白名单 `currentRoute == Routes.HOME || currentRoute == Routes.AI` 更安全。
8. **`currentBackStackEntryAsState()` 首帧为 null**：不要断言/抛异常，让 `showBottomBar` 为 false 即可。
9. **把中间按钮做成 `NavigationBarItem`**：会出现选中态与标签，不符合"中间是操作按钮不是 Tab"的设计 → 用 `Box(Modifier.weight(1f))` + `FloatingActionButton`。
10. **引入 `material-icons-extended` 找更好看的图标**：依赖体积大且违反 `architecture.md` 7.4；`Home`、`Add`、`Star` 都在 `material-icons-core`。
11. **首页 `HomeContent` 仍保留 `onAddTask`/`onOpenAi` 参数**：会导致预览/调用处编译错误或死代码；同步删除。
12. **`HomeScreen` 连同自己的 Scaffold 一起删除**：会导致 TopAppBar 失去状态栏 inset 处理、顶部内容顶到状态栏下面 → 只删除 FAB 和 actions，保留页面自己的 Scaffold + TopAppBar。
13. **`navigateToTab` 定义成顶层函数并对外公开**：契约里是 `AppNavHost` 内部私有逻辑，不需要暴露。
14. **编辑页从 AI 进入后保存仍调用 AI 原来的 `onBack`**：编辑页 `onBack = { navController.popBackStack() }` 即可回到发起页（栈顶是 editor，下面是 AI），不要改成跳首页。
15. **中间 `Box` 加 `fillMaxHeight()`**：`Scaffold` 的 `bottomBar` 槽位给子项的是"最大高度 = 整屏"约束，`NavigationBar` 内部 `Row` 只有 `defaultMinSize(minHeight = …)` 没有高度上限，`fillMaxHeight()` 会把整个底栏撑成全屏，三个入口被垂直居中到屏幕中间（底栏覆盖全屏）→ 中间 `Box` 只用 `Modifier.weight(1f)` 分宽度，FAB 由 `Row` 的 `verticalAlignment = CenterVertically` 居中。

---

## 8. 本阶段禁止事项

- 不新增依赖（含 `material-icons-extended`）、权限、路由、页面、数据库字段。
- 不修改 `MainActivity`、`AndroidManifest.xml`、`data/*`、`reminder/*`、`TaskEditorScreen.kt`、`TaskDetailScreen.kt`、`HomeViewModel.kt`、`TaskGroup.kt`。
- 不改 `AiViewModel` 既有字段/函数语义；不改 `AiService`/`AiModels`（M10 才改）。
- 不做"我的/设置/统计"等新 Tab；不做底栏徽标、NavigationRail、动画扩展。
- 不在编辑页与详情页显示底栏。
- 不自动执行 `git commit`、`git tag`、`git push`。

---

## 9. 学习检查问题

1. 为什么 `MainBottomBar` 里的 `Box` 可以用 `Modifier.weight(1f)`？`weight` 是哪个作用域（Scope）的扩展？
2. 外层 `Scaffold` 不设置 `contentWindowInsets = WindowInsets(0, 0, 0, 0)` 会出现什么现象？为什么会这样？
3. `popUpTo(Routes.HOME) { saveState = true }`、`launchSingleTop = true`、`restoreState = true` 三者分别解决什么问题？去掉任意一个会发生什么？
4. 为什么 AI 页从"二级页面（有返回箭头）"变成"一级页面（Tab）"后必须把 `onBack` 改成 `onSaved`？
5. 为什么 `restoreState` 会让 `saved` 标记产生重复导航风险？`consumeSaved()` 如何在时序上避免它？
6. 为什么详情页和编辑页的 `currentRoute` 不会等于 `Routes.HOME`/`Routes.AI`？带参数路由在 `destination.route` 中是什么形式？
7. 为什么首页自己的 `Scaffold` 不删，而只删 FAB 与顶部 actions？
8. 从 AI 页"手动创建"进入编辑页，保存后为什么回到 AI 页而不是首页？如果产品要求回首页，需要改哪一处？
9. M9 删除了 `HomeScreen` 的 `onAddTask`、`onOpenAi` 参数，属于修改 M1/M6 的旧契约，应该在哪里登记？需要经过什么流程？

---

## 10. 阶段总结与存档（完成时填写）

```
### M9 阶段总结
- 完成的功能：F9-1 ~ F9-6（代码与构建完成，待设备端功能测试验收）
- 新增文件：ui/navigation/MainBottomBar.kt
- 修改文件：ui/navigation/AppNavHost.kt、ui/home/HomeScreen.kt、ui/ai/AiAssistantScreen.kt、ui/ai/AiViewModel.kt、docs/architecture.md、docs/development-plan.md、README.md、docs/M9-bottom-navigation.md
- 核心技术知识：Material3 NavigationBar + RowScope 中置 FAB；外层 Scaffold 设 `contentWindowInsets = WindowInsets(0, 0, 0, 0)` 避免顶部双倍留白、`innerPadding` 只加在 NavHost 上；Tab 切换 `popUpTo(HOME){saveState=true}` + `launchSingleTop` + `restoreState`；`consumeSaved()` 消费一次性保存标记；底栏按路由白名单（HOME / AI）显隐；仅使用 `material-icons-core`（Home / Add / Star）
- 重要执行流程：首页↔AI `navigateToTab`；"＋"→ `editor()` 保存/取消返回发起页；详情→编辑→详情；AI 保存→`consumeSaved()`→`onSaved`→首页 Tab；通知深链→`detail`（底栏隐藏）→返回原页；`./gradlew.bat :app:assembleDebug :app:testDebugUnitTest` BUILD SUCCESSFUL
- 已知问题：设备端功能测试尚未执行；编译存在两条既有 deprecation 警告（`TabRow`、`Icons.Filled.KeyboardArrowRight`），非 M9 引入。设备测试发现底栏全屏问题（中间 `Box` 的 `fillMaxHeight()` 在 `Scaffold.bottomBar` 整屏高度约束下把 `NavigationBar` 撑满全屏），已移除该修饰符并将此坑记入第 7 节第 15 条
- Git Commit：feat(M9): add bottom navigation bar with center add button（待用户确认后提交）
- 下一阶段目标：M10 AI 管理已有任务（修改 / 完成 / 删除，确认后写库，需先确认 Q11–Q14）
```

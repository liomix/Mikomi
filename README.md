# Mikomi

原生 Android 动漫流媒体 App。18 个模块、单向数据流、类型安全导航，按「一套约定，18 个模块都长一样」搭。

**当前状态**：`:app:assembleDebug` 通过。UI 在按七层链路自下而上补——①~⑤ 已就位，③ 只有一件，⑦ 三页是真的（我的 / 设置 / 主题），其余四页是占位文字。数据层与构建层先于 UI 完成。

---

## 1. 结构

```
Mikomi/
├── build-logic/convention/      # 复合构建：5 个约定插件 + MikomiConfig（不参与打包）
├── gradle/libs.versions.toml    # 版本目录：全工程唯一的坐标来源
├── app/                         # 组装层：Hilt 入口 + NavHost + 底栏 + 日夜擦除
├── core/                        # 共享内核，不含任何业务屏幕
│   ├── common/                  # DataResult / FlowExt
│   ├── model/                   # 纯领域模型：Anime / Episode / WatchProgress / UserSettings
│   ├── network/                 # Retrofit + OkHttp + DTO（只管传输）
│   ├── database/                # Room 实体 / DAO / schemas 迁移基线
│   ├── datastore/               # 用户设置（DataStore Preferences）
│   ├── media/                   # PlaybackController（ExoPlayer 持有）+ MikomiPlayerSurface
│   ├── data/                    # 仓库接口 + OfflineFirst 实现 + DTO 映射
│   ├── designsystem/            # ① 设计令牌，无任何 @Composable 组件
│   ├── component/               # ② 基础通用组件
│   ├── component-pro/           # ③ 业务通用组件
│   └── layout/                  # ④ shell/ 页面外框 + ⑤ 页面骨架（模块根包）
└── feature/                     # 业务特性，互不依赖
    ├── home/ map/ profile/      # 一级页：底栏「首页 / 巡礼 / 我的」
    └── detail/ player/ settings/ # 二级页：无底栏，页内留返回
```

18 = app 1 + core 11 + feature 6。`build-logic` 与 `gradle` 是构建设施，不算模块。

## 2. 依赖只能往一个方向流

```
        app  ─────────────────────────────► 所有 feature
         │                                   │
         └──────────►  core:data  ◄──────────┘
                        │
        ┌───────────────┼───────────────┐
     network        database        datastore
        │               │               │
        └────────►  core:common  ◄──────┘
                        │
                   core:model
```

五条硬规则（review 时只看这五条）：

| # | 规则 | 原因 |
|---|---|---|
| 1 | `feature` 之间不得互相依赖 | 想跳转就回传回调给 app 层，由 app 决定目标 |
| 2 | `core:*` 不得依赖任何 `feature` | 内核不知道业务 |
| 3 | `core:model` 零依赖 | 模型要能在纯 JVM 环境（预览、单测）里跑 |
| 4 | DTO 不外泄 | `*Dto` 只在 `core:network` 内出现，出层前必须映射成 `core:model` |
| 5 | `feature` 不直接依赖 `network / database / datastore` | 只认 `core:data` 暴露的仓库接口 |

> 已知例外：`feature/settings` 直接依赖 `:core:datastore` 并用 `UserSettingsRepository`——设置项目前只有它一家消费，
> 而 `core:data` 还没暴露设置仓库。这是欠账不是设计，接设置相关业务数据时一并收上去（见 §11）。

## 3. UI 链路：七层，只准往下看

```
① core:designsystem        设计令牌：色板、字阶、形状、间距、图标尺寸、动效、玻璃、投影
        ↓
② core:component           基础通用组件：零业务语义
        ↓
③ core:component-pro       业务通用组件：认识 Anime/Episode，可带少量非 UI 逻辑
        ↓
④ core:layout  shell/      页面外框：顶栏、悬浮底栏、沉浸式指示器
        ↓
⑤ core:layout  根包         页面骨架：BaseScreen / GridScreen
        ↓
⑥ feature/*/  shared/      模块私有组件（只有本模块的页面用得上）
        ↓
⑦ feature/*/  XxxScreen    最终页面（拿 ViewModel、拿 Context）
```

④⑤ 在同一个 Gradle 模块里，所以模块级依赖只有 ③→④ 一跳；两者之间的箭头是**拼装顺序**：`shell` 当外框包在外面，骨架决定框里怎么摆。

| 层 | 现有 | 不许出现 | 一句话判定 |
|---|---|---|---|
| ① 设计系统 | `Color` / `Type` / `Shape` / `Spacing` / `IconSize` / `Motion` / `Glass` / `Elevation` / `Theme`（唯一入口） | 任何 `@Composable` 组件 | 换个 App 能原样拿走吗 |
| ② 基础通用 | `Container`（唯一的卡片底）、`Glass`（玻璃面）、`Button`（真毛玻璃按钮：`Glass(Overlay)` 底、主色文字／圆角水波纹、可选前导图标）、`Backdrop`（背景源 `rememberBackdrop` / `backdropSource` / `suppressBackdrop`）、`Avatar`（圆形头像）、`ProgressBar`（进度条 / 滑杆）、`TabBar`（胶囊标签栏，`cornerRadius` 决定液体指示器与外层同心的内缩圆角）、`SearchBox`（搜索框）、`Loading`（加载态）、`EmptyState`（空状态）、`Toast`（提示条）、`LottieIcon` / `LottiePlayback`、`icon/IconSource` + `icon/Icon`（`MikomiIcon`） | `Anime`、`Episode` 这类业务类型 | 完全不懂业务也能用吗 |
| ③ 业务通用 | `RevealOverlay`（日夜擦除，含 `DayNightSwitch` / `RevealAnchor`） | 具体页面的布局决策、导航 | 多个页面都要用、且都得懂业务吗 |
| ④ 页面外框 | `shell/TopBar.kt`：`TopBar`（常规顶栏内容：返回 + 居中标题 + 两个预留槽）与 `BlurredTopBar`（毛玻璃宿主：录内容图层，正文滚进栏下才出现渐进模糊，`bar` 槽位放任意顶栏内容）；`shell/BottomNavigationBar`（悬浮胶囊容器，选中与滑动由 ② 的 `TabBar` 承担） | 具体内容的排版、路由策略 | 只管「外框」不管「内容」吗 |
| ⑤ 页面骨架 | `BaseScreen`（底色 + 顶栏槽位 + 头部槽位 + 内容区，顶栏走 `BlurredTopBar` 并统一按 `safeDrawing` 让位）、`GridScreen`（网格页） | 数据来源、跳转 | 只决定「怎么摆」吗 |
| ⑥ 模块私有 | `feature/map/shared/`：`Indicator`（沉浸态底部指示器）、`MapSearchBox`（顶部搜索面板）、`MapSearchSuggestions`（建议列表）；`feature/profile/shared/`：`ProfileHeader`（头像融挖孔 + 昵称简介 + 顶部裸图标）、`ProfileTabBar`（历史 / 收藏标签栏）、`ProfileGoo`（融合渲染管线）、`HistoryContent` / `CollectContent`（两个标签的内容区，各自带圆角卡片） | 被别的 feature import | 只有这一个页面用得上吗 |
| ⑦ 页面 | `XxxScreen`：页面本体，版面直接写在这里，可以拿 ViewModel / Context | 被别的 feature import、自己决定跳到哪里 | 是不是这一屏本身 |

### 三条禁令

1. **只能往下依赖。** 下层永远不认识上层——设计系统里不出现 `Anime`，业务通用组件里不出现任何页面名。
2. **跨 feature 复用不靠 import，靠下沉。** 两个 feature 都想要同一个组件时，把它往下挪到 ③，而不是让 A 去 import B。
3. **同一份逻辑只有一次归属。** 出现第二个使用方就下沉一层；否则它会以复制粘贴的形式分裂成三份。

### 依赖是怎么串起来的

每个模块只 `api` 下一个邻居，不带斜着连的：

```
core:designsystem ← core:component ← core:component-pro ← core:layout
```

feature 在 **UI 链路上**只写一行 `implementation(":core:layout")`（由 `mikomi.android.feature` 统一加上），因为链上是 `api` 而不是 `implementation`，**一条依赖就拿到 ①~⑤ 整条 UI 链路**。新增 feature、新增组件都不必改别人的 `build.gradle.kts`。

> 例外一：`core:media` 的 `MikomiPlayerSurface` 本质属于 ② 层，但它必须持有 media3 依赖，所以寄居在 `core:media`。
>
> 例外二：组装层直达 `:core:layout`、`:core:component`、`:core:designsystem`、`:core:component-pro`——底栏与顶栏由 app 自己画，日夜擦除要在 app 层取景。路由与返回栈策略也只在这一层，组件本身不认识 `NavController`。

## 4. 主题：一个色相旋钮 + 两种材质 + 一套动效

**色相旋钮。** `Theme(themeMode, hue)` 的 `hue` 是 0..359，所有品牌色按 OKLCH 派生（同参考项目 Pavo 的 `--hue`）。色相只管色，明暗由浅色 / 深色两套明度表负责；错误红这类语义色固定在色相 25，不跟旋钮走——否则「删除」会随色相变绿。OKLCH→sRGB 是手写的一小段转换，色域外直接裁边界，不做 gamut mapping。

不接 Material You：动态取色的优先级高于品牌色，开着它旋钮在 Android 12+ 上就是摆设。

色相走完整条链路：`UserSettings.accentHue` → DataStore（`accent_hue`）→ `AppViewModel.settings` → `Theme(hue = …)`。主题页拖一下滑杆全 App 立即换色，页面之间不需要互相通知。滑杆值域就是 0..359，**不做 360 折回**——两端是环上同一个颜色，但在滑杆上是两个位置，得各站各的。

**一种材质，三种归属。** `Glass` 是薄纱玻璃：半透明底 + 顶部微光 + 1dp 发丝边，不糊背后内容。多透由 `GlassRole` 决定，不是由调用方随手给个数：

| 归属 | alpha 从哪来 | 为什么 |
|---|---|---|
| `Card` | 卡片透明度，可到 0 | 背后是页面底色，字照样读得清 |
| `Bar` | 导航栏透明度，最多透 80% | 总留 0.2 染色把「栏」的形状撑住 |
| `Overlay` | **恒定 0.92，不跟设置** | 背后是海报 / 视频 / 地图，透多少是可读性下界，不是口味 |

卡片与导航栏规则不同，所以是 `GlassSpec.from(cardTransparency, barTransparency)` 而不是一个 alpha；浮层根本不进这条链路（`Glass(role = GlassRole.Overlay)`），因为它和那两个设置不是同一类东西——用户调的是观感，浮层要的是可读。设成常量还有个好处：等真模糊做出来，背后那层被糊掉，这一档才能往下走，而「往下走」是模糊给的对比，不是染色给的。

现在用 `Overlay` 的两处是 `SearchBox` 与 `Toast`：一个不能跟着卡片透没，一个必须压在任何图上都读得清。

**两种厚薄：磨砂玻璃 / 薄纱玻璃。** 「磨砂」= 背后有内容、被柔化；「薄纱」= 只透不糊。
不叫「真 / 假」—— 它俩是同一块材料的两种厚薄，薄纱不是残次品。

磨砂只在 API 31+ 出现，靠一个背景源。 `rememberBackdrop()` 把内容录进一个 `GraphicsLayer`
（`Modifier.backdropSource` 标出来），`Glass` 从这层里取「自己背后那一段」画出来，模糊来自
`layer.renderEffect = BlurEffect(12dp)`。没源、或 API < 31 时自动退回薄纱玻璃，染色从 0.6 回到 0.92 ——
同一块材料的两种厚薄，不是两种风格。卡片（`Container`）不参与：它背后就是页面底色，糊纯色等于没糊。

材质本身：`Glass` 保留半透明底 + 顶部微光 + 1dp 发丝边（颗粒与底部暗边已删除）；`Backdrop` 的默认档是 `BlurRadius` 12dp、`Saturation` 1.3、`TintFactor` 0.6。
顶栏走 `BlurredTopBar` 独立录一份内容图层：正文没滚到栏下面时整条透明，正文越过栏底后立刻满强度（默认 20dp 模糊 + 页面底色 160/255 叠层，模糊底边 32dp、底色底边 56dp 渐隐）。

**有一类页面必须关掉它。** `AndroidView`（WebView / 地图 / 视频）不是绘制指令、是另一棵真实的 View 树，
硬塞进图层会让 hwui 的变换栈递归到爆 —— 真机上表现为「地图加载完立刻闪退」，
栈在 `libhwui.so` 的 `computeTransformImpl` 里几百帧同一个函数。所以带 WebView 的页面必须调
`suppressBackdrop()`：进组合时关掉录制、离开时恢复，那一屏的玻璃退回薄纱玻璃。

**浮层不等于 `Container`。** `Container` 是卡片的化身，默认就跟着卡片透明度；要做「毛玻璃但不跟设置」的东西，直接 `Glass(role = Overlay)` 自己排内容，别拿 `Container` 再想办法盖掉它的 alpha。

**投影只有三档。** `none`（0，只给动画收尾用）、`subtle`（1dp，滑块压着轨道那种）、`floating`（10dp，浮在内容上的面板）。

**现在只有搜索建议在用 `floating`。** 底栏和提示条都**不画**投影：它们的「浮着」由玻璃自己交代（模糊、染色、发丝边，加上上下那两圈空隙），而影子既会跟淡入淡出打架，又在真机上调不出满意的观感 —— 为这点高度差付出的代价太高，索性不要。
它是**高度差的语言**：一块面要说明自己离开了原位才配拿投影，贴在同一面上的不用。组件里不再出现裸 `10.dp`。

两个用法上的坑（都踩过）：

- 投影必须挂在**淡入淡出图层的外面**。`AnimatedVisibility` 的 alpha / scale 会给内容套一层自带边界的图层，
  投影落在里面会被那层边界切平，模糊的边变成直角。
- 挂在外面的代价是它不跟着淡出，所以退场时要自己把 elevation 动画到 0（`Toast` 就是这么做的），
  否则内容透明了影子还压在那儿。
- 带投影的东西**别用淡入淡出做主过渡**：alpha 要离屏图层，投影落进去会被逐帧重裁，看起来是「阴影在闪」。
  所以「浮层怎么出现」在令牌里定死成位移：`Theme.motion.enterFromBottom()` / `.exitToBottom()`
  （`SlideModifier` 是布局偏移，不建图层）。提示条是唯一要淡的例外，就得像上面那样把投影单独拎出去。

**一套动效。** `Motion` 只放跨页面必须一致的三档：`revealMs` / `quickMs` / `standardMs` 与曲线。曲线写 `CubicBezierEasing` 的控制点而不是 `FastOutSlowIn` 这类名字——预置曲线会随版本变。

**日夜擦除。** 切主题时先抓一帧旧画面，换完主题按圆形从点击处擦掉旧画面。抓帧、锚点、遮罩都在 app 层编排，`core:component-pro` 只提供 `RevealOverlay` 与 `DayNightSwitch` 接口；页面只上交「切到哪、从哪个点长出来」。

## 5. 底栏：浮层 + TabBar

### 宿主不 inset，各页自己避

`app` 里没有 `Scaffold`，`NavHost` 也不加内边距：内容铺满整个窗口。原因不是个人偏好 ——
宿主一旦统一让位，就**再没有「整屏页」**：地图要把画面画到状态栏底下，拿到的却永远是已经缩过一圈的区域。
`MapScreen` 顶部那条灰底就是这么来的（`Scaffold` 的底色露在状态栏那条，地图从下方才开始）。

规矩一句话：**底色画到 0，内容各页自己避。**

- 普通页面走 `BaseScreen`，它按 `WindowInsets.safeDrawing` 统一避让（状态栏 / 刘海 / 手势条）；
- 整屏页（`MapScreen`、`PlayerScreen`）不套骨架，自己决定避哪条边 —— 地图只让搜索框避开状态栏，
  播放页只让返回键避开；
- 底栏是 `Box` 里的兄弟节点，自带 `navigationBars` 内缩，内容从它下面穿过。

代价是那圈留白得内容自己认——需要滚动的页面从 `LocalBottomBarInset` 取底边，而不是给外层加布局 padding（那样视口同样被收窄，效果一样是穿不过去）：

```kotlin
LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomBarInset.current + Theme.spacing.lg))
```

几何只有一处来源（`BottomNavigationBarDefaults`）：栏本 56、侧 16、顶 4、底 8，`ContentInset = Height + Top + Bottom = 68` 由它们算出来。参考 Telegram 的底栏 `dp(64) + shadow`（`BottomPagerTabs.onMeasure`），但它是贴边通栏，悬浮的栏要更矮、离底更远。

胶囊离四边的距离由 `TabBar` 自己保证（`TabBarDefaults.IndicatorInset`，6dp）：胶囊整个活在「栏内缩一圈之后」的坐标系里，宽度与左边缘都被夹在这一圈内，调用方传不了也不用传。

`TabBar` 的能力边界：

- **选中只换颜色不换字重**——字重一变文字宽度就变，胶囊得跟着改尺寸，看起来像在抖。
- 胶囊宽按**它包住的东西**算：纯文字贴着文字（长短不同 → 宽度插值），给了 `content`（图标 + 文字）就铺满整格。
- 拖动时胶囊中心直接取手指横坐标，中途叠 `4t(1-t)` 的鼓包——「液体」只有这两件事，没有第二套动画。
- 手势用 `awaitHorizontalTouchSlopOrCancellation`：只接管横向，纵向还给外层滚动；越过阈值前不抢点击。

### 底栏会因三种原因消失，所以显隐只有一个所有者

| 情况 | 谁决定 | 什么时候收回来 |
|---|---|---|
| 二级页（详情 / 播放 / 设置） | 路由（`topLevelIndex < 0`） | 不回来，直到退出这一页 |
| 巡礼页沉浸 | 页面申请（进页 2 秒后） | 用户按返回，或离开这一页 |
| 指示器 / 返回键叫出来 | 宿主（`barPeek`） | 2 秒后自动收 |

页面**不持有**「栏现在看不看得见」：它只申请沉浸（`onImmersiveChange`）、读事实（`barVisible`）、
提请求（`onRevealBar`）。在页面里再存一份就会有两套真相 —— 返回键拉起的栏，页面还以为自己是沉浸的，
指示器该不该摆也就判错了。

滑走 / 滑回走 `Theme.motion.standardMs` 的位移，**只滑不淡**，也不是 `if (showBar)` 硬切。
`LocalBottomBarInset` **不跟着动画**：那是内容留白，逐帧改会让列表每帧重新测量。

### 返回键：一个决定者，页面可以让开

`BackHandler` 是**后注册者优先**。这条返回的注册位置是实测定下来的，不是猜的：

- 写在 `NavHost` **之前** → 被导航库那条吃掉（首页 → 巡礼页时返回栈有两层，它是启用的），
  表现是「在巡礼页按返回直接跳回首页」，自己的代码一行都没跑；
- 写在 `NavHost` **之后** → 轮到它了，但巡礼页自己那条（"搜索开着先收起搜索"）又抢不到。

所以：**宿主的那条写在 `NavHost` 之后**，页面要自己吃返回时用 `onBackTakenChange` 把宿主**让开**：

```kotlin
// app
BackHandler(enabled = !mapTakesBack) {
    when {
        !isTopLevel     -> navController.popBackStack()   // 二级页：退出这一页
        !showBar        -> barPeek = true                // 巡礼页：先把底栏还给你，看一眼
        toast.isVisible -> { toast.dismiss(); activity?.finish() }
        else            -> toast.show("再按一次退出")
    }
}

// 巡礼页（feature/map）
BackHandler(enabled = searchingActive && !loading) { collapse() }
LaunchedEffect(searchingActive) { onBackTakenChange(searchingActive) }
```

导航库自己那条另用 `navController.enableOnBackPressed(false)` 关掉，避免两个决定者。

| 第几次 | 当时的样子 | 动作 |
|---|---|---|
| 1 | 底栏藏着 | 叫出来**看一眼**：和指示器同一条路，2 秒后自己收回去 |
| 1 | 底栏在 | 弹「再按一次退出」，提示还挂着时再按就真退 |
| 2 | 提示还在屏幕上 | `activity.finish()` |

两条容易写错的地方，都踩过：

- **叫回底栏别做成「粘住」**。做成粘住就得再补一套「什么时候恢复沉浸」，而且它和指示器的行为不一致 ——
  同一个人点了两种入口，得到两种结果。
- **「再按一次」的窗口别另开计时器**。用**提示自己的可见性**当窗口：提示还挂在屏幕上就是「已经提醒过了」。
  两个计时器一定会错位 —— 提示还在、2 秒窗口已经过期，于是又弹一次，永远退不出去。

## 6. 每个 feature 内部长什么样

```
feature/home/
├── HomeNavigation.kt   # @Serializable 路由 + NavGraphBuilder 扩展（对外唯一契约）
├── HomeScreen.kt       # 页面本体：hiltViewModel + 版面，最终页面就是它
├── HomeUiState.kt      # 屏幕状态（不可变 data class）
├── HomeViewModel.kt    # 组合 Flow → UiState
└── shared/             # ⑥ 本模块私有组件，真实存在时才有（如 map/shared/）
```

**页面就是 `XxxScreen`，不再拆 `XxxContent` 中间层。** 一屏只有一份版面，多拆一层只是让「改一个标题」跨两个文件；
只有同一套版面要在 `@Preview` 或多种状态之间复用时，才把版面抽成一个无状态函数。

文件平铺在 feature 包根，不再套 `ui/`、`navigation/` 子包——模块名已经说明了身份，多一层只是把路径拉长。唯一例外是 `feature/settings/theme/`：主题是设置里的二级页，单独一个包。

**现阶段**：`profile / settings / settings.theme / map` 四页是真的，`home / detail / player` 还是标题 + 一段介绍（`Screen` 保留导航契约的参数签名但暂未接 ViewModel）。**全部页面都是单文件，仓库里已经没有 `XxxContent`。**

`map` 与其它页不同的两处：

- 它没有数据层，数据在地图站点的页面内存里（`window.mapApp`）。Kotlin 侧靠往 WebView 注入 JS
  并把 return 读回来。模块内部按用途分了四块：

  ```
  map/
  ├── MapNavigation.kt · MapScreen.kt    对外契约 + 页面本体
  ├── data/    MapCache（WebView 单实例缓存）· MapSearchHit（合同包 + 三类命中）
  ├── web/     MapScripts（读 assets + 占位符替换）· MapWebView（注入时机 + 回包解析）
  └── shared/  Indicator · MapSearchBox · MapSearchSuggestions   面板只管排版，搜索逻辑在页面
  ```

  `web/` 是模块内的特殊一层：包名 `com.liomix.mikomi.feature.map.web`，也不下沉到
  `core:*` —— 这套「往别人页面里注入脚本」的做法只服务这一张地图，换个站点整段都要重写。
- 它会**进入沉浸**：进页 2 秒后申请宿主把底栏藏起来，底部留一个 `Indicator`（薄纱玻璃薄片）
  作「叫回底栏」的入口。页面只管申请与请求，显隐、自动收回、返回键都归 `app`（见 §5）。
- 顶部也是沉浸的：地图铺到状态栏底下（只有搜索框按 `statusBars` 避让），同时把状态栏图标
  临时转成深色 —— 地图永远是浅色底，深色主题下系统给的浅色图标压上去看不见。离页写回原值。
- 搜索框与底部指示器都**等地图就绪才出现**：加载期间站点自己的头部还没被样式藏掉，
  两个顶部控件会叠在一起；遮罩上也没有「叫回底栏」可言。顶部因此只变这一次。

`profile` 也不走 `BaseScreen`：整屏铺满、`BlurredTopBar` 托住毛玻璃顶栏与顶部裸图标（`ProfileTopActions`），`ProfileHeader` 负责头像融挖孔与昵称/简介浮层，正文是两个标签页 `HistoryContent` / `CollectContent`：

```
profile/
├── ProfileNavigation.kt · ProfileScreen.kt · ProfileUiState.kt · ProfileViewModel.kt
└── shared/   ProfileHeader · ProfileTabBar · ProfileGoo · HistoryContent · CollectContent
```

## 7. 数据流是一条直线，没有回环

```
Room/DataStore ──Flow──► Repository ──Flow──► ViewModel ──StateFlow──► Screen
        ▲                                                            │
        └──────────────── 网络回写（refresh*）◄──── 用户操作 ───────────┘
```

**本地库是单一事实源**：网络请求只负责把数据写回 Room，UI 只订阅 Room。因此离线、旋屏、返回栈重建都不需要额外逻辑，也不会出现「网络回来闪一下又变回去」。

## 8. 加东西的标准动作

**新增页面**

1. `feature/xxx/` 建 `XxxNavigation` / `XxxScreen` / `XxxUiState` / `XxxViewModel` 四件，需要时建 `shared/`；`build.gradle.kts` 只写 `plugins { id("mikomi.android.feature") }` + `namespace`。
2. `XxxNavigation.kt` 声明 `@Serializable data object XxxRoute`，加 `fun NavGraphBuilder.xxxSection(...)`，把导航回调当参数传出去。
3. `settings.gradle.kts` 加 `include(":feature:xxx")`，`app/build.gradle.kts` 加一行依赖。
4. 在 `app/ui/MikomiApp.kt` 的 `NavHost` 里挂 `xxxSection(...)`。
5. 页面上要的组件**先往通用层找**：②③ 已有就直接用；确实只有本模块用得上的，才放进 ⑥。

**新增组件**（放哪一层，按这个顺序问）

1. 不懂业务也能用 → ②，顺手想想是不是该进 `designsystem` 当令牌。
2. 认识 `Anime`/`Episode`，或好几个 feature 都要 → ③。
3. 只管外框（顶栏、底栏、insets）→ ④；只决定怎么摆（骨架、版面）→ ⑤。
4. 只有这一个页面用 → ⑥。**别让另一个 feature import 它。**

**新增一级 Tab**：`app/ui/TopLevelDestination.kt` 加一行枚举，导航图与底栏同时生效——路由留在这层，底栏组件只认「图标 + 文字」。

## 9. 构建层：约定插件而不是复制粘贴

18 个模块的 `compileSdk / minSdk / JVM target / compose / Hilt / KSP` 只写一次，在 `build-logic/convention/`：

| 插件 id | 作用 |
|---|---|
| `mikomi.android.library` | 库基线 + `compileSdk 37.2` + minSdk 24 + JDK 17 + serialization |
| `mikomi.android.library.compose` | 追加 Compose（BOM / runtime / foundation / material3 / tooling） |
| `mikomi.android.hilt` | 追加 KSP + Hilt（含 compiler） |
| `mikomi.android.feature` | feature 全套：compose + hilt + core 依赖 + navigation + lifecycle |
| `mikomi.android.application` | 应用模块：compose + hilt + targetSdk 37 |

SDK 级别在 `MikomiConfig.kt`，库版本在 `gradle/libs.versions.toml`。约定插件里用 `libs.findLibrary("…")` 查目录，别名写错会立刻报错而不是静默用错版本。

### 与给定基线的三处偏差（均已实测，非偏好）

| 项 | 基线 | 实际 | 原因 |
|---|---|---|---|
| Coil | 3.7.0 | **3.6.3** | 3.7.0 用 Kotlin 2.5 编译（元数据 2.5.0），Kotlin 2.3.20 编译器读不了；3.6.3 是元数据 2.4 |
| compileSdk | 37.1 | **37.2** | `tabler-icons 3.52.0` 的 AAR 元数据要求 `compileSdk >= 37.2`，37.1 在 `checkDebugAarMetadata` 直接失败 |
| Hilt | 2.59.2 | **2.61** | 2.59.2 内置的 kotlin-metadata-jvm 最高只认 2.3.0 元数据，Compose 1.13 生态里已有 2.4.0 的类，KAPT 阶段硬失败 |

保留的基线事实：Kotlin **2.3.20**（AGP 9 内置 Kotlin，版本由 compose 插件对齐）、AGP **9.2.1**、Compose BOM **2026.11.01**、Room 2.8.5、Retrofit 3.0.0 / OkHttp 5.5.1、Navigation 2.10.2、Media3 1.11.1、minSdk 24。

> AGP 9 起 `org.jetbrains.kotlin.android` 已被禁止（内置 Kotlin 接管编译），模块里只保留 `org.jetbrains.kotlin.plugin.compose`——这也是 Kotlin 版本靠 compose 插件表达的原因。

### 仓库约定

- 行尾统一 LF（`.bat` / `.ps1` 除外），由 `.gitattributes` 固定入库行尾、`.editorconfig` 约束编辑器，不依赖各人的 `core.autocrlf`。改了属性规则要跑 `git add --renormalize .`。
- 必须跟着仓库走的两类：`gradle/wrapper/gradle-wrapper.jar`、`core/database/schemas/**/*.json`（Room 迁移基线）。
- `docs/`（本地约定）与 `.workbuddy/`（记忆与项目级技能）**不入库**，克隆后没有这两处是正常的。

## 10. 常用命令

```bash
./gradlew :app:assembleDebug                 # 打包
./gradlew :core:data:testDebugUnitTest       # 单测（DTO 映射层，目前唯一的测试）
./gradlew projects                           # 查看模块图
./gradlew :feature:home:assembleDebug        # 单独编译一个 feature（增量验证）
```

首次构建需联网拉依赖；`gradle.properties` 已开启 configuration cache 与 build cache。判断「是否真的重编译」看模块 `build/intermediates/built_in_kotlinc/…/classes/` 的 mtime，别只看 `BUILD SUCCESSFUL`（很多任务是 UP-TO-DATE）。

## 11. 待接入

- ③ 层只有 `RevealOverlay`：评论区、剧集行、收藏按钮都还没有。
- 首页 / 巡礼 / 详情 / 播放仍是占位；`home / detail / player / profile` 的 `ViewModel` / `UiState` 在磁盘上但未接线。
- `core:network` 的 `BASE_URL` 是占位域名（`https://api.mikomi.app/`），接真实接口时改 `NetworkModule`。
- Room 目前 `version = 1` 且未写迁移策略，加表 / 改字段时补 `Migration` 或显式声明破坏性迁移。
- 播放器为前台单实例，未接 `MediaSession`；需要后台 / 锁屏播放时在 `core:media` 增加 `MediaSessionService`，feature 层无需改动。
- 可滚动页面接上后，底边要给 `LocalBottomBarInset` 留白（现在四页占位、内容居中，压不到底栏）。
- 把设置仓库收进 `core:data`，`feature/settings` 才能不再直连 `:core:datastore`（§2 的已知例外）。

# Mikomi

原生 Android 动漫流媒体 App。模块化 + 单向数据流 + 类型安全导航，按「一套约定，18 个模块都长一样」的标准搭建。

---

## 1. 结构总览

```
Mikomi/
├── build-logic/
│   └── convention/              # 复合构建：5 个约定插件 + MikomiConfig（不参与打包）
├── gradle/libs.versions.toml    # 版本目录：全工程唯一的坐标来源
├── app/                         # 组装层：NavHost + 底栏 + Hilt 入口
├── core/                        # 共享内核（不含任何业务屏幕）
│   ├── common/                  # DataResult / AppError / FlowExt
│   ├── model/                   # 纯领域模型：Anime / Episode / WatchProgress / UserSettings
│   ├── designsystem/            # ① 设计令牌：色板、字阶、形状、图标
│   ├── component/               # ② 基础通用组件（待建）
│   ├── component-pro/           # ③ 业务通用组件（待建）
│   ├── layout/                  # ④⑤ shell/ 页面外框 + layout/ 版面编排（待建）
│   ├── network/                 # Retrofit + OkHttp + DTO（只管传输）
│   ├── database/                # Room 实体 / DAO / schemas 迁移基线
│   ├── datastore/               # 用户设置（DataStore Preferences）
│   ├── media/                   # ExoPlayer 持有者 + 播放面板封装
│   └── data/                    # 仓库接口 + OfflineFirst 实现 + 跨层映射
└── feature/                     # 业务特性（互不依赖）
    ├── home/ map/ profile/      # 一级页：底栏「首页 / 巡礼 / 我的」
    └── detail/ player/ settings/ # 二级页：无底栏，页内留返回
```

18 = app 1 + core 11 + feature 6。`build-logic` 与 `gradle` 是构建设施，不算模块。

行尾统一 LF（Windows 批处理与 `.ps1` 除外），由 `.gitattributes` 固定入库行尾、`.editorconfig` 约束编辑器，不依赖各人的 `core.autocrlf`。

## 2. 依赖只能往一个方向流动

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
| 5 | `feature` 不直接依赖 `network/database/datastore` | 只认 `core:data` 暴露的仓库接口 |

## 3. UI 链路：七层，只准往下看

组件从最通用排到最具体，越往下越「认识业务」，越靠上越可复用。

```
① core:designsystem          设计令牌：色板、字阶、形状、图标
        ↓
② core:component             基础通用组件：零业务语义
        ↓
③ core:component-pro         业务通用组件：认识 Anime/Episode，可带少量非 UI 逻辑
        ↓
④ core:layout   shell/       页面外框：顶栏、insets、滚动容器、沉浸式
        ↓
⑤ core:layout   layout/      版面编排：海报墙、横滑行、hero 区
        ↓
⑥ feature/*/   share/        模块私有组件：只服务本模块的页面
        ↓
⑦ feature/*/   XxxContent    最终页面
```

④⑤ 在同一个 Gradle 模块里，所以模块级依赖只有 ③→④ 一跳；两者之间的箭头是**拼装顺序**：`shell` 当外框包在外面，`layout` 当框里的版式。

### 每层放什么，怎么判定

| 层 | 放什么 | 不许出现 | 一句话判定 |
|---|---|---|---|
| ① 设计系统 | `Color.kt`（OKLCH 色板）/ `Type.kt` / `Shape.kt` / `Spacing.kt` / `IconSize.kt` / `Theme.kt`（唯一入口） | 任何 `@Composable` 组件 | 换个 App 能原样拿走吗 |
| ② 基础通用 | `Container`（唯一的卡片底）、`Glass`（玻璃面）、`ProgressBar`（进度条 / 滑杆）、`TabBar`（胶囊标签栏）、`LottieIcon`、`icon/IconSource.kt` + `icon/Icon.kt`（`MikomiIcon`） | `Anime`、`Episode` 这类业务类型 | 完全不懂业务也能用吗 |
| ③ 业务通用 | 评论区、剧集行、收藏按钮：认识业务模型，允许带格式化、埋点、状态机等少量非 UI 逻辑 | 具体页面的布局决策、导航 | 多个页面都要用、且都得懂业务吗 |
| ④ 页面外框 | `shell/TopBar`（返回 + 居中标题 + 两个预留槽）、`shell/BottomNavigationBar`（悬浮胶囊容器，选中与滑动由 ② 的 `TabBar` 承担） | 具体内容的排版、路由策略 | 只管「外框」不管「内容」吗 |
| ⑤ 页面骨架 | `BaseScreen`（底色 + 顶栏槽位 + 内容区）、`GridScreen`（网格页） | 数据来源、跳转 | 只决定「怎么摆」吗 |
| ⑥ 模块私有 | 本模块页面专用的小组件 | 被别的 feature import | 只有这一个页面用得上吗 |
| ⑦ 页面 | `XxxContent`：无状态，只吃 `UiState` 和回调 | 直接碰 Repository / 拿 `Context` 做业务 | 能直接 `@Preview` 吗 |

### 三条禁令

1. **只能往下依赖。** 下层永远不认识上层——设计系统里不出现 `Anime`，业务通用组件里不出现任何页面名。
2. **跨 feature 复用不靠 import，靠下沉。** 两个 feature 都想要同一个组件时，把它往下挪到 ③，而不是让 A 去 import B。
3. **同一份逻辑只有一次归属。** 出现第二个使用方就下沉一层；否则它会以复制粘贴的形式分裂成三份。

### 依赖是怎么串起来的

每个模块只 `api` 下一个邻居，不带斜着连的：

```
core:designsystem ← core:component ← core:component-pro ← core:layout
```

feature 在 **UI 链路上**只写一行 `implementation(":core:layout")`，因为链上是 `api` 而不是 `implementation`，**一条依赖就拿到 ①~⑤ 整条 UI 链路**。所以新增 feature、新增组件，都不用改任何别人的 `build.gradle.kts`。

> 例外说明：`core:media` 里的 `MikomiPlayerSurface` 本质属于 ② 层，但它必须持有 media3 依赖，所以寄居在 `core:media`。
>
> 组装层的两条直达：底栏与顶栏由 `app` 自己画，所以 `app` 直接依赖 `:core:layout`（外壳）与 `:core:component`（图标），
> 不走 feature 那条 `:core:layout` 链路。路由与返回栈策略也只在这一层，组件本身不认识 `NavController`。

### 主题色是一个旋钮

`MikomiTheme(themeMode, hue)`：`hue` 是 0..359 的色相，所有品牌色由它按 OKLCH 派生（同参考项目 Pavo 的 `--hue`）。
色相只管色，明暗由浅色/深色两套明度表负责；错误红这类语义色固定在色相 25，不跟旋钮走。

不接 Material You：动态取色的优先级高于品牌色，开着它旋钮在 Android 12+ 上就是摆设。

色相走完整条链路：`UserSettings.accentHue` → DataStore（`accent_hue`）→ `AppViewModel.settings` → `MikomiTheme(hue = ...)`。
主题页拖一下滑杆，全 App 立即换色，不需要任何页面之间互相通知。

### 底栏是浮层，不是槽位

`BottomNavigationBar` 不放进 `Scaffold(bottomBar = …)`：一占槽位，`innerPadding` 就把视口收在栏上方，
玻璃永远透不出「从底下过去的东西」。现在它是 `Box` 里的兄弟节点，内容铺到栏下面。

代价是那圈留白得内容自己认——需要滚动的页面从 `LocalBottomBarInset` 取底边，而不是给外层加布局 padding
（那样视口同样会被收窄，效果一样是穿不过去）：

```kotlin
LazyColumn(contentPadding = PaddingValues(bottom = LocalBottomBarInset.current + Theme.spacing.lg))
```

高度照 Telegram：它的底栏是 `dp(64) + shadow`（`BottomPagerTabs.onMeasure`），贴边通栏。
悬浮的栏不该比贴边的栏还壮，所以栏本压到 56，省下的 4dp 给底边：顶 4 + 栏 56 + 底 8 = **68**，
总占位与上一版（60 + 4 + 4）一样，只是更矮、浮得更高。这三个数都在 `BottomNavigationBarDefaults` 里，
`ContentInset` 由它们算出来，别处不再写第二遍。

胶囊离四边的距离由 `TabBar` 自己保证（`TabBarDefaults.IndicatorInset`，默认 6dp）：
胶囊整个活在「栏内缩一圈之后」的坐标系里，调用方传不了这个值，也不需要传。

### 当前状态

① 八个令牌文件已就位（Color / Type / Shape / Spacing / IconSize / Motion / Glass / Theme）；② 有 `Container`、`Glass`、`ProgressBar`、`TabBar`、`LottieIcon` 与图标层；④ 有 `TopBar` 与 56dp 悬浮底栏（内部就是 `TabBar`，胶囊四面等距 6dp，内容从栏下穿过）；⑤ 有 `BaseScreen`、`GridScreen`；③ 只有 `RevealOverlay`。

⑦ 已经有三页是真的：**我的**（顶栏 + 右上角设置入口）、**设置**（主题卡片）、**主题**（色相滑杆）。
其余四页仍是占位（一段介绍），等各自的组件到位再换。

## 4. 每个 feature 内部长什么样

```
feature/home/
├── HomeNavigation.kt   # @Serializable 路由 + NavGraphBuilder 扩展（对外唯一契约）
├── HomeScreen.kt       # 有状态：hiltViewModel + collectAsStateWithLifecycle
├── HomeContent.kt      # 无状态：只吃 UiState 和回调，可直接 @Preview
├── HomeUiState.kt      # 屏幕状态（不可变 data class）
├── HomeViewModel.kt    # 组合 Flow → UiState
└── share/              # ⑥ 本模块私有组件
```

文件平铺在 feature 包根，不再套 `ui/`、`navigation/` 子包——模块名已经说明了身份，多一层只是把路径拉长。

> 现阶段是占位态：`Content` 只渲染标题 + 一段介绍，`Screen` 保留导航契约的参数签名但暂未接 `ViewModel`；`map` 只有前三件（无 `UiState`/`ViewModel`）。

## 5. 数据流是一条直线，没有回环

```
Room/DataStore ──Flow──► Repository ──Flow──► ViewModel ──StateFlow──► Content
        ▲                                                            │
        └──────────────── 网络回写（refresh*）◄──── 用户操作 ───────────┘
```

**本地库是单一事实源**：网络请求只负责把数据写回 Room，UI 只订阅 Room。因此离线、旋屏、返回栈重建都不需要额外逻辑，也不会出现「网络回来闪一下又变回去」。

## 6. 新增一个页面的标准动作

1. `feature/xxx/` 建四件套 + 需要时建 `share/`；`build.gradle.kts` 只写 `plugins { id("mikomi.android.feature") }` + `namespace`。
2. `XxxNavigation.kt` 声明 `@Serializable data object XxxRoute`，加一个 `fun NavGraphBuilder.xxxSection(...)`，把导航回调当参数传出去。
3. `settings.gradle.kts` 加 `include(":feature:xxx")`。
4. 在 `app/ui/MikomiApp.kt` 的 `NavHost` 里挂 `xxxSection(...)`；若是一级页面，再往 `MikomiBottomBar.kt` 的枚举里加一行。
5. 页面上要的组件**先往通用层找**：②③ 已有就直接用；确实只有本模块用得上的，才放进 ⑥。

不需要改任何其他模块的构建文件——这是多模块最容易被做坏的地方，这里刻意做成「加一行就行」。

## 7. 构建层：约定插件而不是复制粘贴

18 个模块的 `compileSdk / minSdk / JVM target / compose / Hilt / KSP` 只写一次，在 `build-logic/convention/`：

| 插件 id | 作用 |
|---|---|
| `mikomi.android.library` | Android 库基线 + `compileSdk 37.2` + JDK 17 + serialization |
| `mikomi.android.library.compose` | 追加 Compose（BOM / material3 / foundation / tooling） |
| `mikomi.android.hilt` | 追加 KSP + Hilt（含 compiler） |
| `mikomi.android.feature` | feature 全套：compose + hilt + core 依赖 + navigation + lifecycle |
| `mikomi.android.application` | 应用模块：compose + hilt + targetSdk |

版本号集中在 `MikomiConfig.kt`（SDK 级别）与 `gradle/libs.versions.toml`（库版本）。约定插件里用 `libs.findLibrary("...")` 查目录，别名写错会立刻报错而不是静默用错版本。

## 8. 与给定基线的三处偏差（均已实测，非偏好）

| 项 | 基线 | 实际 | 原因 |
|---|---|---|---|
| Coil | 3.7.0 | **3.6.3** | 3.7.0 用 Kotlin 2.5 编译（元数据 2.5.0），Kotlin 2.3.20 编译器读不了；3.6.3 是元数据 2.4，可编译 |
| compileSdk | 37.1 | **37.2** | `tabler-icons 3.52.0` 的 AAR 元数据要求 `compileSdk >= 37.2`，37.1 会在 `checkDebugAarMetadata` 直接失败 |
| Hilt | 2.59.2 | **2.61** | 2.59.2 内置的 kotlin-metadata-jvm 最高只认到 2.3.0 元数据，而 Compose 1.13 生态里已有 2.4.0 元数据的类，KAPT 阶段会硬失败 |

保留的基线事实：Kotlin **2.3.20**（AGP 9 内置 Kotlin，版本由 compose 插件对齐）、AGP **9.2.1**、Room 2.8.5、Retrofit 3.0.0 / OkHttp 5.5.1、Navigation 2.10.2、Media3 1.11.1、minSdk 24。

> AGP 9 起 `org.jetbrains.kotlin.android` 插件已被禁止（内置 Kotlin 接管编译），模块里只保留 `org.jetbrains.kotlin.plugin.compose`——这也是基线里 Kotlin 版本靠 compose 插件表达的原因。

## 9. 常用命令

```bash
./gradlew :app:assembleDebug                 # 打包
./gradlew :core:data:testDebugUnitTest       # 单测（映射层已覆盖）
./gradlew projects                           # 查看模块图
./gradlew :feature:home:assembleDebug        # 单独编译一个 feature（增量验证）
```

首次构建需联网拉取依赖；`gradle.properties` 已开启 configuration cache 与 build cache。

## 10. 待接入

- ③ 层组件未写；首页 / 巡礼 / 详情 / 播放仍是占位。
- 主题页只有主题色（色相）；明暗切换（跟随系统 / 浅色 / 深色）的入口还没做，`SettingsViewModel.setThemeMode` 已就绪。
- `home` / `detail` / `player` / `profile` 的 `ViewModel` / `UiState` 仍未接线，组件到位后把 `Screen` 接回去即可。
- `core:network` 的 `BASE_URL` 是占位域名，接真实接口时改 `NetworkModule`。
- Room 目前 `version = 1` 且未写迁移策略，加表/改字段时补 `Migration` 或显式声明破坏性迁移。
- 播放器为前台单实例，未接 `MediaSession`；需要后台/锁屏播放时在 `core:media` 增加 `MediaSessionService`，feature 层无需改动。

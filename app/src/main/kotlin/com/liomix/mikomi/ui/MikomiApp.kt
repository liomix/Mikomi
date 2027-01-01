package com.liomix.mikomi.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.liomix.mikomi.core.component.BackdropHost
import com.liomix.mikomi.core.component.LocalPageTransitionSettled
import com.liomix.mikomi.core.component.LocalToastState
import com.liomix.mikomi.core.component.Toast
import com.liomix.mikomi.core.component.rememberBackdrop
import com.liomix.mikomi.core.component.rememberToastState
import com.liomix.mikomi.core.componentpro.motion.DayNightSwitch
import com.liomix.mikomi.core.componentpro.motion.SharedElementLayout
import com.liomix.mikomi.core.componentpro.motion.LocalDayNightSwitch
import com.liomix.mikomi.core.componentpro.motion.RevealAnchor
import com.liomix.mikomi.core.componentpro.motion.RevealOverlay
import com.liomix.mikomi.core.theme.GlassSpec
import com.liomix.mikomi.core.theme.Motion
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.layout.shell.BottomNavigationBar
import com.liomix.mikomi.core.layout.shell.LocalBottomBarInset
import com.liomix.mikomi.core.layout.shell.bottomBarInset
import com.liomix.mikomi.core.model.PageMotion
import com.liomix.mikomi.core.model.ThemeMode
import com.liomix.mikomi.feature.detail.DetailRoute
import com.liomix.mikomi.feature.detail.detailSection
import com.liomix.mikomi.feature.home.HomeRoute
import com.liomix.mikomi.feature.home.homeSection
import com.liomix.mikomi.feature.map.MapRoute
import com.liomix.mikomi.feature.map.mapSection
import com.liomix.mikomi.feature.player.PlayerRoute
import com.liomix.mikomi.feature.player.playerSection
import com.liomix.mikomi.feature.profile.ProfileCollectRoute
import com.liomix.mikomi.feature.profile.ProfileHistoryRoute
import com.liomix.mikomi.feature.profile.ProfileRoute
import com.liomix.mikomi.feature.profile.profileSection
import com.liomix.mikomi.feature.search.SearchResultRoute
import com.liomix.mikomi.feature.search.SearchRoute
import com.liomix.mikomi.feature.search.searchSection
import com.liomix.mikomi.feature.settings.DanmakuSettingRoute
import com.liomix.mikomi.feature.settings.HomeDisplaySettingRoute
import com.liomix.mikomi.feature.settings.SettingsRoute
import com.liomix.mikomi.feature.settings.ThemeRoute
import com.liomix.mikomi.feature.settings.danmakuSettingSection
import com.liomix.mikomi.feature.settings.homeDisplaySettingSection
import com.liomix.mikomi.feature.settings.settingsSection
import com.liomix.mikomi.feature.settings.themeSection
import kotlin.reflect.KClass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 巡礼页点一下指示器（或按一次返回）把底栏叫出来后，停多久再自动收回 */
private const val BAR_PEEK_MILLIS = 2_000L

/** 退出提示。只说接下来会发生什么，不解释 */
private const val EXIT_HINT = "再按一次退出"

/** 擦除遮罩要的那一帧、锚点，以及过渡期间画在遮罩上面的图标 */
private data class DayNightReveal(
    val snapshot: ImageBitmap,
    val anchor: RevealAnchor,
    val expanding: Boolean,
    val icon: @Composable () -> Unit,
)

/**
 * App 组装层：只认识各 feature 的路由类型和 section 扩展，
 * 不认识它们的 ViewModel，也不认识它们的内部文件。
 *
 * 日夜切换的「圆形阴影擦除」也归这一层：切换前先抓一帧旧画面，换完主题再按圆形裁掉旧画面。
 * 页面只上交「切到哪、从哪个点长出来」。
 */
@Composable
fun MikomiApp(appViewModel: AppViewModel = hiltViewModel()) {
    val settings by appViewModel.settings.collectAsStateWithLifecycle()

    val capture = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val revealProgress = remember { Animatable(0f) }
    var reveal by remember { mutableStateOf<DayNightReveal?>(null) }
    // 只有抓旧画面那两帧才把整棵树录进 capture；平时直接画，不做无条件的全屏录制
    var capturing by remember { mutableStateOf(false) }

    val switcher = remember {
        object : DayNightSwitch {
            // 抓旧帧的那两帧里让页面把旧图标隐身，抓完立刻恢复：
            // 旧画面里没有图标，遮罩上就不用补底色方块
            private var hidden by mutableStateOf(false)
            override val iconHidden: Boolean get() = hidden

            override fun toggle(
                target: ThemeMode,
                anchor: RevealAnchor,
                icon: @Composable () -> Unit,
            ) {
                // 动画期间忽略重复触发：连点两下会叠两层遮罩
                if (reveal != null || hidden) return
                scope.launch {
                    hidden = true
                    capturing = true
                    val snapshot = try {
                        // 状态写入 → 重绘 → 落进 capture 层至少隔一帧；等两帧再抓，避免抓到带图标的旧帧
                        withFrameNanos { }
                        withFrameNanos { }
                        runCatching { capture.toImageBitmap() }.getOrNull()
                    } finally {
                        hidden = false
                        capturing = false
                    }
                    // 抓的必须是切换前这一帧，所以顺序不能换：先抓帧，再写设置
                    appViewModel.setThemeMode(target)
                    if (snapshot == null) return@launch

                    reveal = DayNightReveal(
                        snapshot = snapshot,
                        anchor = anchor,
                        // 切夜间：旧画面从图标处被挖开（发散）；切日间：旧画面收进图标（收敛）
                        expanding = target == ThemeMode.Dark,
                        icon = icon,
                    )
                    revealProgress.snapTo(0f)
                    revealProgress.animateTo(
                        targetValue = 1f,
                        // 擦除跑在 Theme 之外（遮罩要盖住整棵树），所以取令牌默认值；
                        // 要按宿主覆盖动效，得把 switcher 挪进 Theme 内部
                        animationSpec = tween(
                            durationMillis = Motion.Default.revealMs,
                            easing = Motion.Default.revealEasing,
                        ),
                    )
                    reveal = null
                }
            }
        }
    }

    // 透明度 / 磨砂强度换算成玻璃档位这一步属于设计系统的规则，这里只递百分数
    val glass = GlassSpec.from(
        cardTransparency = settings.cardTransparency,
        barTransparency = settings.barTransparency,
        blurRadius = settings.blurRadius,
        simulatedScrim = settings.simulatedScrim,
    )
    CompositionLocalProvider(LocalDayNightSwitch provides switcher) {
        Box(modifier = Modifier.fillMaxSize()) {
            Theme(
                themeMode = settings.themeMode,
                hue = settings.accentHue,
                glass = glass,
            ) {
                Box(
                    modifier = Modifier.drawWithContent {
                        // 平时直接画；只有日夜切换抓旧帧时才录这一层。整屏录制放每帧会白白多一次离屏
                        if (capturing) {
                            capture.record { this@drawWithContent.drawContent() }
                            drawLayer(capture)
                        } else {
                            drawContent()
                        }
                    },
                ) {
                    AppNavigation(pageMotion = settings.pageMotion)
                }
            }
            reveal?.let { state ->
                RevealOverlay(
                    snapshot = state.snapshot,
                    anchor = state.anchor,
                    progress = { revealProgress.value },
                    expanding = state.expanding,
                    icon = state.icon,
                )
            }
        }
    }
}

/**
 * 系统栏图标明暗唯一入口：状态栏与导航栏各写各的。
 *
 * 分成两条 effect 而不是合在一条：两条口径在不同页面可能只有一条变化，没变的那条不重写窗口
 * （部分机型对同一值重写系统栏外观也会闪一下）；LaunchedEffect key 相同就不会重复执行。
 */
@Composable
private fun SystemBarAppearance(
    statusBarDarkIcons: Boolean,
    navigationBarDarkIcons: Boolean,
) {
    val activity = LocalActivity.current ?: return
    val view = LocalView.current
    LaunchedEffect(activity, view, statusBarDarkIcons) {
        WindowCompat.getInsetsController(activity.window, view).isAppearanceLightStatusBars =
            statusBarDarkIcons
    }
    LaunchedEffect(activity, view, navigationBarDarkIcons) {
        WindowCompat.getInsetsController(activity.window, view).isAppearanceLightNavigationBars =
            navigationBarDarkIcons
    }
}

/**
 * 页面对系统栏图标的声明：默认交给主题；只有整屏背景与主题无关的页面才显式指定深浅。
 *
 * 系统栏口径按「主题」而不是按「路由」：首页 ⇄ 详情这类普通页面跳转不再改图标明暗，
 * 避免转场瞬间状态栏翻色（与 Kazumi 的 SysAppBar 只看 Theme.brightness 的口径一致）。
 */
private enum class SystemBarIconTone {
    /** 跟主题明暗走：浅色主题深色图标，深色主题浅色图标 */
    FollowTheme,

    /** 固定深色图标：浅底上保证对比度 */
    Dark,

    /** 固定浅色图标：深底上保证对比度 */
    Light,
    ;

    fun resolveDarkIcons(themeIsDark: Boolean): Boolean = when (this) {
        FollowTheme -> !themeIsDark
        Dark -> true
        Light -> false
    }
}

/** 页面声明的系统栏图标口径：不写的页面走默认 [SystemBarIconTone.FollowTheme] */
private data class PageBarIcons(
    val statusBar: SystemBarIconTone = SystemBarIconTone.FollowTheme,
    val navigationBar: SystemBarIconTone = SystemBarIconTone.FollowTheme,
)

private fun pageBarIcons(
    route: NavDestination?,
    playerFullscreen: Boolean,
): PageBarIcons = when {
    // 巡礼地图：站点永远是浅色底，状态栏与导航栏都固定深色图标
    route?.hasRoute<MapRoute>() == true -> PageBarIcons(
        statusBar = SystemBarIconTone.Dark,
        navigationBar = SystemBarIconTone.Dark,
    )
    // 播放页：行内是白底（深色图标），全屏看视频系统栏滑出（浅色图标）
    route?.hasRoute<PlayerRoute>() == true -> {
        val tone = if (playerFullscreen) SystemBarIconTone.Light else SystemBarIconTone.Dark
        PageBarIcons(statusBar = tone, navigationBar = tone)
    }
    // 其余页面（含首页 ⇄ 详情）一律跟主题，跨页转场不改状态栏外观
    else -> PageBarIcons()
}

@Composable
private fun AppNavigation(pageMotion: PageMotion) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    // 页面转场统一在这里定：两档具名语义 + 当前页转场是否已落定（给页内区域入场让路）
    val motion = Theme.motion
    val pageTransitions = remember(motion, pageMotion) { PageTransitions(motion, pageMotion) }
    // 转场落定 = 当前页生命周期到达 RESUMED。必须用 Compose 状态观察 lifecycle：
    // 直接读 currentState 不会随转场结束触发重组，页内区域入场会一直等不到起播（内容停在首帧透明）
    val pageSettled = backStackEntry?.let { entry ->
        val state by entry.lifecycle.currentStateAsState()
        state == Lifecycle.State.RESUMED
    } ?: false

    // 详情 / 播放 / 设置是二级页，不显示底栏；巡礼页会自己进入沉浸，也把底栏收起来
    val topLevelIndex = currentDestination.topLevelIndex()
    val isTopLevel = topLevelIndex >= 0

    // ## 底栏显隐：两种「不显示」分开记
    // - mapImmersive：巡礼页**申请**的沉浸（页面自己发，进页两秒后），一直有效；
    // - barPeek：**临时**叫出来看一眼（指示器点一下），过两秒自己收回。
    //
    // 页面那边不存自己是不是沉浸的：返回键也能把栏叫回来，两份状态一定会分叉。
    var mapImmersive by remember { mutableStateOf(false) }
    var barPeek by remember { mutableStateOf(false) }
    // 巡礼页 / 搜索页宣布「这一下返回归我」（巡礼页要收起搜索、搜索页要收起建议）。宿主据此让开，
    // 否则它的处理器注册得更晚、会把页面那一下抢走
    var mapTakesBack by remember { mutableStateOf(false) }
    var searchTakesBack by remember { mutableStateOf(false) }
    LaunchedEffect(barPeek) {
        if (barPeek) {
            delay(BAR_PEEK_MILLIS)
            barPeek = false
        }
    }
    val showBar = isTopLevel && (!mapImmersive || barPeek)

    // ## 系统栏图标：宿主统一决定，按落点路由切换
    // 播放页全屏会隐藏系统栏、滑出时用浅色图标：页面只上报全屏事实，明暗口径仍由这里按路由算。
    // 离开播放页时复位，下次进播放页从行内（深色图标）起步。
    var playerFullscreen by remember { mutableStateOf(false) }
    LaunchedEffect(currentDestination) {
        if (currentDestination?.hasRoute<PlayerRoute>() != true) playerFullscreen = false
    }
    val themeIsDark = Theme.isDark
    val pageBars = pageBarIcons(currentDestination, playerFullscreen)
    SystemBarAppearance(
        statusBarDarkIcons = pageBars.statusBar.resolveDarkIcons(themeIsDark),
        navigationBarDarkIcons = pageBars.navigationBar.resolveDarkIcons(themeIsDark),
    )

    // 返回按页守卫：页面退场过渡期间仍留在组合里，同一位置的连点会再次触发它的 onBack，
    // 无守卫的 `popBackStack()` 会把下面一页也弹掉（连点主题页左上角会一路退回首页）。
    // 只有当前落点仍是这一页时才退，否则视为过渡期的陈旧回调直接忽略。
    fun backFrom(route: KClass<*>): () -> Unit = {
        val current = navController.currentDestination
        if (current != null && current.hierarchy.any { it.hasRoute(route) }) {
            navController.popBackStack()
        }
    }

    // 背景源：内容录一份，浮层的玻璃从里面取自己背后那一段。
    // 模糊半径取「实时毛玻璃」设置，和顶栏同一份 Theme.glass；
    // 低版本（< 31）`enabled` 自动为 false，玻璃退回原来的样子，连录制都跳过
    val backdrop = rememberBackdrop(blurRadius = Theme.glass.blurRadius)

    // ## 返回键：一级页接管，二级页照旧 popBackStack
    // 一次一级页的返回只做一件事：先「把底栏还给你」，再说「再按一次退出」，最后才真的走。
    val toast = rememberToastState()
    val activity = LocalActivity.current
    CompositionLocalProvider(
        LocalBottomBarInset provides bottomBarInset(showBar),
        // 全局唯一的提示状态：一级 / 二级页都通过它说话，摆放与让位由这里的 Toast 统一决定
        LocalToastState provides toast,
    ) {
        // 内容铺满整个窗口：状态栏、刘海、手势条由各页自己避让。
        //
        // 这里刻意不用 `Scaffold` + `innerPadding`：宿主一统一让位，就再没有「整屏页」了 ——
        // 地图页顶部那条灰底就是这么来的（`Scaffold` 的底色露在状态栏那条，
        // 因为 NavHost 被整体下移，地图永远从状态栏下方开始）。
        // 普通页面交给 `BaseLayout` 统一避让，地图、播放这类整屏页自己决定避不避。
        BackdropHost(
            state = backdrop,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            // 底栏与 Toast 都不可见时没人读这份源，跳过录制
            active = { showBar || toast.isVisible },
            content = {
                CompositionLocalProvider(LocalPageTransitionSettled provides pageSettled) {
                    SharedElementLayout(modifier = Modifier.fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute,
                            modifier = Modifier.fillMaxSize(),
                            enterTransition = pageTransitions.enter,
                            exitTransition = pageTransitions.exit,
                            popEnterTransition = pageTransitions.popEnter,
                            popExitTransition = pageTransitions.popExit,
                        ) {
                            homeSection(
                                onAnimeClick = { preview ->
                                    navController.navigate(DetailRoute(preview))
                                },
                                onPlayEpisode = { animeId, episodeId ->
                                    navController.navigate(PlayerRoute(animeId, episodeId))
                                },
                                onProfileClick = {
                                    navController.navigate(ProfileRoute) {
                                        popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                onSearchClick = {
                                    navController.navigate(SearchRoute) { launchSingleTop = true }
                                },
                            )
                            searchSection(
                                onOpenResult = { query ->
                                    navController.navigate(SearchResultRoute(query)) { launchSingleTop = true }
                                },
                                onBack = backFrom(SearchResultRoute::class),
                                onAnimeClick = { preview ->
                                    navController.navigate(DetailRoute(preview))
                                },
                                onBackTakenChange = { searchTakesBack = it },
                            )
                            mapSection(
                                onAnimeClick = { animeId -> navController.navigate(DetailRoute(animeId)) },
                                // 页面申请沉浸，宿主决定显隐；指示器的显隐反过来要读「栏现在看得见吗」
                                onImmersiveChange = { mapImmersive = it },
                                barVisible = showBar,
                                onRevealBar = { barPeek = true },
                                onBackTakenChange = { mapTakesBack = it },
                            )
                            profileSection(
                                navController = navController,
                                // 历史记录直接续播：回到记录里的同一视频源、同一线路与同一集
                                onHistoryClick = { history ->
                                    navController.navigate(
                                        PlayerRoute(
                                            animeId = history.animeId,
                                            episodeId = history.episodeId,
                                            episodeNumber = history.episodeNumber,
                                            sourceId = history.sourceId.ifBlank { null },
                                            sourceName = history.sourceName.ifBlank { null },
                                            lineName = history.lineName.ifBlank { null },
                                            startPositionMs = history.positionMs,
                                        ),
                                    )
                                },
                                onOpenHistory = {
                                    navController.navigate(ProfileHistoryRoute) { launchSingleTop = true }
                                },
                                onBackFromHistory = backFrom(ProfileHistoryRoute::class),
                                onCollectClick = { preview ->
                                    navController.navigate(DetailRoute(preview))
                                },
                                onOpenCollections = {
                                    navController.navigate(ProfileCollectRoute) { launchSingleTop = true }
                                },
                                onBackFromCollections = backFrom(ProfileCollectRoute::class),
                                onOpenTheme = {
                                    navController.navigate(ThemeRoute) { launchSingleTop = true }
                                },
                                onOpenSettings = {
                                    navController.navigate(SettingsRoute) { launchSingleTop = true }
                                },
                            )
                            detailSection(
                                onPlayEpisode = { animeId, episodeId, episodeNumber, sourceId, lineName ->
                                    navController.navigate(
                                        PlayerRoute(
                                            animeId = animeId,
                                            episodeId = episodeId,
                                            episodeNumber = episodeNumber,
                                            sourceId = sourceId,
                                            lineName = lineName,
                                        ),
                                    )
                                },
                            )
                            playerSection(
                                onBack = backFrom(PlayerRoute::class),
                                onFullscreenChange = { playerFullscreen = it },
                            )
                            settingsSection(
                                onBack = backFrom(SettingsRoute::class),
                                onOpenTheme = {
                                    navController.navigate(ThemeRoute) { launchSingleTop = true }
                                },
                                onOpenHomeDisplaySetting = {
                                    navController.navigate(HomeDisplaySettingRoute) { launchSingleTop = true }
                                },
                                onOpenDanmakuSetting = {
                                    navController.navigate(DanmakuSettingRoute) { launchSingleTop = true }
                                },
                            )
                            themeSection(onBack = backFrom(ThemeRoute::class))
                            homeDisplaySettingSection(onBack = backFrom(HomeDisplaySettingRoute::class))
                            danmakuSettingSection(onBack = backFrom(DanmakuSettingRoute::class))
                        }
                    }
                }
            },
            overlay = {
                // ## 返回键只有一个决定者
                // 这条必须写在 `NavHost` **之后**：`BackHandler` 是后注册者优先，
                // 写在前面会被导航库那条（首页 → 巡礼页时返回栈有两层，它是启用的）先吃掉，
                // 表现为「在巡礼页按返回，直接跳回首页」。
                // 代价是巡礼页自己的「先收起搜索」抢不到 —— 所以它用 [mapTakesBack] 让宿主让开，
                // 那一小段时间由页面全权处理。
                DisposableEffect(navController) {
                    navController.enableOnBackPressed(false)
                    onDispose { navController.enableOnBackPressed(true) }
                }
                BackHandler(enabled = !mapTakesBack && !searchTakesBack) {
                    when {
                        // 二级页：这一下就是退出这一页
                        !isTopLevel -> navController.popBackStack()
                        // 底栏藏着：不是「要退出」，是「让我先看见壳」。走和指示器**同一条路** ——
                        // 都是「看一眼就走」，两秒后自己收回去，不会留在屏幕上
                        !showBar -> barPeek = true
                        // 提示还挂在屏幕上 = 「已经提醒过一次了」。用**提示自己的可见性**当窗口，
                        // 而不是另开一个计时器：两个计时器一定会错位（提示还在、窗口已经过了，
                        // 于是又弹一次，永远退不出去）
                        toast.isVisible -> {
                            toast.dismiss()
                            activity?.finish()
                        }
                        else -> toast.show(EXIT_HINT)
                    }
                }

                // 底栏浮在内容上面，不占 Scaffold 的 bottomBar 槽：占了视口就被收窄，
                // 玻璃也就永远透不出「从底下过去的东西」。各页该留的底边留白由 LocalBottomBarInset 给
                //
                // 滑走 / 滑回，**只滑不淡**。淡入会给内容套一层带 alpha 的离屏图层，
                // 而底栏自身带投影 —— 投影是画在节点边界之外的，落进那层就被裁到边界、逐帧重裁，
                // 看起来就是「阴影在闪」。滑是布局偏移（`SlideModifier`），不建图层，投影原样跟手。
                //
                // `LocalBottomBarInset` 不跟着动画：那是内容留白，逐帧改会让列表每帧重新测量
                AnimatedVisibility(
                    visible = showBar,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    // 浮层只滑不淡：淡入要离屏图层，会把画在节点边界之外的投影逐帧裁掉
                    enter = slideInVertically(tween(Theme.motion.standardMs)) { it },
                    exit = slideOutVertically(tween(Theme.motion.standardMs)) { it },
                ) {
                    BottomNavigationBar(
                        items = TopLevelDestination.items,
                        selectedIndex = topLevelIndex,
                        onSelect = { index ->
                            navController.navigate(TopLevelDestination.entries[index].route) {
                                // 回到起始页再切 Tab，避免返回栈无限堆叠
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }

                // 提示统一浮在屏幕底部，高度按页面层级分两档：
                // - 一级页有底栏（`LocalBottomBarInset > 0`）：贴着底栏上沿再留一档小缝；
                // - 二级页没有底栏（inset = 0）：落回手势条上方的默认位置，不被无关留白抬高
                val hasBottomBar = LocalBottomBarInset.current > 0.dp
                Toast(
                    state = toast,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(
                            bottom = if (hasBottomBar) {
                                LocalBottomBarInset.current + Theme.spacing.xs
                            } else {
                                Theme.spacing.lg
                            },
                        ),
                )
            },
        )
    }
}

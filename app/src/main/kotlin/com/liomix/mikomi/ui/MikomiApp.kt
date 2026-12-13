package com.liomix.mikomi.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.liomix.mikomi.core.componentpro.DayNightSwitch
import com.liomix.mikomi.core.componentpro.LocalDayNightSwitch
import com.liomix.mikomi.core.componentpro.RevealAnchor
import com.liomix.mikomi.core.componentpro.RevealOverlay
import com.liomix.mikomi.core.designsystem.GlassSpec
import com.liomix.mikomi.core.designsystem.Motion
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.layout.shell.BottomNavigationBar
import com.liomix.mikomi.core.layout.shell.LocalBottomBarInset
import com.liomix.mikomi.core.layout.shell.bottomBarInset
import com.liomix.mikomi.core.model.ThemeMode
import com.liomix.mikomi.feature.detail.DetailRoute
import com.liomix.mikomi.feature.detail.detailSection
import com.liomix.mikomi.feature.home.HomeRoute
import com.liomix.mikomi.feature.home.homeSection
import com.liomix.mikomi.feature.map.mapSection
import com.liomix.mikomi.feature.player.PlayerRoute
import com.liomix.mikomi.feature.player.playerSection
import com.liomix.mikomi.feature.profile.profileSection
import com.liomix.mikomi.feature.settings.SettingsRoute
import com.liomix.mikomi.feature.settings.ThemeRoute
import com.liomix.mikomi.feature.settings.settingsSection
import com.liomix.mikomi.feature.settings.themeSection
import kotlinx.coroutines.launch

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

    val switcher = remember {
        object : DayNightSwitch {
            override fun toggle(
                target: ThemeMode,
                anchor: RevealAnchor,
                icon: @Composable () -> Unit,
            ) {
                // 动画期间忽略重复触发：连点两下会叠两层遮罩
                if (reveal != null) return
                scope.launch {
                    // 抓的必须是切换前这一帧，所以顺序不能换：先抓帧，再写设置
                    val snapshot = runCatching { capture.toImageBitmap() }.getOrNull()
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

    CompositionLocalProvider(LocalDayNightSwitch provides switcher) {
        Box(modifier = Modifier.fillMaxSize()) {
            Theme(
                themeMode = settings.themeMode,
                hue = settings.accentHue,
                // 透明度换算成玻璃档位这一步属于设计系统的规则，这里只递百分数
                glass = GlassSpec.from(
                    cardTransparency = settings.cardTransparency,
                    barTransparency = settings.barTransparency,
                ),
            ) {
                Box(
                    modifier = Modifier.drawWithContent {
                        // 每帧记一层：点下去时手上有「此刻」的画面，不会抓到过期帧
                        capture.record { this@drawWithContent.drawContent() }
                        drawLayer(capture)
                    },
                ) {
                    AppNavigation()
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

@Composable
private fun AppNavigation() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // 详情 / 播放 / 设置是二级页，不显示底栏；巡礼页会自己进入沉浸，也把底栏收起来
    val topLevelIndex = currentDestination.topLevelIndex()
    var mapImmersive by remember { mutableStateOf(false) }
    val showBar = topLevelIndex >= 0 && !mapImmersive

    CompositionLocalProvider(LocalBottomBarInset provides bottomBarInset(showBar)) {
        // 内容铺满整个窗口：状态栏、刘海、手势条由各页自己避让。
        //
        // 这里刻意不用 `Scaffold` + `innerPadding`：宿主一统一让位，就再没有「整屏页」了 ——
        // 地图页顶部那条灰底就是这么来的（`Scaffold` 的底色露在状态栏那条，
        // 因为 NavHost 被整体下移，地图永远从状态栏下方开始）。
        // 普通页面交给 `BaseScreen` 统一避让，地图、播放这类整屏页自己决定避不避。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                modifier = Modifier.fillMaxSize(),
            ) {
                homeSection(
                    onAnimeClick = { animeId -> navController.navigate(DetailRoute(animeId)) },
                    onPlayEpisode = { animeId, episodeId ->
                        navController.navigate(PlayerRoute(animeId, episodeId))
                    },
                )
                mapSection(
                    onAnimeClick = { animeId -> navController.navigate(DetailRoute(animeId)) },
                    // 巡礼页把地图铺满整屏时会藏起底栏；沉浸状态由页面持有，宿主只负责显隐
                    onImmersiveChange = { mapImmersive = it },
                )
                profileSection(
                    onAnimeClick = { animeId -> navController.navigate(DetailRoute(animeId)) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                )
                detailSection(
                    onBack = { navController.popBackStack() },
                    onPlayEpisode = { animeId, episodeId ->
                        navController.navigate(PlayerRoute(animeId, episodeId))
                    },
                )
                playerSection(onBack = { navController.popBackStack() })
                settingsSection(
                    onBack = { navController.popBackStack() },
                    onOpenTheme = { navController.navigate(ThemeRoute) },
                )
                themeSection(onBack = { navController.popBackStack() })
            }

            // 底栏浮在内容上面，不占 Scaffold 的 bottomBar 槽：占了视口就被收窄，
            // 玻璃也就永远透不出「从底下过去的东西」。各页该留的底边留白由 LocalBottomBarInset 给
            if (showBar) {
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
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }
    }
}

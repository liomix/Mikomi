package com.liomix.mikomi.feature.map

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import java.util.Locale
import kotlinx.coroutines.delay
import com.liomix.mikomi.core.component.BackdropDefaults
import com.liomix.mikomi.core.component.Loading
import com.liomix.mikomi.core.component.R
import com.liomix.mikomi.core.component.suppressBackdrop
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.designsystem.glassColor
import com.liomix.mikomi.feature.map.data.MapCache
import com.liomix.mikomi.feature.map.data.MapSearchHit
import com.liomix.mikomi.feature.map.data.MapSearchPayload
import com.liomix.mikomi.feature.map.shared.Indicator
import com.liomix.mikomi.feature.map.shared.MapSearchBox
import com.liomix.mikomi.feature.map.web.MapWebView

/** 巡礼地图（anitabi）页面地址 */
private const val MAP_URL = "https://www.anitabi.cn/map?c=138.5098%2C37.2073&z=5.2"

/** 进页后多久进入沉浸（把底栏藏起来）：留两秒让人先看清这是地图 */
private const val IMMERSE_DELAY_MILLIS = 2_000L

/** 输入防抖：检索在页面内完成，防抖只为少跨几次 JSBridge */
private const val SEARCH_DEBOUNCE_MILLIS = 240L

/**
 * 「最近更新」还没拿到时的重试：地图刚打开、作品数据还在路上，用户却已经点开了搜索框。
 * 5 × 400ms 够覆盖这段空窗，又不会在确实没数据时一直卡着「加载中」。
 */
private const val LATEST_RETRY_COUNT = 5
private const val LATEST_RETRY_DELAY_MILLIS = 400L

/**
 * 加载遮罩底色：与站点地图底色一致（`#9DDBF1`），不随夜间模式变深。
 *
 * 它顶替的是站点那块同色的启动页（`.ui-loading`，已被样式藏掉），作用是把「还没画出来的
 * 地图」整块盖住。取同一个色值，遮罩撤掉时不会有底色跳变 —— 看起来就是地图在上面画出来。
 */
private val MapBackground = Color(0xFF9DDBF1)

/**
 * 巡礼：一张内嵌的 anitabi 地图（WebView）+ 自绘的搜索框与底部指示器。
 *
 * 这个页面没有自己的数据层：作品、地标、取景地全在页面内存里（`window.mapApp`）。
 * Kotlin 侧能做的是「往页面里注入一段 JS，把 return 读回来」—— 脚本放在模块根的
 * `scripts/`，经 [com.liomix.mikomi.feature.map.web.MapScripts] 读入并替换参数，[MapWebView] 只管注入时机与回包解析。
 *
 * 三件需要解释的事：
 *
 * 1. **沉浸**：进页 2 秒后申请宿主把应用底栏藏起来（[onImmersiveChange]），地图因此
 *    铺满整屏。底栏**显隐归宿主**：指示器只提请求（[onRevealBar]），是否显示由 [barVisible]
 *    告诉页面 —— 因为返回键也要能叫回底栏，页面不该有第二份显隐状态。
 * 2. **加载遮罩不等于 `onPageFinished`**：文档到齐时地图还是空白的，站点原本用浅蓝
 *    启动页盖住这段空窗；启动页被藏之后由我们接住，所以用 [Loading] 盖到「地图真画出来」。
 * 3. **键盘避让**：搜索态之外给地图加 `imePadding` —— WebView 只有自身尺寸变了，才会
 *    当成 viewport 变化去重排，页内输入框才不会压在键盘下面。搜索态里打字的是 App
 *    自己的输入框，地图再缩一次只会白跳一下。
 *
 * @param onImmersiveChange 沉浸状态变化，宿主据此显隐底栏
 */
@Composable
fun MapScreen(
    onAnimeClick: (String) -> Unit,
    onImmersiveChange: (Boolean) -> Unit = {},
    barVisible: Boolean = true,
    onRevealBar: () -> Unit = {},
    onBackTakenChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scheme = MaterialTheme.colorScheme
    // 站点里「返回地图」那枚链接按 Button 的玻璃配色渲染：染色取「浮层玻璃真正模糊时」的档
    // （Overlay alpha × TintFactor），底往亮处抬、描边同比例淡；主题变了随更新重注
    val overlayColor = Theme.layer.overlay
    val glassSpec = Theme.glass
    val backStyle = remember(scheme, overlayColor, glassSpec) {
        val tint = glassSpec.alphaOf(GlassRole.Overlay) * BackdropDefaults.TintFactor
        BackButtonStyle(
            text = scheme.primary.toCssHex(),
            background = scheme.glassColor(overlayColor, tint).copy(alpha = tint).toCssRgba(),
            border = scheme.outlineVariant.copy(alpha = 0.6f * tint).toCssRgba(),
        )
    }
    val field = rememberTextFieldState()
    val query = field.text.toString()

    // 这一屏里有一棵 WebView：它录不进 `GraphicsLayer`（硬塞会让 hwui 的变换栈递归到爆），
    // 所以先跟背景源说一声 —— 这一屏的玻璃退回假玻璃，别的页照旧
    suppressBackdrop()

    // 地图铺到状态栏下之后，状态栏图标得转深色：地图永远是浅色底，深色主题下系统给的是
    // 浅色图标，压在浅色地图上等于看不见。离页恢复原值，别的页面仍按主题走
    LightStatusBarIcons()

    var loading by remember { mutableStateOf(true) }
    var map by remember { mutableStateOf<MapWebView?>(null) }
    var focused by remember { mutableStateOf(false) }
    var hits by remember { mutableStateOf<List<MapSearchHit>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }

    // 沉浸：进页 2 秒后申请宿主把底栏藏起来。
    //
    // 之后**不再持有**「底栏现在看不看得见」：返回键也要能把栏叫回来，两处各存一份状态
    // 迟早对不上（比如返回键拉起的栏，页面这边还以为自己是沉浸的）。
    // 所以页面只发申请（`onImmersiveChange`）、只读事实（[barVisible]）、只提请求（[onRevealBar]）。
    LaunchedEffect(Unit) {
        delay(IMMERSE_DELAY_MILLIS)
        onImmersiveChange(true)
    }
    // 离开页面必须把底栏还回去，否则其它页面会带着「沉浸」进来
    DisposableEffect(Unit) {
        onDispose {
            onImmersiveChange(false)
            onBackTakenChange(false)
        }
    }

    // 面板会被「加载中」卸下，焦点也跟着丢；不主动清掉 focused 的话，加载结束后会凭空
    // 冒出一屏建议（输入框并没有被聚焦，键盘也不会弹）
    LaunchedEffect(loading) { if (loading) focused = false }

    // 搜索：聚焦但没输入时给「最近更新」，输入后按关键词检索。两者同一套回包结构
    LaunchedEffect(query, focused) {
        if (!focused && query.isBlank()) return@LaunchedEffect
        searching = true
        if (query.isBlank()) {
            var payload = map?.latestHits() ?: MapSearchPayload()
            var attempt = 0
            // 首屏数据常在地图加载完之后才到，此刻列表空是「还不能查」而不是「没有作品」
            while (!payload.ready && attempt < LATEST_RETRY_COUNT) {
                delay(LATEST_RETRY_DELAY_MILLIS)
                payload = map?.latestHits() ?: MapSearchPayload()
                attempt++
            }
            hits = payload.hits
            ready = payload.ready
        } else {
            delay(SEARCH_DEBOUNCE_MILLIS)
            val payload = map?.search(query.trim()) ?: MapSearchPayload()
            hits = payload.hits
            ready = payload.ready
        }
        searching = false
    }

    val searchingActive = focused || query.isNotBlank()

    val collapse: () -> Unit = {
        field.clearText()
        focusManager.clearFocus()
        hits = emptyList()
    }

    // 搜索态优先吃掉返回键：先收起搜索，而不是直接离开巡礼页。
    // 加载期间搜索框不在屏幕上，返回键就该直接离开 —— 否则会「按了没反应」（收起了一个看不见的面板）
    //
    // 但按下顺序上宿主的处理器更靠后（它必须压在导航库上面），所以这里还要**告诉宿主让开**：
    // 否则搜索态下按返回会被宿主的「再按一次退出」截走。谁吃这一下，只能由页面说了算。
    BackHandler(enabled = searchingActive && !loading) { collapse() }
    LaunchedEffect(searchingActive) { onBackTakenChange(searchingActive) }

    // 面板底边（px，相对本 Box）：点空白的判定范围从这里往下，不能盖住输入框与建议条目
    var panelBottomPx by remember { mutableIntStateOf(0) }

    // 搜索框底边（dp，根坐标）：站点那排作品筛选圆头像要摆在它正下方。
    // 还没量到前为 null，WebView 里那排先藏起来，免得在站点原来的位置闪一下
    var searchBoxBottom by remember { mutableStateOf<Dp?>(null) }
    val spacing = Theme.spacing

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                // 地图铺到状态栏底下：沉浸感的来源就是这一块。搜索框自己避让（见下方面板），
                // 所以不会被时钟压住；不给地图让位，状态栏那条就会露出页面底色，看着像没贴合屏幕
                .then(if (searchingActive) Modifier else Modifier.imePadding()),
            factory = { ctx ->
                MapCache.acquire(ctx, MAP_URL).also { acquired ->
                    map = acquired
                    acquired.onLoadingChanged = { loading = it }
                    // 缓存页已经完整画过一次，切回来应当瞬时出现；新页要从遮罩开始
                    loading = !acquired.hasCachedWebView
                }
            },
            update = { view ->
                view.updateBackButtonStyle(
                    text = backStyle.text,
                    background = backStyle.background,
                    border = backStyle.border,
                )
                searchBoxBottom?.let { bottom ->
                    // 与搜索框之间留一档间距，和面板里搜索框与建议列表的间距保持一致
                    view.updateBangumisListTop(bottom.value + spacing.sm.value)
                }
            },
            onRelease = {
                // 容器随本次组合卸载：搜索不能再对着一个已经摘下来的 WebView 求值
                map = null
                MapCache.release(it.detachForCache())
            },
        )

        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MapBackground),
                contentAlignment = Alignment.Center,
            ) {
                Loading(
                    animationRes = R.raw.loading_2,
                    text = "地图加载中…",
                )
            }
        }

        // 点建议框以外的任何地方都收起搜索。这里**不消费**手势，只在 Initial 阶段旁听，
        // 判据是「按下到抬起几乎没有位移」：遮罩下面是地图，一旦 consume 掉 down，
        // 搜索态下地图就彻底拖不动了。所以拖动照旧交给地图，只有轻点才算「点空白」。
        //
        // 三个条件缺一不可：面板在屏幕上、面板位置量过了（> 0）、正在加载时不铺 ——
        // 最后一条是因为加载期面板根本不显示，铺一层看不见的判定区只会让地图点不动。
        if (searchingActive && !loading && panelBottomPx > 0) {
            val topInset = with(LocalDensity.current) { panelBottomPx.toDp() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topInset)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial,
                                )
                                var dragged = false
                                var up = false
                                while (!up) {
                                    val change = awaitPointerEvent(PointerEventPass.Initial)
                                        .changes.firstOrNull { it.id == down.id } ?: break
                                    if (!dragged &&
                                        (change.position - down.position).getDistance() >
                                        viewConfiguration.touchSlop
                                    ) {
                                        dragged = true
                                    }
                                    up = !change.pressed
                                }
                                if (!dragged) collapse()
                            }
                        }
                    },
            )
        }

        // 底栏藏起来时才有这条薄片：它是「怎么把底栏叫回来」的唯一可见入口。
        // 加载中不摆 —— 那时屏幕上只有遮罩，没有可沉浸的画面，摆个把手只是噪音。
        //
        // 淡入淡出而不是硬切：它出现/消失的那一帧，正好是底栏滑走/滑回的那一帧，
        // 两条动画叠着走，看起来才是「换了个把手」而不是「换了张图」
        AnimatedVisibility(
            visible = !loading && !barVisible,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = Theme.spacing.sm),
            enter = fadeIn(tween(Theme.motion.quickMs)) +
                slideInVertically(tween(Theme.motion.quickMs)) { height -> height / 2 },
            exit = fadeOut(tween(Theme.motion.quickMs)) +
                slideOutVertically(tween(Theme.motion.quickMs)) { height -> height / 2 },
        ) {
            Indicator(onClick = onRevealBar)
        }

        // 搜索面板最后声明，且**等地图就绪才出现**：加载期间站点自己的头部还在
        // （隐藏样式是边加载边注入的），两个顶部控件会叠在一起，看起来像上部分 UI 错乱；
        // 等地图画出来再摆，顶部只变这一次
        if (!loading) {
            MapSearchBox(
                state = field,
                active = searchingActive,
                hits = hits,
                searching = searching,
                ready = ready,
                onFocusChanged = { focused = it },
                onSearch = { focusManager.clearFocus() },
                onHitClick = { hit ->
                    focusManager.clearFocus()
                    map?.openHit(hit) { result ->
                        // 只有调试包回报：这个页面全靠注入脚本驱动，出问题时要能分清
                        // 「脚本没跑 / 对象没找到 / 飞了但落点不对」
                        if (context.isDebuggable()) {
                            Toast.makeText(context, "地图定位：$result", Toast.LENGTH_SHORT).show()
                        }
                    }
                    collapse()
                },
                onSearchBoxBottom = { searchBoxBottom = it },
                // 面板底边（px，相对本 Box）由页面记：它就是「点空白收起」的下界。
                // 挂在 modifier 上而不是让组件回调 —— 组件不知道自己在谁里面，也量不出父坐标系
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .onGloballyPositioned { panelBottomPx = it.boundsInParent().bottom.toInt() },
            )
        }
    }
}

private fun Context.isDebuggable(): Boolean =
    applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

private data class BackButtonStyle(
    val text: String,
    val background: String,
    val border: String,
)

/** 主题色转成 WebView 样式能直接用的 #RRGGBB */
private fun Color.toCssHex(): String =
    String.format(Locale.ROOT, "#%06X", 0xFFFFFF and toArgb())

/** 带透明度的颜色转成 CSS rgba() */
private fun Color.toCssRgba(): String {
    val argb = toArgb()
    val red = (argb shr 16) and 0xFF
    val green = (argb shr 8) and 0xFF
    val blue = argb and 0xFF
    return String.format(Locale.ROOT, "rgba(%d,%d,%d,%.3f)", red, green, blue, alpha)
}

/**
 * 让状态栏图标在栈期间保持深色（浅色地图配深色图标）。
 *
 * 这是页面级的临时改动，不是全局主题设置：`Theme` 只管应用内的颜色，状态栏属于窗口，
 * 只有地图这一页有「内容始终浅色」的前提。所以进页存下原值、离页写回，
 * 别的页面照旧按明暗主题走。
 */
@Composable
private fun LightStatusBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        if (window == null) return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val previous = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = true
        onDispose { controller.isAppearanceLightStatusBars = previous }
    }
}

private fun Context.findActivity(): Activity? {
    var context = this
    while (context is ContextWrapper) {
        if (context is Activity) return context
        context = context.baseContext
    }
    return null
}

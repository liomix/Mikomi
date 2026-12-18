package com.liomix.mikomi.core.layout.shell

import android.os.Build
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 顶栏的两种形态，都在这个文件里：
 *
 * 1. [TopBar] —— 常规页面的顶栏内容（返回箭头 + 居中标题 + 右侧两个操作槽位），
 *    设置、主题这类标准二级页直接塞进 `BaseScreen.topBar`，由骨架负责毛玻璃；
 * 2. [BlurredTopBar] —— 毛玻璃宿主：录一份内容图层，正文滚到栏下面才从 0 渐入模糊，
 *    栏内放什么由 `bar` 槽位决定。`BaseScreen` 用它包 [TopBar]；个人页这类
 *    头部是浮层的页面直接用它，`bar` 放自己的裸图标操作条。
 *
 * 一个管「栏长什么样」，一个管「栏怎么浮在滚动内容上并糊背后」，拆开两件职责，
 * 彼此组合而不是各写一套毛玻璃；放同一文件是为了读顶栏时不用在两处来回跳。
 */

private val TopBarHeight: Dp = 56.dp
private val SlotSize: Dp = 48.dp

/**
 * 常规页面的顶栏内容：左侧 iOS 样式的返回箭头、标题居中、右侧预留两个按钮位。
 *
 * 「预留」是字面意思：两个槽位即使空着也占满宽度，标题才永远停在屏幕正中。
 * 如果槽位按内容测宽，加了按钮标题就会偏 —— 这是顶栏最常见的错位来源。
 *
 * 状态栏区域不在这里处理：`BaseScreen` 统一按 `SafeDrawing` 让位，顶栏只是它下面的第一行。
 * 自己塞 `statusBarsPadding()` 会在「骨架里」和「整屏页里」两种用法下各错一次。
 */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    firstAction: (@Composable () -> Unit)? = null,
    secondAction: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(TopBarHeight)
            .padding(horizontal = Theme.spacing.xs),
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(SlotSize),
            ) {
                MikomiIcon(
                    source = IconSource.Back,
                    contentDescription = "返回",
                    size = IconSize.Large,
                )
            }
        }

        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            // 左右各让出两个槽位：留得对称，标题才是几何居中而不是「看着差不多居中」
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = SlotSize * 2),
        )

        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .height(SlotSize),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ActionSlot(action = firstAction)
            ActionSlot(action = secondAction)
        }
    }
}

@Composable
private fun ActionSlot(action: (@Composable () -> Unit)?) {
    Box(modifier = Modifier.size(SlotSize), contentAlignment = Alignment.Center) {
        action?.invoke()
    }
}

private object TopBarFade {
    val MaskFade = 32.dp
    val OverlayFade = 56.dp
    val FallbackFade = 48.dp
    val RowsFade = 12.dp
    const val OverlayAlpha = 160f / 255f
    const val FallbackAlpha = 210f / 255f

    /** 整块玻璃（[BlurredTopBar] 的 `fadeBottom = false`）沿用参考项目那组实测值 */
    const val FlatScrimAlpha = 0.95f
    const val FlatBlurAlpha = 0.65f
}

/**
 * 带毛玻璃底的顶栏：**正文没滚到它下面时完全透明、与页面同色无差别**，
 * 正文一进到栏下面立刻满强度糊出来，按 TG 个人页顶栏的渐进玻璃画。
 *
 * 用法是两个槽位，顶栏真实高度由组件自己量出来交给内容：
 *
 * ```kotlin
 * BlurredTopBar(scrollState = scrollState, content = { ... }) { barHeight ->
 *     Column(Modifier.verticalScroll(scrollState)) { … }
 * }
 * ```
 *
 * 显隐由 [scrollState] + [contentGap] 自动算出，顶栏不需要各页手写进度：
 * - `contentGap`：滚动内容第一项在初始状态离栏底的额外距离（默认 0；
 *   BaseScreen 传 `contentPadding` 的上边距，个人页传头部收起高度）；
 * - 正文还没滚过这段距离时整条栏（底色 + 模糊）都不画，只剩栏内图标；
 * - 正文一越过栏底进入顶栏下面，立刻满强度显示。
 *
 * ## 为什么不能直接用 `Modifier.blur`
 * `Modifier.blur` 只能模糊自己这一层；顶栏是透明的，对其模糊等于糊空气。
 * 要模糊的是它背后的内容，所以先把内容区的绘制指令录进一个 [GraphicsLayer]，
 * 顶栏再从这层里裁出自己那一段盖上去。录的是绘制指令而不是重新组合内容 ——
 * 后者会让列表多一份滚动状态，滚起来立刻露馅。
 *
 * ## 平台降级
 * `RenderEffect` 是 API 31+。低版本连录制都跳过，只铺页面底色的渐隐层。
 *
 * @param barColor 模糊之上那层底色，默认页面底色 [Theme.layer.base]（才不会出现栏与页的色差）
 * @param blurRadius 模糊半径，默认 20dp（比薄顶栏的 12dp 更糊，压住经过的正文）
 * @param scrollState 正文滚动状态；传了才能算出正文是否进入顶栏
 * @param contentGap 正文第一项初始离栏底的距离（上边距 / 头部占位）
 * @param barAlpha 外部直接给这条栏的不透明度（0..1），给了就替代 `scrollState` 的二值判断；
 *   在绘制阶段读取，逐帧变化（如首页顶栏随滚动从透明渐变到满强度）不会触发重组
 * @param fadeBottom 底边是否渐隐，默认 `true` 走渐进玻璃（模糊底边 32dp、底色底边 56dp 渐隐）。
 *   传 `false` 退回参考项目的整块玻璃：整条栏是一块边界清晰的矩形，先铺 0.95 底色挡原件、
 *   再叠 0.65 的模糊结果，边缘不会出现一圈发雾的渐变
 * @param reserveSpace 是否让内容等顶栏量出高度后再组合，默认 `true`
 * @param bar 顶栏内容（标题、返回键等），高度由它决定
 * @param content 页面内容，参数是量出来的顶栏高度，直接拿去占位或做 `contentPadding`
 */
@Composable
fun BlurredTopBar(
    modifier: Modifier = Modifier,
    barColor: Color = Theme.layer.base,
    blurRadius: Dp = 20.dp,
    scrollState: ScrollState? = null,
    contentGap: Dp = 0.dp,
    barAlpha: (() -> Float)? = null,
    fadeBottom: Boolean = true,
    reserveSpace: Boolean = true,
    bar: @Composable () -> Unit,
    content: @Composable BoxScope.(barHeight: Dp) -> Unit,
) {
    val blurLayer = rememberGraphicsLayer()
    // 模糊层自己带一层页面底色：顶栏只取模糊结果时，背后那层就是页面本身
    val backdrop = MaterialTheme.colorScheme.background
    val blurEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    if (blurEnabled) {
        val radiusPx = with(LocalDensity.current) { blurRadius.toPx() }
        // 必须在 layer 被画之前设好；Clamp 而不是 Decal：顶栏贴着屏幕边缘，Decal 会让最外圈发暗
        SideEffect {
            blurLayer.renderEffect = BlurEffect(radiusPx, radiusPx, TileMode.Clamp)
        }
    }

    val density = LocalDensity.current
    val gapPx = with(density) { contentGap.toPx() }
    // 高度必须是状态：测量阶段就算好也没用，内容需要在拿到值后重新组合
    var barHeight by remember { mutableStateOf(0.dp) }
    var barMeasured by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        // 内容：录一份给顶栏当模糊源，同时照常画到屏幕
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    if (blurEnabled) {
                        blurLayer.record {
                            drawRect(backdrop)
                            this@drawWithContent.drawContent()
                        }
                    }
                    drawContent()
                },
        ) {
            // 高度未知时先不组合内容，避免 Lazy 列表拿到错误的 contentPadding 后停在顶栏下
            // 空的顶栏没有高度可等，量到 0 也算量完
            if (!reserveSpace || barMeasured) content(barHeight)
        }

        // 顶栏：自己的 bounds 就是裁剪框，模糊层只露出这一段
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { size ->
                    barHeight = with(density) { size.height.toDp() }
                    barMeasured = true
                }
                .clipToBounds()
                .drawWithContent {
                    // 正文还没进到栏下面 → 0，整条透明；一进到栏下面 → 立刻满强度。
                    // 外部给了 barAlpha 就按它来（首页这类「头图 + 渐变顶栏」要连续进度）
                    val strength = barAlpha?.invoke() ?: if (scrollState == null) {
                        1f
                    } else {
                        if (scrollState.value > gapPx) 1f else 0f
                    }
                    if (strength > 0f) {
                        val clamped = strength.coerceIn(0f, 1f)
                        if (fadeBottom) {
                            drawProgressiveGlass(blurLayer, clamped, blurEnabled, barColor)
                        } else {
                            drawFlatGlass(blurLayer, clamped, blurEnabled, barColor)
                        }
                    }
                    // drawWithContent 不会自动画子内容，漏了这行顶栏控件就全不见了
                    drawContent()
                },
        ) {
            bar()
        }
    }
}

/**
 * TG 顶栏渐进玻璃：整体按 [strength] 淡入，模糊底边 32dp 渐隐、底色 160/255 底边 56dp 渐隐。
 * 无模糊（API < 31）时退回底色 210/255、底边 48dp 渐隐。
 */
private fun DrawScope.drawProgressiveGlass(
    blurLayer: GraphicsLayer,
    strength: Float,
    blurEnabled: Boolean,
    barColor: Color,
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return
    val bounds = Rect(0f, 0f, width, height)
    drawContext.canvas.saveLayer(bounds, Paint().apply { alpha = strength })
    if (blurEnabled) {
        // 模糊结果只在底边 MaskFade 内渐隐：上面整段保留，下面线性收到 0
        drawContext.canvas.saveLayer(bounds, Paint())
        drawLayer(blurLayer)
        drawRect(
            brush = bottomFadeBrush(
                color = Color.White,
                fadePx = TopBarFade.MaskFade.toPx(),
            ),
            blendMode = BlendMode.DstIn,
        )
        drawContext.canvas.restore()
        drawRect(
            brush = bottomFadeBrush(
                color = barColor.copy(alpha = TopBarFade.OverlayAlpha),
                fadePx = TopBarFade.OverlayFade.toPx(),
            ),
        )
    } else {
        drawRect(
            brush = bottomFadeBrush(
                color = barColor.copy(alpha = TopBarFade.FallbackAlpha),
                fadePx = TopBarFade.FallbackFade.toPx(),
            ),
        )
    }
    drawContext.canvas.restore()
}

/**
 * 参考项目的整块玻璃：没有底边渐隐，整条栏就是一块边界清晰的矩形。
 *
 * 顺序照参考项目不能反：**先铺 0.95 的不透明底色挡住原内容**，再把模糊结果按 0.65 浮上去。
 * 反过来写（模糊层 + 半透明底）时，清晰的原件会从缝里透出来，和模糊副本叠在一起，
 * 看起来像「根本没糊」。低版本没有模糊时，这层近实底色就是全部。
 */
private fun DrawScope.drawFlatGlass(
    blurLayer: GraphicsLayer,
    strength: Float,
    blurEnabled: Boolean,
    barColor: Color,
) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return
    val bounds = Rect(0f, 0f, width, height)
    drawContext.canvas.saveLayer(bounds, Paint().apply { alpha = strength })
    drawRect(barColor.copy(alpha = TopBarFade.FlatScrimAlpha))
    if (blurEnabled) {
        drawContext.canvas.saveLayer(bounds, Paint().apply { alpha = TopBarFade.FlatBlurAlpha })
        drawLayer(blurLayer)
        drawContext.canvas.restore()
    }
    drawContext.canvas.restore()
}

private fun DrawScope.bottomFadeBrush(color: Color, fadePx: Float): Brush {
    val total = size.height
    if (total <= 0f) return Brush.verticalGradient(listOf(color, color))
    val start = ((total - fadePx) / total).coerceIn(0f, 1f)
    return Brush.verticalGradient(
        0f to color,
        start to color,
        1f to color.copy(alpha = 0f),
    )
}

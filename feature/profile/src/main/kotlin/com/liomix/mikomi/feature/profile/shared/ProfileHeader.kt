package com.liomix.mikomi.feature.profile.shared

import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liomix.mikomi.core.component.Avatar
import com.liomix.mikomi.core.component.LottiePlayback
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.feature.profile.R
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

/**
 * 「我的」头部的尺寸与动效常量，逐项对齐 Telegram 13.4.6
 * （`ProfileActivity` 的 `startY` / `getHeaderOnlyExtraHeight` / `avatarScale` / `pullUpProgress`
 * 与 `ProfileGooeyView` 的 `AVATAR_SIZE_DP`）。
 *
 * 头像容器固定 100dp，显示大小靠缩放：展开时 96dp，收起时缩进居中挖孔。
 */
internal object ProfileHeaderDefaults {
    /** Telegram 竖屏手机 `ActionBar.getCurrentActionBarHeight()`：56dp */
    val ActionBarHeight = 56.dp

    /**
     * 可折叠头高（Telegram `getHeaderOnlyExtraHeight()` 无操作行的 168dp 分支）：
     * 页面不做操作按钮行，头部只需收起头像这一段，标签栏才会贴近简介。
     */
    val CollapseHeight = 168.dp

    /** 内容区顶部让出的高度：动作栏 + 可折叠头 = 224dp，与 Telegram 列表 paddingTop 一致 */
    val ContentTop = ActionBarHeight + CollapseHeight

    /** 头像容器边长（`ProfileGooeyView.AVATAR_SIZE_DP = 100`） */
    val AvatarContainer = 100.dp

    /** 展开态头像的显示直径（`avatarScale = 96 / 100`） */
    const val AvatarExpandedDp = 96f

    /** `startY = statusBar + actionBarHeight - dp(21)` */
    val AvatarTopShift = 21.dp

    /** 没有前摄挖孔时头像收起的终点（Telegram `getHiddenAvatarCenterY(-dp(29))` 的回退值） */
    val HiddenCenterFallback = (-29).dp

    /** 没有可用挖孔时收起后的头像尺寸（`getHiddenAvatarSizeDp` 的回退值 24dp） */
    const val HiddenAvatarFallbackDp = 24f

    /** 头像底到姓名顶之间预留的 8dp（`avatarBottom` 公式里的 `dpf2(8)`） */
    val AvatarBottomGap = 8.dp

    /** 姓名位置的微调量（Telegram 的 `dp(1.3)` / `dp(7) * diff`） */
    val NameTopShift = 1.3.dp
    val NameCollapseShift = 7.dp

    /** 副标题相对头像底的偏移（`dp(24)` / `dp(11) * diff`） */
    val SubtitleGap = 24.dp
    val SubtitleCollapseShift = 11.dp

    /** 展开态姓名的放大比例（`nameScale = 1 + 0.12 * diff`） */
    const val NameScaleDelta = 0.12f

    /** 旧机手画脖子的连通距离（与 Telegram 阈值模糊的连通范围近似） */
    val GooConnectGap = 28.dp

    /** 收起吸附的甩动速度阈值（px/s）：比它更快的上甩直接吸到收起锚点，否则弹回展开 */
    const val CollapseFlingVelocity = -1000f

    /** 展开吸附的下甩速度阈值（px/s）：比它更快的下甩直接弹回展开 */
    const val ExpandFlingVelocity = 1000f
}

/** 仅接受居中的圆形挖孔：非居中、横屏或宽刘海按「没有挖孔」走回退路径 */
@Immutable
private data class CenterNotch(
    /** 绘制用的孔圆心与半径：Telegram 把圆形孔画在 boundingRect 底边贴圆的位置 */
    val circleCenter: Offset,
    val radiusPx: Float,
    /** 挖孔矩形（与 Telegram `notchInfo.bounds` 同一个框，参与 goo 的取景与裁剪） */
    val bounds: RectF,
    /** 头像收起的终点：挖孔矩形的垂直中心 */
    val hiddenCenterYPx: Float,
    /** 收起后的头像直径：挖孔宽度的一半（dp） */
    val hiddenSizeDp: Float,
)

/**
 * 头部几何：只放 px 常量与纯函数，供绘制阶段逐帧读取 [ScrollState]，
 * 不进入组合也就不会因为滚动逐帧重组。
 */
@Immutable
private data class HeaderGeometry(
    val statusBarPx: Float,
    val actionBarPx: Float,
    val collapsePx: Float,
    val containerPx: Float,
    val startTopPx: Float,
    val hiddenTopPx: Float,
    val hiddenScale: Float,
    val notch: CenterNotch?,
    val avatarTopShiftPx: Float,
    val avatarBottomGapPx: Float,
    val nameTopShiftPx: Float,
    val nameCollapseShiftPx: Float,
    val subtitleGapPx: Float,
    val subtitleCollapseShiftPx: Float,
    val connectGapPx: Float,
) {
    /** 0 = 展开，1 = 完全收起（= Telegram 的 `pullUpProgress`）；线性跟手 */
    fun progress(scroll: Int): Float = (scroll / collapsePx).coerceIn(0f, 1f)

    /** Telegram 的 `calculateHeaderExtraDiff()`：1 = 展开，0 = 收起 */
    fun diff(scroll: Int): Float = 1f - progress(scroll)

    /** `avatarScale = lerp(intoSize, 96, diff) / 100` */
    fun avatarScale(diff: Float): Float =
        ProfileGooDefaults.lerp(hiddenScale, ProfileHeaderDefaults.AvatarExpandedDp / 100f, diff)

    /** `avatarY = lerp(endY, startY, diff)`（容器左上角） */
    fun avatarTopPx(diff: Float): Float =
        ProfileGooDefaults.lerp(hiddenTopPx, startTopPx, diff)

    /** Telegram 的 `avatarBottom`：姓名/副标题排布的共同基准 */
    fun avatarBottomPx(diff: Float): Float {
        val endNameY = statusBarPx + actionBarPx / 2f * (1f + diff) - avatarTopShiftPx
        return floor(endNameY) + (containerPx * avatarScale(diff) + avatarBottomGapPx) * diff
    }

    fun nameTopPx(diff: Float): Float =
        avatarBottomPx(diff) + nameTopShiftPx + nameCollapseShiftPx * diff

    fun subtitleTopPx(diff: Float): Float =
        avatarBottomPx(diff) + subtitleGapPx + subtitleCollapseShiftPx * diff
}

/**
 * 个人资料头部浮层：大头像 + 姓名 + 副标题，整个头部不跟着列表滚，
 * 而是按 Telegram 13.4.6 的几何公式随滚动进度换算位置与缩放。
 *
 * [scrollState] 只在绘制阶段（`graphicsLayer` / `Canvas`）读取，滚动不触发重组。
 *
 * ## 展开态
 * 头像容器 100dp 缩放 0.96 → 显示 96dp；左上角 `statusBar + 56dp - 21dp`、水平居中。
 * 姓名与副标题从 `avatarBottom` 往下排，姓名再放大 1.12。
 *
 * ## 收起过程（`diff` 从 1 线性到 0）
 * - 头像：`scale = lerp(挖孔半宽 / 100, 0.96, diff)`，`top = lerp(挖孔中心 Y, startY, diff)`；
 * - 姓名/副标题按 `avatarBottom` 同步上移到动作栏居中区（保留显示、不淡出，
 *   与 Telegram 折叠态顶部仍显示昵称和简介一致）；
 * - 融合效果：黑洞与粘连带由 [ProfileGooRenderer] 按 Telegram `ProfileGooeyView` 的
 *   「15px 模糊 + 3× 缩放 + 0.49 alpha 阈值」管线生成；头像自身按同一模糊半径和
 *   `0.75 × 淡出比例` 的透明度叠在黑色剪影上，复现画面里的压暗、黑边与融进挖孔的过程。
 */
@Composable
fun ProfileHeader(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val densityScope = LocalDensity.current
    val statusBarPx = WindowInsets.statusBars.getTop(densityScope).toFloat()
    val screenWidthPx = configuration.screenWidthDp * densityScope.density
    val portrait = configuration.screenHeightDp >= configuration.screenWidthDp
    val notch = remember(view, configuration) {
        if (portrait) readCenterNotch(view, screenWidthPx, densityScope.density) else null
    }
    val geometry = remember(statusBarPx, screenWidthPx, densityScope, notch) {
        with(densityScope) {
            val actionBarPx = ProfileHeaderDefaults.ActionBarHeight.toPx()
            val containerPx = ProfileHeaderDefaults.AvatarContainer.toPx()
            val avatarTopShiftPx = ProfileHeaderDefaults.AvatarTopShift.toPx()
            HeaderGeometry(
                statusBarPx = statusBarPx,
                actionBarPx = actionBarPx,
                collapsePx = ProfileHeaderDefaults.CollapseHeight.toPx(),
                containerPx = containerPx,
                startTopPx = statusBarPx + actionBarPx - avatarTopShiftPx,
                hiddenTopPx = notch?.hiddenCenterYPx ?: ProfileHeaderDefaults.HiddenCenterFallback.toPx(),
                hiddenScale = (notch?.hiddenSizeDp ?: ProfileHeaderDefaults.HiddenAvatarFallbackDp) / 100f,
                notch = notch,
                avatarTopShiftPx = avatarTopShiftPx,
                avatarBottomGapPx = ProfileHeaderDefaults.AvatarBottomGap.toPx(),
                nameTopShiftPx = ProfileHeaderDefaults.NameTopShift.toPx(),
                nameCollapseShiftPx = ProfileHeaderDefaults.NameCollapseShift.toPx(),
                subtitleGapPx = ProfileHeaderDefaults.SubtitleGap.toPx(),
                // Telegram：floor(11 * density)，注意是直接乘 density 得到的 px
                subtitleCollapseShiftPx = floor(11f * density),
                connectGapPx = ProfileHeaderDefaults.GooConnectGap.toPx(),
            )
        }
    }
    val gooRenderer = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ProfileGooRenderer() else null
    }
    val avatarBitmap = remember(view) {
        BitmapFactory.decodeResource(view.resources, R.drawable.profile_avatar)
    }

    val avatarPainter = painterResource(R.drawable.profile_avatar)
    val nameStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 17.5.sp,
        fontWeight = FontWeight.Bold,
    )
    val subtitleStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
    )

    Box(modifier = modifier.fillMaxSize()) {
        // 1. 黑洞 + 粘连轮廓（Telegram ProfileGooeyView 的阈值模糊管线）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diff = geometry.diff(scrollState.value)
            val progress = 1f - diff
            if (progress <= 0f || progress >= 1f) return@Canvas
            val notch = geometry.notch ?: return@Canvas

            val avatarTop = geometry.avatarTopPx(diff)
            val avatarDiameter = geometry.containerPx * geometry.avatarScale(diff)
            val avatarRadius = avatarDiameter / 2f
            val avatarCenter = Offset(size.width / 2f, avatarTop + avatarRadius)

            if (gooRenderer != null && avatarBitmap != null) {
                gooRenderer.draw(
                    canvas = drawContext.canvas.nativeCanvas,
                    density = density,
                    screenWidth = size.width.toInt(),
                    screenHeight = size.height.toInt(),
                    avatarCenter = avatarCenter,
                    avatarRadius = avatarRadius,
                    notchCenter = notch.circleCenter,
                    notchRadius = notch.radiusPx,
                    notchBounds = notch.bounds,
                    progress = progress,
                    avatarBitmap = avatarBitmap,
                )
            } else {
                drawGooFallback(
                    notchCenter = notch.circleCenter,
                    notchRadius = notch.radiusPx,
                    avatarCenter = avatarCenter,
                    avatarRadius = avatarRadius,
                    progress = progress,
                    connectGap = geometry.connectGapPx,
                    density = density,
                    imageAlpha = ProfileGooDefaults.avatarPresence(progress),
                )
            }
        }

        // 2. 头像本体：完全展开时由 Avatar 组件直接画；一旦开始收起就交给上面的 goo 管线整帧绘制
        Avatar(
            painter = avatarPainter,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val diff = geometry.diff(scrollState.value)
                    val progress = 1f - diff
                    val scale = geometry.avatarScale(diff)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    // 布局左缘在 (宽 - 容器)/2，缩放绕左上角，补回半宽差才能保持水平居中
                    translationX = geometry.containerPx / 2f * (1f - scale)
                    translationY = geometry.avatarTopPx(diff)
                    alpha = if (gooRenderer != null && avatarBitmap != null) {
                        if (progress <= 0f) 1f else 0f
                    } else {
                        // 低版本没有 RenderEffect：退回「压暗 + 淡出」的简单过渡
                        when {
                            progress <= 0f -> 1f
                            progress >= 1f -> 0f
                            else -> ProfileGooDefaults.AvatarOverlayAlpha *
                                ProfileGooDefaults.avatarPresence(progress)
                        }
                    }
                },
            size = ProfileHeaderDefaults.AvatarContainer,
            contentDescription = "头像",
        )

        // 4. 姓名与副标题（压在头像上面：最后阶段头像底部会与姓名轻微重叠）
        Text(
            text = "Liomix",
            style = nameStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val diff = geometry.diff(scrollState.value)
                    translationY = geometry.nameTopPx(diff)
                    val scale = 1f + ProfileHeaderDefaults.NameScaleDelta * diff
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 0f)
                },
        )
        Text(
            text = "Mikomi真好用",
            style = subtitleStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val diff = geometry.diff(scrollState.value)
                    translationY = geometry.subtitleTopPx(diff)
                },
        )
    }
}

/**
 * 个人页顶部裸图标操作条：左上主题色板、右上设置齿轮。
 *
 * 位置照 Telegram `SimpleActionBar` 的动作栏：图标在 56dp 动作栏里居中
 * （状态栏下方大致垂直居中），左右与屏幕留 4dp 的触控内缩。
 */
@Composable
internal fun ProfileTopActions(
    onThemeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
            .height(56.dp)
            // Telegram SimpleActionBar：46dp 圆钮、两侧各 6dp、动作栏内居中（顶 5dp）
            // 裸图标沿用同一个圆心：48dp 触控框下，左右内缩 5dp、垂直居中 → 圆心 (29dp, 28dp)
            .padding(horizontal = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onThemeClick) {
            // 进页面自动演一遍，播完停在末帧；点击只负责跳转，不重新触发播放。
            // 素材本身是彩色色板，不能用当前内容色单色化。
            LottiePlayback(
                resId = ComponentR.raw.setting_theme,
                contentDescription = "主题",
                size = IconSize.Large.dp,
                iterations = 1,
            )
        }
        IconButton(onClick = onSettingsClick) {
            MikomiIcon(
                source = IconSource.Settings,
                contentDescription = "设置",
                size = IconSize.Large,
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

/**
 * 读取居中的圆形前摄挖孔（窗口坐标）。
 *
 * 与 Telegram `NotchInfoUtils` + `ProfileGooeyView.onSizeChanged` 同一套判断：
 * 挖孔偏离屏幕中线超过 2dp 或横屏时当作没有挖孔，退回到顶部外 29dp / 24dp 的回退路径。
 */
private fun readCenterNotch(view: View, screenWidthPx: Float, density: Float): CenterNotch? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    val rect = view.rootWindowInsets
        ?.displayCutout
        ?.boundingRects
        ?.firstOrNull { bounds: Rect ->
            bounds.width() > 0 && bounds.height() > 0 &&
                abs(bounds.exactCenterX() - screenWidthPx / 2f) <= 2f * density
        }
        ?: return null
    val width = rect.width().toFloat()
    val height = rect.height().toFloat()
    val radius = min(width, height) / 2f
    // isLikelyCircle：宽度不超过 32dp，或宽不大于高
    if (width > 32f * density && width > height) return null
    return CenterNotch(
        circleCenter = Offset(rect.exactCenterX(), rect.bottom - radius),
        radiusPx = radius,
        bounds = RectF(rect.left.toFloat(), rect.top.toFloat(), rect.right.toFloat(), rect.bottom.toFloat()),
        hiddenCenterYPx = rect.exactCenterY(),
        hiddenSizeDp = 0.5f * width / density,
    )
}

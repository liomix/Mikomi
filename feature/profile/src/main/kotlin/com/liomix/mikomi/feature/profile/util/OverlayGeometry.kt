package com.liomix.mikomi.feature.profile.util

import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.View
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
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
internal object OverlayDefaults {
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
internal data class CenterNotch(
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
internal data class OverlayGeometry(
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
        OverlayGooeyDefaults.lerp(hiddenScale, OverlayDefaults.AvatarExpandedDp / 100f, diff)

    /** `avatarY = lerp(endY, startY, diff)`（容器左上角） */
    fun avatarTopPx(diff: Float): Float =
        OverlayGooeyDefaults.lerp(hiddenTopPx, startTopPx, diff)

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
 * 读取居中的圆形前摄挖孔（窗口坐标）。
 *
 * 与 Telegram `NotchInfoUtils` + `ProfileGooeyView.onSizeChanged` 同一套判断：
 * 挖孔偏离屏幕中线超过 2dp 或横屏时当作没有挖孔，退回到顶部外 29dp / 24dp 的回退路径。
 */
internal fun readCenterNotch(view: View, screenWidthPx: Float, density: Float): CenterNotch? {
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

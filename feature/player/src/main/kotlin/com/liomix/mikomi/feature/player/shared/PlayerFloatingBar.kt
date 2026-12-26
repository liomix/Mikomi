package com.liomix.mikomi.feature.player.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.roundToInt

/** 播放页悬浮栏的固定规格 */
internal object PlayerFloatingBarDefaults {
    /** 回到顶部圆钮直径：与详情页悬浮栏的圆钮同尺寸（56dp） */
    val ButtonSize = 56.dp
}

/**
 * 播放页右下角的「回到顶部」悬浮圆钮。
 *
 * 只在内容离开顶部（[percent] 1..100）时出现：圆内显示当前页面的滚动百分比，
 * 尺寸与详情页悬浮栏圆钮一致（[PlayerFloatingBarDefaults.ButtonSize]），直接复用按钮组件的
 * 默认 `Tinted` 圆形淡主题色底与按压 / 水波纹规则；点击触发 [onScrollToTop] 快速回到顶部，
 * 滚回顶部后百分比归零、圆钮自动隐去。
 *
 * 显示 / 隐藏走轻微淡入 + 缩放，不改变内容布局；退出时圆内保留上一次百分比，避免闪一下 0%。
 *
 * @param percent 当前滚动百分比：0 表示在顶部 / 不可滚动（隐藏），1..100 为进度
 * @param onScrollToTop 点击回到顶部
 * @param modifier 位置与安全区由调用方决定（与详情悬浮栏同一种 BottomEnd 定位方式）
 */
@Composable
internal fun PlayerFloatingBar(
    percent: Int,
    onScrollToTop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 退出动画期间 percent 已经归零：留住最后一帧的有效读数，不让圆内闪成 0%
    var shownPercent by remember { mutableIntStateOf(1) }
    SideEffect {
        if (percent > 0) shownPercent = percent
    }

    AnimatedVisibility(
        visible = percent > 0,
        modifier = modifier,
        enter = fadeIn(tween(Theme.motion.quickMs)) +
            scaleIn(tween(Theme.motion.quickMs), initialScale = 0.85f),
        exit = fadeOut(tween(Theme.motion.quickMs)) +
            scaleOut(tween(Theme.motion.quickMs), targetScale = 0.85f),
    ) {
        IconButton(
            contentDescription = "回到顶部，当前已浏览 $shownPercent%",
            onClick = onScrollToTop,
            size = PlayerFloatingBarDefaults.ButtonSize,
        ) {
            Text(
                text = "$shownPercent%",
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.SemiBold,
                // 跟随 IconButton 注入的 onPrimaryContainer，圆底上可读
                color = LocalContentColor.current,
                maxLines = 1,
            )
        }
    }
}

/**
 * 等高网格当前的滚动百分比（0 = 顶部 / 滚不动，1..100 = 进度）。
 *
 * 算法：首行索引 + 首项已滚过的像素（[LazyGridState.firstVisibleItemScrollOffset]）占可滚动总高度的比例。
 * 网格卡片等高（剧集卡 60dp）且间距固定，所以滚动高度 = 首行 × 行距 + 行内偏移，
 * 可滚动总高度 = 总行高 − 视口高；首尾两端直接钉在 0 / 100，避免取整误差停在 99%。
 */
internal fun LazyGridState.scrollPercent(): Int {
    val info = layoutInfo
    if (info.totalItemsCount == 0) return 0
    // 顶部（或内容不足一屏）：canScrollBackward 为假，圆钮不显示
    if (!canScrollBackward) return 0
    // 已滚到底：直接给 100%
    if (!canScrollForward) return 100
    val first = info.visibleItemsInfo.minByOrNull { it.index } ?: return 0
    val columns = info.maxSpan.coerceAtLeast(1)
    val totalRows = (info.totalItemsCount + columns - 1) / columns
    val firstRow = firstVisibleItemIndex / columns
    val rowHeight = first.size.height.coerceAtLeast(1)
    val spacing = info.mainAxisItemSpacing
    val rowPitch = (rowHeight + spacing).coerceAtLeast(1)
    val viewportHeight = (info.viewportEndOffset - info.viewportStartOffset).coerceAtLeast(1)
    val contentHeight = info.beforeContentPadding + totalRows * rowHeight +
        (totalRows - 1).coerceAtLeast(0) * spacing + info.afterContentPadding
    val maxScroll = (contentHeight - viewportHeight).coerceAtLeast(1)
    val scrolled = firstRow * rowPitch + firstVisibleItemScrollOffset
    val fraction = (scrolled.toFloat() / maxScroll).coerceIn(0f, 1f)
    return (fraction * 100).roundToInt().coerceIn(1, 100)
}

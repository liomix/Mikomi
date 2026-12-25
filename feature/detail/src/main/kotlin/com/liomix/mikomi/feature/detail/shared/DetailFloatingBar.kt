package com.liomix.mikomi.feature.detail.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.LottieIcon
import com.liomix.mikomi.core.component.LottiePlayback
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.component.EnterStart
import com.liomix.mikomi.core.component.rememberRegionEnter
import com.liomix.mikomi.core.component.staggeredReveal
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 悬浮按钮组的固定规格：两个按钮等大、各自独立成圆 */
internal object DetailFloatingBarDefaults {
    /** 单个圆钮的直径，同时也是触控边长 */
    val ButtonSize = 56.dp

    /** 两个圆钮之间的垂直间距（与 `Theme.spacing.lg` 同档） */
    val Gap = 16.dp

    /** 整组占用的高度：两个圆钮 + 中间间距 */
    val TotalHeight = ButtonSize * 2 + Gap

    /** 收藏 Lottie 素材是 512 画布、可见图形约占七成，36dp 盒子约等于 25dp 可见 */
    val CollectIconSize = 36.dp
}

/**
 * 详情页右下角的悬浮操作按钮组：收藏 + 播放，两个圆钮**垂直排列、各自独立**，只放图标不写文字。
 *
 * 每颗直接复用基础组件 [IconButton]（主题色淡底 `primaryContainer` + 深色内容
 * `onPrimaryContainer`，按压缩放与圆角水波纹和文字按钮同一套），不共享底板、不走毛玻璃。
 * 收藏在上、播放在下；位置与安全区由页面通过 `modifier` 决定，组件只管自己长什么样。
 *
 * 收藏按钮用 `detail_collect` 矢量动画：
 * - 未收藏时按 `LocalContentColor`（主题色深色）单色化；
 * - 点收藏后立刻切回素材原色、从第 0 帧演一遍并停在末帧（彩色星星）；
 * - 取消收藏直接回到单色首帧，不倒放整套动画。
 * 视觉切换先于 Room 回写，点下去立刻有反馈；收藏落库后由外部状态校准。
 *
 * 入场：整组随页面转场落定后错峰淡入上浮，收藏在上先出、播放在下后出，只播一次。
 *
 * @param isFavorite 当前是否已收藏（来自本地缓存的行）
 * @param onFavoriteChange 收藏状态发生变化时回调目标状态（true = 收藏，false = 取消收藏）
 * @param onPlayClick 播放按钮点击
 */
@Composable
internal fun DetailFloatingBar(
    isFavorite: Boolean,
    onFavoriteChange: (Boolean) -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 随详情页进入立即起播，与封面飞行同窗
    val enter = rememberRegionEnter(
        ready = true,
        rhythm = Theme.motion.detailEnter,
        start = EnterStart.Immediately,
    )
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(DetailFloatingBarDefaults.Gap),
    ) {
        CollectButton(
            isFavorite = isFavorite,
            onFavoriteChange = onFavoriteChange,
            modifier = Modifier.staggeredReveal(index = 0, enter = enter),
        )
        PlayButton(
            onClick = onPlayClick,
            modifier = Modifier.staggeredReveal(index = 1, enter = enter),
        )
    }
}

@Composable
private fun CollectButton(
    isFavorite: Boolean,
    onFavoriteChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 先按点击结果切视觉状态：不等 Room 回写那一拍，图标立刻变彩并起播
    var collected by rememberSaveable { mutableStateOf(isFavorite) }
    var playRound by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(false) }

    // 本地缓存回写（例如从首页带着已收藏状态进来、或外部同步）后与外部状态对齐；
    // 外部变成未收藏时一并停掉播放态，避免停在彩色末帧
    LaunchedEffect(isFavorite) {
        collected = isFavorite
        if (!isFavorite) playing = false
    }

    IconButton(
        contentDescription = if (collected) "取消收藏" else "收藏",
        onClick = {
            val target = !collected
            collected = target
            if (target) {
                playRound++
                playing = true
            } else {
                playing = false
            }
            onFavoriteChange(target)
        },
        modifier = modifier,
        size = DetailFloatingBarDefaults.ButtonSize,
    ) {
        if (playing) {
            // 换 key 才会从头演：连续点收藏时上一轮还在末帧，不换 key 会接着停住不动
            key(playRound) {
                LottieIcon(
                    resId = ComponentR.raw.detail_collect,
                    contentDescription = null,
                    size = DetailFloatingBarDefaults.CollectIconSize,
                    tint = null,
                    playback = LottiePlayback.Play(iterations = 1),
                )
            }
        } else {
            LottieIcon(
                resId = ComponentR.raw.detail_collect,
                contentDescription = null,
                size = DetailFloatingBarDefaults.CollectIconSize,
                // 已收藏保留素材原色，未收藏跟随 IconButton 注入的主题色深色
                tint = if (collected) null else LocalContentColor.current,
                playback = LottiePlayback.Target(if (collected) 1f else 0f),
            )
        }
    }
}

@Composable
private fun PlayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        contentDescription = "播放",
        onClick = onClick,
        modifier = modifier,
        size = DetailFloatingBarDefaults.ButtonSize,
    ) {
        MikomiIcon(
            source = IconSource.Play,
            contentDescription = null,
            // 颜色跟随 IconButton 注入的主题色深色（LocalContentColor）
            size = IconSize.XLarge,
        )
    }
}

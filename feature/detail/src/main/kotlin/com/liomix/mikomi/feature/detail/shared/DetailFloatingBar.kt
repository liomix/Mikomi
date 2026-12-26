package com.liomix.mikomi.feature.detail.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.EnterStart
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.component.rememberHaptic
import com.liomix.mikomi.core.component.LottieIcon
import com.liomix.mikomi.core.component.LottiePlayback
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.component.rememberRegionEnter
import com.liomix.mikomi.core.component.staggeredReveal
import com.liomix.mikomi.core.theme.GlassKind
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.HapticToken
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

    /** 播放 Lottie 素材同一张 512 画布，与收藏同尺寸盒子，两颗圆钮视觉重量一致 */
    val PlayIconSize = 36.dp
}

/**
 * 详情页右下角的悬浮操作按钮组：收藏 + 播放，两个圆钮**垂直排列、各自独立**，只放图标不写文字。
 *
 * 每颗都是独立的圆形模拟毛玻璃按钮（[Glass]，`kind = Simulated`）：底是固定的白玻璃（这里直接覆写
 * `color = White`，不上升到主题令牌），图标用主题色 `primary`；不共享底板。
 * 按压缩放与圆形水波纹与文字按钮同一套手感。
 * 播放按钮用 `detail_play` 矢量动画（素材原色）：**只在入场时播一遍**并停在末帧，点击不重播，
 * 点击动作直接交给 [onPlayClick]。
 *
 * 收藏在上、播放在下；位置与安全区由页面通过 `modifier` 决定，组件只管自己长什么样。
 *
 * 收藏按钮用 `detail_collect` 矢量动画：
 * - 未收藏时按 `LocalContentColor`（主题色 `primary`）单色化；
 * - 入场也会演一遍，按当前状态定方向：**已收藏顺播一遍**停在彩色末帧，**未收藏逆播一遍**落回单色首帧；
 * - 点收藏后立刻切回素材原色、从第 0 帧演一遍并停在末帧（彩色星星）；
 * - 取消收藏则**逆着播放**（[LottiePlayback.Reverse]）：从彩色末帧倒放回首帧，演完落回单色首帧。
 * 点击有明确的确认震动（[HapticToken.Confirm]）。
 * 视觉切换先于 Room 回写，点下去立刻有反馈；收藏落库后由外部状态校准。
 *
 * ## 已知前提（等收藏链路彻底实现后再收紧）
 * 入场的「顺播 / 逆播」方向直接读 [isFavorite]。当前详情页在本地缓存回来前用首页带来的预览
 * [Anime] 撑头部，而预览里没有收藏信息（`isFavorite` 默认 `false`）：从首页进已收藏的番时，
 * 入场可能先按未收藏逆播，等 Room 回写真实状态后再改顺播。收藏链路彻底实现后（例如把收藏状态
 * 作为独立流 / 在入口传入已知收藏状态），应等真实收藏状态就绪后再起播入场动画。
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
    val haptic = rememberHaptic()
    // 先按点击结果切视觉状态：不等 Room 回写那一拍，图标立刻变彩并起播
    var collected by rememberSaveable { mutableStateOf(isFavorite) }
    var playRound by remember { mutableIntStateOf(0) }
    // 入场即演一遍：已收藏顺播、未收藏逆播（两者互斥，进入组合只走其中一支）
    var playing by remember { mutableStateOf(isFavorite) }
    var reversing by remember { mutableStateOf(!isFavorite) }

    // 本地缓存回写（例如从首页带着已收藏状态进来、或外部同步）后与外部状态对齐。
    // 只处理「外部值与自己刚点的结果不一致」：Room 回写确认本次点击时值本来就相等，
    // 不能顺手把正放 / 倒放状态清掉（否则取消收藏的倒放刚起步就被打回静态帧）。
    //
    // 已知局限：若进入时 [isFavorite] 只是预览占位的 false、真实收藏状态稍后才从 Room 流回来，
    // 这里会当作「外部改了状态」只对齐 collected，不会纠正已经起播的入场方向 ——
    // 等收藏链路彻底实现（收藏状态就绪后再进本组件 / 单独传收藏流）再处理。
    LaunchedEffect(isFavorite) {
        if (collected == isFavorite) return@LaunchedEffect
        collected = isFavorite
        if (!isFavorite) {
            playing = false
            reversing = false
        }
    }

    FloatingGlassButton(
        contentDescription = if (collected) "取消收藏" else "收藏",
        onClick = {
            val target = !collected
            collected = target
            playRound++
            if (target) {
                playing = true
                reversing = false
            } else {
                playing = false
                reversing = true
            }
            haptic(HapticToken.Confirm)
            onFavoriteChange(target)
        },
        modifier = modifier,
    ) {
        when {
            playing -> {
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
            }
            reversing -> {
                // 取消收藏：把收藏那一下逆着倒放回去，演完落回单色首帧
                key(playRound) {
                    LottieIcon(
                        resId = ComponentR.raw.detail_collect,
                        contentDescription = null,
                        size = DetailFloatingBarDefaults.CollectIconSize,
                        tint = null,
                        playback = LottiePlayback.Reverse(
                            onFinished = { reversing = false },
                        ),
                    )
                }
            }
            else -> {
                LottieIcon(
                    resId = ComponentR.raw.detail_collect,
                    contentDescription = null,
                    size = DetailFloatingBarDefaults.CollectIconSize,
                    // 已收藏保留素材原色，未收藏跟随注入的主题色
                    tint = if (collected) null else LocalContentColor.current,
                    playback = LottiePlayback.Target(if (collected) 1f else 0f),
                )
            }
        }
    }
}

@Composable
private fun PlayButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FloatingGlassButton(
        contentDescription = "播放",
        onClick = onClick,
        modifier = modifier,
    ) {
        LottieIcon(
            resId = ComponentR.raw.detail_play,
            contentDescription = null,
            size = DetailFloatingBarDefaults.PlayIconSize,
            tint = null,
            // 只在进入组合时演一遍并停在末帧；点击只走 onClick，不重建也不换 key，因此不会重播
            playback = LottiePlayback.Play(iterations = 1),
        )
    }
}

/**
 * 悬浮圆钮：模拟毛玻璃正圆（固定白底），图标与文字始终用主题色；
 * 按压缩到 90% 再弹回、水波纹裁在圆内，手感与其它按钮一致。
 */
@Composable
private fun FloatingGlassButton(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val contentColor = MaterialTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) FloatingPressedScale else 1f,
        animationSpec = tween(durationMillis = Theme.motion.quickMs),
        label = "floating-button-press",
    )
    Glass(
        role = GlassRole.Overlay,
        kind = GlassKind.Simulated,
        // 只在详情页这组浮钮用的固定白底：不上令牌，直接覆写底色
        color = { Color.White },
        shape = CircleShape,
        modifier = modifier
            .size(DetailFloatingBarDefaults.ButtonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
                content = content,
            )
        }
    }
}

/** 浮层圆钮按下缩放：比普通按钮略轻，浮在页面上不晃 */
private const val FloatingPressedScale = 0.92f

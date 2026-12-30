package com.liomix.mikomi.core.component

import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.Theme

/** 加载动画的默认档位 */
object LoadingDefaults {
    /** 64dp：单看是「一小块在动」，铺在整屏中心时又不会碎成一颗小点 */
    val Size = 64.dp
}

/**
 * 各加载动画可见内容到底边的留白（占 512 画布高度的比例）。
 *
 * 贴纸动画画布都是 512 方图，但人物 / 表情不贴底，直接叠文字会让「图标 → 文字」的
 * 视觉间距忽大忽小；这里按各自底边留白补足到统一基准，未登记的素材按 0 处理。
 */
private val AnimationBottomWhitespace: Map<Int, Float> = mapOf(
    R.raw.loading_player_1 to 0f,
    R.raw.loading_player_2 to 5f / 512f,
    R.raw.loading_player_3 to 14f / 512f,
)

/** 视觉间距基准：取各素材中最大的底边留白 */
private val BaselineBottomWhitespace: Float =
    AnimationBottomWhitespace.values.maxOrNull() ?: 0f

/**
 * 加载态：一段循环播放的动画 + 可选的说明文字。
 *
 * 素材默认 [R.raw.loading_1]；不同页面想换成自己的那只，直接传 [animationRes]
 * （巡礼页用 `R.raw.loading_2`）—— 组件不判断「哪个页面该用哪只」，那是页面的知识。
 *
 * ## 尺寸与位置
 * 组件自身**只占内容大小**，不 `fillMaxSize`：调用方给 `Modifier.fillMaxSize()` 它就居中铺满，
 * 给 `Modifier.size(80.dp)` 它就是一个小角落里的指示器。自带 `fillMaxSize` 的话第二种用法就得先拆掉。
 *
 * ## 为什么配文是可选的
 * 一句话就能解释的加载（「正在搜寻附近的圣地」）比一只转圈的动画更让人安心；
 * 单纯等一下的场景则不需要多一行字，所以默认不传就没有。
 *
 * @param animationRes `res/raw` 下的循环动画
 * @param size 动画盒子的边长
 * @param text 动画下方的说明；null 时只有动画
 * @param textColor 说明文字颜色：默认随页面内容色；压在视频 / 黑底浮层上时传固定亮色
 */
@Composable
fun Loading(
    modifier: Modifier = Modifier,
    @RawRes animationRes: Int = R.raw.loading_1,
    size: Dp = LoadingDefaults.Size,
    text: String? = null,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            LottieIcon(
                resId = animationRes,
                // 动画本身就是「正在加载」的语义，但读屏拿不到画面，得用文字交代
                contentDescription = "加载中",
                size = size,
                tint = null,
                playback = LottiePlayback.Play(),
            )
            if (text != null) {
                val bottomWhitespace = AnimationBottomWhitespace[animationRes] ?: 0f
                Spacer(Modifier.height(Theme.spacing.sm + size * (BaselineBottomWhitespace - bottomWhitespace)))
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = textColor,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

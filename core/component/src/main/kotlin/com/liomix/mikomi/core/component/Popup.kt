package com.liomix.mikomi.core.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.liomix.mikomi.core.theme.Theme

/** 弹窗动效的固定规格 */
object PopupDefaults {
    /** 入场 / 退场起始缩放：略小着放大到位，像「弹」出来 */
    const val EnterScale = 0.86f
}

/**
 * 弹窗：按 [visible] 缩放 + 淡入淡出，退场动画结束才卸载。
 *
 * 位移 / 缩放 / 透明度由同一个进度驱动（`standardMs` + `enterEasing`），进出场与打断都连续；
 * 变换只走绘制层，不改变布局与命中区。组件只负责显隐动效，不拦截触摸，
 * 表面（玻璃底 / 形状）与内部布局交给 [content] 自己决定，位置由调用方的 `modifier` 决定。
 *
 * @param visible 是否显示；置 false 后等退场动画放完再卸载内容
 * @param enterScale 起始缩放（< 1），展开到位回到 1x
 * @param content 弹窗内容；退场期间仍保持最后一帧内容，由调用方自行保留需要的数据
 */
@Composable
fun Popup(
    visible: Boolean,
    modifier: Modifier = Modifier,
    enterScale: Float = PopupDefaults.EnterScale,
    content: @Composable BoxScope.() -> Unit,
) {
    val motion = Theme.motion
    val spec = tween<Float>(
        durationMillis = motion.standardMs,
        easing = motion.enterEasing,
    )
    // 显隐进度的唯一事实源：0 = 收起，1 = 完全展开
    val progress = remember { Animatable(0f) }
    // 退场动画结束前仍留在组合里；visible 变 false 后等进度收回 0 再卸载
    var mounted by remember { mutableStateOf(visible) }

    LaunchedEffect(visible) {
        if (visible) {
            mounted = true
            progress.animateTo(1f, spec)
        } else if (mounted) {
            progress.animateTo(0f, spec)
            mounted = false
        }
    }

    if (!visible && !mounted) return

    Box(
        modifier = modifier.graphicsLayer {
            val t = progress.value
            alpha = t
            scaleX = enterScale + (1f - enterScale) * t
            scaleY = scaleX
        },
        content = content,
    )
}

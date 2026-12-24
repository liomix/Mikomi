package com.liomix.mikomi.core.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image as ComposeImage
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.Theme

/** 头像的默认档位 */
object AvatarDefaults {
    /** 常规圆形头像边长；大头像由页面给尺寸 */
    val Size: Dp = 40.dp

    /** 毛玻璃外圈宽度：头像图内缩这一圈，玻璃才露出来 */
    val GlassInset: Dp = 3.dp
}

/** 头像外圈玻璃：默认浮层档，或随页面滚动的动态底色/透明度 */
sealed interface AvatarGlass {
    data object Overlay : AvatarGlass
    class Dynamic(val color: () -> Color, val alpha: () -> Float) : AvatarGlass
}

/**
 * 头像（Painter 入口）：圆形裁切 + 居中铺满的唯一入口。
 * 圆角与裁切不交给调用方 —— 头像永远是正圆。
 *
 * @param glass 外圈毛玻璃，默认无；[AvatarGlass.Dynamic] 可随滚动插值
 */
@Composable
fun Avatar(
    painter: Painter,
    modifier: Modifier = Modifier,
    size: Dp = AvatarDefaults.Size,
    contentDescription: String? = null,
    glass: AvatarGlass? = null,
) {
    AvatarSurface(modifier = modifier, size = size, glass = glass) {
        ComposeImage(
            painter = painter,
            contentDescription = contentDescription,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
        )
    }
}

/**
 * 头像（图片模型入口）：接受 Coil 能加载的 model。
 * [fallback] 垫在图片下面；不传时用默认头像图。毛玻璃外圈见 [AvatarGlass]。
 *
 * @param fallback 图片未就绪时的兜底内容；`null` 走默认头像
 * @param skeleton 是否用圆形骨架占位，加载成功后淡出
 * @param onLoadStateChange 加载状态变化回调
 */
@Composable
fun Avatar(
    model: Any?,
    modifier: Modifier = Modifier,
    size: Dp = AvatarDefaults.Size,
    contentDescription: String? = null,
    fallback: (@Composable BoxScope.() -> Unit)? = null,
    glass: AvatarGlass? = null,
    skeleton: Boolean = false,
    onLoadStateChange: ((ImageLoadState) -> Unit)? = null,
) {
    var loaded by rememberSaveable(model) { mutableStateOf(false) }
    AvatarSurface(modifier = modifier, size = size, glass = glass) {
        if (!skeleton) {
            if (fallback != null) {
                fallback()
            } else {
                ComposeImage(
                    painter = painterResource(R.drawable.avatar_default),
                    contentDescription = if (model == null) contentDescription else null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        if (model != null) {
            Image(
                model = model,
                modifier = Modifier.matchParentSize(),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                onLoadStateChange = { state ->
                    if (state == ImageLoadState.Success) loaded = true
                    onLoadStateChange?.invoke(state)
                },
            )
        }
        if (skeleton) {
            AnimatedVisibility(
                visible = !loaded,
                modifier = Modifier.matchParentSize(),
                exit = fadeOut(tween(durationMillis = Theme.motion.quickMs)),
            ) {
                Skeleton(modifier = Modifier.fillMaxSize(), shape = CircleShape)
            }
        }
    }
}

/** 头像外形：正圆裁切、可选毛玻璃外圈、铺在下面的 surfaceVariant 底 */
@Composable
private fun AvatarSurface(
    modifier: Modifier,
    size: Dp,
    glass: AvatarGlass?,
    content: @Composable BoxScope.() -> Unit,
) {
    val roleColor = Theme.layer.overlay
    val roleAlpha = Theme.glass.alphaOf(GlassRole.Overlay)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (glass != null) {
            val color = when (glass) {
                AvatarGlass.Overlay -> { { roleColor } }
                is AvatarGlass.Dynamic -> glass.color
            }
            val alpha = when (glass) {
                AvatarGlass.Overlay -> { { roleAlpha } }
                is AvatarGlass.Dynamic -> glass.alpha
            }
            Glass(
                role = GlassRole.Overlay,
                alpha = alpha,
                shape = CircleShape,
                color = color,
                modifier = Modifier.matchParentSize(),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(if (glass != null) AvatarDefaults.GlassInset else 0.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

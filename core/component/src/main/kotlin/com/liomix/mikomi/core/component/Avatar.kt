package com.liomix.mikomi.core.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.Theme

/** 头像的默认档位 */
object AvatarDefaults {
    /** 列表行、评论、成员条里的常规圆形头像；大头像（资料页头部）由页面自己给尺寸 */
    val Size: Dp = 40.dp

    /** 毛玻璃外圈的宽度：头像图内缩这一圈，玻璃才看得见 */
    val GlassInset: Dp = 3.dp
}

/**
 * 头像：圆形裁切 + 居中铺满（CenterCrop）的唯一入口。
 *
 * 不关心图片从哪来：[painter] 给本地/矢量图，[Avatar] 的 `model` 重载给网络图（Coil）。
 * 尺寸由调用方按场合给，圆角和裁切不交给调用方 —— 头像永远是正圆，
 * 不然不同页面各自写 `clip(RoundedCornerShape(...))` 会冒出八角、椭圆、带描边等七八种版本。
 *
 * ## 毛玻璃外圈（默认关闭）
 * `glass = true` 时，头像外多一圈 [Glass] 圆环（真模糊取景 + 染色 + 发丝边），头像图内缩
 * [AvatarDefaults.GlassInset] 让这圈玻璃露出来 —— 浮在图片上的场合（首页顶栏）用它，
 * 其余页面默认保持干净的圆头像。玻璃底材默认取 `GlassRole.Overlay`，需要随页面滚动插值时
 * 由调用方传 `glassColor` / `glassAlpha`（都是绘制阶段求值的 lambda，逐帧变化不触发重组）。
 *
 * @param painter 已经解码好的图（`painterResource` / 矢量等）
 * @param size 头像边长，默认 [AvatarDefaults.Size]
 * @param contentDescription 无障碍描述；旁边已经有名字时传 `null` 避免重复朗读
 * @param glassColor 毛玻璃底材覆写，`null` 时取 `Overlay` 层的底色
 * @param glassAlpha 毛玻璃染色不透明度覆写，`null` 时取 `Overlay` 档的透明度
 */
@Composable
fun Avatar(
    painter: Painter,
    modifier: Modifier = Modifier,
    size: Dp = AvatarDefaults.Size,
    contentDescription: String? = null,
    glass: Boolean = false,
    glassColor: (() -> Color)? = null,
    glassAlpha: (() -> Float)? = null,
) {
    AvatarSurface(
        modifier = modifier,
        size = size,
        glass = glass,
        glassColor = glassColor,
        glassAlpha = glassAlpha,
    ) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop,
        )
    }
}

/**
 * 头像（图片模型）：接受 Coil 能加载的 `model`（URL、`ImageRequest`、字节数组……）。
 *
 * [fallback] 垫在图片下面：加载中图片是透明的，会露出兜底内容；加载失败同理。
 * 不传时就用全 App 通用的默认头像图 [R.drawable.avatar_default]（个人页、首页顶栏、设置账号卡片共用）。
 * 毛玻璃外圈见上面的 painter 重载说明，默认关闭。
 *
 * @param model 图片模型，`null` 时只显示 [fallback]
 * @param size 头像边长，默认 [AvatarDefaults.Size]
 * @param fallback 图片未就绪时的兜底内容（首字、占位图标）；`null` 走默认头像
 * @param glassColor 毛玻璃底材覆写，`null` 时取 `Overlay` 层的底色
 * @param glassAlpha 毛玻璃染色不透明度覆写，`null` 时取 `Overlay` 档的透明度
 */
@Composable
fun Avatar(
    model: Any?,
    modifier: Modifier = Modifier,
    size: Dp = AvatarDefaults.Size,
    contentDescription: String? = null,
    fallback: (@Composable BoxScope.() -> Unit)? = null,
    glass: Boolean = false,
    glassColor: (() -> Color)? = null,
    glassAlpha: (() -> Float)? = null,
) {
    AvatarSurface(
        modifier = modifier,
        size = size,
        glass = glass,
        glassColor = glassColor,
        glassAlpha = glassAlpha,
    ) {
        if (fallback != null) {
            fallback()
        } else {
            Image(
                painter = painterResource(R.drawable.avatar_default),
                contentDescription = if (model == null) contentDescription else null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        }
        if (model != null) {
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/**
 * 头像外形：正圆裁切、可选的毛玻璃外圈、以及铺在下面的 `surfaceVariant` 底。
 *
 * 玻璃层是 `matchParentSize` 的兄弟节点，绘制在头像图下面；内层再按 [AvatarDefaults.GlassInset]
 * 内缩并裁圆，所以那圈玻璃不是「贴在图片上的滤镜」，而是真正从头像边缘露出来的磨砂环。
 */
@Composable
private fun AvatarSurface(
    modifier: Modifier,
    size: Dp,
    glass: Boolean,
    glassColor: (() -> Color)?,
    glassAlpha: (() -> Float)?,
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
        if (glass) {
            Glass(
                role = GlassRole.Overlay,
                alpha = glassAlpha ?: { roleAlpha },
                shape = CircleShape,
                color = glassColor ?: { roleColor },
                modifier = Modifier.matchParentSize(),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(if (glass) AvatarDefaults.GlassInset else 0.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

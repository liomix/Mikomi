package com.liomix.mikomi.core.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** 头像的默认档位 */
object AvatarDefaults {
    /** 列表行、评论、成员条里的常规圆形头像；大头像（资料页头部）由页面自己给尺寸 */
    val Size: Dp = 40.dp
}

/**
 * 头像：圆形裁切 + 居中铺满（CenterCrop）的唯一入口。
 *
 * 不关心图片从哪来：[painter] 给本地/矢量图，[Avatar] 的 `model` 重载给网络图（Coil）。
 * 尺寸由调用方按场合给，圆角和裁切不交给调用方 —— 头像永远是正圆，
 * 不然不同页面各自写 `clip(RoundedCornerShape(...))` 会冒出八角、椭圆、带描边等七八种版本。
 *
 * @param painter 已经解码好的图（`painterResource` / 矢量等）
 * @param size 头像边长，默认 [AvatarDefaults.Size]
 * @param contentDescription 无障碍描述；旁边已经有名字时传 `null` 避免重复朗读
 */
@Composable
fun Avatar(
    painter: Painter,
    modifier: Modifier = Modifier,
    size: Dp = AvatarDefaults.Size,
    contentDescription: String? = null,
) {
    Image(
        painter = painter,
        contentDescription = contentDescription,
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentScale = ContentScale.Crop,
    )
}

/**
 * 头像（图片模型）：接受 Coil 能加载的 `model`（URL、`ImageRequest`、字节数组……）。
 *
 * [fallback] 垫在图片下面：加载中图片是透明的，会露出兜底内容；加载失败同理。
 * 典型的兜底是首字母或人像图标，也可以什么都不传，只剩 `surfaceVariant` 底色。
 *
 * @param model 图片模型，`null` 时只显示 [fallback]
 * @param size 头像边长，默认 [AvatarDefaults.Size]
 * @param fallback 图片未就绪时的兜底内容（首字、占位图标）
 */
@Composable
fun Avatar(
    model: Any?,
    modifier: Modifier = Modifier,
    size: Dp = AvatarDefaults.Size,
    contentDescription: String? = null,
    fallback: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        fallback()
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

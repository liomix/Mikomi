package com.liomix.mikomi.core.component.icon

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.MikomiTheme

/**
 * 唯一的图标渲染入口：尺寸只从 IconSize 令牌取，颜色默认跟随当前内容色。
 *
 * 不要在这里放业务语义（比如「播放中显示暂停」），那属于业务通用组件的事。
 * 这里只保证「同样语义的图标，在所有页面里大小一致、基线一致」。
 */
@Composable
fun MikomiIcon(
    source: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: IconSize = MikomiTheme.iconSize,
) {
    Icon(
        imageVector = source,
        contentDescription = contentDescription,
        modifier = modifier.size(size.dp),
        tint = tint,
    )
}

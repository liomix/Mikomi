package com.liomix.mikomi.core.component

import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.Theme

/** 触发滚动前的停留时长：先让读者看清开头 */
private const val ScrollInitialDelayMs = 1_200

/** 一轮跑完后的停顿：从头重跑前留一拍呼吸 */
private const val ScrollRepeatDelayMs = 1_200

/** 滚动速度（dp/s） */
private val ScrollVelocity = 32.dp

/**
 * 单行可滚动文字：放得下时与普通 Text 完全相同；超宽时不换行、不截断，
 * 而是从左往右匀速滚动展示全文，首尾按 [Theme] 间距留缝后无缝重跑。
 *
 * 基本通用组件：只认识文字与样式，不认识任何业务类型。
 * 溢出判断、动画图层与无障碍都交给平台 `basicMarquee`，这里只固定滚动语义。
 */
@Composable
fun TextScrolling(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
) {
    Text(
        text = text,
        modifier = modifier.basicMarquee(
            iterations = Int.MAX_VALUE,
            animationMode = MarqueeAnimationMode.Immediately,
            initialDelayMillis = ScrollInitialDelayMs,
            repeatDelayMillis = ScrollRepeatDelayMs,
            velocity = ScrollVelocity,
            spacing = MarqueeSpacing(Theme.spacing.xl),
        ),
        color = color,
        style = style,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
    )
}

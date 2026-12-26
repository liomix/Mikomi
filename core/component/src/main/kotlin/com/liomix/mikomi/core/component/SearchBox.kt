package com.liomix.mikomi.core.component

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme

/** 三个尺寸。高度与旧版同档（40dp），改档位只改这里 */
object SearchBoxDefaults {
    /** 一条输入行，不是能随页面拉高的容器；两个页面里的搜索框高度不同会被读成换了个控件 */
    val Height = 40.dp

    /**
     * 40 高的胶囊里用 20 的图标：24 会让图标在视觉上压过 14sp 的文字，
     * 而搜索框里图标是配角，主角是那行字
     */
    val LeadingIconSize = IconSize.Medium

    /** 尾部清除键的触控区。整条栏只有 40 高，撑不到 48，32 是这个高度下能给的最大方框 */
    val ClearButtonSize = 32.dp
}

/**
 * 搜索框：胶囊壳 + 放大镜 + 单行输入 + 清除键，完整成品。
 *
 * 玻璃走 `Overlay` 档（不随卡片透明度变淡）；聚焦时只画一条品牌色描边。
 * 键盘动作固定为「搜索」；文本归调用方持有的 [TextFieldState]，组件不存副本。
 *
 * @param state 输入框状态，由调用方持有
 * @param placeholder 占位提示
 * @param width 输入框宽度；不传铺满，传了固定
 * @param height 输入框高度，默认 [SearchBoxDefaults.Height]
 * @param onFocusChanged 焦点进出回调
 * @param onSearch 按下搜索时回调；为 null 时只收键盘
 * @param onClear 点尾部清除键的动作；默认只清文本不抢焦点（清完多半接着打），
 *   页面要借「清除」做额外动作（如退页）时可覆写
 */
@Composable
fun SearchBox(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索",
    width: Dp = Dp.Unspecified,
    height: Dp = SearchBoxDefaults.Height,
    onFocusChanged: ((Boolean) -> Unit)? = null,
    onSearch: (() -> Unit)? = null,
    onClear: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val textStyle = MaterialTheme.typography.bodyMedium
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val keyboard = LocalSoftwareKeyboardController.current
    val empty = state.text.isEmpty()

    LaunchedEffect(focused) { onFocusChanged?.invoke(focused) }

    Box(
        modifier = modifier
            .then(if (width == Dp.Unspecified) Modifier.fillMaxWidth() else Modifier.width(width))
            .height(height)
            .clip(CircleShape),
    ) {
        Glass(
            role = GlassRole.Overlay,
            shape = CircleShape,
            // 聚焦那一帧由下面这道接管，同一位置只画一条边
            border = !focused,
            modifier = Modifier.matchParentSize(),
        )
        if (focused) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(width = Theme.dimension.hairline, color = scheme.primary, shape = CircleShape),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = Theme.spacing.md,
                    end = if (empty) Theme.spacing.md else Theme.spacing.xs,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MikomiIcon(
                source = IconSource.Search,
                // 图标是装饰：输入框自己会念这个动作，图标再念一遍等于说两次
                contentDescription = null,
                size = SearchBoxDefaults.LeadingIconSize,
                tint = scheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(Theme.spacing.sm))

            BasicTextField(
                state = state,
                modifier = Modifier.weight(1f),
                textStyle = textStyle.copy(color = scheme.onSurface),
                // 单行：回车就是「搜索」，不换行也就不会把 40 高的胶囊撑高
                lineLimits = TextFieldLineLimits.SingleLine,
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = KeyboardActionHandler { performDefaultAction ->
                    performDefaultAction()
                    keyboard?.hide()
                    onSearch?.invoke()
                },
                interactionSource = interaction,
                // 占位文字走装饰器而不是在外面叠一个 Text：共用同一块区域，基线不会差一两个像素，
                // 有内容时也不必再手动藏
                decorator = TextFieldDecorator { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (empty) {
                            Text(
                                text = placeholder,
                                style = textStyle,
                                color = scheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        innerTextField()
                    }
                },
            )

            if (!empty) {
                ClearButton(onClick = onClear ?: state::clearText)
            }
        }
    }
}

/** 清除键：默认只清文本，不抢焦点 —— 清完多半还要接着打，收键盘等于让用户再点一次；页面可覆写动作 */
@Composable
private fun ClearButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        modifier = modifier
            .size(SearchBoxDefaults.ClearButtonSize)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MikomiIcon(
            source = IconSource.Close,
            contentDescription = "清除",
            size = IconSize.Small,
            tint = tint,
        )
    }
}

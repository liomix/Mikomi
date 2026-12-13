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
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.Theme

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
 * 搜索框：胶囊壳 + 放大镜 + 一行可编辑文本 + 尾部的清除键。
 *
 * 尺寸照旧版（高 40、`bodyMedium` 14sp、胶囊形），横向内边距与新项目的间距令牌对齐：
 * 左 12（`spacing.md`）、右 12；出现清除键时右侧收到 4（`spacing.xs`），否则按钮会顶到圆角上。
 *
 * ## 玻璃，但用 `Overlay` 档
 * 输入件要的是和别处同一套材质（半透底 + 微光 + 发丝边），但它不该跟着「卡片透明度」一起淡 ——
 * 卡片调到最透时，输入框整块消失不是输入框该有的行为。所以走
 * `Glass(role = GlassRole.Overlay)`：0.92 是常量、跟设置无关，轨道看起来仍是这个 App 的东西，
 * 而不是一块 M3 色板。
 *
 * ## 焦点
 * 获得焦点时边框换成品牌色。光标闪烁只说明「键盘开着」，边框说明「是哪一处在收字」——
 * 一屏有两个输入件时这点区别是必要的。
 *
 * 描边因此只有**一条**：聚焦时由我们自己画品牌色（`Glass(border = false)`），
 * 而不是在发丝边上再压一道 1dp —— 两条同位置的描边在圆角处会各留半个像素，看得出来。
 *
 * ## 键盘
 * 输入法动作固定是「搜索」，按下时先走默认行为（收键盘）再回调 [onSearch]：
 * 收键盘是搜索这个动作的一部分，让每个调用方各写一遍迟早会漏。
 *
 * ## 文本归调用方
 * 收 [TextFieldState] 而不是 `(value, onValueChange)`：文本是**页面级的输入态**，
 * 由页面 `rememberTextFieldState()` 持有，业务侧要看就用 `snapshotFlow { state.text }` 订阅。
 * 组件不在内部存副本，也就没有「外部值和输入框谁先到」的同步问题；
 * 清空、防抖、只取非空串都是页面的决定，组件只负责在按清除键时 `clearText()`。
 *
 * @param state 输入框状态，由调用方持有
 * @param placeholder 占位提示，单行省略；有内容时自动隐藏
 * @param onFocusChanged 焦点进出。页面靠它决定「要不要把建议面板摆出来」——
 *   输入框自己不会长出一个面板，那属于页面的事
 * @param onSearch 按下输入法「搜索」时回调；为 null 时只收键盘
 */
@Composable
fun SearchBox(
    state: TextFieldState,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索",
    onFocusChanged: ((Boolean) -> Unit)? = null,
    onSearch: (() -> Unit)? = null,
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
            .fillMaxWidth()
            .height(SearchBoxDefaults.Height)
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
                    .border(width = 1.dp, color = scheme.primary, shape = CircleShape),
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
                ClearButton(onClick = state::clearText)
            }
        }
    }
}

/** 清除键：只清文本，不抢焦点 —— 清完多半还要接着打，收键盘等于让用户再点一次 */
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

package com.liomix.mikomi.core.component

import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.Theme

/** 空状态的默认档位 */
object EmptyStateDefaults {
    /** 120dp：插画要看得清脸，又不能大到把「为什么空」那一行字挤到屏外 */
    val IllustrationSize = 120.dp
}

/**
 * 空状态：一张插画 + 一句「结论，请动作」。
 *
 * 句式固定为「[text]，请[actionText]」：
 * - [text] 说明发生了什么：「加载失败」「暂无收藏」；
 * - 「请」和前半句一样是普通文字，只有 [actionText]（如「重试」）由主题色标识可点，
 *   点击直接触发 [onAction]（不另起按钮）。没有出路时只传 [text]。
 *
 * 只用一行话把空态说完：插画已经交代情绪，不再叠第二行解释。
 *
 * 和 [Loading] 同一个约定：自身只占内容大小，铺满还是占一角由 `modifier` 决定。
 * 左右各留 `spacing.lg`，长句不会贴着屏幕边折行。
 *
 * @param text 结论前半句，如「加载失败」
 * @param actionText 可点击的动作词，如「重试」（前面自动补「请」，整句如「加载失败，请重试」）；需与 [onAction] 成对出现
 * @param onAction 点击动作词触发（如真去重试）
 * @param illustrationRes `res/raw` 下的循环动画
 * @param illustrationSize 插画的边长
 */
@Composable
fun EmptyState(
    text: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    @RawRes illustrationRes: Int = R.raw.empty,
    illustrationSize: Dp = EmptyStateDefaults.IllustrationSize,
) {
    require((actionText == null) == (onAction == null)) {
        "EmptyState 的 actionText 与 onAction 必须成对出现"
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(horizontal = Theme.spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            LottieIcon(
                resId = illustrationRes,
                // 插画是情绪，不是信息：结论由下面那行字说，插画不必再念一遍
                contentDescription = null,
                size = illustrationSize,
                tint = null,
                playback = LottiePlayback.Play(),
            )
            Spacer(Modifier.height(Theme.spacing.lg))
            Text(
                text = emptyStateSentence(
                    text = text,
                    actionText = actionText,
                    actionColor = MaterialTheme.colorScheme.primary,
                    onAction = onAction,
                ),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 拼出「xxxx，请yyy」：整句普通文字，「请」不参与着色，只有动作词 [actionText]
 * 由主题色 + 半粗体标出可点，点击直接走 [onAction]。
 */
private fun emptyStateSentence(
    text: String,
    actionText: String?,
    actionColor: Color,
    onAction: (() -> Unit)?,
): AnnotatedString = buildAnnotatedString {
    append(text)
    if (actionText != null && onAction != null) {
        append("，请")
        withLink(
            LinkAnnotation.Clickable(
                tag = "empty-state-action",
                styles = TextLinkStyles(
                    style = SpanStyle(
                        color = actionColor,
                        fontWeight = FontWeight.SemiBold,
                    ),
                ),
                linkInteractionListener = { onAction() },
            ),
        ) {
            append(actionText)
        }
    }
}

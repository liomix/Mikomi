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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.theme.Theme

/** 空状态的默认档位 */
object EmptyStateDefaults {
    /** 120dp：插画要看得清脸，又不能大到把「为什么空」那两行字挤到屏外 */
    val IllustrationSize = 120.dp
}

/**
 * 空状态：一张插画 + 一句结论 + 一句解释 + 一个可选的动作。
 *
 * 素材默认 [R.raw.empty]，配色与加载动画同一套（同一位角色的系列贴纸）。
 *
 * ## 为什么分成三层文字
 * - [title] 是**结论**：「还没有收藏」——一句话说清发生了什么；
 * - [description] 是**解释**：「点作品页的爱心就会出现在这里」——告诉用户怎么办；
 * - [action] 是**出口**：重试、去逛逛。空状态最怕只说了「没有」却没给出路。
 *
 * 三层都可省：只给 [title] 就是一句话；不给 [action] 就没有按钮。但不要用 [description]
 * 去重复 [title] 的意思，两行说同一件事比一行更让人烦。
 *
 * ## 尺寸与位置
 * 和 [Loading] 同一个约定：自身只占内容大小，铺满还是占一角由 `modifier` 决定。
 * 左右各留 `spacing.lg`，长句不会贴着屏幕边折行。
 *
 * @param title 结论，单行也好多行也好，居中
 * @param description 解释，可省
 * @param illustrationRes `res/raw` 下的循环动画
 * @param illustrationSize 插画的边长
 * @param action 动作槽位（如「重试」按钮），可省
 */
@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    @RawRes illustrationRes: Int = R.raw.empty,
    illustrationSize: Dp = EmptyStateDefaults.IllustrationSize,
    action: (@Composable () -> Unit)? = null,
) {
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
                text = title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (description != null) {
                Spacer(Modifier.height(Theme.spacing.sm))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (action != null) {
                Spacer(Modifier.height(Theme.spacing.xl))
                action()
            }
        }
    }
}

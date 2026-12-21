package com.liomix.mikomi.feature.settings.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.designsystem.Theme

/**
 * 设置项卡片：玻璃卡片 + 可选的「标题行（标题 / 小字说明 / 右侧控件）」+ 内容。
 *
 * 与 [SettingPageCard] 的区别：
 * - [SettingPageCard] 是设置主页的「分组入口」卡片：品牌蓝标题、可整卡跳转、带前进箭头，
 *   内容区排 [SettingSubCard] 子入口；
 * - [SettingCard] 是外观设置页的「设置项面板」：标题是普通正文色（与主题页卡内标题一致）、
 *   没有箭头，内容自己决定（开关、滑杆、分隔线、通栏可点行）。
 *
 * 标题行左侧是纵向的标题 + 小字说明（`bodySmall`、`onSurfaceVariant`），右侧 [trailing]
 * 放开关这类控件 —— 开关卡就是「标题 + 说明 + Switch」整张卡一个入口。
 * 主题页那种全宽内容可以只传 `contentPadding = PaddingValues()`，标题与内容全部自己排。
 *
 * 默认给 `md` 内边距；分隔线、通栏可点行要铺到卡片边缘时传 `contentPadding = PaddingValues()`。
 *
 * @param modifier 追加在卡片外层（卡片默认全宽）
 * @param title 卡片标题（`titleMedium`），可省
 * @param description 标题下方的小字说明，可省
 * @param contentPadding 卡片内容（含标题行）的内边距；全宽内容传 `PaddingValues()`
 * @param trailing 标题行右侧的控件（如开关），可省
 * @param content 标题行下方的附加内容，纵向排列
 */
@Composable
fun SettingCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    description: String? = null,
    contentPadding: PaddingValues = PaddingValues(Theme.spacing.md),
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Container(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
    ) {
        if (title != null || trailing != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Theme.spacing.md),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    if (title != null) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                    if (description != null) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                trailing?.invoke()
            }
        }
        content()
    }
}

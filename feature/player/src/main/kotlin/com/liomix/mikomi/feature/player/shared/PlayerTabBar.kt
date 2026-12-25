package com.liomix.mikomi.feature.player.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.TabBar
import com.liomix.mikomi.core.component.TabBarStyle
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.TagStyle
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import java.util.Locale

/** 播放页的两个内容标签：枚举顺序即标签顺序 */
enum class PlayerTab(val label: String) {
    Episodes("剧集"),
    Comments("评论"),
}

private val PlayerTabBarItems = PlayerTab.entries.map { it.label }

/** 数据源标签的最大宽度：源名 + 线路名太长时省略，不把左侧标签挤没 */
private val SourceTagMaxWidth = 150.dp

/**
 * 播放页导航条：左侧「剧集 / 评论」用 [TabBar] 的下划线样式并**紧挨着靠左**，
 * 右侧是两个展示型 [Tag] —— 弹幕圆形开关（只放图标）与数据源标签（云图标 + 源名 + 当前线路）。
 *
 * 标签栏不铺满剩余宽度：栏宽按「最宽标签文字 + 两侧留白」× 标签数算（[TabBar] 每格等宽），
 * 两个标签因此挨在一起、整组贴左；中间用 `weight` 占位把右侧两个标签推到行尾。
 *
 * 底部一条 1dp 发丝线把标签栏与内容区分开；下划线指示器正压在这条线上滑动
 * （线先画、栏后画 —— 下划线覆盖线的那一段，线像轨道，指示器像滑块）。
 *
 * 两个 Tag 都用 [TagStyle.Display]：
 * - 弹幕开关：显式传 `Shape = CircleShape` + 四边等宽 `sm` 内边距，做成正圆（20 图标 + 2×8 = 36dp，与数据源标签等高）；
 *   按开关语义挂 `toggleable`（读屏报开关状态），图标随开 / 关换 `DanmakuOn` / `DanmakuOff`；
 * - 数据源标签：云图标 + 源名-线路号（如「DM84-3」），按按钮语义挂 `clickable`，点击进入换源。
 * 行为不塞进 Tag 组件本身（展示标签不接收 onClick），而是由调用方通过 modifier 显式附加。
 *
 * @param selectedTab 当前内容标签
 * @param onTabSelect 点标签或拖动下划线后回调
 * @param danmakuEnabled 弹幕是否开启：决定胶囊里是开启还是关闭图标
 * @param onDanmakuToggle 点弹幕胶囊
 * @param sourceName 当前视频源名；为空时不显示该标签（还没探到源）
 * @param lineName 当前线路名（线路1、线路2…）：取号拼在源名后显示为「DM84-3」
 * @param onSourceClick 点当前数据源标签（换源）
 * @param commentCount 评论数：大于 0 时在「评论」标签右侧紧跟一枚数量 Tag（如 1k）；null/0 不显示
 */
@Composable
internal fun PlayerTabBar(
    selectedTab: PlayerTab,
    onTabSelect: (PlayerTab) -> Unit,
    danmakuEnabled: Boolean,
    onDanmakuToggle: () -> Unit,
    sourceName: String,
    lineName: String,
    onSourceClick: () -> Unit,
    commentCount: Int? = null,
    modifier: Modifier = Modifier,
) {
    val tagShape = MaterialTheme.shapes.small
    val textStyle = MaterialTheme.typography.titleSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val cellPadding = Theme.spacing.md
    // 栏宽 = （最宽标签文字 + 两侧呼吸）× 标签数：[TabBar] 每格等宽，这样两标签刚好挨着靠左
    val tabsWidth = remember(textStyle, density, cellPadding) {
        val widest = PlayerTabBarItems.maxOf { label ->
            with(density) {
                measurer.measure(label, textStyle, maxLines = 1, softWrap = false).size.width.toDp()
            }
        }
        (widest + cellPadding * 2) * PlayerTabBarItems.size
    }
    Box(modifier = modifier.fillMaxWidth()) {
        // 分隔线先放（画在底层）：标签栏的下划线指示器压在这条线上，移动时像在轨道上滑
        HorizontalDivider(
            modifier = Modifier.align(Alignment.BottomCenter),
            color = MaterialTheme.colorScheme.outlineVariant,
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Theme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabBar(
                tabs = PlayerTabBarItems,
                selectedIndex = selectedTab.ordinal,
                onSelect = { index -> onTabSelect(PlayerTab.entries[index]) },
                style = TabBarStyle.Underline,
                width = tabsWidth,
            )
            // 「评论」紧跟着评论数（标签栏右缘就落在"评论"这一格尾部，自带 md 格内留白）
            commentCount?.takeIf { it > 0 }?.let { count ->
                Tag(text = formatCommentCount(count))
            }
            Spacer(Modifier.weight(1f))
            Row(
                horizontalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 圆形开关：20 图标 + 四边 8 = 36dp；与数据源标签（20 图标 + 上下 8）等高
                Tag(
                    style = TagStyle.Display,
                    icon = if (danmakuEnabled) IconSource.DanmakuOn else IconSource.DanmakuOff,
                    iconSize = IconSize.Medium,
                    contentPadding = PaddingValues(Theme.spacing.sm),
                    shape = CircleShape,
                    modifier = Modifier
                        .clip(CircleShape)
                        .toggleable(
                            value = danmakuEnabled,
                            role = Role.Switch,
                            onValueChange = { onDanmakuToggle() },
                        )
                        .semantics { contentDescription = "弹幕" },
                )
                if (sourceName.isNotBlank()) {
                    // 线路名本身是自编号「线路N」：只取号拼成「DM84-3」，太长还会挤掉标签
                    val lineNumber = lineName.removePrefix("线路").takeIf { it.isNotBlank() }
                    val sourceLabel = if (lineNumber == null) sourceName else "$sourceName-$lineNumber"
                    Tag(
                        text = sourceLabel,
                        style = TagStyle.Display,
                        icon = IconSource.Cloud,
                        iconSize = IconSize.Medium,
                        modifier = Modifier
                            .widthIn(max = SourceTagMaxWidth)
                            .clip(tagShape)
                            .clickable(role = Role.Button, onClick = onSourceClick)
                            .semantics { contentDescription = "切换视频源，当前 $sourceLabel" },
                    )
                }
            }
        }
    }
}

/** 评论数缩写：不到 1000 原样；以上按 k 记（1000 → 1k、1200 → 1.2k）。用 Locale.ROOT 保证小数点是「.」 */
private fun formatCommentCount(count: Int): String {
    if (count < 1_000) return count.toString()
    val thousands = count / 1_000f
    return if (thousands % 1f == 0f) {
        "${thousands.toInt()}k"
    } else {
        String.format(Locale.ROOT, "%.1fk", thousands)
    }
}

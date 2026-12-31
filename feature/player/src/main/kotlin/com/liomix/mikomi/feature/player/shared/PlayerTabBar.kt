package com.liomix.mikomi.feature.player.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Button
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.TabBar
import com.liomix.mikomi.core.component.TabBarStyle
import com.liomix.mikomi.core.component.Tag
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.model.DanmakuSettings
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

/** 播放页顶栏的两个动作按钮不用组件默认 40dp：显式取 36dp（20 图标 + 四边 sm 8），与原标签等高 */
private val PlayerTabBarButtonSize = 36.dp

/**
 * 播放页导航条：左侧「剧集 / 评论」用 [TabBar] 的下划线样式并**紧挨着靠左**，
 * 右侧是两个「动作」——弹幕开关圆钮（[IconButton]，[IconButton.toggle] 开关语义）
 * 与数据源按钮（[Button]，云图标 + 源名 + 当前线路，点击换源）；只剩评论数是只读 [Tag]。
 *
 * 标签栏不铺满剩余宽度：栏宽按「最宽标签文字 + 两侧留白」× 标签数算（[TabBar] 每格等宽），
 * 两枚右侧按钮因此挨在一起、整组贴左；中间用 `weight` 占位把右侧控件推到行尾。
 *
 * 这一栏较特殊：右侧还挂着弹幕 / 数据源控件，[TabBar] 自带的分隔线只覆盖它自己那段宽度，
 * 划不开「整栏」与「内容区」—— 所以这里再沿整行底边补一条同色同粗的线（与 [TabBar] 那条无缝接成一条），
 * 下划线指示器仍压在线上滑。
 *
 * @param selectedTab 当前内容标签
 * @param onTabSelect 点标签或拖动下划线后回调
 * @param danmakuSettings 弹幕全局设置：开关圆钮的图标与开关语义读取其中的 enabled
 * @param onDanmakuToggle 点弹幕圆钮
 * @param sourceName 当前视频源名；为空（未探到 / 探源失败）时按钮显示「选择视频源」，始终可点开换源抽屉
 * @param lineName 当前线路名（线路1、线路2…）：取号拼在源名后显示为「DM84-3」
 * @param onSourceClick 点当前数据源按钮（换源）
 * @param commentCount 评论数：大于 0 时在「评论」标签右侧紧跟一枚数量 Tag（如 1k）；null/0 不显示
 */
@Composable
internal fun PlayerTabBar(
    selectedTab: PlayerTab,
    onTabSelect: (PlayerTab) -> Unit,
    danmakuSettings: DanmakuSettings,
    onDanmakuToggle: () -> Unit,
    sourceName: String,
    lineName: String,
    onSourceClick: () -> Unit,
    commentCount: Int? = null,
    modifier: Modifier = Modifier,
) {
    val danmakuEnabled = danmakuSettings.enabled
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
    val dividerColor = MaterialTheme.colorScheme.outlineVariant
    val hairline = Theme.dimension.hairline
    Row(
        modifier = modifier
            .fillMaxWidth()
            // 整行底边的分隔线：[TabBar] 只画它自己那段宽，这里补齐剩余整行，拼成通栏的一条
            .drawBehind {
                val thickness = hairline.toPx().coerceAtLeast(1f)
                drawRect(
                    color = dividerColor,
                    topLeft = Offset(0f, size.height - thickness),
                    size = Size(size.width, thickness),
                )
            }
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
                // 弹幕开关：圆形淡主题色按钮 + 开关语义，图标随开 / 关切换
                IconButton(
                    contentDescription = "弹幕",
                    onClick = onDanmakuToggle,
                    size = PlayerTabBarButtonSize,
                    toggle = danmakuEnabled,
                ) {
                    MikomiIcon(
                        source = if (danmakuEnabled) IconSource.DanmakuOn else IconSource.DanmakuOff,
                        contentDescription = null,
                        size = IconSize.Medium,
                    )
                }
                // 换源入口始终在：探源失败 / 还没探到源时也要能点开抽屉重试或手动选源
                // 线路名本身是自编号「线路N」：只取号拼成「DM84-3」，太长还会挤掉按钮文字
                val lineNumber = lineName.removePrefix("线路").takeIf { it.isNotBlank() }
                val sourceLabel = when {
                    sourceName.isBlank() -> "选择视频源"
                    lineNumber == null -> sourceName
                    else -> "$sourceName-$lineNumber"
                }
                Button(
                    text = sourceLabel,
                    leadingIcon = IconSource.Cloud,
                    onClick = onSourceClick,
                    // 四边统一 sm：20 图标 + 2×8 = 36dp，与左侧弹幕圆钮等高（不用默认 10dp 内边距）
                    padding = Theme.spacing.sm,
                    modifier = Modifier
                        .widthIn(max = SourceTagMaxWidth)
                        .semantics { contentDescription = "切换视频源，当前 $sourceLabel" },
                )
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

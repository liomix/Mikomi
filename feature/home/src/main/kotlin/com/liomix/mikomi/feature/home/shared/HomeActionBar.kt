package com.liomix.mikomi.feature.home.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.theme.IconSize
import com.liomix.mikomi.core.theme.Theme
import kotlin.math.roundToInt

/** 首页操作栏的三个入口。目的地由上层路由决定，组件只把点了哪个交出去 */
enum class HomeAction(val label: String, val icon: ImageVector) {
    Schedule("时间表", IconSource.Schedule),
    Rank("排行榜", IconSource.Rank),
    Category("分类", IconSource.Category),
}

/** 三栏并排这个布局的物理尺寸，不属于图标档位（IconSize 里没有 28 这一档） */
private val ActionIconSize = 28.dp

/** 底色保持满不透明的剩余比例下限：低于它开始随高度一起淡出，收完（剩余 0）时正好归零 */
private const val ContainerFadeFrom = 0.8f

/** 内容提前淡出的剩余比例下限：剩余比例降到它时图标文字已完全消失（底色仍在，先没字再没块） */
private const val ContentFadeUntil = 0.4f

/**
 * 首页操作栏：时间表 / 排行榜 / 分类，三栏均分，放在轮播下方。
 *
 * ## 收放：整栏与内容分开变
 * 与 Telegram `ProfileActionsView` 同一套口径：滚动压缩不是把内容压扁，而是
 * - **整栏**：只上报缩小后的高度，圆角随高度一起变圆，收到底时正好是胶囊；
 * - **内容**：以「顶部居中」为锚点等比缩小；图标文字先提前淡出（剩余 [ContentFadeUntil] 时归零），
 *   底色随后随高度一起淡到剩余 0 才归零。
 * 所以收到底时不会出现一行字被挤成一根线的瞬间，也不会出现「栏已经看不见、高度还占着」的空档：
 * 高度与底色在同一进度归零，正好是顶栏完全显现的那一刻，整个过程发生在顶栏背景之上。
 *
 * 位置与滚动进度由页面给（`collapse`：0 展开、1 收起），组件不知道自己在哪一屏。
 * 折叠进度以 lambda 传入，只在布局 / 绘制阶段读取 —— 滚动逐帧变化时只重排这一栏和重绘，
 * 不触发组合重组。
 *
 * @param onActionClick 点了哪个入口
 * @param collapse 折叠进度，0 展开、1 收起（绘制阶段求值）
 */
@Composable
fun HomeActionBar(
    onActionClick: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    collapse: () -> Float = { 0f },
) {
    fun remaining(): Float = (1f - collapse()).coerceIn(0f, 1f)
    val cardColor = Theme.layer.card
    val minCorner = Theme.spacing.md

    Box(
        modifier = modifier
            .fillMaxWidth()
            // 背景自己画：底色尺寸跟着布局后的高度走，内容仍按自然高度排布（不能用 Surface，会被一起压扁）
            .drawBehind {
                val remaining = remaining()
                // 底色随剩余比例一起淡到 0：高度归零与底色消失落在同一进度，正好顶栏完全显现
                val containerAlpha = (remaining / ContainerFadeFrom).coerceIn(0f, 1f)
                val half = size.height / 2f
                val minCornerPx = minCorner.toPx()
                val cornerPx = (minCornerPx + (half - minCornerPx) * (1f - remaining)).coerceIn(0f, half)
                drawRoundRect(
                    color = cardColor.copy(alpha = containerAlpha),
                    cornerRadius = CornerRadius(cornerPx, cornerPx),
                )
            }
            // 只把高度报成缩小后的值；内容按原高测量，不被父给的高度挤扁
            .layout { measurable, constraints ->
                val remaining = remaining()
                val placeable = measurable.measure(
                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                )
                val height = (placeable.height * remaining).roundToInt().coerceAtLeast(0)
                layout(placeable.width, height) { placeable.place(0, 0) }
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = Theme.spacing.xs)
                .graphicsLayer {
                    val remaining = remaining()
                    // 框是「变矮变圆」，内容是「整体变小」：顶边不动、底部往上收
                    val contentAlpha = ((remaining - ContentFadeUntil) / (1f - ContentFadeUntil)).coerceIn(0f, 1f)
                    scaleX = remaining
                    scaleY = remaining
                    transformOrigin = TransformOrigin(0.5f, 0f)
                    alpha = contentAlpha
                },
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            HomeAction.entries.forEach { action ->
                ActionItem(
                    action = action,
                    onClick = { onActionClick(action) },
                )
            }
        }
    }
}

@Composable
private fun ActionItem(
    action: HomeAction,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Theme.spacing.lg, vertical = Theme.spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MikomiIcon(
            source = action.icon,
            // 文字就在下面，读屏只念一次
            contentDescription = null,
            tint = tint,
            size = IconSize(ActionIconSize),
        )
        Spacer(Modifier.height(Theme.spacing.xs))
        Text(
            text = action.label,
            style = MaterialTheme.typography.labelMedium,
            color = tint,
            maxLines = 1,
        )
    }
}

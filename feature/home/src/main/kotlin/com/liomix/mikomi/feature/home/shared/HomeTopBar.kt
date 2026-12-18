package com.liomix.mikomi.feature.home.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Avatar
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.component.SearchBoxDefaults
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.designsystem.GlassSpec
import com.liomix.mikomi.core.designsystem.IconSize
import com.liomix.mikomi.core.designsystem.Theme

/** 顶栏的固定尺寸。与搜索框同档，头像、搜索框、行高三者同值，不存在「视觉 40、占位 48」的差额 */
object HomeTopBarDefaults {
    val Height = SearchBoxDefaults.Height

    /**
     * 控件下方的收边留白：让毛玻璃底边不贴着按钮底线，否则那条底色会被读成按钮自带的下边框。
     * 与参考项目的 `TopBarScrimTail` 同值（`spacing.sm`）。
     */
    val ScrimTail = 8.dp
}

/** 浮在轮播上时的玻璃不透明度：压在封面上，透一点才像浮着的控件 */
private const val ImageGlassAlpha = 0.62f

/** 浮在轮播上时提示文字的不透明度：白字全实会在亮封面上更抢眼 */
private const val ImageHintAlpha = 0.85f

/**
 * 首页顶栏：左侧头像、右侧搜索入口。
 *
 * ## 材质按 [solid] 在两端之间插值
 * - **浮在轮播上**（`solid = 0`）：白底薄纱玻璃 + 白色内容，图片从下面透过来；
 * - **压在页面底色上**（`solid = 1`）：退回 `GlassRole.Overlay` 这一档（与 SearchBox 同一块材料），
 *   内容换成 `onSurfaceVariant`，上滑后按钮压着正文也读得清。
 *
 * 中间过程由调用方按滚动进度逐帧给 `solid`，两端是同一条材质线的两个位置，不是到某一帧硬切。
 *
 * ## 状态栏与毛玻璃尾巴归它自己
 * 状态栏内缩加在这里，调用方直接把本组件当作 `BlurredTopBar` 的 `bar` 即可；
 * 底部留 [HomeTopBarDefaults.ScrimTail]，让毛玻璃的渐隐边完整落在控件下方（详见该常量）。
 * 底色本身（模糊 + 染色）由 `BlurredTopBar` 按 `barAlpha` 铺，这里只管控件与几何。
 */
@Composable
fun HomeTopBar(
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    solid: Float = 0f,
    searchHint: String = "搜索番剧",
) {
    val scheme = MaterialTheme.colorScheme
    val progress = solid.coerceIn(0f, 1f)
    val glassColor = lerp(Color.White, Theme.layer.overlay, progress)
    val glassAlpha = ImageGlassAlpha + (GlassSpec.OverlayAlpha - ImageGlassAlpha) * progress
    val contentColor = lerp(Color.White, scheme.onSurfaceVariant, progress)
    val hintColor = lerp(Color.White.copy(alpha = ImageHintAlpha), scheme.onSurfaceVariant, progress)

    Row(
        modifier = modifier
            .fillMaxWidth()
            // 状态栏与横屏挖孔一起避：顶栏是浮层，没有外层骨架替它让位
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(
                start = Theme.spacing.lg,
                end = Theme.spacing.lg,
                top = Theme.spacing.xs,
                bottom = HomeTopBarDefaults.ScrimTail,
            )
            .height(HomeTopBarDefaults.Height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(
            model = null,
            size = HomeTopBarDefaults.Height,
            contentDescription = "我的",
            // 点击挂在头像外面一层：头像自己只负责圆形裁切与兜底
            modifier = Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onProfileClick),
            // 兜底底色固定是 surfaceVariant，所以图标固定取 onSurfaceVariant，不跟着 solid 插值
            fallback = {
                MikomiIcon(
                    source = IconSource.Profile,
                    contentDescription = null,
                    size = IconSize.Medium,
                    tint = scheme.onSurfaceVariant,
                )
            },
        )

        Spacer(Modifier.width(Theme.spacing.md))

        SearchEntry(
            hint = searchHint,
            glassColor = glassColor,
            glassAlpha = glassAlpha,
            contentColor = contentColor,
            hintColor = hintColor,
            onClick = onSearchClick,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * 搜索入口：只负责「看起来是搜索框、点了去搜索」，不可输入。
 *
 * 几何与 [com.liomix.mikomi.core.component.SearchBox] 同一档（40dp 胶囊、左内边距 `spacing.md`、
 * 20dp 图标、`bodyMedium`），输入框是另一件事 —— 首页点它跳到搜索页，不在原地收字。
 */
@Composable
private fun SearchEntry(
    hint: String,
    glassColor: Color,
    glassAlpha: Float,
    contentColor: Color,
    hintColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(HomeTopBarDefaults.Height)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Glass(
            alpha = glassAlpha,
            shape = CircleShape,
            color = glassColor,
            modifier = Modifier.matchParentSize(),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Theme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MikomiIcon(
                source = IconSource.Search,
                // 图标是装饰：整条入口读屏念的是提示文字与「按钮」
                contentDescription = null,
                size = SearchBoxDefaults.LeadingIconSize,
                tint = contentColor,
            )
            Spacer(Modifier.width(Theme.spacing.sm))
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = hintColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

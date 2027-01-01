package com.liomix.mikomi.feature.home.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Avatar
import com.liomix.mikomi.core.component.AvatarGlass
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.component.SearchBoxDefaults
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.componentpro.motion.sharedSearchBoxElement
import com.liomix.mikomi.core.theme.GlassDefaults
import com.liomix.mikomi.core.theme.GlassRole
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.theme.colorOf

/** 顶栏的固定尺寸。与搜索框同档，头像、搜索框、行高三者同值，不存在「视觉 40、占位 48」的差额 */
object HomeTopBarDefaults {
    val Height = SearchBoxDefaults.Height

    /**
     * 控件下方的收边留白：让毛玻璃底边不贴着按钮底线，否则那条底色会被读成按钮自带的下边框。
     * 与参考项目的 `TopBarScrimTail` 同值（`spacing.sm`）。
     */
    val ScrimTail = 8.dp
}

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
 * ## 进度按绘制阶段求值
 * [solid] 是 lambda：整体透明度走 `graphicsLayer`，玻璃底色与染色交给 `Glass` / `Avatar` 的绘制
 * lambda，图标与文字用白色掩膜 + `SrcIn` 在绘制阶段着色 —— 进度逐帧变化时整条顶栏
 * （头像、玻璃、搜索外框、点击层、文字与图标）都不重组，只重绘。
 *
 * ## 上划显示顶栏控件
 * [showControlsOnScroll] 开启时，头像与搜索框直接跟 `solid` 同一条进度走：顶栏透明时完全隐藏，
 * 顶栏开始出现毛玻璃时一起淡入、完全模糊时完全显现 —— 不另设阈值，也不到某一帧硬切。
 * 隐藏时点击一并关掉，避免点到看不见的控件；关闭该设置则控件常驻。
 *
 * ## 安全区与毛玻璃由宿主管
 * 状态栏与横屏挖孔由 `BlurredTopBar` 统一避让，本组件只排控件这一行；
 * 底部留 [HomeTopBarDefaults.ScrimTail]，让毛玻璃底边不贴着按钮底线。
 * 底色本身（模糊 + 染色）也由 `BlurredTopBar` 按 `barAlpha` 铺，这里不画任何玻璃背景。
 *
 * @param solid 顶栏显现进度，0 浮在轮播上、1 压在页面底色上（绘制阶段求值）
 */
@Composable
fun HomeTopBar(
    onSearchClick: () -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier,
    solid: () -> Float = { 0f },
    showControlsOnScroll: Boolean = true,
    searchHint: String = "搜索番剧",
) {
    fun progress(): Float = solid().coerceIn(0f, 1f)

    val currentSolid = rememberUpdatedState(solid)
    // 只关心「控件能不能点」这一个布尔翻转（进度从 0 变正才解禁），不是每帧读进度
    val controlsEnabled by remember(showControlsOnScroll) {
        derivedStateOf {
            if (showControlsOnScroll) currentSolid.value().coerceIn(0f, 1f) > 0f else true
        }
    }

    val overlayColor = Theme.layer.colorOf(GlassRole.Overlay)
    val overlayAlpha = Theme.glass.alphaOf(GlassRole.Overlay)
    val glassColor: () -> Color = { lerp(Color.White, overlayColor, progress()) }
    // 浮在图上白玻璃（OverImageAlpha）→ 压住正文的浮层档（OverlayAlpha），同一条材质线插值
    val glassAlpha: () -> Float = {
        GlassDefaults.OverImageAlpha + (overlayAlpha - GlassDefaults.OverImageAlpha) * progress()
    }
    val scheme = MaterialTheme.colorScheme
    val iconColor: () -> Color = { lerp(Color.White, scheme.onSurfaceVariant, progress()) }
    val hintLight = Color.White.copy(alpha = ImageHintAlpha)
    val hintColor: () -> Color = { lerp(hintLight, scheme.onSurfaceVariant, progress()) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = if (showControlsOnScroll) solid().coerceIn(0f, 1f) else 1f
            }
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
            // 点击挂在头像外面一层：头像自己只负责圆形裁切、默认图与毛玻璃外圈
            modifier = Modifier
                .clip(CircleShape)
                .clickable(enabled = controlsEnabled, role = Role.Button, onClick = onProfileClick),
            // 与搜索入口同一块会随 solid 过渡的材质：浮在图上白玻璃，压住正文后退回配色容器
            glass = AvatarGlass.Dynamic(color = glassColor, alpha = glassAlpha),
        )

        Spacer(Modifier.width(Theme.spacing.md))

        SearchEntry(
            hint = searchHint,
            iconColor = iconColor,
            hintColor = hintColor,
            glassColor = glassColor,
            glassAlpha = glassAlpha,
            enabled = controlsEnabled,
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
 *
 * 外框、点击层、玻璃、图标与文字全都不在组合期读进度：底层玻璃随 `glassColor` / `glassAlpha`、
 * 图标与文字随 `iconColor` / `hintColor` 在绘制阶段过渡。
 */
@Composable
private fun SearchEntry(
    hint: String,
    iconColor: () -> Color,
    hintColor: () -> Color,
    glassColor: () -> Color,
    glassAlpha: () -> Float,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(HomeTopBarDefaults.Height)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        // 搜索框外壳参与共享元素转场：首页入口 → 搜索页顶栏搜索框，边界与胶囊形一起过渡
        Box(
            modifier = Modifier
                .matchParentSize()
                .sharedSearchBoxElement(),
        ) {
            Glass(
                role = GlassRole.Overlay,
                alpha = glassAlpha,
                shape = CircleShape,
                color = glassColor,
                modifier = Modifier.matchParentSize(),
            )
            SearchContent(
                hint = hint,
                iconColor = iconColor,
                hintColor = hintColor,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = Theme.spacing.md),
            )
        }
    }
}

/**
 * 搜索入口的图标与提示文字：内容只排一次，颜色由 [dynamicTint] 在绘制阶段刷上，
 * 滚动进度逐帧变化时这里不重组、文字也不重新排版。
 */
@Composable
private fun SearchContent(
    hint: String,
    iconColor: () -> Color,
    hintColor: () -> Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MikomiIcon(
            source = IconSource.Search,
            // 图标是装饰：整条入口读屏念的是提示文字与「按钮」
            contentDescription = null,
            size = SearchBoxDefaults.LeadingIconSize,
            tint = Color.White,
            modifier = Modifier.dynamicTint(iconColor),
        )
        Spacer(Modifier.width(Theme.spacing.sm))
        Text(
            text = hint,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .dynamicTint(hintColor),
        )
    }
}

/**
 * 按绘制阶段求值的纯色给内容上色：内容画成白色掩膜，再用 [BlendMode.SrcIn] 刷上 `color()`。
 *
 * 字形/矢量的抗锯齿覆盖率就是掩膜的 alpha，所以结果与「直接用该颜色画」一致；
 * 区别只是颜色在绘制 lambda 里读进度逐帧插值，组合期不需要关心进度。
 */
private fun Modifier.dynamicTint(color: () -> Color): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(color = color(), blendMode = BlendMode.SrcIn)
    }

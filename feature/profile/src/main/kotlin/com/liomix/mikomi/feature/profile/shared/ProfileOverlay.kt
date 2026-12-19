package com.liomix.mikomi.feature.profile.shared

import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.liomix.mikomi.core.component.Avatar
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.feature.profile.util.OverlayGeometry
import com.liomix.mikomi.feature.profile.util.OverlayGooeyDefaults
import com.liomix.mikomi.feature.profile.util.OverlayGooeyRenderer
import com.liomix.mikomi.feature.profile.util.OverlayDefaults
import com.liomix.mikomi.feature.profile.util.drawGooeyFallback
import com.liomix.mikomi.feature.profile.util.readCenterNotch
import kotlin.math.floor

/**
 * 个人资料页的固定浮层：大头像 + 姓名 + 副标题，整个浮层不跟着列表滚，
 * 而是按 Telegram 13.4.6 的几何公式随滚动进度换算位置与缩放。
 *
 * [scrollState] 只在绘制阶段（`graphicsLayer` / `Canvas`）读取，滚动不触发重组。
 *
 * ## 展开态
 * 头像容器 100dp 缩放 0.96 → 显示 96dp；左上角 `statusBar + 56dp - 21dp`、水平居中。
 * 姓名与副标题从 `avatarBottom` 往下排，姓名再放大 1.12。
 *
 * ## 收起过程（`diff` 从 1 线性到 0）
 * - 头像：`scale = lerp(挖孔半宽 / 100, 0.96, diff)`，`top = lerp(挖孔中心 Y, startY, diff)`；
 * - 姓名/副标题按 `avatarBottom` 同步上移到动作栏居中区（保留显示、不淡出，
 *   与 Telegram 折叠态顶部仍显示昵称和简介一致）；
 * - 融合效果：黑洞与粘连带由 [com.liomix.mikomi.feature.profile.util.OverlayGooeyRenderer] 按 Telegram `ProfileGooeyView` 的
 *   「15px 模糊 + 3× 缩放 + 0.49 alpha 阈值」管线生成；头像自身按同一模糊半径和
 *   `0.75 × 淡出比例` 的透明度叠在黑色剪影上，复现画面里的压暗、黑边与融进挖孔的过程。
 */
@Composable
fun ProfileOverlay(
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val densityScope = LocalDensity.current
    val statusBarPx = WindowInsets.statusBars.getTop(densityScope).toFloat()
    val screenWidthPx = configuration.screenWidthDp * densityScope.density
    val portrait = configuration.screenHeightDp >= configuration.screenWidthDp
    val notch = remember(view, configuration) {
        if (portrait) readCenterNotch(view, screenWidthPx, densityScope.density) else null
    }
    val geometry = remember(statusBarPx, screenWidthPx, densityScope, notch) {
        with(densityScope) {
            val actionBarPx = OverlayDefaults.ActionBarHeight.toPx()
            val containerPx = OverlayDefaults.AvatarContainer.toPx()
            val avatarTopShiftPx = OverlayDefaults.AvatarTopShift.toPx()
            OverlayGeometry(
                statusBarPx = statusBarPx,
                actionBarPx = actionBarPx,
                collapsePx = OverlayDefaults.CollapseHeight.toPx(),
                containerPx = containerPx,
                startTopPx = statusBarPx + actionBarPx - avatarTopShiftPx,
                hiddenTopPx = notch?.hiddenCenterYPx
                    ?: OverlayDefaults.HiddenCenterFallback.toPx(),
                hiddenScale = (notch?.hiddenSizeDp
                    ?: OverlayDefaults.HiddenAvatarFallbackDp) / 100f,
                notch = notch,
                avatarTopShiftPx = avatarTopShiftPx,
                avatarBottomGapPx = OverlayDefaults.AvatarBottomGap.toPx(),
                nameTopShiftPx = OverlayDefaults.NameTopShift.toPx(),
                nameCollapseShiftPx = OverlayDefaults.NameCollapseShift.toPx(),
                subtitleGapPx = OverlayDefaults.SubtitleGap.toPx(),
                // Telegram：floor(11 * density)，注意是直接乘 density 得到的 px
                subtitleCollapseShiftPx = floor(11f * density),
                connectGapPx = OverlayDefaults.GooConnectGap.toPx(),
            )
        }
    }
    val gooRenderer = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) OverlayGooeyRenderer() else null
    }
    val avatarBitmap = remember(view) {
        BitmapFactory.decodeResource(view.resources, ComponentR.drawable.avatar_default)
    }

    val avatarPainter = painterResource(ComponentR.drawable.avatar_default)
    val nameStyle = MaterialTheme.typography.titleMedium.copy(
        fontSize = 17.5.sp,
        fontWeight = FontWeight.Bold,
    )
    val subtitleStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
    )

    Box(modifier = modifier.fillMaxSize()) {
        // 1. 黑洞 + 粘连轮廓（Telegram ProfileGooeyView 的阈值模糊管线）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val diff = geometry.diff(scrollState.value)
            val progress = 1f - diff
            if (progress <= 0f || progress >= 1f) return@Canvas
            val notch = geometry.notch ?: return@Canvas

            val avatarTop = geometry.avatarTopPx(diff)
            val avatarDiameter = geometry.containerPx * geometry.avatarScale(diff)
            val avatarRadius = avatarDiameter / 2f
            val avatarCenter = Offset(size.width / 2f, avatarTop + avatarRadius)

            if (gooRenderer != null && avatarBitmap != null) {
                gooRenderer.draw(
                    canvas = drawContext.canvas.nativeCanvas,
                    density = density,
                    screenWidth = size.width.toInt(),
                    screenHeight = size.height.toInt(),
                    avatarCenter = avatarCenter,
                    avatarRadius = avatarRadius,
                    notchCenter = notch.circleCenter,
                    notchRadius = notch.radiusPx,
                    notchBounds = notch.bounds,
                    progress = progress,
                    avatarBitmap = avatarBitmap,
                )
            } else {
                drawGooeyFallback(
                    notchCenter = notch.circleCenter,
                    notchRadius = notch.radiusPx,
                    avatarCenter = avatarCenter,
                    avatarRadius = avatarRadius,
                    progress = progress,
                    connectGap = geometry.connectGapPx,
                    density = density,
                    imageAlpha = OverlayGooeyDefaults.avatarPresence(progress),
                )
            }
        }

        // 2. 头像本体：完全展开时由 Avatar 组件直接画；一旦开始收起就交给上面的 goo 管线整帧绘制
        Avatar(
            painter = avatarPainter,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val diff = geometry.diff(scrollState.value)
                    val progress = 1f - diff
                    val scale = geometry.avatarScale(diff)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    // 布局左缘在 (宽 - 容器)/2，缩放绕左上角，补回半宽差才能保持水平居中
                    translationX = geometry.containerPx / 2f * (1f - scale)
                    translationY = geometry.avatarTopPx(diff)
                    alpha = if (gooRenderer != null && avatarBitmap != null) {
                        if (progress <= 0f) 1f else 0f
                    } else {
                        // 低版本没有 RenderEffect：退回「压暗 + 淡出」的简单过渡
                        when {
                            progress <= 0f -> 1f
                            progress >= 1f -> 0f
                            else -> OverlayGooeyDefaults.AvatarOverlayAlpha *
                                OverlayGooeyDefaults.avatarPresence(progress)
                        }
                    }
                },
            size = OverlayDefaults.AvatarContainer,
            contentDescription = "头像",
        )

        // 4. 姓名与副标题（压在头像上面：最后阶段头像底部会与姓名轻微重叠）
        Text(
            text = "Liomix",
            style = nameStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val diff = geometry.diff(scrollState.value)
                    translationY = geometry.nameTopPx(diff)
                    val scale = 1f + OverlayDefaults.NameScaleDelta * diff
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0.5f, 0f)
                },
        )
        Text(
            text = "Mikomi真好用",
            style = subtitleStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    val diff = geometry.diff(scrollState.value)
                    translationY = geometry.subtitleTopPx(diff)
                },
        )
    }
}

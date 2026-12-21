package com.liomix.mikomi.feature.settings.appearance

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.BackdropHost
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.component.rememberBackdrop
import com.liomix.mikomi.core.designsystem.GlassRole
import com.liomix.mikomi.core.designsystem.Theme

/** 拖动哪一组参数就预览哪一块玻璃 */
internal enum class GlassPreviewGroup {
    /** 实时毛玻璃：顶栏、底栏那种真取景模糊 */
    Real,

    /** 模拟毛玻璃：卡片那种靠参数模拟观感的薄纱 */
    Simulated,
}

private val PreviewWidth = 240.dp
private val PreviewHeight = 144.dp
private val PreviewGlassHeight = 84.dp

/**
 * 调参数时的玻璃预览：拖动滑杆期间浮在页面上方，松手即收起，不占页面布局。
 *
 * 背景用彩色插画 [ComponentR.drawable.avatar_default]（不是纯色，模糊和染色变化才看得出来），
 * 玻璃块压在画面中央，四周留出原图对照；所有材质都读本页 `Theme.glass` 的草稿值，
 * 拖动时逐帧更新，松手才落盘。
 */
@Composable
internal fun GlassPreview(
    group: GlassPreviewGroup,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(width = PreviewWidth, height = PreviewHeight)
            .clip(MaterialTheme.shapes.large),
    ) {
        when (group) {
            GlassPreviewGroup.Real -> RealGlassSample()
            GlassPreviewGroup.Simulated -> SimulatedGlassSample()
        }
    }
}

/** 实时毛玻璃样本：给预览单独建一份取景源，背景图录进去，玻璃块从里面取景 */
@Composable
private fun RealGlassSample() {
    val backdrop = rememberBackdrop(Theme.glass.blurRadius)
    BackdropHost(
        state = backdrop,
        modifier = Modifier.fillMaxSize(),
        content = { PreviewBackdrop() },
        overlay = {
            PreviewGlassBlock(
                label = "实时毛玻璃",
                role = GlassRole.Bar,
                modifier = Modifier.align(Alignment.Center),
            )
        },
    )
}

/** 模拟毛玻璃样本：同一张背景上直接叠一块不取景的玻璃 */
@Composable
private fun SimulatedGlassSample() {
    Box(modifier = Modifier.fillMaxSize()) {
        PreviewBackdrop()
        PreviewGlassBlock(
            label = "模拟毛玻璃",
            role = GlassRole.Card,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
private fun PreviewBackdrop() {
    Image(
        model = ComponentR.drawable.avatar_default,
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun PreviewGlassBlock(
    label: String,
    role: GlassRole,
    modifier: Modifier = Modifier,
) {
    Glass(
        role = role,
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Theme.spacing.md)
            .height(PreviewGlassHeight),
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

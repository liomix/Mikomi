package com.liomix.mikomi.feature.map.shared

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Glass
import com.liomix.mikomi.core.designsystem.GlassKind
import com.liomix.mikomi.core.designsystem.GlassRole

/**
 * 薄片的不透明度。刻意比 `GlassRole.Overlay` 的浮层档低得多 ——
 * 那一档是「表面上有字要读」的下界，这条薄片上没有字，它是**记号**不是表面。
 * 所以给具体数值，而不是占用一个语义档位。
 */
private const val IndicatorAlpha = 0.45f

/**
 * 沉浸态底部的指示器：地图铺满整屏时，它是「底栏还能叫回来」的唯一线索。
 *
 * 材质用 [Glass] 的模拟毛玻璃（不取景，纯白薄片），只是把不透明度压得很低 ——
 * 压在浅色地图上几乎只剩一点亮度差，这是刻意的：它得能被找到，但不该抢地图的注意力。
 *
 * 点一下唤出底栏，几秒后自动再收起（收回逻辑归宿主，组件不持有时序）。
 *
 * 不加涟漪、不加投影：它是地图画面上的一层薄片，一动就显脏。
 */
@Composable
fun Indicator(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .width(96.dp)
            .height(20.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "唤出底部导航栏" },
    ) {
        Glass(
            role = GlassRole.Overlay,
            // 浮层归属但不要取景：显式走模拟毛玻璃
            kind = GlassKind.Simulated,
            alpha = { IndicatorAlpha },
            shape = CircleShape,
            // 旧版写死的是白：地图永远是浅色，跟着主题取色会在深色模式下得到一块深色薄片
            color = Color.White,
            // 20dp 高的薄片上不画发丝边：边比填充更显眼，会读成一条框而不是一片雾
            border = false,
            modifier = Modifier.matchParentSize(),
        )
    }
}

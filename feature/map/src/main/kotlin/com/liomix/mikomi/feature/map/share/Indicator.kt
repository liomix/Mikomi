package com.liomix.mikomi.feature.map.share

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * 沉浸态底部的指示器：地图铺满整屏时，它是「底栏还能叫回来」的唯一线索。
 *
 * 一条很淡的白条，压在浅色地图上几乎只是亮度差一点点 —— 这是刻意的：它得能被找到，
 * 但不该抢地图的注意力。点一下唤出底栏，几秒后自动再收起（收起逻辑归页面，不在组件里）。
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
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.45f))
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = "唤出底部导航栏" },
    )
}

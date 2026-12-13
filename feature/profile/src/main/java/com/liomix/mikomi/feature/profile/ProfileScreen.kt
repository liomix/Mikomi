package com.liomix.mikomi.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 占位页：只渲染一段介绍。
 * 回调参数属于导航契约的一部分，先保留签名，等页面做起来再接上。
 */
@Composable
fun ProfileScreen(
    onAnimeClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ProfileContent(modifier = modifier)
}

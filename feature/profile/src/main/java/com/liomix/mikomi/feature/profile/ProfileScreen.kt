package com.liomix.mikomi.feature.profile

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * `onAnimeClick` 暂时还没接上（收藏列表未做），先留着签名维持导航契约。
 */
@Composable
fun ProfileScreen(
    onAnimeClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ProfileContent(onOpenSettings = onOpenSettings, modifier = modifier)
}

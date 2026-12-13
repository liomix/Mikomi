package com.liomix.mikomi.core.media.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.media3.common.Player
import androidx.media3.ui.compose.material3.Player as Media3Player

/** 把 media3 的 Compose 播放面板包一层，业务层不直接依赖 media3 的 Composable。 */
@Composable
fun MikomiPlayerSurface(
    player: Player,
    modifier: Modifier = Modifier,
) {
    Media3Player(player = player, modifier = modifier)
}

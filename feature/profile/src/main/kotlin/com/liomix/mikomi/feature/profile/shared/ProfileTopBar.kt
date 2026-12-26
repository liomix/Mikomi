package com.liomix.mikomi.feature.profile.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.IconButton
import com.liomix.mikomi.core.component.IconButtonStyle
import com.liomix.mikomi.core.component.LottieIcon
import com.liomix.mikomi.core.component.LottiePlayback
import com.liomix.mikomi.core.component.icon.IconSource
import com.liomix.mikomi.core.component.icon.MikomiIcon
import com.liomix.mikomi.core.component.R as ComponentR
import com.liomix.mikomi.core.theme.IconSize

/**
 * 个人页顶栏：左上主题色板、右上设置齿轮。
 *
 * 位置照 Telegram `SimpleActionBar` 的动作栏：图标在 56dp 动作栏里居中
 * （状态栏下方大致垂直居中），左右与屏幕留 4dp 的触控内缩。
 *
 * 只排这一行控件：状态栏与横屏挖孔由 `BlurredTopBar` 统一避让，玻璃也由宿主铺，
 * 与首页 `HomeTopBar` 是同一个角色 —— 各自 feature 的自定义顶栏，不是常规 `TopBar`。
 */
@Composable
fun ProfileTopBar(
    onThemeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            // Telegram SimpleActionBar：46dp 圆钮、两侧各 6dp、动作栏内居中（顶 5dp）
            // 裸图标沿用同一个圆心：48dp 触控框下，左右内缩 5dp、垂直居中 → 圆心 (29dp, 28dp)
            .padding(horizontal = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            contentDescription = "主题",
            onClick = onThemeClick,
            style = IconButtonStyle.Plain,
        ) {
            // 进页面自动演一遍，播完停在末帧；点击只负责跳转，不重新触发播放。
            // 素材本身是彩色色板，不能用当前内容色单色化。
            LottieIcon(
                resId = ComponentR.raw.setting_theme,
                contentDescription = null,
                size = IconSize.Large.dp,
                tint = null,
                playback = LottiePlayback.Play(iterations = 1),
            )
        }
        IconButton(
            contentDescription = "设置",
            onClick = onSettingsClick,
            style = IconButtonStyle.Plain,
        ) {
            MikomiIcon(
                source = IconSource.Settings,
                contentDescription = null,
                size = IconSize.Large,
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

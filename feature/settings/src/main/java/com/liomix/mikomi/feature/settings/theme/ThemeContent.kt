package com.liomix.mikomi.feature.settings.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import com.liomix.mikomi.core.component.Container
import com.liomix.mikomi.core.component.ProgressBar
import com.liomix.mikomi.core.designsystem.MikomiHue
import com.liomix.mikomi.core.designsystem.MikomiTheme
import com.liomix.mikomi.core.layout.BaseScreen
import com.liomix.mikomi.core.layout.shell.TopBar
import kotlin.math.roundToInt

/**
 * 主题页：只有主题色一项，用一条色相滑杆选。
 *
 * 滑杆底下铺的就是 `MikomiHue.spectrum()` —— 和主题引擎同一个色板，
 * 所以「条上看到的颜色」和「选完之后的界面」不存在第二套色值。
 *
 * 拖动时整屏实时跟着变，这就是最直接的预览，不再额外画色卡。
 */
@Composable
fun ThemeContent(
    hue: Int,
    onHueChange: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BaseScreen(
        modifier = modifier,
        topBar = { TopBar(title = "主题", onBack = onBack) },
        contentPadding = PaddingValues(
            horizontal = MikomiTheme.spacing.lg,
            vertical = MikomiTheme.spacing.md,
        ),
    ) {
        // 拖滑杆时每帧都会重组，色相环只算一次
        val spectrum = remember { Brush.horizontalGradient(MikomiHue.spectrum()) }

        Container(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "主题色",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "$hue°",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(MikomiTheme.spacing.md))
            ProgressBar(
                progress = hue / 360f,
                onProgressChange = { fraction ->
                    // 滑到最右端是 360，折回 0：色相环首尾是同一个颜色
                    onHueChange((fraction * 360f).roundToInt() % 360)
                },
                brush = spectrum,
                contentDescription = "主题色相",
            )
            Spacer(Modifier.height(MikomiTheme.spacing.sm))
            Text(
                text = "整屏配色跟着这一条走，明暗由系统外观决定。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

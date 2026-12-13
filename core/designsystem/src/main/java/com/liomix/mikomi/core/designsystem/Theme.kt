package com.liomix.mikomi.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.liomix.mikomi.core.model.ThemeMode

/**
 * 设计系统的唯一入口。颜色、字体、形状、间距、图标尺寸都从这里注入。
 *
 * 不接 Material You（动态取色）：动态色的优先级高于品牌色，
 * 一旦开启，色相旋钮在 Android 12+ 上就完全失效 —— 两套机制会互相顶掉，只能选一个。
 */
@Composable
fun MikomiTheme(
    themeMode: ThemeMode = ThemeMode.System,
    hue: Int = MikomiHue.Default,
    glass: GlassSpec = GlassSpec.Solid,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    val accentHue = MikomiHue.normalize(hue)
    val colorScheme = remember(accentHue, darkTheme) {
        if (darkTheme) darkScheme(accentHue) else lightScheme(accentHue)
    }

    CompositionLocalProvider(
        LocalSpacing provides Spacing.Default,
        LocalIconSize provides IconSize.Medium,
        LocalMikomiHue provides accentHue,
        LocalGlass provides glass,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = MikomiTypography,
            shapes = MikomiShapes,
            content = content,
        )
    }
}

/**
 * MaterialTheme 之外的令牌都从这里取：`MikomiTheme.spacing.lg`、`MikomiTheme.hue`。
 * 颜色和字体照旧走 `MaterialTheme.colorScheme` / `MaterialTheme.typography`，不另起一套。
 */
object MikomiTheme {
    val spacing: Spacing
        @Composable @ReadOnlyComposable get() = LocalSpacing.current

    val iconSize: IconSize
        @Composable @ReadOnlyComposable get() = LocalIconSize.current

    val hue: Int
        @Composable @ReadOnlyComposable get() = LocalMikomiHue.current

    /** 玻璃材质的当前档位：`MikomiTheme.glass.cardAlpha` / `.barAlpha` */
    val glass: GlassSpec
        @Composable @ReadOnlyComposable get() = LocalGlass.current

    /**
     * 装饰性品牌色：明暗共用一个值，不随主题翻转。
     * 图标、指示条这类非文字元素用它 —— 否则切明暗时它们会先换色再等背景跟上。
     */
    val accent: Color
        @Composable @ReadOnlyComposable get() = accentColor(LocalMikomiHue.current)
}


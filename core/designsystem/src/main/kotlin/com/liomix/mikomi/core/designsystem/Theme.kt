package com.liomix.mikomi.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.liomix.mikomi.core.designsystem.feedback.LocalMotion
import com.liomix.mikomi.core.designsystem.feedback.Motion
import com.liomix.mikomi.core.model.ThemeMode

/**
 * 设计系统的唯一入口。颜色、字体、形状、间距、图标尺寸都从这里注入。
 *
 * 不接 Material You（动态取色）：动态色的优先级高于品牌色，
 * 一旦开启，色相旋钮在 Android 12+ 上就完全失效 —— 两套机制会互相顶掉，只能选一个。
 */
@Composable
fun Theme(
    themeMode: ThemeMode = ThemeMode.System,
    hue: Int = Hue.Default,
    glass: GlassSpec = GlassSpec.Solid,
    elevation: Elevation = Elevation.Default,
    motion: Motion = Motion.Default,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.System -> isSystemInDarkTheme()
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    val accentHue = Hue.normalize(hue)
    val colorScheme = remember(accentHue, darkTheme) {
        if (darkTheme) darkScheme(accentHue) else lightScheme(accentHue)
    }
    // 层底色跟配色方案走，不额外开口子：换主题/色相时四层一起变
    val layer = remember(colorScheme) { Layer.from(colorScheme) }

    CompositionLocalProvider(
        // 根内容色：页面骨架只铺 background 不套 Surface，没它默认是 Color.Black，
        // 夜间模式下顶栏标题、返回箭头这些不写颜色的字和图标就全黑贴在暗底上
        LocalContentColor provides colorScheme.onBackground,
        LocalDarkTheme provides darkTheme,
        LocalSpacing provides Spacing.Default,
        // 普通图标默认 24（Large）：20 只留给「次要行尾」那种降一档的场合
        LocalIconSize provides IconSize.Large,
        LocalHue provides accentHue,
        LocalGlass provides glass,
        LocalMotion provides motion,
        LocalElevation provides elevation,
        LocalLayer provides layer,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = defaultTypography,
            shapes = defaultShapes,
            content = content,
        )
    }
}

/**
 * 当前解析后的明暗（`ThemeMode.System` 已按系统落成实际主题）。
 * 主题之外的东西（系统状态栏/导航栏图标外观）也从这一个事实源取，别各自再判一次系统。
 */
val LocalDarkTheme = staticCompositionLocalOf { false }

/**
 * MaterialTheme 之外的令牌都从这里取：`Theme.spacing.lg`、`Theme.hue`、`Theme.motion`。
 * 颜色和字体照旧走 `MaterialTheme.colorScheme` / `MaterialTheme.typography`，不另起一套。
 */
object Theme {
    /** 当前是否深色主题：系统栏图标、非 Compose 的配色判断都走这里 */
    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalDarkTheme.current

    val spacing: Spacing
        @Composable @ReadOnlyComposable get() = LocalSpacing.current

    val iconSize: IconSize
        @Composable @ReadOnlyComposable get() = LocalIconSize.current

    val hue: Int
        @Composable @ReadOnlyComposable get() = LocalHue.current

    /** 玻璃材质的当前档位：`Theme.glass.cardAlpha` / `.barAlpha` */
    val glass: GlassSpec
        @Composable @ReadOnlyComposable get() = LocalGlass.current

    /**
     * 装饰性品牌色：明暗共用一个值，不随主题翻转。
     * 图标、指示条这类非文字元素用它 —— 否则切明暗时它们会先换色再等背景跟上。
     */
    val accent: Color
        @Composable @ReadOnlyComposable get() = accentColor(LocalHue.current)

    /** 投影档位：`Theme.elevation.floating` / `.subtle` */
    val elevation: Elevation
        @Composable @ReadOnlyComposable get() = LocalElevation.current

    /** 动效令牌：`Theme.motion.revealMs` / `.revealEasing` */
    val motion: Motion
        @Composable @ReadOnlyComposable get() = LocalMotion.current

    /** 层令牌：`Theme.layer.barBlurRadius` / `.barBlurAlpha` */
    val layer: Layer
        @Composable @ReadOnlyComposable get() = LocalLayer.current
}


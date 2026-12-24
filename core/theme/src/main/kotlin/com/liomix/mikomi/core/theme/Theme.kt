package com.liomix.mikomi.core.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import com.liomix.mikomi.core.model.ThemeMode

/**
 * 设计系统的唯一入口，只做两件事：把各文件算好的令牌注入下去，再通过 [Theme] 统一导出。
 *
 * 日/夜的明暗判断、配色方案、层底色都在 `Color.kt` 里算好，这里不参与决策。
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
    val colors = rememberDayNightColors(themeMode, hue)

    CompositionLocalProvider(
        // 根内容色：页面骨架只铺 background 不套 Surface，没它默认是 Color.Black，
        // 夜间模式下顶栏标题、返回箭头这些不写颜色的字和图标就全黑贴在暗底上
        LocalContentColor provides colors.scheme.onBackground,
        LocalDayNightColors provides colors,
        LocalSpacing provides Spacing.Default,
        // 普通图标默认 24（Large）：20 只留给「次要行尾」那种降一档的场合
        LocalIconSize provides IconSize.Large,
        LocalGlass provides glass,
        LocalMotion provides motion,
        LocalElevation provides elevation,
        LocalDimension provides Dimension.Default,
    ) {
        MaterialTheme(
            colorScheme = colors.scheme,
            typography = defaultTypography,
            shapes = defaultShapes,
            content = content,
        )
    }
}

/**
 * MaterialTheme 之外的令牌都从这里取：`Theme.<文件名>.<令牌>`，
 * 如 `Theme.spacing.lg`、`Theme.motion.revealEasing`、`Theme.color.hue`。
 * 颜色和字体照旧走 `MaterialTheme.colorScheme` / `MaterialTheme.typography`，不另起一套。
 */
object Theme {
    /** 当前是否深色主题：系统栏图标、非 Compose 的配色判断都走这里 */
    val isDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalDayNightColors.current.isDark

    val spacing: Spacing
        @Composable @ReadOnlyComposable get() = LocalSpacing.current

    val iconSize: IconSize
        @Composable @ReadOnlyComposable get() = LocalIconSize.current

    /** 玻璃材质的当前档位：`Theme.glass.cardAlpha` / `.barAlpha` */
    val glass: GlassSpec
        @Composable @ReadOnlyComposable get() = LocalGlass.current

    /**
     * `Color.kt` 的令牌：色相旋钮与装饰性品牌色。
     *
     * `Theme.color.accent` 明暗共用一个值、不随主题翻转：图标、指示条这类非文字元素用它 ——
     * 否则切明暗时它们会先换色再等背景跟上。
     */
    val color: ColorTokens
        @Composable @ReadOnlyComposable get() = LocalDayNightColors.current.color

    /** 投影档位：`Theme.elevation.floating` / `.subtle` */
    val elevation: Elevation
        @Composable @ReadOnlyComposable get() = LocalElevation.current

    /** 动效令牌：`Theme.motion.revealMs` / `.revealEasing` */
    val motion: Motion
        @Composable @ReadOnlyComposable get() = LocalMotion.current

    /** 基础尺寸：`Theme.dimension.hairline` / `.minTouchTarget` */
    val dimension: Dimension
        @Composable @ReadOnlyComposable get() = LocalDimension.current

    /** 层令牌：各层底色，见 `Layer`（随日/夜翻转，来自 `Color.kt`） */
    val layer: Layer
        @Composable @ReadOnlyComposable get() = LocalDayNightColors.current.layer
}

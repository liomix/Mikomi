package com.liomix.mikomi.core.designsystem

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * 层的语义令牌：界面里每一块面先回答「垫在谁上面」，底色由所属层统一给出，
 * 而不是每个组件各自去翻色板。
 *
 * | Token | 用途 | 典型组件 |
 * |---|---|---|
 * | `layer.base` | 页面底色 / 内容层 | BaseLayout、Surface、列表 |
 * | `layer.card` | 卡片 / 容器层 | Container、Glass(Card) |
 * | `layer.bar` | 导航栏层 | TopBar 毛玻璃、BottomNavigationBar |
 * | `layer.overlay` | 浮层层 | Toast、SearchBox、搜索建议 |
 *
 * 与 `GlassRole` 分工：**层管底色取哪个槽位，玻璃管这块面有多透、糊不糊**。
 * 两者不是一回事 —— 同一层上的玻璃可以调透明度，但不能自己换一层底色。
 */
@Immutable
data class Layer(
    /** `layer.base`：页面底色 / 内容层（BaseLayout、Surface、列表） */
    val base: Color,
    /** `layer.card`：卡片 / 容器层（Container、Glass(Card)） */
    val card: Color,
    /** `layer.bar`：导航栏层（顶栏毛玻璃、BottomNavigationBar） */
    val bar: Color,
    /** `layer.overlay`：浮层层（Toast、SearchBox、搜索建议） */
    val overlay: Color,
) {
    companion object {
        /** 层底色全部由当前配色方案派生：换主题/色相见 `Theme`，调用方不该各写一个色值 */
        fun from(scheme: ColorScheme): Layer = Layer(
            base = scheme.background,
            card = scheme.surfaceContainer,
            bar = scheme.surface,
            overlay = scheme.surfaceContainerHigh,
        )
    }
}

val LocalLayer = staticCompositionLocalOf { Layer.from(lightColorScheme()) }

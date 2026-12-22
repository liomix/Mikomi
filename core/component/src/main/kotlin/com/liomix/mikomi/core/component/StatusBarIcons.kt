package com.liomix.mikomi.core.component

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * 页面级临时切换状态栏图标明暗（深色图标 / 浅色图标），离开页面时还原进入前的值。
 *
 * 全 App 只在页面对系统栏有固定前提时使用（浅色地图、深纱头图）：进页存原值、离页写回，
 * 其余页面照旧由 `app` 的全局主题跟着明暗走。
 *
 * @param dark true = 深色图标（浅底），false = 浅色图标（深底）
 */
@Composable
fun StatusBarIcons(dark: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, dark) {
        val window = view.context.findActivity()?.window
        if (window == null) return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val previous = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = dark
        onDispose { controller.isAppearanceLightStatusBars = previous }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

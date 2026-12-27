package com.liomix.mikomi.core.component

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 全屏沉浸系统栏：进入时隐藏状态栏与导航栏（从边缘滑入可临时唤出），离开时恢复。
 *
 * 滑出时的图标明暗由宿主按页面语义统一决定（播放页全屏时用浅色图标，在视频画面上也读得清）；
 * 离开组合（退出全屏）时自动恢复系统栏，不会把整页留在沉浸状态。
 */
@Composable
fun ImmersiveSystemBar(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        val window = view.context.findActivity()?.window
        if (window == null) return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        if (enabled) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (enabled) controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

/**
 * 全屏播放的横屏锁定：进入时跟随重力锁横屏（`SENSOR_LANDSCAPE`，横屏正反都能用），
 * 退出或离开页面时还原进入前的方向（通常是 `UNSPECIFIED`）。
 *
 * 系统栏隐藏与它配套（见 [ImmersiveSystemBars]）：只铺满不转屏在竖屏设备上仍是一片黑边，
 * 真正的全屏是「横屏 + 铺满 + 隐藏系统栏」三件事一起做。
 */
@Composable
fun LandscapeOrientation(enabled: Boolean) {
    val activity = LocalContext.current.findActivity() ?: return
    DisposableEffect(activity, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        val previous = activity.requestedOrientation
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity.requestedOrientation = previous }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

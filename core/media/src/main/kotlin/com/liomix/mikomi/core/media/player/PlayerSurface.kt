package com.liomix.mikomi.core.media.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView

/**
 * 画面填充方式：与 Media3 的缩放模式一一对应，不做别的推断。
 */
enum class VideoScale {
    /** 等比铺满，多余留黑边（默认）。 */
    Fit,

    /** 等比放大到填满，超出部分裁掉。 */
    Crop,

    /** 不保持宽高比，直接拉伸铺满。 */
    Stretch,
}

/**
 * 画面本体：`PlayerView` 里装 [PlaybackController] 的播放器。
 *
 * 三件事必须在这里做（少一个就出问题）：
 * - `useController = false`：播放控制归页面自己的控制层，PlayerView 自带的控制器会盖住它，
 *   还会抢走「点画面显隐」的手势；
 * - `resizeMode` 跟着 [scale] 走（填充方式就是它）；
 * - `onRelease` 里把 `player` 置空：PlayerView 持有 Surface，不置空会跟着 Activity 泄漏。
 *
 * 不要给这个 `AndroidView` 加 key，也不要在别处再组合一份：Surface 一旦重建，
 * 切全屏 / 出错重试时就会黑一帧。
 */
@Composable
fun PlayerSurface(
    controller: PlaybackController,
    modifier: Modifier = Modifier,
    scale: VideoScale = VideoScale.Fit,
) {
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                useController = false
                player = controller.exoPlayer
            }
        },
        update = { view ->
            view.resizeMode = scale.resizeMode
            if (view.player !== controller.exoPlayer) view.player = controller.exoPlayer
        },
        onRelease = { view -> view.player = null },
        modifier = modifier,
    )
}

/** 填充方式 → Media3 的缩放模式。三档一一对应，不做别的推断。 */
private val VideoScale.resizeMode: Int
    get() = when (this) {
        VideoScale.Fit -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        VideoScale.Crop -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        VideoScale.Stretch -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    }

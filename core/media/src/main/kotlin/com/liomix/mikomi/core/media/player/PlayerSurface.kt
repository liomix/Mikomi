package com.liomix.mikomi.core.media.player

import android.view.LayoutInflater
import android.view.TextureView
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.liomix.mikomi.core.media.R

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
 * 画面用 `texture_view` 而不是默认的 `surface_view`：TextureView 跟随 View 变换，
 * 播放页的双指缩放（graphicsLayer scale / translate）才能作用到画面上；SurfaceView 独立合成、不吃视图变换。
 *
 * 不要给这个 `AndroidView` 加 key，也不要在别处再组合一份：Surface 一旦重建，
 * 切全屏 / 出错重试时就会黑一帧。
 *
 * @param visible 画面是否可见：原生 `SurfaceView` 由系统单独合成，**不跟随** Compose 的淡出 / 位移等
 *   过渡动效；页面退场（返回上一页）或切后台时必须立刻把它收起来，否则视频会滞留在新页面上
 *   （表现为返回详情页时播放画面还浮在上面）。用 `INVISIBLE` 而不是 `GONE`：不触发重新布局。
 */
@Composable
fun PlayerSurface(
    controller: PlaybackController,
    modifier: Modifier = Modifier,
    scale: VideoScale = VideoScale.Fit,
    visible: Boolean = true,
) {
    AndroidView(
        factory = { context ->
            (LayoutInflater.from(context).inflate(R.layout.player_surface, null) as PlayerView).apply {
                useController = false
                player = controller.exoPlayer
                controller.attachFrameSource(videoSurfaceView as? TextureView)
            }
        },
        update = { view ->
            view.resizeMode = scale.resizeMode
            if (view.player !== controller.exoPlayer) view.player = controller.exoPlayer
            controller.attachFrameSource(view.videoSurfaceView as? TextureView)
            val target = if (visible) View.VISIBLE else View.INVISIBLE
            if (view.visibility != target) view.visibility = target
        },
        onRelease = { view ->
            controller.detachFrameSource(view.videoSurfaceView as? TextureView)
            view.player = null
        },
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

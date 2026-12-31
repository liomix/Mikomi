package com.liomix.mikomi.feature.player.danmaku

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liomix.mikomi.core.componentpro.danmaku.DanmakuLayer
import com.liomix.mikomi.core.danmaku.timeline.DanmakuTimeline
import com.liomix.mikomi.core.media.player.PlaybackController
import com.liomix.mikomi.core.media.player.PlaybackState
import com.liomix.mikomi.core.model.DanmakuSettings
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 播放页弹幕接入层：把播放器的 200ms 状态轮询换算成连续的弹幕时钟，再连同时间轴、设置交给 [DanmakuLayer]。
 *
 * 播放器进度每 200ms 才刷新一次，直接把 `positionMs` 交给绘制会让弹幕一跳一跳地走；
 * 这里在每个状态到达时记下「基准位置 + 到达时刻 + 倍速」，帧时钟按经过的真实时间线性外推，
 * 下一次轮询回来再对齐到真实进度。暂停 / 缓冲时不外推，弹幕原地冻结。
 *
 * 状态订阅分两条：播放与否只订阅 `isPlaying`（驱动帧循环开关，不跟随进度高频重组）；
 * 用于外推的基准由普通协程写入非 Compose 状态，绘制阶段直接读，避免每 200ms 重组一层。
 *
 * @param controller 全应用唯一的播放器控制器
 * @param timeline 当前集弹幕时间轴
 * @param settings 弹幕全局设置
 */
@Composable
fun PlaybackDanmaku(
    controller: PlaybackController,
    timeline: DanmakuTimeline,
    settings: DanmakuSettings,
    modifier: Modifier = Modifier,
) {
    val clock = remember(controller) { PlaybackTimeClock() }
    LaunchedEffect(controller) {
        controller.state.collect { state ->
            clock.onState(state, SystemClock.uptimeMillis())
        }
    }
    val playing by remember(controller) {
        controller.state.map { it.isPlaying }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = controller.state.value.isPlaying)
    val timeMs: () -> Long = remember(clock) {
        { clock.timeAt(SystemClock.uptimeMillis()) }
    }
    DanmakuLayer(
        timeline = timeline,
        settings = settings,
        timeMs = timeMs,
        playing = playing,
        modifier = modifier,
    )
}

/**
 * 弹幕时钟：把 200ms 轮询到的播放状态外推成连续时间。
 *
 * 位置 / 倍速 / 播放态任一变化都重新锚定；只有播放中才按倍速外推，
 * 暂停或缓冲期间返回锚定位置（时间冻结）。
 *
 * [revision] 在每次重锚时递增，[timeAt] 在绘制阶段读取它：播放中帧时钟本来就逐帧重绘，
 * 暂停时它让「拖动进度 / 切倍速」这类重锚动作只失效一次绘制（引擎自行清屏重起步），
 * 而不必为了刷新一帧让帧时钟空转。
 */
private class PlaybackTimeClock {

    private var basePositionMs = 0L
    private var speed = 1f
    private var playing = false
    private var anchoredAtMs = 0L
    private val revision = mutableLongStateOf(0L)

    fun onState(state: PlaybackState, nowMs: Long) {
        val changed = state.positionMs != basePositionMs ||
            state.speed != speed ||
            state.isPlaying != playing
        if (!changed) return
        basePositionMs = state.positionMs
        speed = state.speed
        playing = state.isPlaying
        anchoredAtMs = nowMs
        revision.longValue++
    }

    fun timeAt(nowMs: Long): Long {
        revision.longValue // 绘制阶段订阅：重锚即失效一次绘制
        if (!playing) return basePositionMs
        val elapsed = (nowMs - anchoredAtMs).coerceAtLeast(0L)
        return basePositionMs + (elapsed * speed).toLong()
    }
}

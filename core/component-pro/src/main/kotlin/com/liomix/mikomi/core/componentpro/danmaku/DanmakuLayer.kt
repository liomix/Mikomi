package com.liomix.mikomi.core.componentpro.danmaku

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.liomix.mikomi.core.danmaku.engine.DanmakuEngine
import com.liomix.mikomi.core.danmaku.filter.DanmakuFilter
import com.liomix.mikomi.core.danmaku.layout.DanmakuLayoutSpec
import com.liomix.mikomi.core.danmaku.timeline.DanmakuTimeline
import com.liomix.mikomi.core.model.DanmakuSettings

/** 弹幕标准字号（sp）：字号设置按百分比相对它缩放 */
private val DefaultStandardTextSize: TextUnit = 16.sp

/**
 * 时间轴末端查询上界（毫秒）：`DanmakuTimeline.window` 的时间桶下标用 Int 计算，
 * 取 `Int.MAX_VALUE` 秒可被夹回最后一个桶，不会溢出成负数。
 */
private const val TimelineEndMs = 2_147_483_647_000L

/**
 * 弹幕画面层：帧时钟 + 视口尺寸 → 引擎 → 绘制，不拦截任何触摸。
 *
 * 这一层只认「时间轴 + 设置 + 当前播放时间」三件事：
 * - 视口尺寸在绘制阶段从节点实际大小取得，随全屏 / 行内尺寸变化自动重建排版；
 * - 设置变化由同一份 [DanmakuSettings] 驱动：字号 / 速度 / 显示区域改排版几何，
 *   类型开关与屏蔽词先过滤时间轴；开关关闭立即清屏；
 * - [playing] 为 true 时每帧推进一次 [timeMs] 并重绘，为 false 时冻结当前帧，
 *   不空烧帧时钟；暂停 / 拖动进度后的时间跳变由引擎自行清屏重起步。
 *
 * @param timeline 当前集弹幕时间轴（未做显示过滤的原始时间轴）
 * @param settings 弹幕全局设置
 * @param timeMs 当前播放时间（毫秒，视频时间）；在绘制阶段逐帧读取
 * @param playing 是否推进帧时钟；暂停 / 缓冲时传 false 冻结弹幕
 * @param standardTextSize 标准字号（`Danmaku.fontSize = 100` 对应字号），默认 16sp
 */
@Composable
fun DanmakuLayer(
    timeline: DanmakuTimeline,
    settings: DanmakuSettings,
    timeMs: () -> Long,
    modifier: Modifier = Modifier,
    playing: Boolean = true,
    standardTextSize: TextUnit = DefaultStandardTextSize,
) {
    val density = LocalDensity.current
    val standardTextSizePx = with(density) { standardTextSize.toPx() }
    val renderer = remember { DanmakuRenderer() }
    val engine = remember(renderer) { DanmakuEngine(renderer::measureWidth) }
    val loaded = remember { TimelineHolder() }

    // 只在影响可见内容的过滤项变化时重建时间轴；字号 / 速度 / 透明度不触碰时间轴
    val visibleTimeline = remember(
        timeline,
        settings.showScroll,
        settings.showTop,
        settings.showBottom,
        settings.blockedWords,
    ) {
        val unfiltered = settings.showScroll && settings.showTop && settings.showBottom &&
            settings.blockedWords.isEmpty()
        if (unfiltered) {
            timeline
        } else {
            DanmakuTimeline.of(
                DanmakuFilter.apply(timeline.window(0L, TimelineEndMs), settings),
            )
        }
    }

    // 帧时钟：只写一个绘制阶段读取的状态，每帧仅让绘制失效，不触发重组
    val frameNanos = remember { mutableLongStateOf(0L) }
    LaunchedEffect(playing, settings.enabled) {
        if (!playing || !settings.enabled) return@LaunchedEffect
        while (true) {
            withFrameNanos { nanos -> frameNanos.longValue = nanos }
        }
    }

    Box(
        modifier = modifier.drawBehind {
            frameNanos.longValue // 订阅帧时钟：每帧只重绘、不重组
            if (!settings.enabled) {
                // 关闭即清屏：丢弃运行态，重新开启时从当前时间重新起步
                if (loaded.timeline != null) {
                    engine.load(DanmakuTimeline.Empty)
                    loaded.timeline = null
                }
                return@drawBehind
            }
            if (loaded.timeline !== visibleTimeline) {
                engine.load(visibleTimeline)
                loaded.timeline = visibleTimeline
            }
            val layout = DanmakuLayoutSpec.from(
                viewportWidthPx = size.width,
                viewportHeightPx = size.height,
                standardTextSizePx = standardTextSizePx,
                settings = settings,
            )
            engine.update(layout)
            val scene = engine.advance(timeMs())
            if (scene.isEmpty) return@drawBehind
            clipRect {
                renderer.draw(
                    canvas = drawContext.canvas.nativeCanvas,
                    scene = scene,
                    opacity = settings.opacity / 100f,
                )
            }
        },
    )
}

/** 记录引擎当前装载的是哪一份过滤后时间轴：引用没变就不重复装载，避免每帧清屏 */
private class TimelineHolder {
    var timeline: DanmakuTimeline? = null
}

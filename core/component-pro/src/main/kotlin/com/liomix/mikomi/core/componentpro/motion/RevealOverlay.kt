package com.liomix.mikomi.core.componentpro.motion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.liomix.mikomi.core.model.ThemeMode
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 圆形阴影擦除：旧画面盖在新界面上，只留圆心以外（发散）或以内（收缩）的部分。
 *
 * 照 Telegram `ChatThemeBottomSheet.setupLightDarkTheme()`：
 * - 抓帧时先把图标藏掉（`darkThemeView.setAlpha(0f)`），旧画面里没有图标；
 * - 挖洞/收缩两种方向共用一条 progress；
 * - **图标每帧重画在遮罩之上**（`canvas.translate(x, y); darkThemeView.draw(canvas)`）——
 *   否则收缩方向时图标正好在圆心，是最后一块被揭开的区域，动画看起来「等暗色收完才播」。
 *
 * 旧图标靠抓帧时隐身（页面读 [DayNightSwitch.iconHidden]），**不再事后拿底色方块去盖**：
 * 那样会按图标框留下一块方形补丁，深色或高透明下色差最明显，看起来就是一块黑方块。
 *
 * - [expanding] = true：旧画面留在圆**外**，洞从图标处长大 = 暗区发散
 * - [expanding] = false：旧画面留在圆**内**，向图标收缩 = 暗区收敛
 */
@Composable
fun RevealOverlay(
    snapshot: ImageBitmap,
    anchor: RevealAnchor,
    progress: () -> Float,
    expanding: Boolean,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // 擦除期间吃掉所有触摸：400ms 里连点两下会切两次主题
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                },
        ) {
            val fraction = progress().coerceIn(0f, 1f)
            // 半径与 Telegram 同一条式子：0.9 × 长边
            val radius = max(size.width, size.height) * 0.9f *
                if (expanding) fraction else (1f - fraction)

            val hole = Path().apply {
                addOval(Rect(center = anchor.bounds.center, radius = radius.coerceAtLeast(0f)))
            }
            // expanding：把旧画面挖掉这个圆；否则只保留这个圆
            clipPath(hole, clipOp = if (expanding) ClipOp.Difference else ClipOp.Intersect) {
                drawImage(
                    image = snapshot,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(snapshot.width, snapshot.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                    filterQuality = FilterQuality.Low,
                )
            }
        }

        // 图标固定在锚点上，不参与擦除，动画从第一帧就可见
        Layout(content = icon, modifier = Modifier.fillMaxSize()) { measurables, constraints ->
            val placeable = measurables.first().measure(Constraints())
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(
                    x = (anchor.bounds.center.x - placeable.width / 2f).roundToInt(),
                    y = (anchor.bounds.center.y - placeable.height / 2f).roundToInt(),
                )
            }
        }
    }
}

/**
 * 擦除的锚点：图标在窗口里的位置（图标本体靠抓帧时隐身，旧画面里没有需要遮的东西）。
 */
data class RevealAnchor(
    val bounds: Rect,
)

/**
 * 日夜切换的注入点：页面只上交「切到哪、锚点在哪、过渡时用哪个图标」，
 * 介质怎么演（圆形阴影擦除、淡入、无动画）由宿主决定，页面一行都不用动。
 *
 * 抓旧帧时宿主把 [iconHidden] 置为 true，页面据此把将被擦掉的图标按隐身 ——
 * 和 Telegram 的 `setAlpha(0)` 同一个做法；帧抓完立刻恢复，页面不必知道动画细节。
 */
interface DayNightSwitch {
    /** 抓帧时是否让页面把旧图标画成透明（不触发重组，只影响绘制） */
    val iconHidden: Boolean

    fun toggle(
        target: ThemeMode,
        anchor: RevealAnchor,
        icon: @Composable () -> Unit,
    )
}

val LocalDayNightSwitch = staticCompositionLocalOf<DayNightSwitch?> { null }

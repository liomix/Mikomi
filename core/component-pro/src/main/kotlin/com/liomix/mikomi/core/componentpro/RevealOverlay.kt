package com.liomix.mikomi.core.componentpro

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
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
                // 旧画面里的图标已经被藏掉了，这里补一块底色，别让下面的新图标透出旧图标的残影
                drawRect(
                    color = anchor.backdrop,
                    topLeft = anchor.bounds.topLeft,
                    size = anchor.bounds.size,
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
 * 擦除的锚点：图标在窗口里的位置，加上它背后那层底色。
 *
 * [backdrop] 用来在旧画面里抹掉原来的图标 —— 抓帧那一刻图标还画着，
 * 页面给一个它自己垫在图标下的颜色，比去猜「图标背后到底是什么」可靠。
 */
data class RevealAnchor(
    val bounds: Rect,
    val backdrop: Color,
)

/**
 * 日夜切换的注入点：页面只上交「切到哪、锚点在哪、过渡时用哪个图标」，
 * 介质怎么演（圆形阴影擦除、淡入、无动画）由宿主决定，页面一行都不用动。
 */
interface DayNightSwitch {
    fun toggle(
        target: ThemeMode,
        anchor: RevealAnchor,
        icon: @Composable () -> Unit,
    )
}

val LocalDayNightSwitch = staticCompositionLocalOf<DayNightSwitch?> { null }

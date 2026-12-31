package com.liomix.mikomi.core.componentpro.shatter

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * 粉碎粒子宿主：子树里所有 [Shatter] 的尘粒统一画在这一层 —— **子树内容之上、宿主之后的浮层之下**。
 *
 * 为什么要有这一层：尘粒要是就地画在条目里，z 序就等于条目在列表 / 网格里的绘制顺序 ——
 * 删第一张卡时后面上滑补位的卡画在它之后，会把刚飞出的尘粒盖住；删最后一张又没人盖，
 * 同一个删除动效深浅不一。宿主把粒子抽出来画在整块内容之上，删第几张观感都一致；
 * 宿主又只是内容层的一部分，顶栏毛玻璃、Toast、Dialog 这些外壳 / 浮层仍在它上面。
 *
 * **页面骨架统一挂宿主**：`BaseLayout` 与个人页都在内容最外层套了 `ShatterHost`，
 * 页面里的列表 / 网格直接写 [Shatter] 即可，不需要各列表自己再包一层。
 * 宿主按环境就近生效：子树里再有更近的 [ShatterHost]（如轮播图要尘粒跟着自己的底边渐隐走）
 * 就用内层那个；完全没有宿主时 [Shatter] 会自查一份本地宿主，仍走同一条宿主绘制管线。
 *
 * 用法（页面级宿主，页面内容整体铺开）：
 * ```kotlin
 * ShatterHost(modifier = Modifier.fillMaxSize()) {
 *     GridLayout(...) { items(...) { DeleteTarget(...) { ... } } }
 * }
 * ```
 *
 * 粒子层放在宿主 Box 的最后、不挂任何触摸处理：只负责画，不挡交互、不占布局；
 * 绘制阶段只读粒子快照与帧号，推进动画不会触发重组。
 */
@Composable
fun ShatterHost(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val host = remember { ShatterHostState() }
    Box(modifier = modifier) {
        CompositionLocalProvider(LocalShatterHost provides host) {
            content()
        }
        ShatterParticleLayer(host, Modifier.matchParentSize())
    }
}

/**
 * 宿主 / 本地宿主的粒子绘制层：放在内容之后绘制，读在绘制阶段只触发重画不重组。
 *
 * 坐标监听挂在粒子层自己身上：它的原点就是尘粒绘制坐标的原点，
 * 宿主传什么 modifier（含 padding）都不影响条目偏移换算。
 */
@Composable
internal fun ShatterParticleLayer(host: ShatterHostState, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.onGloballyPositioned { host.coordinates = it }) {
        host.draw(this)
    }
}

/** 宿主层状态：记录自身布局坐标（换算条目偏移用）与当前在播的尘粒列表 */
@Stable
internal class ShatterHostState {
    /** 宿主节点在窗口中的坐标：条目的节点坐标减去它，就是尘粒在宿主画布里的平移量 */
    var coordinates: LayoutCoordinates? = null

    private val dusts = mutableStateListOf<ShatterDust>()

    fun add(dust: ShatterDust) {
        dusts.add(dust)
    }

    fun remove(dust: ShatterDust) {
        dusts.remove(dust)
    }

    /** 在宿主画布上逐条平移绘制；帧号与列表都是快照状态，读在绘制阶段只触发重画不重组 */
    fun draw(scope: DrawScope) {
        val canvas = scope.drawContext.canvas.nativeCanvas
        for (i in dusts.indices) {
            val dust = dusts[i]
            dust.frame
            canvas.save()
            canvas.translate(dust.offsetX, dust.offsetY)
            dust.particles.draw(canvas)
            canvas.restore()
        }
    }
}

/**
 * 一条正在播放的尘化：粒子状态 + 它在宿主画布里的平移量 + 帧号。
 */
@Stable
internal class ShatterDust(
    val particles: ShatterParticles,
    val offsetX: Float,
    val offsetY: Float,
) {
    /** 帧号：只用来在绘制阶段失效重画，不承载数据、不触发重组 */
    var frame by mutableLongStateOf(0L)
}

/** 当前子树所属的粉碎粒子宿主；null 时 [Shatter] 自查一份本地宿主，绘制管线不变 */
internal val LocalShatterHost = staticCompositionLocalOf<ShatterHostState?> { null }

package com.liomix.mikomi.core.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 投影按「浮在谁上面」分档，不按好看分。
 *
 * 和 `Shape` 同一个思路：体量越大、离背景越远，影子才越重。它是**高度差的语言**，
 * 不是装饰 —— 一块面要说明自己离开了原来的位置，才配拿投影；贴在同一面上的东西不用。
 *
 * 三档就够：这份项目里「浮起来」的东西一共四件（底栏、搜索建议、提示条、滑块），
 * 其中三件是同一件事，滑块是另一件，剩下的 `none` 只给动画收尾用。
 * 多出来的档位没人用，只会让下次选档变成抽签。
 *
 * ## 拿了投影就等于接受了「不能淡」
 * 投影画在节点边界之外，而 alpha 要离屏图层、离屏图层的边界就是节点边界 —— 两者天生冲突：
 * 影子会被逐帧裁切，表现为直角边或闪烁。所以动效那边只给「位移」这一条路
 * （[Motion.enterFromBottom]）；确实要淡的浮层（如提示条），得把投影拎到动画层外面，
 * 再让它自己按同一条曲线掉到 [none]。
 */
@Immutable
data class Elevation(
    /** 没有离开原位。写出来是为了让动画的起点/终点不是裸 `0.dp` —— 那是同一套语言里的「零档」 */
    val none: Dp = 0.dp,
    /** 贴在同一面上、只是避免重叠处看不清（滑杆的滑块压着轨道） */
    val subtle: Dp = 1.dp,
    /** 浮在页面内容之上、可以离开原位的整块：底栏、搜索建议、提示条 */
    val floating: Dp = 10.dp,
) {
    companion object {
        val Default = Elevation()
    }
}

val LocalElevation = staticCompositionLocalOf { Elevation.Default }

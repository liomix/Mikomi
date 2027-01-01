package com.liomix.mikomi.core.componentpro.motion

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape

/**
 * Banner 横幅族：宽幅运营图（轮播 / 热搜）到详情竖版封面的异构共享。
 *
 * 两端内容同源但取景不同：只共享边界（走 `sharedBounds`），全程保持入口宽幅画面不动，
 * 只在边界最后 [com.liomix.mikomi.core.theme.Motion.quickMs] 淡换到目标内容（详情竖裁封面或返回的横幅卡）；
 * 两端的裁切取景共用同一份 [CoverCrop]，缩窄过程中裁的是同一块画面，不会左右错位。
 * [sharedElementKey] 直接用入口归属 key（`carousel:<id>` / `search-hot:<id>`）。
 *
 * @param sharedElementKey 入口发给具体条目的归属 key，两端共用
 * @param shape 转场中的裁切形状（入口端保持自身形状，落点端用封面圆角）
 */
@Composable
fun Modifier.sharedBannerElement(
    sharedElementKey: String,
    shape: Shape,
): Modifier {
    val (enter, exit) = rememberSharedContentSwap()
    return sharedBoundsNode(
        key = sharedElementKey,
        shape = shape,
        boundsTransform = rememberSharedElementBoundsTransform(),
        enter = enter,
        exit = exit,
    )
}

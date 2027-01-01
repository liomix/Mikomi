package com.liomix.mikomi.core.componentpro.motion

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.liomix.mikomi.core.theme.Theme

/**
 * 共享元素四族的公共契约。
 *
 * | 族 | 入口（组件 / 调用处） | 底层原语 | 内容语义 | key |
 * |---|---|---|---|---|
 * | Cover 封面 | [sharedCoverElement] / `SharedCover(Portrait)` | `sharedElement` | 整块同内容等比变形 | 入口归属 `entryKey` |
 * | Banner 横幅 | [sharedBannerElement] / `SharedCover(Wide)` | `sharedBounds` | 边界变形 + 末段换画 | 入口归属 `entryKey` |
 * | Title 标题 | [sharedTitleElement] | `sharedBounds` | 边界变形 + 末段换画 | `title:<entryKey>` |
 * | SearchBox 搜索框 | [sharedSearchBoxElement] | `sharedBounds` | 壳变形 + 内容淡换 | 固定 `search-box` |
 *
 * 四族共用同一条节奏：边界时长取 [com.liomix.mikomi.core.theme.Motion.sharedElementMs]（前进 / 返回对称），
 * 有内容换场的族在边界最后 [com.liomix.mikomi.core.theme.Motion.quickMs] 完成换画，与边界同一拍结束。
 * 节奏只由族决定，不再由宿主页面身份兜底，也不存在两端声明不一致的默认值。
 */
/** 共享元素四族：封面 / 横幅 / 标题 / 搜索框 */
enum class SharedFamily { Cover, Banner, Title, SearchBox }

internal object SharedKeys {
    /**
     * 三个条目级族（Cover / Banner / Title）都从入口发给具体条目的归属 key 派生：
     * - Cover 与 Banner 直接使用入口归属本身（`cover:<id>` / `carousel:<id>` / `search-hot:<id>`），
     *   两者本来就由入口命名空间区分，同一入口的封面只属于一种形态；
     * - Title 与同条目的主元素共存于一次转场，加家族前缀 `title:` 区分「同一张封面的标题」；
     * - SearchBox 是跨页同一个控件，用页面级常量 key。
     */
    fun title(entryKey: String): String = "title:$entryKey"

    const val searchBox: String = "search-box"
}

/** 四族共用的边界节奏：固定 [com.liomix.mikomi.core.theme.Motion.sharedElementMs]，前进 / 返回同值同曲线 */
@Composable
internal fun rememberSharedElementBoundsTransform(): BoundsTransform {
    val motion = Theme.motion
    return remember(motion) {
        BoundsTransform { _, _ ->
            tween(durationMillis = motion.sharedElementMs, easing = motion.enterEasing)
        }
    }
}

/**
 * 边界族（Banner / Title / SearchBox）共用的内容换画时间表：边界全程保持来源内容不动，
 * 只在最后 [com.liomix.mikomi.core.theme.Motion.quickMs] 淡换到目标内容，换画结束即边界落定。
 */
@Composable
internal fun rememberSharedContentSwap(): Pair<EnterTransition, ExitTransition> {
    val motion = Theme.motion
    return remember(motion) {
        val swapDelayMs = (motion.sharedElementMs - motion.quickMs).coerceAtLeast(0)
        val swapMs = (motion.sharedElementMs - swapDelayMs).coerceAtLeast(0)
        val enter = fadeIn(
            animationSpec = tween(
                durationMillis = swapMs,
                delayMillis = swapDelayMs,
                easing = motion.enterEasing,
            ),
        )
        val exit = fadeOut(
            animationSpec = tween(
                durationMillis = swapMs,
                delayMillis = swapDelayMs,
                easing = motion.enterEasing,
            ),
        )
        enter to exit
    }
}

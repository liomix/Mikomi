package com.liomix.mikomi.core.componentpro

import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.liomix.mikomi.core.theme.Theme

/**
 * L3 页内组件动效 · 内容增删的网格补位：条目从数据里摘掉时，其余海报滑到新格位，而不是一帧对齐。
 *
 * 被删条目已经先粉碎并收拢过占位（见 [DeleteTarget]），纵向的「往上收」由收拢本身带动；
 * 这里补的是网格独有的「换列 / 换行」—— 后面几张卡要从第 2 列滑到第 1 列，只能靠 placement 动画。
 * 时长与曲线取 [Theme.motion] 的通用位移参数，不另立令牌。
 */
@Composable
fun LazyGridItemScope.animateItemMotion(): Modifier = Modifier.animateItem(
    placementSpec = tween(
        durationMillis = Theme.motion.standardMs,
        easing = Theme.motion.enterEasing,
    ),
    fadeOutSpec = tween(
        durationMillis = Theme.motion.quickMs,
        easing = Theme.motion.enterEasing,
    ),
)

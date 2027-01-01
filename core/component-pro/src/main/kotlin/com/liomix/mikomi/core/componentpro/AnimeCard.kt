package com.liomix.mikomi.core.componentpro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.TextScrolling
import com.liomix.mikomi.core.component.SkeletonDirection
import com.liomix.mikomi.core.component.rememberImageCached
import com.liomix.mikomi.core.componentpro.motion.SharedCover
import com.liomix.mikomi.core.componentpro.motion.sharedTitleElement
import com.liomix.mikomi.core.theme.Theme
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.resolvedCoverUrl
import com.liomix.mikomi.core.model.sharedElementKey
import kotlinx.coroutines.flow.first

object AnimeCardDefaults {
    /** 竖版封面宽高比（2:3），卡片与加载骨架共用同一比例 */
    const val CoverAspectRatio = 2f / 3f
}

/**
 * 番剧卡片：竖版封面 + 单行标题，整卡可点。
 *
 * 业务通用组件：认识 [Anime]，但不知道任何页面布局与网格列数——尺寸完全由外部
 * （例如网格的单元格约束）传进来。封面统一走 [Image]。
 *
 * ## 单卡的加载态
 * 封面没加载好之前，这张卡片以骨架形态出现（封面扫光 + 标题占位条），
 * 只有这张卡自己的封面**真正加载完成**后才淡出。骨架一直盖在已经画好的封面上层，
 * 淡完才卸掉，不会出现「骨架先撤、露出底色框、封面后到」的一帧；加载中或失败都保持骨架。
 * 标题始终参与布局、只按透明度显隐，切换时卡片高度不变。
 *
 * @param anime 要展示的番剧
 * @param onClick 点击整卡
 * @param onLongClick 可选长按回调，带窗口坐标（用于跟手弹窗）；不传时行为与普通 clickable 完全一致
 */
@Composable
fun AnimeCard(
    anime: Anime,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: ((windowOffset: Offset) -> Unit)? = null,
) {
    val coverUrl = anime.resolvedCoverUrl
    // Coil 内存缓存已命中时直接按已加载起帧：同图卡片跨页出现不重播骨架，共享封面 / 标题不闪加载态
    val coverCached = rememberImageCached(coverUrl)
    var coverLoaded by rememberSaveable(coverUrl) { mutableStateOf(coverCached) }
    // 骨架在组合里只留到淡完：用 boolean 控制挂载，透明度在绘制阶段读动画值，
    // 淡出过程每帧只更新图层，不重组整张卡片（滚动时同时多张封面到位也不掉帧）
    var skeletonVisible by rememberSaveable(coverUrl) { mutableStateOf(!coverCached) }
    val skeletonAlpha = animateFloatAsState(
        targetValue = if (coverLoaded) 0f else 1f,
        animationSpec = tween(durationMillis = Theme.motion.quickMs),
        label = "anime-card-skeleton",
        finishedListener = { if (it <= 0f) skeletonVisible = false },
    )
    // 恢复后直接是 0（已加载过）时 finishedListener 不会回调，这里补一次卸载
    LaunchedEffect(coverUrl) {
        snapshotFlow { skeletonAlpha.value }.first { it <= 0f }
        skeletonVisible = false
    }
    val shape = MaterialTheme.shapes.medium

    Column(
        modifier = modifier
            .clip(shape)
            .then(
                if (onLongClick == null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier.animeCardGestures(onClick = onClick, onLongClick = onLongClick)
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(AnimeCardDefaults.CoverAspectRatio),
        ) {
            SharedCover(
                anime = anime,
                modifier = Modifier.fillMaxSize(),
                onLoadStateChange = { state ->
                    when (state) {
                        ImageLoadState.Success -> coverLoaded = true
                        // 命中缓存起帧后若实际加载失败，退回骨架占位
                        ImageLoadState.Error -> if (coverLoaded) {
                            coverLoaded = false
                            skeletonVisible = true
                        }
                        ImageLoadState.Loading -> Unit
                    }
                },
            )
            if (skeletonVisible) {
                Skeleton(
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = skeletonAlpha.value },
                    direction = SkeletonDirection.Horizontal,
                    shape = shape,
                )
            }
        }
        Spacer(Modifier.height(Theme.spacing.xs))
        Box(modifier = Modifier.fillMaxWidth()) {
            // 标题族一律登记，封面网格页之间互配；详情对 Portrait 封面不发标题 key，不会配到详情
            TextScrolling(
                text = anime.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .graphicsLayer { alpha = 1f - skeletonAlpha.value }
                    .sharedTitleElement(sharedElementKey = anime.sharedElementKey),
            )
            if (skeletonVisible) {
                Skeleton(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(0.7f)
                        .height(Theme.spacing.md)
                        .graphicsLayer { alpha = skeletonAlpha.value },
                    direction = SkeletonDirection.Horizontal,
                    shape = MaterialTheme.shapes.extraSmall,
                )
            }
        }
    }
}

/**
 * 需要长按落点时的手势：不用 clickable 是因为它拿不到长按坐标；
 * 水波纹用同一套 [PressInteraction] 自己驱动，保留与 clickable 一致的点按 / 长按反馈。
 */
@Composable
private fun Modifier.animeCardGestures(
    onClick: () -> Unit,
    onLongClick: (windowOffset: Offset) -> Unit,
): Modifier {
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val interactionSource = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    val currentClick by rememberUpdatedState(onClick)
    val currentLongClick by rememberUpdatedState(onLongClick)
    return this
        .onGloballyPositioned { coordinates = it }
        .indication(interactionSource = interactionSource, indication = indication)
        .pointerInput(Unit) {
            detectTapGestures(
                onPress = { pressOffset ->
                    val press = PressInteraction.Press(pressOffset)
                    interactionSource.emit(press)
                    val released = tryAwaitRelease()
                    interactionSource.emit(
                        if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                    )
                },
                onTap = { currentClick() },
                onLongPress = { local ->
                    currentLongClick(coordinates?.localToWindow(local) ?: local)
                },
            )
        }
}

/**
 * 番剧卡片的骨架占位：与 [AnimeCard] 同一封面比例、标题位置。
 *
 * 列表还没数据时用它铺满首屏；[AnimeCard] 自身封面未加载完成时也用同样的骨架形态。
 */
@Composable
fun AnimeCardSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Skeleton(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(AnimeCardDefaults.CoverAspectRatio),
            direction = SkeletonDirection.Horizontal,
            shape = MaterialTheme.shapes.medium,
        )
        Spacer(Modifier.height(Theme.spacing.xs))
        Skeleton(
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .height(Theme.spacing.md),
            direction = SkeletonDirection.Horizontal,
            shape = MaterialTheme.shapes.extraSmall,
        )
    }
}

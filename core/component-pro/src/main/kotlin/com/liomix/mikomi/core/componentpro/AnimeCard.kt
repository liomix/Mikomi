package com.liomix.mikomi.core.componentpro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonDirection
import com.liomix.mikomi.core.designsystem.Theme
import com.liomix.mikomi.core.model.Anime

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
 * 只有这张卡自己的封面到位后才撤掉。封面到位后骨架**淡出**而不是立刻移除：
 * 骨架一直盖在已画好的封面上层，淡完才卸掉，不会出现「骨架先撤、露出底色框、封面后到」的一帧。
 * 封面加载失败时同样淡出，退回 `surfaceVariant` 占位底，不会永远扫光。
 * 标题始终参与布局、只按透明度显隐，切换时卡片高度不变。
 *
 * @param anime 要展示的番剧
 * @param onClick 点击整卡
 */
@Composable
fun AnimeCard(
    anime: Anime,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val coverUrl = anime.coverUrl ?: anime.bannerUrl
    // 没有封面地址就没有可等的图：直接算加载完成，露出占位底
    var coverLoaded by rememberSaveable(coverUrl) { mutableStateOf(coverUrl == null) }
    // 封面到位后骨架淡出：淡完（归 0）才把骨架从组合里卸掉，过渡期间封面始终有骨架盖着
    val skeletonAlpha by animateFloatAsState(
        targetValue = if (coverLoaded) 0f else 1f,
        animationSpec = tween(durationMillis = Theme.motion.quickMs),
        label = "anime-card-skeleton",
    )
    val shape = MaterialTheme.shapes.medium

    Column(
        modifier = modifier
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(AnimeCardDefaults.CoverAspectRatio)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            Image(
                model = coverUrl,
                // 下面的标题就是它的名字，读屏读一次
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                onLoadStateChange = { state ->
                    // 封面有结果（成功，或失败退到占位底）才撤掉骨架；加载中一直保持扫光
                    coverLoaded = state != ImageLoadState.Loading
                },
            )
            if (skeletonAlpha > 0f) {
                Skeleton(
                    modifier = Modifier
                        .matchParentSize()
                        .alpha(skeletonAlpha),
                    direction = SkeletonDirection.Horizontal,
                    shape = shape,
                )
            }
        }
        Spacer(Modifier.height(Theme.spacing.xs))
        Box(modifier = Modifier.fillMaxWidth()) {
            // 标题一直参与布局，只靠透明度跟随骨架淡入：加载完成后不会因换回文字而改变卡片高度
            Text(
                text = anime.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(1f - skeletonAlpha),
            )
            if (skeletonAlpha > 0f) {
                Skeleton(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(0.7f)
                        .height(Theme.spacing.md)
                        .alpha(skeletonAlpha),
                    direction = SkeletonDirection.Horizontal,
                    shape = MaterialTheme.shapes.extraSmall,
                )
            }
        }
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

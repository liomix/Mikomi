package com.liomix.mikomi.feature.detail.shared

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.componentpro.AnimeCardDefaults
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.theme.Theme
import java.util.Locale

/** 缺失字段的占位：不把「没有」显示成 0 或空行，保持三行信息的版面高度稳定 */
private const val MissingValue = "—"

/** 头部背景的高斯模糊半径：把封面纹理化开成柔和色底，只留大块色相 */
private val BackdropBlurRadius = 40.dp

/** 背景压暗遮罩：模糊后的图亮度不可控，固定黑纱保证白字对比度 */
private const val BackdropScrimAlpha = 0.58f

/** 头图上次要文字的透明度 */
private const val HeaderSecondaryAlpha = 0.9f

/**
 * 详情页自绘头部：高斯模糊头图铺满背景 + 左对齐动漫标题 + 下方摘要（左竖版封面、右首播 / 排名 / 评分）。
 *
 * 整块头部从屏幕顶端铺起（背景延伸到状态栏后面），内容自己按状态栏让位；
 * 标题与封面同在内容列里、共用同一个左右边距令牌，标题左侧对齐封面左侧。
 *
 * 封面沿用与首页卡片同一个 [AnimeCardDefaults.CoverAspectRatio] 与同一份 `coverUrl`，
 * 以后做「首页卡片 → 详情封面」转场时两端画的是同一张图、同一个比例。
 *
 * 左封面与右信息列各占一半（`weight(1f)`），信息列的三个字段顺序固定、纵向等距，封面本身决定这块头部的高度。
 * 标题就在同一组件上方，封面因此只作装饰（`contentDescription = null`），读屏内容由标题与右侧文字承担。
 *
 * @param anime 要展示的番剧；缺失字段（日期 / 排名 / 评分）显示 [MissingValue]
 */
@Composable
fun AniSummary(
    anime: Anime,
    modifier: Modifier = Modifier,
) {
    // 头图上是深纱 + 白字，状态栏图标进页临时换成白色（离页恢复）
    LightStatusBarIcons()
    val backdrop = anime.bannerUrl ?: anime.coverUrl

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black),
    ) {
        if (backdrop != null) {
            Image(
                model = backdrop,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .blur(BackdropBlurRadius, BlurredEdgeTreatment.Rectangle),
            )
        }
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = BackdropScrimAlpha)),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                .padding(
                    start = Theme.spacing.lg,
                    end = Theme.spacing.lg,
                    top = Theme.spacing.md,
                    bottom = Theme.spacing.lg,
                ),
        ) {
            Text(
                text = anime.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Start,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(Theme.spacing.lg))
            SummaryBody(anime = anime)
        }
    }
}

/**
 * 头部加载骨架：与 [AniSummary] 同构 —— 同样的状态栏让位、内容边距、
 * 标题行 / 封面比例 / 三行事实位置，数据到达后原地替换不跳动。
 *
 * 由页面套 [com.liomix.mikomi.core.component.SkeletonGroup] 让所有占位块共用一拍扫光。
 */
@Composable
fun AniSummarySkeleton(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val titleHeight = with(density) { typography.headlineSmall.lineHeight.toDp() }
    val labelHeight = with(density) { typography.bodyMedium.lineHeight.toDp() }
    val valueHeight = with(density) { typography.titleLarge.lineHeight.toDp() }
    val shapes = MaterialTheme.shapes

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Theme.layer.card),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                .padding(
                    start = Theme.spacing.lg,
                    end = Theme.spacing.lg,
                    top = Theme.spacing.md,
                    bottom = Theme.spacing.lg,
                ),
        ) {
            Skeleton(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .height(titleHeight),
                shape = shapes.small,
            )
            Spacer(Modifier.height(Theme.spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
            ) {
                Skeleton(
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(AnimeCardDefaults.CoverAspectRatio),
                    shape = shapes.medium,
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = Theme.spacing.xs),
                    verticalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
                ) {
                    repeat(3) {
                        Column(verticalArrangement = Arrangement.spacedBy(Theme.spacing.xxs)) {
                            Skeleton(
                                modifier = Modifier
                                    .fillMaxWidth(0.4f)
                                    .height(labelHeight),
                                shape = shapes.extraSmall,
                            )
                            Skeleton(
                                modifier = Modifier
                                    .fillMaxWidth(0.58f)
                                    .height(valueHeight),
                                shape = shapes.small,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 标题下方的摘要行：左封面 + 右侧三行事实 */
@Composable
private fun SummaryBody(
    anime: Anime,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .aspectRatio(AnimeCardDefaults.CoverAspectRatio)
                .clip(MaterialTheme.shapes.medium)
                .background(Theme.layer.card),
        ) {
            Image(
                model = anime.coverUrl ?: anime.bannerUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            modifier = Modifier
                .weight(1f)
                // 与封面顶端留一点呼吸：文字行框自带行距，不靠 padding 追平封面圆角
                .padding(top = Theme.spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
        ) {
            SummaryFact(
                label = "首播",
                value = anime.airDate?.takeIf { it.isNotBlank() }
                    ?: anime.releaseYear?.toString()
                    ?: MissingValue,
            )
            SummaryFact(
                label = "排名",
                value = anime.rank?.takeIf { it > 0 }?.toString() ?: MissingValue,
            )
            SummaryFact(
                label = "评分",
                value = anime.rating?.let { String.format(Locale.ROOT, "%.1f", it) } ?: MissingValue,
            )
        }
    }
}

/** 一行事实：小字标签在上、加粗数值在下，三行共用同一套字阶与间距 */
@Composable
private fun SummaryFact(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.xxs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = HeaderSecondaryAlpha),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 头图是深纱 + 白字，状态栏图标在栈期间保持白色（`isAppearanceLightStatusBars = false`）。
 * 页面级临时改动：进页存下原值、离页写回，别的页面照旧按明暗主题走。
 */
@Composable
private fun LightStatusBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = view.context.findActivity()?.window
        if (window == null) return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        val previous = controller.isAppearanceLightStatusBars
        controller.isAppearanceLightStatusBars = false
        onDispose { controller.isAppearanceLightStatusBars = previous }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

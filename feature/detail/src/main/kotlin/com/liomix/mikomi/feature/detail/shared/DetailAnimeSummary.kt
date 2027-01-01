package com.liomix.mikomi.feature.detail.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.TextScrolling
import com.liomix.mikomi.core.component.rememberImagePainter
import com.liomix.mikomi.core.component.EnterStart
import com.liomix.mikomi.core.component.rememberRegionEnterState
import com.liomix.mikomi.core.component.staggeredReveal
import com.liomix.mikomi.core.componentpro.AnimeCardDefaults
import com.liomix.mikomi.core.componentpro.motion.SharedCover
import com.liomix.mikomi.core.componentpro.motion.sharedTitleElement
import com.liomix.mikomi.core.componentpro.motion.toImageAlignment
import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.CoverCrop
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.resolvedCoverUrl
import com.liomix.mikomi.core.theme.Theme
import java.util.Locale

/** 缺失字段的占位：不把「没有」显示成 0 或空行，保持三行信息的版面高度稳定 */
private const val MissingValue = "—"

/** 头部背景的高斯模糊半径：把封面纹理化开成柔和色底，只留大块色相 */
private val BackdropBlurRadius = 40.dp

/**
 * 背景模糊的降采样倍率：先按 1 / 该倍率尺寸绘制同一张裁剪背景，在低分辨率层上做模糊，
 * 再等比放大回原尺寸。模糊半径同步除以该倍率，放大后等效屏幕模糊半径仍是 [BackdropBlurRadius]；
 * 构图、取景对齐与边缘处理都不变，只把模糊层像素量降到 1/4，减轻每帧模糊与合成的开销。
 */
private const val BackdropDownsample = 2f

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
 * @param coverShape 入场封面在原入口的形态：决定共享封面是整块缩放还是边界共享元素转场
 * @param sharedElementKey 入场素材的共享元素转场归属；无入场预览时为 null（封面 / 标题都不登记）
 * @param coverCrop 入场封面的横向取景中心（入口按自己图片的尺寸与构图声明）；无预览时居中
 */
@Composable
fun DetailAnimeSummary(
    anime: Anime,
    modifier: Modifier = Modifier,
    isFactsLoading: Boolean = false,
    coverShape: CoverShape = CoverShape.Portrait,
    sharedElementKey: String? = null,
    coverCrop: CoverCrop = CoverCrop.Center,
) {
    // 头图上是深纱 + 白字，状态栏图标用浅色——由 app 按落点路由统一决定（见宿主的状态栏口径）
    val coverUrl = anime.resolvedCoverUrl
    // 背景与左侧封面共用同一份 Painter：整页只向 ImageLoader 发一次请求
    val coverPainter = rememberImagePainter(coverUrl)
    // 背景与封面共用同一份由入口声明的取景中心：轮播、热搜图尺寸不同，各按各的构图裁
    val imageAlignment = coverCrop.toImageAlignment()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Black),
    ) {
        if (coverUrl != null) {
            BlurredBackdrop(
                painter = coverPainter,
                // 全屏模糊头图与左侧封面同一取景，视觉上是同一块画面被放大/裁窄
                alignment = imageAlignment,
                modifier = Modifier.matchParentSize(),
            )
        }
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
            // 只有宽幅入口（Banner）共享标题；封面网格页 ⇄ 详情只共享封面，标题各留原位
            TextScrolling(
                text = anime.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                modifier = Modifier.sharedTitleElement(
                    sharedElementKey = sharedElementKey.takeIf {
                        coverShape == CoverShape.Wide
                    },
                ),
            )
            Spacer(Modifier.height(Theme.spacing.lg))
            SummaryBody(
                anime = anime,
                isFactsLoading = isFactsLoading,
                painter = coverPainter,
                coverShape = coverShape,
                sharedElementKey = sharedElementKey,
                imageAlignment = imageAlignment,
            )
        }
    }
}

/**
 * 头部背景的模糊层：与原先「整张铺满 + 40dp 模糊」同一份取景、同一等效模糊半径，
 * 只是改为降采样实现 —— 在 1/[BackdropDownsample] 尺寸的低分辨率层上做同比例缩放后的模糊，
 * 再用绘制层放大回铺满，避免对整块高分辨率画面逐帧做重模糊。
 */
@Composable
private fun BlurredBackdrop(
    painter: Painter,
    alignment: Alignment,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        Image(
            painter = painter,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = alignment,
            modifier = Modifier
                .requiredSize(maxWidth / BackdropDownsample, maxHeight / BackdropDownsample)
                .graphicsLayer {
                    scaleX = BackdropDownsample
                    scaleY = BackdropDownsample
                    transformOrigin = TransformOrigin(0f, 0f)
                }
                .blur(
                    radius = BackdropBlurRadius / BackdropDownsample,
                    edgeTreatment = BlurredEdgeTreatment.Rectangle,
                ),
        )
    }
}

/**
 * 头部加载骨架：与 [DetailAnimeSummary] 同构 —— 同样的状态栏让位、内容边距、
 * 标题行 / 封面比例 / 三行事实位置，数据到达后原地替换不跳动。
 *
 * 组件内部自套 [SkeletonGroup]：标题、封面、摘要共用一拍扫光；
 * 数据就绪后整块骨架卸载，扫光时钟也随之消失。
 */
@Composable
fun DetailAnimeSummarySkeleton(modifier: Modifier = Modifier) {
    val titleHeight = with(LocalDensity.current) {
        MaterialTheme.typography.headlineSmall.lineHeight.toDp()
    }
    val shapes = MaterialTheme.shapes

    SkeletonGroup {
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
                    SummaryFactsSkeleton(
                        modifier = Modifier
                            .weight(1f)
                            .padding(top = Theme.spacing.xs),
                    )
                }
            }
        }
    }
}

/** 标题下方的摘要行：左封面 + 右侧三行事实（摘要未就绪时右侧换成同构骨架） */
@Composable
private fun SummaryBody(
    anime: Anime,
    isFactsLoading: Boolean,
    painter: Painter,
    coverShape: CoverShape,
    sharedElementKey: String?,
    imageAlignment: Alignment,
    modifier: Modifier = Modifier,
) {
    // 随页面进入立即起播，与页面转场同起点；就绪晚于转场则在就绪时起播，不补播已落定的区域
    val factsEnter = rememberRegionEnterState(
        ready = true,
        rhythm = Theme.motion.detailEnter,
        start = EnterStart.WithPageTransition,
    )
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
    ) {
        SharedCover(
            anime = anime,
            modifier = Modifier.weight(1f),
            painter = painter,
            alignment = imageAlignment,
            coverShape = coverShape,
            sharedElementKey = sharedElementKey,
        )
        // 与封面顶端留一点呼吸：文字行框自带行距，不靠 padding 追平封面圆角
        val factsModifier = Modifier
            .weight(1f)
            .padding(top = Theme.spacing.xs)
        if (isFactsLoading) {
            SkeletonGroup {
                SummaryFactsSkeleton(modifier = factsModifier)
            }
        } else {
            Column(
                modifier = factsModifier,
                verticalArrangement = Arrangement.spacedBy(Theme.spacing.lg),
            ) {
                SummaryFact(
                    label = AnnotatedString("首播"),
                    value = anime.airDate?.takeIf { it.isNotBlank() }
                        ?: anime.releaseYear?.toString()
                        ?: MissingValue,
                    modifier = Modifier.staggeredReveal(index = 0, enter = factsEnter),
                )
                SummaryFact(
                    label = AnnotatedString("排名"),
                    value = anime.rank?.takeIf { it > 0 }?.toString() ?: MissingValue,
                    modifier = Modifier.staggeredReveal(index = 1, enter = factsEnter),
                )
                SummaryFact(
                    label = ratingLabel(count = anime.ratingCount),
                    value = anime.rating?.let { String.format(Locale.ROOT, "%.1f", it) } ?: MissingValue,
                    modifier = Modifier.staggeredReveal(index = 2, enter = factsEnter),
                )
            }
        }
    }
}

/**
 * 「评分」标签改成「评分(xxx人评)」：人数是数字，用主题色 + 斜体强调；
 * 括号和「评分」「人评」保持白字次要标签。
 * 还没有人数（旧缓存、未评分）时退回普通「评分」，不显示「评分(0人评)」这种假信息。
 */
@Composable
private fun ratingLabel(count: Int?): AnnotatedString {
    val shown = count?.takeIf { it > 0 } ?: return AnnotatedString("评分")
    val accent = Theme.color.accent
    return buildAnnotatedString {
        append("评分 (")
        withStyle(
            SpanStyle(
                color = accent,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Bold,
            ),
        ) {
            append(shown.toString())
        }
        append("人评)")
    }
}

/** 摘要行加载骨架：与三行事实同构（标签条 + 数值条） */
@Composable
private fun SummaryFactsSkeleton(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val typography = MaterialTheme.typography
    val labelHeight = with(density) { typography.bodyMedium.lineHeight.toDp() }
    val valueHeight = with(density) { typography.titleLarge.lineHeight.toDp() }
    val shapes = MaterialTheme.shapes
    Column(
        modifier = modifier,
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

/**
 * 一行事实：小字标签在上、加粗斜体数值在下，三行共用同一套字阶与间距。
 *
 * 数值用主题色（`Theme.color.accent`，随色相旋钮走的那一档装饰色）并做斜体强调，
 * 在深色头图上比纯白正文更有层级；标签保持白字淡化，仍承担「这是什么字段」的说明。
 */
@Composable
private fun SummaryFact(
    label: AnnotatedString,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        // 铺满整列宽：入场淡入时节点会渲染进离屏图层、超出布局边界的像素会被裁，
        // 斜体数值末尾向右探出的那一点必须落在图层边界内，所以不能用文字的紧边界当图层边界
        modifier = modifier.fillMaxWidth(),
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
            fontStyle = FontStyle.Italic,
            color = Theme.color.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

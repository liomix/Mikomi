package com.liomix.mikomi.feature.search.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liomix.mikomi.core.component.Image
import com.liomix.mikomi.core.component.ImageLoadState
import com.liomix.mikomi.core.component.LocalRefreshing
import com.liomix.mikomi.core.component.Skeleton
import com.liomix.mikomi.core.component.SkeletonDirection
import com.liomix.mikomi.core.component.SkeletonGroup
import com.liomix.mikomi.core.component.TrimmedImage
import com.liomix.mikomi.core.component.TabBar
import com.liomix.mikomi.core.component.TabBarDefaults
import com.liomix.mikomi.core.component.TabBarStyle
import com.liomix.mikomi.core.component.rememberImageCached
import com.liomix.mikomi.core.componentpro.motion.sharedCoverElement
import com.liomix.mikomi.core.componentpro.motion.sharedWideTitleElement
import com.liomix.mikomi.core.componentpro.motion.toImageAlignment
import com.liomix.mikomi.core.model.CoverShape
import com.liomix.mikomi.core.model.bannerCrop
import com.liomix.mikomi.core.model.sharedElementKey
import com.liomix.mikomi.core.model.SearchHot
import com.liomix.mikomi.core.model.SearchHotCategory
import com.liomix.mikomi.core.theme.Theme

/** 分类 tab 上的中文标签（数据模型只管 key，展示文案留在页面层） */
private val SearchHotCategory.label: String
    get() = when (this) {
        SearchHotCategory.Japanese -> "日漫"
        SearchHotCategory.Chinese -> "国漫"
    }

/**
 * 热搜卡片宽高比 17:6：以 360dp 屏下 328×116dp 为基准，宽度铺满内容区、高度随宽度等比。
 * 手机与平板单列都保持同一比例，封面素材不会被拉伸或裁切。
 *
 * **远程素材规格**（Mikomi-Res `search-hot/search_hot.json` 的 `coverUrl`，不在安装包里）：
 * 封面按 17:6 出图，母图建议 **2400×848 px**（2.83:1，单列平板 768dp 宽 × 3 倍密度也够；
 * 手机 4x 仅需 1312×464），全设备共用一张，由 Coil 降采样显示，不按设备准备多套。
 * 封面是有损 WebP（q90）：不透明插画用无损 PNG 压不动，WebP q90 视觉几乎无差且只有约 1/7 体积。
 */
private const val HotCardAspectRatio = 328f / 116f

/** 分类栏规格：高 32dp 贴合标题行（指示器高 20 与 titleSmall 行高一致），外轮廓用圆角方形而非半圆胶囊 */
private val HotTabBarHeight = 32.dp
private val HotTabBarCornerRadius = 8.dp

/** 加载中骨架卡片的占位张数（与首屏常驻两张卡片一致） */
private const val HotSkeletonCount = 2

/** 艺术字可见高度占卡片高度的比例（360dp 基准下 44dp / 116dp），卡片放大时同步等比放大 */
private const val HotTitleArtHeightFraction = 44f / 116f

/**
 * **远程艺术字规格**（Mikomi-Res `search_hot.json` 的 `artUrl`）：透明底 PNG，约 800×310 画布；
 * 导出时四周透明留白可以不一致，排版前由 [TrimmedImage] 按 alpha 裁掉，再统一可见内容高度与左缘。
 */

/**
 * 搜索页热搜区：标题行（左「Mikomi热搜」，右「日漫 / 国漫」方形 TabBar）+ 宽幅热搜卡片。
 * 数据来自 Mikomi-Res 远程 `search-hot/search_hot.json`（经 SearchHotRepository 缓存到 Room），
 * 封面与艺术字都是远程素材，规格见 [HotCardAspectRatio] 与 [HotTitleArtHeightFraction]。
 *
 * 卡片尺寸按 [HotCardAspectRatio] 走，宽度随内容区、高度等比（平板单列不拉长不变形）。
 * 卡片从下到上：
 * 1. 清晰封面整张铺满（素材按同一比例出图）；
 * 2. 顶层放透明底标题艺术字（[SearchHot.titleArtUrl]），裁掉透明留白后垂直居中、左缘对齐；
 *    艺术字高度按卡片高度的 [HotTitleArtHeightFraction] 等比，随卡片放大；没有艺术字时退回标题大字兜底。
 *
 * 只负责呈现与点击；分类切换由调用方持有（[selectedCategory] / [onCategorySelect]），
 * 数据获取与缓存归页面 ViewModel 与数据层仓库。
 *
 * @param selectedCategory 当前选中的分类
 * @param onCategorySelect 切换分类
 * @param items 当前分类下的热搜条目
 * @param onItemClick 点某张卡片
 * @param isLoading 业务自己的加载态（首次无数据等）；下拉刷新中的骨架态由刷新组件注入的
 *   [LocalRefreshing] 表达，组件自己把两者合起来决定是否亮骨架
 */
@Composable
internal fun SearchHot(
    selectedCategory: SearchHotCategory,
    onCategorySelect: (SearchHotCategory) -> Unit,
    items: List<SearchHot>,
    onItemClick: (SearchHot) -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Theme.spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Mikomi热搜",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            HotCategoryTabBar(
                selectedCategory = selectedCategory,
                onCategorySelect = onCategorySelect,
            )
        }

        // 刷新中亮骨架是刷新组件的规则：业务加载态与刷新态在这里合流，页面只声明自己的业务加载态
        val refreshing = LocalRefreshing.current
        if (isLoading || refreshing) {
            // 刷新期间骨架张数沿用当前展示条目的数量（至少保底两张），
            // 不拿旧卡片冒充刷新结果，也不让区块高度在刷新瞬间跳变
            val skeletonCount = items.size.coerceAtLeast(HotSkeletonCount)
            SkeletonGroup {
                repeat(skeletonCount) { HotCardSkeleton() }
            }
        } else {
            items.forEach { item ->
                // 按条目 id 归属卡片状态：切分类 / 列表换内容时是换了一张新卡，
                // 不沿用同槽位上一条的加载态与动画进度
                key(item.id) {
                    HotCard(
                        item = item,
                        onClick = { onItemClick(item) },
                    )
                }
            }
        }
    }
}

/** 日漫 / 国漫切换：复用 TabBar 的 Pill 样式，方形圆角、宽按标签文字实测收窄，嵌在热搜标题行右侧 */
@Composable
private fun HotCategoryTabBar(
    selectedCategory: SearchHotCategory,
    onCategorySelect: (SearchHotCategory) -> Unit,
) {
    val categories = SearchHotCategory.entries
    TabBar(
        tabs = categories.map { it.label },
        selectedIndex = categories.indexOf(selectedCategory).coerceAtLeast(0),
        onSelect = { index -> onCategorySelect(categories[index]) },
        style = TabBarStyle.Pill,
        height = HotTabBarHeight,
        width = rememberHotTabBarWidth(),
        cornerRadius = HotTabBarCornerRadius,
    )
}

/** 栏宽 = 最长标签的胶囊宽 x 标签数 + 两侧内缩（与 TabBarDefaults 同一份几何） */
@Composable
private fun rememberHotTabBarWidth(): Dp {
    val textStyle = MaterialTheme.typography.titleSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(textStyle, density) {
        val cellWidth = SearchHotCategory.entries.maxOf { category ->
            with(density) {
                measurer.measure(category.label, textStyle, maxLines = 1, softWrap = false).size.width.toDp()
            } + TabBarDefaults.IndicatorPadding * 2
        }
        cellWidth * SearchHotCategory.entries.size + TabBarDefaults.IndicatorInset * 4
    }
}

/**
 * 单张热搜卡片，从下到上：清晰封面 → 标题艺术字（或文字兜底）。
 *
 * 封面没到位之前，整卡以骨架形态出现（扫光占位）：只有这张卡自己的封面真正加载成功才淡出，
 * 加载中或失败都保持骨架；骨架盖在封面层之上、标题层之下，标题到达时可直接压在骨架上。
 * 封面已命中 Coil 内存缓存时直接按已加载起帧，不重播骨架（从详情返回同一张卡不闪）。
 */
@Composable
private fun HotCard(
    item: SearchHot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.medium
    // 内存缓存已命中直接按已加载起帧，避免同图跨页出现时先闪一帧骨架
    val bannerCached = rememberImageCached(item.bannerUrl)
    var bannerLoaded by rememberSaveable(item.bannerUrl) { mutableStateOf(bannerCached) }
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(HotCardAspectRatio)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        // 艺术字可见高度跟卡片高度等比：手机约 44dp，平板单列自动放大
        val titleArtHeight = maxHeight * HotTitleArtHeightFraction
        // 封面层（底图）作为共享封面素材：热搜图是宽幅（17:6），
        // 进详情时只共享容器边界、两端内容裁切淡换，不硬缩进竖版封面。
        // 圆角裁切必须挂在共享节点本身上（sharedCoverElement 之后）：进共享元素转场后节点会被提到 overlay，
        // 外层 BoxWithConstraints 的 clip(shape) 不再跟着走，只挂外层就会在转场时长出直角。
        Box(
            modifier = Modifier
                .matchParentSize()
                .sharedCoverElement(
                    sharedElementKey = item.sharedElementKey,
                    coverShape = CoverShape.Wide,
                    shape = shape,
                )
                .clip(shape),
        ) {
            // 底层：清晰封面整张铺满（素材已是卡片宽高比）。
            // 静止时不裁切，取景中心无感；转场中节点被压窄成详情封面比例时，用与详情同一份取景中心，
            // 两端裁出同一块画面，交叉淡换才不会有画面左右错位
            Image(
                model = item.bannerUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = item.bannerCrop.toImageAlignment(),
                onLoadStateChange = { state ->
                    when (state) {
                        // 只有加载成功才允许撤骨架；加载中保持现状
                        ImageLoadState.Success -> bannerLoaded = true
                        // 命中缓存起帧后若实际加载失败，退回骨架占位
                        ImageLoadState.Error -> bannerLoaded = false
                        ImageLoadState.Loading -> Unit
                    }
                },
                modifier = Modifier.matchParentSize(),
            )
        }
        // 骨架的显隐完全由「封面是否真正就位」决定：进入立即占位（不播入场动画），
        // 封面到位才走 quickMs 淡出，并一直盖到淡完才卸下，不会先露底色框再等图
        AnimatedVisibility(
            visible = !bannerLoaded,
            modifier = Modifier.matchParentSize(),
            enter = EnterTransition.None,
            exit = fadeOut(tween(durationMillis = Theme.motion.quickMs)),
        ) {
            Skeleton(
                modifier = Modifier.fillMaxSize(),
                direction = SkeletonDirection.Horizontal,
                shape = shape,
            )
        }
        // 标题层：透明底标题艺术字（裁掉透明留白，可见内容左缘统一对齐到卡片内边距）；没有艺术字时用中文名大字兜底。
        // 与封面分开登记为共享标题：它共享自己的边界，不跟着整卡封面一起被裁切
        val titleArtUrl = item.titleArtUrl
        if (!titleArtUrl.isNullOrBlank()) {
            TrimmedImage(
                model = titleArtUrl,
                contentDescription = item.title,
                height = titleArtHeight,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = Theme.spacing.lg, end = Theme.spacing.sm)
                    .sharedWideTitleElement(sharedElementKey = item.sharedElementKey),
            )
        } else {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(horizontal = Theme.spacing.lg)
                    .fillMaxWidth(0.62f)
                    .sharedWideTitleElement(sharedElementKey = item.sharedElementKey),
            )
        }
    }
}

/** 加载中的骨架卡片：与真卡片同比例、同圆角 */
@Composable
private fun HotCardSkeleton(modifier: Modifier = Modifier) {
    Skeleton(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(HotCardAspectRatio),
        direction = SkeletonDirection.Horizontal,
        shape = MaterialTheme.shapes.medium,
    )
}

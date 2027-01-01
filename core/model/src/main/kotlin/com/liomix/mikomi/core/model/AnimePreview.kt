package com.liomix.mikomi.core.model

/**
 * 封面素材的形态：决定「封面 → 详情」的共享元素转场按哪种方式连续变形。
 *
 * - [Portrait]：竖版海报（2:3，首页 / 搜索结果 / 收藏区的海报卡）。与详情页左侧封面同构，整块共享元素随边界等比缩放；
 * - [Wide]：宽幅运营图（首页轮播 24:19、热搜卡片 17:6）。与详情页封面异构，只共享边界、两端内容各自裁切后淡换，
 *   不把宽图硬缩进竖版封面框里变形。
 */
/**
 * 路由（`DetailRoute`）的可序列化字段，release 混淆时必须保留类名（见 `app/proguard-rules.pro`）：
 * kotlinx.serialization 的默认 `serialName` 就是全限定名，R8 改名后反序列化会按旧名找不到枚举
 * （`Cannot find class with name "…CoverShape"`），冷启动即崩。
 */
enum class CoverShape {
    Portrait,
    Wide,
}

/**
 * 封面裁进详情头部时的取景中心：横向用 **0..1 比例** 表示（0 贴左、0.5 居中、1 贴右）。
 *
 * 不同来源的图尺寸不同，裁掉的比例完全不同：
 * - 轮播 24:19 裁进 2:3 封面槽后还能看到一半左右宽度；
 * - 热搜 17:6 裁进 2:3 封面槽后只剩约四分之一宽度。
 * 只用一个全局重心，必然顾此失彼，所以由各入口在自己的 `toPreview()` 里声明自己的裁切中心，
 * 详情页只按收到的这一份取景。换算成 Compose 的 `BiasAlignment(-1..1)` 在展示层统一做，
 * 业务侧不再直接写 -1..1，避免把 0.5 误当成“居中”。
 */
@JvmInline
value class CoverCrop(val horizontal: Float) {
    companion object {
        val Center = CoverCrop(0.5f)
    }
}

/**
 * 从任一封面入口进入详情时上交的入场素材：这张卡是谁、叫什么、封面长什么样、从哪个入口来的。
 *
 * 详情页在本地缓存 / 网络数据回来前先用它撑住首帧（标题、封面、头部背景），
 * 共享元素转场凭 [sharedElementKey] 配对、凭 [coverShape] 决定变形方式、凭 [coverCrop] 决定头部取景。
 *
 * @param sharedElementKey 共享元素转场的归属 key：**由入口给「具体那一个条目」发**，不是只认番剧 ——
 *   同一部番剧可能同时出现在轮播、海报网格、热搜里（轮播甚至可能换图再上线一张），
 *   只有归属唯一，各入口的封面才不会互相配对、互相拖进转场
 * @param coverCrop 这张封面在详情头部的横向取景中心（各入口按自己图片的构图声明）
 */
data class AnimePreview(
    val animeId: String,
    val sharedElementKey: String,
    val title: String,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val coverShape: CoverShape = CoverShape.Portrait,
    val coverCrop: CoverCrop = CoverCrop.Center,
) {
    /** 还原成详情页的入场预览番剧：只带标题与图片，其余字段等真实数据补齐 */
    fun toAnime(): Anime = Anime(
        id = animeId,
        title = title,
        coverUrl = coverUrl,
        bannerUrl = bannerUrl,
    )
}

/**
 * 竖版海报卡的共享元素 key：按所在列表的番剧 id（同屏网格按 id 去重）。
 * 首页动漫区、搜索结果、个人页收藏区 / 收藏完整页共用这把 Cover 族 key；
 * 哪些页面之间允许配对由 app 的 `PageTransitions` 按共享元素族声明，这里只负责条目身份。
 */
fun coverSharedElementKey(animeId: String) = "cover:$animeId"

/** 轮播条目的归属：按轮播运营条目自己的 id（同一番剧换图再上线是不同条目） */
fun carouselSharedElementKey(carouselId: String) = "carousel:$carouselId"

/** 热搜卡片的归属：按热搜运营条目自己的 id（同一番剧在不同运营位互不串台） */
fun searchHotSharedElementKey(hotId: String) = "search-hot:$hotId"

/** 番剧海报卡的转场归属（卡片封面与点击进详情共用同一份） */
val Anime.sharedElementKey: String
    get() = coverSharedElementKey(id)

/** 首页轮播条目的转场归属（轮播封面 / 标题 / 点击进详情共用同一份） */
val Carousel.sharedElementKey: String
    get() = carouselSharedElementKey(id)

/** 热搜卡片的转场归属（封面 / 标题 / 点击进详情共用同一份） */
val SearchHot.sharedElementKey: String
    get() = searchHotSharedElementKey(id)

/** 轮播封面在详情裁切时的取景中心（入口卡片转场缩窄时也用同一份，两端裁到同一块画面） */
val Carousel.bannerCrop: CoverCrop
    get() = CarouselBannerCrop

/** 热搜封面在详情裁切时的取景中心（入口卡片与详情端共用同一份） */
val SearchHot.bannerCrop: CoverCrop
    get() = SearchHotBannerCrop

/** 轮播图 24:19：裁进 2:3 后仍保留约一半宽度，取景接近居中 */
private val CarouselBannerCrop = CoverCrop(0.50f)

/** 热搜图 17:6：只剩约四分之一宽度可见，人物主体偏右，取景需要比轮播明显更靠右 */
private val SearchHotBannerCrop = CoverCrop(0.75f)

/** 竖版海报卡片（首页网格 / 搜索结果）的入场素材：卡片上那张竖版封面直接当封面图 */
fun Anime.toPreview(): AnimePreview = AnimePreview(
    animeId = id,
    sharedElementKey = sharedElementKey,
    title = title,
    coverUrl = coverUrl,
    bannerUrl = bannerUrl,
)

/** 首页轮播的入场素材：宽幅运营图（24:19）放进横幅位，共享元素转场走共享边界 */
fun Carousel.toPreview(): AnimePreview = AnimePreview(
    animeId = animeId,
    sharedElementKey = sharedElementKey,
    title = title,
    bannerUrl = bannerUrl,
    coverShape = CoverShape.Wide,
    coverCrop = bannerCrop,
)

/** 热搜卡片的入场素材：宽幅运营图（17:6）放进横幅位，共享元素转场走共享边界 */
fun SearchHot.toPreview(): AnimePreview = AnimePreview(
    animeId = animeId,
    sharedElementKey = sharedElementKey,
    title = title,
    bannerUrl = bannerUrl,
    coverShape = CoverShape.Wide,
    coverCrop = bannerCrop,
)

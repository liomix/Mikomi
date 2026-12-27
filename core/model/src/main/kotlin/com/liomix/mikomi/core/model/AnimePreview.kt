package com.liomix.mikomi.core.model

/**
 * 封面素材的形态：决定「封面 → 详情」共享转场怎么飞。
 *
 * - [Poster]：竖版海报（2:3，首页 / 搜索结果的海报卡）。与详情页左侧封面同构，整块内容跟着边界等比缩放；
 * - [Wide]：宽幅运营图（首页轮播 24:19、热搜卡片 17:6）。与详情页封面异构，只飞容器边界、两端内容各自裁切后淡换，
 *   不把宽图硬缩进竖版封面框里变形。
 */
enum class CoverShape {
    Poster,
    Wide,
}

/**
 * 从任一封面入口进入详情时上交的入场素材：这张卡是谁、叫什么、封面长什么样、从哪个入口来的。
 *
 * 详情页在本地缓存 / 网络数据回来前先用它撑住首帧（标题、封面、头部背景），
 * 共享转场凭 [flightKey] 配对、凭 [coverShape] 决定飞行方式。
 *
 * @param flightKey 共享转场的归属 key：**由入口给「具体那一个条目」发**，不是只认番剧 ——
 *   同一部番剧可能同时出现在轮播、海报网格、热搜里（轮播甚至可能换图再上线一张），
 *   只有归属唯一，各入口的封面才不会互相配对、互相拖进转场
 */
data class AnimePreview(
    val animeId: String,
    val flightKey: String,
    val title: String,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val coverShape: CoverShape = CoverShape.Poster,
) {
    /** 还原成详情页的入场预览番剧：只带标题与图片，其余字段等真实数据补齐 */
    fun toAnime(): Anime = Anime(
        id = animeId,
        title = title,
        coverUrl = coverUrl,
        bannerUrl = bannerUrl,
    )
}

/** 竖版海报卡的归属：按所在列表的番剧 id（同屏网格按 id 去重） */
fun posterFlightKey(animeId: String) = "poster:$animeId"

/** 轮播条目的归属：按轮播运营条目自己的 id（同一番剧换图再上线是不同条目） */
fun carouselFlightKey(carouselId: String) = "carousel:$carouselId"

/** 热搜卡片的归属：按热搜运营条目自己的 id（同一番剧在不同运营位互不串台） */
fun searchHotFlightKey(hotId: String) = "search-hot:$hotId"

/** 番剧海报卡的转场归属（卡片封面与点击进详情共用同一份） */
val Anime.flightKey: String
    get() = posterFlightKey(id)

/** 首页轮播条目的转场归属（轮播封面 / 标题 / 点击进详情共用同一份） */
val Carousel.flightKey: String
    get() = carouselFlightKey(id)

/** 热搜卡片的转场归属（封面 / 标题 / 点击进详情共用同一份） */
val SearchHot.flightKey: String
    get() = searchHotFlightKey(id)

/** 竖版海报卡片（首页网格 / 搜索结果）的入场素材：卡片上那张竖版封面直接当封面图 */
fun Anime.toPreview(): AnimePreview = AnimePreview(
    animeId = id,
    flightKey = flightKey,
    title = title,
    coverUrl = coverUrl,
    bannerUrl = bannerUrl,
)

/** 首页轮播的入场素材：宽幅运营图（24:19）放进横幅位，共享转场走边界飞行 */
fun Carousel.toPreview(): AnimePreview = AnimePreview(
    animeId = animeId,
    flightKey = flightKey,
    title = title,
    bannerUrl = imageUrl,
    coverShape = CoverShape.Wide,
)

/** 热搜卡片的入场素材：宽幅运营图（17:6）放进横幅位，共享转场走边界飞行 */
fun SearchHot.toPreview(): AnimePreview = AnimePreview(
    animeId = animeId,
    flightKey = flightKey,
    title = title,
    bannerUrl = coverUrl,
    coverShape = CoverShape.Wide,
)

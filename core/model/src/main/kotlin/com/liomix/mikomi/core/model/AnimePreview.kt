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
 * 从任一封面入口进入详情时上交的入场素材：这张卡是谁、叫什么、封面长什么样。
 *
 * 详情页在本地缓存 / 网络数据回来前先用它撑住首帧（标题、封面、头部背景），
 * 共享封面也凭 [animeId] 配对、凭 [coverShape] 决定飞行方式。
 */
data class AnimePreview(
    val animeId: String,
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

/** 竖版海报卡片（首页网格 / 搜索结果）的入场素材：卡片上那张竖版封面直接当封面图 */
fun Anime.toPreview(): AnimePreview = AnimePreview(
    animeId = id,
    title = title,
    coverUrl = coverUrl,
    bannerUrl = bannerUrl,
)

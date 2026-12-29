package com.liomix.mikomi.core.model

/**
 * 搜索页「Mikomi热搜」条目：运营维护的一张卡片（分类 + 跳转番剧 + 封面 + 标题艺术字）。
 *
 * 点击只进 [animeId] 对应的详情页；[id] 是条目自身 ID，用于列表 key 与去重；
 * [sort] 越小越靠前（同一分类内展示顺序）。
 */
data class SearchHot(
    val id: String,
    val category: SearchHotCategory,
    val animeId: String,
    val title: String,
    /** 宽幅运营图地址（Mikomi-Res 远程图，按卡片 17:6 比例出图，母图建议 2400×848 px） */
    val bannerUrl: String,
    /** 透明底标题艺术字 PNG 地址（Mikomi-Res 远程图，约 800×310 画布，透明留白由 UI 裁掉）；没有时用 [title] 文字兜底 */
    val titleArtUrl: String? = null,
    val sort: Int = 0,
)

/** 热搜分类；[key] 对应 `search_hot.json` 的 `category` 字段 */
enum class SearchHotCategory(val key: String) {
    Japanese("jp"),
    Chinese("cn"),
    ;

    companion object {
        fun fromKey(key: String): SearchHotCategory? =
            entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

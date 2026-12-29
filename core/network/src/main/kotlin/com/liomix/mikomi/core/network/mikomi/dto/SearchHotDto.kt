package com.liomix.mikomi.core.network.mikomi.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 搜索页热搜响应（`search-hot/search_hot.json`）。
 *
 * 根字段是资源名 `search-hot`（带连字符，靠 [SerialName] 对齐）；字段带默认值，
 * 静态 JSON 省略可选字段也不会解析失败。
 */
@Serializable
data class SearchHotListDto(
    @SerialName("search-hot")
    val items: List<SearchHotDto> = emptyList(),
)

/**
 * 单条热搜配置：分类 + 跳转番剧 + 标题 + 封面 + 透明底艺术字。
 *
 * [category] 取 `jp` / `cn`；[titleArtUrl] 可缺省（此时页面用 [title] 兜底）；[sort] 同分类内展示顺序。
 * 远程素材约定（Mikomi-Res 仓库 `search-hot/img-jp|img-cn/`）：
 * - [bannerUrl]：宽幅运营图（不透明 RGB），按卡片 17:6 比例出图，母图建议 2400×848 px；
 *   格式用有损 WebP（q90），插画类封面 PSNR 约 40 dB，体积约为无损 PNG 的 1/7～1/10；
 * - [titleArtUrl]：透明底标题艺术字 PNG，约 800×310 画布，透明留白由 App 裁掉后对齐；
 * 全设备共用同一张图，由 Coil 按视图尺寸降采样，不按设备分辨率维护多套。
 */
@Serializable
data class SearchHotDto(
    val id: String = "",
    val category: String = "",
    val animeId: String = "",
    val title: String = "",
    @SerialName("coverUrl")
    val bannerUrl: String = "",
    @SerialName("artUrl")
    val titleArtUrl: String? = null,
    val sort: Int = 0,
)

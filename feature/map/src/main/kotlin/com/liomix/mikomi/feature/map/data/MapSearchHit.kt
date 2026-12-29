package com.liomix.mikomi.feature.map.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * 一次搜索的完整回包。
 *
 * 数据不是走 HTTP 拿的，而是从地图页面自己的内存里读出来的：站点把整个应用对象挂在
 * `window.mapApp` 上，里面的 `bangumis` 就是当前地图掌握的全部作品（每部带取景点）。
 *
 * @param ready 页面是否已经就绪。地图数据没到位时不是「没搜到」，而是「还不能搜」——
 *   这两件事在界面上必须是两句话，否则用户会以为站里没有这部片
 * @param total 命中总数；界面只展示前若干条，这个数字用来说明「还有更多」
 * @param hits 前若干条命中
 */
@Serializable
data class MapSearchPayload(
    val ready: Boolean = false,
    val total: Int = 0,
    val hits: List<MapSearchHit> = emptyList(),
)

/**
 * 一条搜索命中，三选一。分三种是因为「点击之后地图该去哪」不一样：
 *
 * - `city`：城市。站点只把城市名当关键词筛作品，这里补这一类，是因为「搜城市」最自然的
 *   期望是地图移过去，而不是列一屏作品；
 * - `point`：具体取景地标，点击落到这个点的坐标；
 * - `bangumi`：整部作品，点击缩放到它所有取景地的范围。
 *
 * [id] 用来在页面里现取对象（作品 id / 地标 id），[index] 只作列表 key。
 * **不要用下标取对象**：页面回传的是搜索那一刻的快照，SPA 一旦换路由或重新灌数据，
 * 下标就和界面上的列表对不上了。
 */
@Serializable
data class MapSearchHit(
    val kind: String = KIND_BANGUMI,
    /** 作品 id 或地标 id；城市条目为空串 */
    val id: String = "",
    /** 在命中列表里的位置，仅用于列表 key */
    val index: Int = -1,
    /** 主标题：作品名 / 地标名 / 城市名 */
    val title: String = "",
    /** 副标题：原名，或地标所属的作品名 */
    val subtitle: String = "",
    /** 所属城市 */
    val city: String = "",
    /** 封面绝对地址（地标用实拍图），可能为空 */
    @SerialName("cover")
    val coverUrl: String = "",
    /** 作品收录的取景地数量（城市 / 地标恒为 0） */
    val points: Int = 0,
) {
    val isSpot: Boolean get() = kind == KIND_POINT

    val isCity: Boolean get() = kind == KIND_CITY

    companion object {
        const val KIND_CITY = "city"
        const val KIND_POINT = "point"
        const val KIND_BANGUMI = "bangumi"
    }
}

package com.liomix.mikomi.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 首页动漫区的分页游标：整张表只有一行（[SINGLETON_ID]）。
 *
 * 和条目表分开存，是因为它描述的是「这批列表取到哪了」，不是某一条番剧的属性：
 * - [nextOffset] 下次向数据源请求的偏移量（按原始返回条数推进，重复项不影响游标）；
 * - [endReached] 数据源已经到末页，界面据此停止触底加载更多。
 */
@Entity(tableName = "home_anime_section_meta")
data class HomeAnimeSectionMetaEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val nextOffset: Int = 0,
    val endReached: Boolean = false,
) {
    companion object {
        const val SINGLETON_ID = 0
    }
}

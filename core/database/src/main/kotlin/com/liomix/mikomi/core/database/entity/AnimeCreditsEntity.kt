package com.liomix.mikomi.core.database.entity

import androidx.room.Entity

/**
 * 条目主创缓存行：角色（`kind = Character`）与制作人员（`kind = Staff`）共用一张表。
 *
 * 类别与位置都显式落库：展示顺序沿用服务端给的顺序（角色按主次、职员按职位重要度），
 * 不在读取时重排。主键按 `animeId` 打头，订阅某部番剧时走同一条前缀索引。
 *
 * @param position 同一类别内的展示顺序（从 0 开始）
 */
@Entity(
    tableName = "anime_credit",
    primaryKeys = ["animeId", "kind", "id"],
)
data class AnimeCreditsEntity(
    val animeId: String,
    val kind: String,
    val id: String,
    val name: String,
    val subtitle: String? = null,
    val role: String,
    val avatarUrl: String? = null,
    val position: Int,
)

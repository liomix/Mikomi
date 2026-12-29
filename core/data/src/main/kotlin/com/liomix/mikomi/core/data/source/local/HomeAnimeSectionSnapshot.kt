package com.liomix.mikomi.core.data.source.local

import com.liomix.mikomi.core.model.Anime

/**
 * 本地源读出的首页动漫区快照：已加载条目 + 是否到末页。
 *
 * 两者由同一条查询取得，交给仓库直接映射成对外的 [com.liomix.mikomi.core.data.repository.HomeAnimeFeed]。
 */
data class HomeAnimeSectionSnapshot(
    val items: List<Anime> = emptyList(),
    val endReached: Boolean = false,
)

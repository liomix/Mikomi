package com.liomix.mikomi.feature.profile

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.WatchHistory

/** 个人页状态：收藏列表与观看历史（最近优先，顺序均由仓库保证） */
data class ProfileUiState(
    val collections: List<Anime> = emptyList(),
    val history: List<WatchHistory> = emptyList(),
)

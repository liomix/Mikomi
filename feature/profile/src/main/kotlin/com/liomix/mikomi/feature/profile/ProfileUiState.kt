package com.liomix.mikomi.feature.profile

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.WatchHistory

/** 个人页状态：收藏列表（占位）与观看历史（最近观看在前） */
data class ProfileUiState(
    val favorites: List<Anime> = emptyList(),
    val history: List<WatchHistory> = emptyList(),
)

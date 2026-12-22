package com.liomix.mikomi.feature.detail

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Episode

data class DetailUiState(
    val anime: Anime? = null,
    val episodes: List<Episode> = emptyList(),
    val isLoading: Boolean = true,
    /** 首播 / 排名 / 评分还在等摘要数据；封面与标题已由入场信息或旧缓存撑住 */
    val isFactsLoading: Boolean = false,
    val errorMessage: String? = null,
)

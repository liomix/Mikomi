package com.liomix.mikomi.feature.detail

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.AnimeCredits
import com.liomix.mikomi.core.model.Episode

data class DetailUiState(
    val anime: Anime? = null,
    val episodes: List<Episode> = emptyList(),
    val isLoading: Boolean = true,
    /** 首播 / 排名 / 评分还在等摘要数据；封面与标题已由入场信息或旧缓存撑住 */
    val isFactsLoading: Boolean = false,
    /** 角色 & 主创；本地还没有缓存时两段都是空列表 */
    val credits: AnimeCredits = AnimeCredits(),
    /** 角色 & 主创还在等首批数据（有旧缓存时为 false，直接展示旧值） */
    val isCreditsLoading: Boolean = true,
    /** 角色 & 主创首次加载失败的原因；有旧缓存时为 null */
    val creditsError: String? = null,
    val errorMessage: String? = null,
)

package com.liomix.mikomi.feature.home

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.WatchProgress

data class HomeUiState(
    val trending: List<Anime> = emptyList(),
    val continueWatching: List<WatchProgress> = emptyList(),
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
) {
    val isEmpty: Boolean
        get() = trending.isEmpty() && continueWatching.isEmpty() && !isRefreshing
}

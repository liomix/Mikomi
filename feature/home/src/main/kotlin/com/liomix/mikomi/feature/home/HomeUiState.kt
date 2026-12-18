package com.liomix.mikomi.feature.home

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Carousel

data class HomeUiState(
    val carousel: List<Carousel> = emptyList(),
    val trending: List<Anime> = emptyList(),
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
)

package com.liomix.mikomi.feature.home

import com.liomix.mikomi.core.model.Anime

data class HomeUiState(
    val carousel: List<Anime> = emptyList(),
    val trending: List<Anime> = emptyList(),
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
)

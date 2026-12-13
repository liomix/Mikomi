package com.liomix.mikomi.feature.player

import com.liomix.mikomi.core.model.Anime
import com.liomix.mikomi.core.model.Episode

data class PlayerUiState(
    val anime: Anime? = null,
    val episode: Episode? = null,
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
)

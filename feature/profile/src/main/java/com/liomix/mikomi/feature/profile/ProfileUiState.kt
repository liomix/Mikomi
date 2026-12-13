package com.liomix.mikomi.feature.profile

import com.liomix.mikomi.core.model.Anime

data class ProfileUiState(
    val favorites: List<Anime> = emptyList(),
)

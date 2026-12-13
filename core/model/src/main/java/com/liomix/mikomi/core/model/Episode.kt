package com.liomix.mikomi.core.model

data class Episode(
    val id: String,
    val animeId: String,
    val number: Int,
    val title: String,
    val streamUrl: String,
    val thumbnailUrl: String? = null,
    val durationMs: Long = 0L,
)

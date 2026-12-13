package com.liomix.mikomi.core.network

import com.liomix.mikomi.core.network.model.AnimeDto
import com.liomix.mikomi.core.network.model.EpisodeDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface MikomiApi {

    @GET("v1/anime/trending")
    suspend fun trending(): List<AnimeDto>

    @GET("v1/anime/{id}")
    suspend fun anime(@Path("id") id: String): AnimeDto

    @GET("v1/anime/{id}/episodes")
    suspend fun episodes(@Path("id") id: String): List<EpisodeDto>

    @GET("v1/anime/search")
    suspend fun search(@Query("q") query: String): List<AnimeDto>
}

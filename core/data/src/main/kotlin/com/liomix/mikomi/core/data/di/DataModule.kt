package com.liomix.mikomi.core.data.di

import com.liomix.mikomi.core.data.repository.AnimeRepository
import com.liomix.mikomi.core.data.repository.DefaultPlaybackRepository
import com.liomix.mikomi.core.data.repository.OfflineFirstAnimeRepository
import com.liomix.mikomi.core.data.repository.PlaybackRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    @Singleton
    abstract fun bindsAnimeRepository(impl: OfflineFirstAnimeRepository): AnimeRepository

    @Binds
    @Singleton
    abstract fun bindsPlaybackRepository(impl: DefaultPlaybackRepository): PlaybackRepository
}

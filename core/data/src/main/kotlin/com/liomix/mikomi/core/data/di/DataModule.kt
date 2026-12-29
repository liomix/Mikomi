package com.liomix.mikomi.core.data.di

import com.liomix.mikomi.core.data.repository.AnimeCommentRepository
import com.liomix.mikomi.core.data.repository.CollectRepository
import com.liomix.mikomi.core.data.repository.DetailCreditsRepository
import com.liomix.mikomi.core.data.repository.DetailOverviewRepository
import com.liomix.mikomi.core.data.repository.HomeAnimeSectionRepository
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.data.repository.SearchHistoryRepository
import com.liomix.mikomi.core.data.repository.SearchHotRepository
import com.liomix.mikomi.core.data.repository.SearchRepository
import com.liomix.mikomi.core.data.repository.VideoSourceRepository
import com.liomix.mikomi.core.data.repository.WatchHistoryRepository
import com.liomix.mikomi.core.data.repository.VideoStreamRepository
import com.liomix.mikomi.core.data.repository.impl.AnimeCommentRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.CollectRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.DetailCreditsRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.DetailOverviewRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.HomeAnimeSectionRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.HomeCarouselRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.SearchHistoryRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.SearchHotRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.SearchRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.VideoSourceRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.VideoStreamRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.WatchHistoryRepositoryImpl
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
    abstract fun bindAnimeCommentRepository(
        impl: AnimeCommentRepositoryImpl,
    ): AnimeCommentRepository

    @Binds
    @Singleton
    abstract fun bindCollectRepository(
        impl: CollectRepositoryImpl,
    ): CollectRepository

    @Binds
    @Singleton
    abstract fun bindDetailOverviewRepository(
        impl: DetailOverviewRepositoryImpl,
    ): DetailOverviewRepository

    @Binds
    @Singleton
    abstract fun bindDetailCreditsRepository(
        impl: DetailCreditsRepositoryImpl,
    ): DetailCreditsRepository

    @Binds
    @Singleton
    abstract fun bindHomeAnimeSectionRepository(
        impl: HomeAnimeSectionRepositoryImpl,
    ): HomeAnimeSectionRepository

    @Binds
    @Singleton
    abstract fun bindHomeCarouselRepository(
        impl: HomeCarouselRepositoryImpl,
    ): HomeCarouselRepository

    @Binds
    @Singleton
    abstract fun bindSearchRepository(
        impl: SearchRepositoryImpl,
    ): SearchRepository

    @Binds
    @Singleton
    abstract fun bindSearchHistoryRepository(
        impl: SearchHistoryRepositoryImpl,
    ): SearchHistoryRepository

    @Binds
    @Singleton
    abstract fun bindSearchHotRepository(
        impl: SearchHotRepositoryImpl,
    ): SearchHotRepository

    @Binds
    @Singleton
    abstract fun bindVideoSourceRepository(
        impl: VideoSourceRepositoryImpl,
    ): VideoSourceRepository

    @Binds
    @Singleton
    abstract fun bindVideoStreamRepository(
        impl: VideoStreamRepositoryImpl,
    ): com.liomix.mikomi.core.data.repository.VideoStreamRepository

    @Binds
    @Singleton
    abstract fun bindWatchHistoryRepository(
        impl: WatchHistoryRepositoryImpl,
    ): WatchHistoryRepository
}

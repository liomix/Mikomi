package com.liomix.mikomi.core.data.di

import com.liomix.mikomi.core.data.repository.AnimeCommentRepository
import com.liomix.mikomi.core.data.repository.DanmakuRepository
import com.liomix.mikomi.core.data.repository.ProfileCollectRepository
import com.liomix.mikomi.core.data.repository.DetailCreditsRepository
import com.liomix.mikomi.core.data.repository.DetailOverviewRepository
import com.liomix.mikomi.core.data.repository.VideoEpisodeTitleRepository
import com.liomix.mikomi.core.data.repository.HomeAnimeSectionRepository
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.data.repository.SearchHistoryRepository
import com.liomix.mikomi.core.data.repository.SearchHotRepository
import com.liomix.mikomi.core.data.repository.SearchRepository
import com.liomix.mikomi.core.data.repository.VideoSourceRepository
import com.liomix.mikomi.core.data.repository.VideoStreamRepository
import com.liomix.mikomi.core.data.repository.ProfileWatchHistoryRepository
import com.liomix.mikomi.core.data.repository.impl.AnimeCommentRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.DanmakuRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.ProfileCollectRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.DetailCreditsRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.DetailOverviewRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.VideoEpisodeTitleRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.HomeAnimeSectionRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.HomeCarouselRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.SearchHistoryRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.SearchHotRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.SearchRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.VideoSourceRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.VideoStreamRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.ProfileWatchHistoryRepositoryImpl
import com.liomix.mikomi.core.data.source.danmaku.DanDanPlaySource
import com.liomix.mikomi.core.data.source.danmaku.DanmakuSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.multibindings.IntoSet
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** 仓库接口 → 实现的唯一绑定入口：全在 core:data 内，一处就能看全数据层对外能力 */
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
    abstract fun bindDanmakuRepository(
        impl: DanmakuRepositoryImpl,
    ): DanmakuRepository

    /** 弹幕源插件收集点：新增弹幕源在这里加一行 `@IntoSet` 绑定，注册表按优先级自动选用 */
    @Binds
    @IntoSet
    abstract fun bindDanDanPlaySource(impl: DanDanPlaySource): DanmakuSource

    @Binds
    @Singleton
    abstract fun bindProfileCollectRepository(
        impl: ProfileCollectRepositoryImpl,
    ): ProfileCollectRepository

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
    abstract fun bindVideoEpisodeTitleRepository(
        impl: VideoEpisodeTitleRepositoryImpl,
    ): VideoEpisodeTitleRepository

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
    ): VideoStreamRepository

    @Binds
    @Singleton
    abstract fun bindProfileWatchHistoryRepository(
        impl: ProfileWatchHistoryRepositoryImpl,
    ): ProfileWatchHistoryRepository
}

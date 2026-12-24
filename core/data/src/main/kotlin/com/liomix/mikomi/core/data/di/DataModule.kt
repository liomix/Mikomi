package com.liomix.mikomi.core.data.di

import com.liomix.mikomi.core.data.repository.DetailCommentRepository
import com.liomix.mikomi.core.data.repository.DetailCreditsRepository
import com.liomix.mikomi.core.data.repository.DetailOverviewRepository
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.data.repository.impl.DetailCommentRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.DetailCreditsRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.DetailOverviewRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.HomeAniSectionRepositoryImpl
import com.liomix.mikomi.core.data.repository.impl.HomeCarouselRepositoryImpl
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
    abstract fun bindDetailCommentRepository(
        impl: DetailCommentRepositoryImpl,
    ): DetailCommentRepository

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
    abstract fun bindHomeAniSectionRepository(
        impl: HomeAniSectionRepositoryImpl,
    ): HomeAniSectionRepository

    @Binds
    @Singleton
    abstract fun bindHomeCarouselRepository(
        impl: HomeCarouselRepositoryImpl,
    ): HomeCarouselRepository
}

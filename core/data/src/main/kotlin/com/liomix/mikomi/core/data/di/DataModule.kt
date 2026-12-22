package com.liomix.mikomi.core.data.di

import com.liomix.mikomi.core.data.repository.AniSummaryRepository
import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.repository.HomeCarouselRepository
import com.liomix.mikomi.core.data.repository.impl.AniSummaryRepositoryImpl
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
    abstract fun bindAniSummaryRepository(
        impl: AniSummaryRepositoryImpl,
    ): AniSummaryRepository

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

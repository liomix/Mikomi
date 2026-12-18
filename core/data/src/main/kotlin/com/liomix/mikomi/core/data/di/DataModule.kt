package com.liomix.mikomi.core.data.di

import com.liomix.mikomi.core.data.repository.HomeAniSectionRepository
import com.liomix.mikomi.core.data.repository.impl.HomeAniSectionRepositoryImpl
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
    abstract fun bindsHomeAniSectionRepository(
        impl: HomeAniSectionRepositoryImpl,
    ): HomeAniSectionRepository
}

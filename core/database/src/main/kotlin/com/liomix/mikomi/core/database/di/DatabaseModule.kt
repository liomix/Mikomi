package com.liomix.mikomi.core.database.di

import android.content.Context
import androidx.room.Room
import com.liomix.mikomi.core.database.MikomiDatabase
import com.liomix.mikomi.core.database.dao.AnimeCreditsDao
import com.liomix.mikomi.core.database.dao.AnimeDao
import com.liomix.mikomi.core.database.dao.AnimeEpisodeTitleDao
import com.liomix.mikomi.core.database.dao.CarouselDao
import com.liomix.mikomi.core.database.dao.DanmakuDao
import com.liomix.mikomi.core.database.dao.EpisodeDao
import com.liomix.mikomi.core.database.dao.HomeAnimeSectionDao
import com.liomix.mikomi.core.database.dao.SearchHotDao
import com.liomix.mikomi.core.database.dao.WatchHistoryDao
import com.liomix.mikomi.core.database.dao.VideoSourceDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MikomiDatabase =
        Room.databaseBuilder(context, MikomiDatabase::class.java, "mikomi.db")
            .addMigrations(
                MikomiDatabase.MIGRATION_1_2,
                MikomiDatabase.MIGRATION_2_3,
                MikomiDatabase.MIGRATION_3_4,
                MikomiDatabase.MIGRATION_4_5,
                MikomiDatabase.MIGRATION_5_6,
                MikomiDatabase.MIGRATION_6_7,
                MikomiDatabase.MIGRATION_7_8,
                MikomiDatabase.MIGRATION_8_9,
                MikomiDatabase.MIGRATION_9_10,
                MikomiDatabase.MIGRATION_10_11,
                MikomiDatabase.MIGRATION_11_12,
                MikomiDatabase.MIGRATION_12_13,
                MikomiDatabase.MIGRATION_13_14,
                MikomiDatabase.MIGRATION_14_15,
                MikomiDatabase.MIGRATION_15_16,
                MikomiDatabase.MIGRATION_16_17,
                MikomiDatabase.MIGRATION_17_18,
                MikomiDatabase.MIGRATION_18_19,
                MikomiDatabase.MIGRATION_19_20,
            )
            .build()

    @Provides
    fun provideAnimeDao(database: MikomiDatabase): AnimeDao = database.animeDao()

    @Provides
    fun provideAnimeCreditsDao(database: MikomiDatabase): AnimeCreditsDao = database.animeCreditsDao()

    @Provides
    fun provideAnimeEpisodeTitleDao(database: MikomiDatabase): AnimeEpisodeTitleDao =
        database.animeEpisodeTitleDao()

    @Provides
    fun provideEpisodeDao(database: MikomiDatabase): EpisodeDao = database.episodeDao()

    @Provides
    fun provideWatchHistoryDao(database: MikomiDatabase): WatchHistoryDao = database.watchHistoryDao()

    @Provides
    fun provideHomeAnimeSectionDao(database: MikomiDatabase): HomeAnimeSectionDao = database.homeAnimeSectionDao()

    @Provides
    fun provideCarouselDao(database: MikomiDatabase): CarouselDao = database.carouselDao()

    @Provides
    fun provideSearchHotDao(database: MikomiDatabase): SearchHotDao = database.searchHotDao()

    @Provides
    fun provideVideoSourceDao(database: MikomiDatabase): VideoSourceDao = database.videoSourceDao()

    @Provides
    fun provideDanmakuDao(database: MikomiDatabase): DanmakuDao = database.danmakuDao()
}

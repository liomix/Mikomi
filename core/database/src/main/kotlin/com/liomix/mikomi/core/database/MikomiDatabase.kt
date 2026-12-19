package com.liomix.mikomi.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.liomix.mikomi.core.database.dao.AnimeDao
import com.liomix.mikomi.core.database.dao.CarouselDao
import com.liomix.mikomi.core.database.dao.EpisodeDao
import com.liomix.mikomi.core.database.dao.HomeAniSectionDao
import com.liomix.mikomi.core.database.dao.WatchProgressDao
import com.liomix.mikomi.core.database.entity.AnimeEntity
import com.liomix.mikomi.core.database.entity.CarouselEntity
import com.liomix.mikomi.core.database.entity.EpisodeEntity
import com.liomix.mikomi.core.database.entity.HomeAniSectionEntity
import com.liomix.mikomi.core.database.entity.WatchProgressEntity

@Database(
    entities = [
        AnimeEntity::class,
        EpisodeEntity::class,
        WatchProgressEntity::class,
        HomeAniSectionEntity::class,
        CarouselEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MikomiDatabase : RoomDatabase() {
    abstract fun animeDao(): AnimeDao

    abstract fun episodeDao(): EpisodeDao

    abstract fun watchProgressDao(): WatchProgressDao

    abstract fun homeAniSectionDao(): HomeAniSectionDao

    abstract fun carouselDao(): CarouselDao

    companion object {
        /**
         * 1 → 2：新增首页动漫区与轮播的独立缓存表。
         * 只建新表，不动既有 anime / episode / watch_progress 数据。
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `home_ani_section` " +
                        "(`id` TEXT NOT NULL, `title` TEXT NOT NULL, `coverUrl` TEXT, " +
                        "`bannerUrl` TEXT, `position` INTEGER NOT NULL, " +
                        "`updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `carousel` " +
                        "(`id` TEXT NOT NULL, `animeId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`imageUrl` TEXT NOT NULL, `sort` INTEGER NOT NULL, " +
                        "`updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }
    }
}

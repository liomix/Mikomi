package com.liomix.mikomi.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
import com.liomix.mikomi.core.database.entity.AnimeCreditsEntity
import com.liomix.mikomi.core.database.entity.AnimeEntity
import com.liomix.mikomi.core.database.entity.AnimeEpisodeTitleEntity
import com.liomix.mikomi.core.database.entity.CarouselEntity
import com.liomix.mikomi.core.database.entity.DanmakuCacheEntity
import com.liomix.mikomi.core.database.entity.EpisodeEntity
import com.liomix.mikomi.core.database.entity.HomeAnimeSectionEntity
import com.liomix.mikomi.core.database.entity.HomeAnimeSectionMetaEntity
import com.liomix.mikomi.core.database.entity.SearchHotEntity
import com.liomix.mikomi.core.database.entity.WatchHistoryEntity
import com.liomix.mikomi.core.database.entity.VideoSourceEntity

@Database(
    entities = [
        AnimeEntity::class,
        AnimeCreditsEntity::class,
        AnimeEpisodeTitleEntity::class,
        EpisodeEntity::class,
        WatchHistoryEntity::class,
        HomeAnimeSectionEntity::class,
        HomeAnimeSectionMetaEntity::class,
        CarouselEntity::class,
        SearchHotEntity::class,
        VideoSourceEntity::class,
        DanmakuCacheEntity::class,
    ],
    version = 20,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MikomiDatabase : RoomDatabase() {
    abstract fun animeDao(): AnimeDao

    abstract fun animeCreditsDao(): AnimeCreditsDao

    abstract fun animeEpisodeTitleDao(): AnimeEpisodeTitleDao

    abstract fun episodeDao(): EpisodeDao

    abstract fun watchHistoryDao(): WatchHistoryDao

    abstract fun homeAnimeSectionDao(): HomeAnimeSectionDao

    abstract fun carouselDao(): CarouselDao

    abstract fun searchHotDao(): SearchHotDao

    abstract fun videoSourceDao(): VideoSourceDao

    abstract fun danmakuDao(): DanmakuDao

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

        /**
         * 2 → 3：首页动漫区改为增量分页 + 综合质量排序。
         * 条目表补评分/票数/排名三列，新增单行分页游标表；旧缓存是单页 24 条且没有质量字段，
         * 直接清空，升级后首屏按新的分页口径重新拉取（缓存可重建）。
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `home_ani_section` ADD COLUMN `ratingScore` REAL")
                db.execSQL("ALTER TABLE `home_ani_section` ADD COLUMN `ratingCount` INTEGER")
                db.execSQL("ALTER TABLE `home_ani_section` ADD COLUMN `rank` INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `home_ani_section_meta` " +
                        "(`id` INTEGER NOT NULL, `nextOffset` INTEGER NOT NULL, " +
                        "`endReached` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("DELETE FROM `home_ani_section`")
            }
        }

        /**
         * 3 → 4：首页动漫区改用 Next 趋势榜，顺序由服务端给定，去掉上版为本地综合质量排序
         * 加的评分/票数/排名三列。缓存可重建，直接按新结构重建空表并清掉分页游标，
         * 升级后首屏按趋势榜重新拉取第一页。
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `home_ani_section`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `home_ani_section` " +
                        "(`id` TEXT NOT NULL, `title` TEXT NOT NULL, `coverUrl` TEXT, " +
                        "`bannerUrl` TEXT, `position` INTEGER NOT NULL, " +
                        "`updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("DELETE FROM `home_ani_section_meta`")
            }
        }

        /**
         * 4 → 5：缓存刷新时间迁出条目行，统一交给 `core/data/cache` 的刷新时间存储（DataStore）。
         * 条目表/轮播表去掉 updatedAtEpochMs 列；缓存可重建，直接按新结构重建两张表并清空游标，
         * 新刷新时间存储为空，升级后首屏会重新刷新一次。
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `home_ani_section`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `home_ani_section` " +
                        "(`id` TEXT NOT NULL, `title` TEXT NOT NULL, `coverUrl` TEXT, " +
                        "`bannerUrl` TEXT, `position` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("DELETE FROM `home_ani_section_meta`")
                db.execSQL("DROP TABLE IF EXISTS `carousel`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `carousel` " +
                        "(`id` TEXT NOT NULL, `animeId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`imageUrl` TEXT NOT NULL, `sort` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        /**
         * 5 → 6：为详情头部补充首播日期与站内排名两列。
         * 只追加空列，不动已有 anime 行；详情首次打开时按 id 远程刷新回写。
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `anime` ADD COLUMN `airDate` TEXT")
                db.execSQL("ALTER TABLE `anime` ADD COLUMN `rank` INTEGER")
            }
        }

        /**
         * 6 → 7：新增番剧主创缓存表（角色 + 制作人员）。
         * 只建新表；主创在首次进入「角色&主创」标签时远程拉取并回写。
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `anime_credit` " +
                        "(`animeId` TEXT NOT NULL, `kind` TEXT NOT NULL, `id` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, `subtitle` TEXT, `role` TEXT NOT NULL, " +
                        "`imageUrl` TEXT, `position` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`animeId`, `kind`, `id`))",
                )
            }
        }

        /**
         * 7 → 8：anime 表追加评分人数列（详情头部「xxx 人评分」）。
         * 只加空列；下次打开详情刷新时按远程结果回写。
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `anime` ADD COLUMN `ratingCount` INTEGER")
            }
        }

        /**
         * 8 → 9：新增已安装视频源表。
         * 只建新表；首次启动由数据层从随包 assets 播种，旧数据不受影响。
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `video_source` " +
                        "(`id` TEXT NOT NULL, `kind` TEXT NOT NULL DEFAULT 'Plugin', " +
                        "`name` TEXT NOT NULL, `engineId` TEXT NOT NULL, " +
                        "`version` INTEGER NOT NULL, `baseUrl` TEXT NOT NULL, `json` TEXT NOT NULL, " +
                        "`enabled` INTEGER NOT NULL, `position` INTEGER NOT NULL, " +
                        "`builtIn` INTEGER NOT NULL, `edited` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        /**
         * 9 → 10：新增搜索页热搜缓存表（Mikomi-Res 的 search-hot/search_hot.json）。
         * 只建新表，不动既有的番剧 / 收藏 / 视频源数据；第一次进入搜索页按 TTL 拉取回写。
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `search_hot` " +
                        "(`id` TEXT NOT NULL, `category` TEXT NOT NULL, `animeId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `coverUrl` TEXT NOT NULL, `artUrl` TEXT, " +
                        "`sort` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
            }
        }

        /**
         * 10 → 11：观看进度占位表换成正式的观看历史表。
         * 旧表从未被写入，直接删除并按新结构重建；新增视频源名一列供历史卡片展示。
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `watch_progress`")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watch_history` " +
                        "(`animeId` TEXT NOT NULL, `episodeId` TEXT NOT NULL, `animeTitle` TEXT NOT NULL, " +
                        "`episodeNumber` INTEGER NOT NULL, `coverUrl` TEXT, `sourceName` TEXT NOT NULL, " +
                        "`positionMs` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, " +
                        "`updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`animeId`))",
                )
            }
        }

        /** 11 → 12：观看历史补线路名一列，历史卡片展示「视频源-线路」 */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `watch_history` ADD COLUMN `lineName` TEXT NOT NULL DEFAULT ''",
                )
            }
        }

        /** 12 → 13：观看历史补视频源 id 一列，点击历史可直接回到原源原线路续播 */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `watch_history` ADD COLUMN `sourceId` TEXT NOT NULL DEFAULT ''",
                )
            }
        }

        /**
         * 13 → 14：anime 表补收藏时间列，收藏列表按最近收藏在前排序。
         * 只加空列且默认 0，已有收藏保留标记（同一时间按标题排），下次收藏 / 取消时写入真实时间。
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `anime` ADD COLUMN `collectedAtEpochMs` INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        /** 14 → 15：观看历史补当前集小标题一列，历史行展示「第x集 + 小标题」 */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `watch_history` ADD COLUMN `episodeTitle` TEXT NOT NULL DEFAULT ''",
                )
            }
        }

        /**
         * 15 → 16：统一封面/宽幅图命名——
         * carousel.imageUrl → bannerUrl、search_hot.coverUrl → bannerUrl、search_hot.artUrl → titleArtUrl、
         * anime_credit.imageUrl → avatarUrl。
         * 为兼容低版本 SQLite（不支持 RENAME COLUMN），三张表均按新列名重建并保留原数据。
         */
        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `carousel_new` (" +
                        "`id` TEXT NOT NULL, `animeId` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`bannerUrl` TEXT NOT NULL, `sort` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "INSERT INTO `carousel_new` (`id`, `animeId`, `title`, `bannerUrl`, `sort`) " +
                        "SELECT `id`, `animeId`, `title`, `imageUrl`, `sort` FROM `carousel`",
                )
                db.execSQL("DROP TABLE `carousel`")
                db.execSQL("ALTER TABLE `carousel_new` RENAME TO `carousel`")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `search_hot_new` (" +
                        "`id` TEXT NOT NULL, `category` TEXT NOT NULL, `animeId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `bannerUrl` TEXT NOT NULL, `titleArtUrl` TEXT, " +
                        "`sort` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "INSERT INTO `search_hot_new` (`id`, `category`, `animeId`, `title`, `bannerUrl`, `titleArtUrl`, `sort`) " +
                        "SELECT `id`, `category`, `animeId`, `title`, `coverUrl`, `artUrl`, `sort` FROM `search_hot`",
                )
                db.execSQL("DROP TABLE `search_hot`")
                db.execSQL("ALTER TABLE `search_hot_new` RENAME TO `search_hot`")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `anime_credit_new` (" +
                        "`animeId` TEXT NOT NULL, `kind` TEXT NOT NULL, `id` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, `subtitle` TEXT, `role` TEXT NOT NULL, `avatarUrl` TEXT, " +
                        "`position` INTEGER NOT NULL, PRIMARY KEY(`animeId`, `kind`, `id`))",
                )
                db.execSQL(
                    "INSERT INTO `anime_credit_new` (`animeId`, `kind`, `id`, `name`, `subtitle`, `role`, `avatarUrl`, `position`) " +
                        "SELECT `animeId`, `kind`, `id`, `name`, `subtitle`, `role`, `imageUrl`, `position` FROM `anime_credit`",
                )
                db.execSQL("DROP TABLE `anime_credit`")
                db.execSQL("ALTER TABLE `anime_credit_new` RENAME TO `anime_credit`")
            }
        }

        /**
         * 16 → 17：收藏命名收口，`anime.isFavorite` → `isCollected`。
         * 为兼容低版本 SQLite（不支持 RENAME COLUMN），按新列名重建并保留原数据。
         */
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `anime_new` (" +
                        "`id` TEXT NOT NULL, `title` TEXT NOT NULL, `originalTitle` TEXT, " +
                        "`coverUrl` TEXT, `bannerUrl` TEXT, `synopsis` TEXT, `genres` TEXT NOT NULL, " +
                        "`status` TEXT NOT NULL, `rating` REAL, `ratingCount` INTEGER, " +
                        "`totalEpisodes` INTEGER, `releaseYear` INTEGER, `studio` TEXT, " +
                        "`isTrending` INTEGER NOT NULL, `isCollected` INTEGER NOT NULL, " +
                        "`collectedAtEpochMs` INTEGER NOT NULL DEFAULT 0, `airDate` TEXT, `rank` INTEGER, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "INSERT INTO `anime_new` (`id`, `title`, `originalTitle`, `coverUrl`, `bannerUrl`, `synopsis`, " +
                        "`genres`, `status`, `rating`, `ratingCount`, `totalEpisodes`, `releaseYear`, `studio`, " +
                        "`isTrending`, `isCollected`, `collectedAtEpochMs`, `airDate`, `rank`) " +
                        "SELECT `id`, `title`, `originalTitle`, `coverUrl`, `bannerUrl`, `synopsis`, " +
                        "`genres`, `status`, `rating`, `ratingCount`, `totalEpisodes`, `releaseYear`, `studio`, " +
                        "`isTrending`, `isFavorite`, `collectedAtEpochMs`, `airDate`, `rank` FROM `anime`",
                )
                db.execSQL("DROP TABLE `anime`")
                db.execSQL("ALTER TABLE `anime_new` RENAME TO `anime`")
            }
        }

        /**
         * 17 → 18：`Ani` 缩写统一为 `Anime`，首页动漫区两张表改名——
         * home_ani_section → home_anime_section、home_ani_section_meta → home_anime_section_meta。
         * 直接表改名保留已有缓存与分页游标。
         */
        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `home_ani_section` RENAME TO `home_anime_section`")
                db.execSQL("ALTER TABLE `home_ani_section_meta` RENAME TO `home_anime_section_meta`")
            }
        }

        /** 18 → 19：新增 Bangumi 剧集小标题缓存表（播放源集名常为纯数字，小标题由 Bangumi 按集号提供） */
        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `anime_episode_title` (" +
                        "`animeId` TEXT NOT NULL, `number` INTEGER NOT NULL, `title` TEXT NOT NULL, " +
                        "PRIMARY KEY(`animeId`, `number`))",
                )
            }
        }

        /**
         * 19 → 20：新增弹幕缓存表（按番剧 + 集缓存弹幕正文 + 源标识 + 拉取时刻）。
         * 只建新表，不动既有数据；首次播放某集时按需拉取回写。
         */
        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `danmaku_cache` (" +
                        "`animeId` TEXT NOT NULL, `episodeId` TEXT NOT NULL, `source` TEXT NOT NULL, " +
                        "`content` TEXT NOT NULL, `fetchedAtEpochMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`animeId`, `episodeId`))",
                )
            }
        }
    }
}

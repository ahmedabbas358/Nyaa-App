package com.aniflow.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.aniflow.core.database.converter.Converters
import com.aniflow.core.database.dao.AnimeDao
import com.aniflow.core.database.dao.AnimeExternalIdDao
import com.aniflow.core.database.dao.CollectionDao
import com.aniflow.core.database.dao.DownloadFileDao
import com.aniflow.core.database.dao.DownloadHistoryDao
import com.aniflow.core.database.dao.DownloadPlanDao
import com.aniflow.core.database.dao.DownloadPlanItemDao
import com.aniflow.core.database.dao.DownloadSegmentDao
import com.aniflow.core.database.dao.DownloadTaskDao
import com.aniflow.core.database.dao.EpisodeDao
import com.aniflow.core.database.dao.EpisodeMappingDao
import com.aniflow.core.database.dao.FavoriteDao
import com.aniflow.core.database.dao.LibraryDao
import com.aniflow.core.database.dao.MalSyncDao
import com.aniflow.core.database.dao.MediaTrackDao
import com.aniflow.core.database.dao.ParserMetadataDao
import com.aniflow.core.database.dao.PreferenceDao
import com.aniflow.core.database.dao.ProfileDao
import com.aniflow.core.database.dao.ProviderCacheDao
import com.aniflow.core.database.dao.ProviderDao
import com.aniflow.core.database.dao.ProviderRequestDao
import com.aniflow.core.database.dao.ReleaseDao
import com.aniflow.core.database.dao.ReleaseEpisodeDao
import com.aniflow.core.database.dao.ReleaseGroupDao
import com.aniflow.core.database.dao.ReleaseMatchDao
import com.aniflow.core.database.dao.RuleDao
import com.aniflow.core.database.dao.SavedSearchDao
import com.aniflow.core.database.dao.SeasonDao
import com.aniflow.core.database.dao.SyncEventDao
import com.aniflow.core.database.dao.UploaderDao
import com.aniflow.core.database.entity.AnimeEntity
import com.aniflow.core.database.entity.AnimeExternalIdEntity
import com.aniflow.core.database.entity.AnimeTitleEntity
import com.aniflow.core.database.entity.AnimeTitleFtsEntity
import com.aniflow.core.database.entity.CollectionEntity
import com.aniflow.core.database.entity.CollectionItemEntity
import com.aniflow.core.database.entity.DownloadFileEntity
import com.aniflow.core.database.entity.DownloadHistoryEntity
import com.aniflow.core.database.entity.DownloadPlanEntity
import com.aniflow.core.database.entity.DownloadPlanItemEntity
import com.aniflow.core.database.entity.DownloadSegmentEntity
import com.aniflow.core.database.entity.DownloadTaskEntity
import com.aniflow.core.database.entity.EpisodeEntity
import com.aniflow.core.database.entity.EpisodeMappingEntity
import com.aniflow.core.database.entity.FavoriteEntity
import com.aniflow.core.database.entity.LibraryFileEntity
import com.aniflow.core.database.entity.LibraryItemEntity
import com.aniflow.core.database.entity.MalSyncJobEntity
import com.aniflow.core.database.entity.MalSyncLogEntity
import com.aniflow.core.database.entity.MediaAudioTrackEntity
import com.aniflow.core.database.entity.MediaSubtitleEntity
import com.aniflow.core.database.entity.ParserMetadataEntity
import com.aniflow.core.database.entity.PreferenceEntity
import com.aniflow.core.database.entity.DownloadProfileEntity
import com.aniflow.core.database.entity.ProviderCacheEntity
import com.aniflow.core.database.entity.ProviderEntity
import com.aniflow.core.database.entity.ProviderRequestEntity
import com.aniflow.core.database.entity.ReleaseEntity
import com.aniflow.core.database.entity.ReleaseEpisodeEntity
import com.aniflow.core.database.entity.ReleaseGroupEntity
import com.aniflow.core.database.entity.ReleaseMatchEntity
import com.aniflow.core.database.entity.ReleaseSearchFtsEntity
import com.aniflow.core.database.entity.RuleEntity
import com.aniflow.core.database.entity.SavedSearchEntity
import com.aniflow.core.database.entity.SeasonEntity
import com.aniflow.core.database.entity.SyncEventEntity
import com.aniflow.core.database.entity.UploaderEntity
import com.aniflow.core.database.entity.WatchSessionEntity

/**
 * Room Database for AniFlow Android (Section 10, 11, 134, 135 + Platform v2 Integration).
 * Database Name: aniflow.db
 * Version: 2
 * Schema Export: Enabled (stored in schemas/)
 * Zero destructive fallback migrations in production.
 */
@Database(
    entities = [
        ProviderEntity::class,
        AnimeEntity::class,
        AnimeTitleEntity::class,
        AnimeTitleFtsEntity::class,
        SeasonEntity::class,
        EpisodeEntity::class,
        UploaderEntity::class,
        ReleaseGroupEntity::class,
        ReleaseEntity::class,
        ReleaseSearchFtsEntity::class,
        ReleaseEpisodeEntity::class,
        CollectionEntity::class,
        CollectionItemEntity::class,
        SavedSearchEntity::class,
        DownloadProfileEntity::class,
        RuleEntity::class,
        FavoriteEntity::class,
        PreferenceEntity::class,
        DownloadPlanEntity::class,
        DownloadPlanItemEntity::class,
        DownloadTaskEntity::class,
        DownloadFileEntity::class,
        DownloadSegmentEntity::class,
        DownloadHistoryEntity::class,
        LibraryItemEntity::class,
        LibraryFileEntity::class,
        ProviderCacheEntity::class,
        ProviderRequestEntity::class,
        ParserMetadataEntity::class,
        // v2 Platform Integration Entities
        AnimeExternalIdEntity::class,
        EpisodeMappingEntity::class,
        MalSyncJobEntity::class,
        MalSyncLogEntity::class,
        ReleaseMatchEntity::class,
        MediaSubtitleEntity::class,
        MediaAudioTrackEntity::class,
        WatchSessionEntity::class,
        SyncEventEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AniFlowDatabase : RoomDatabase() {

    abstract fun providerDao(): ProviderDao
    abstract fun animeDao(): AnimeDao
    abstract fun seasonDao(): SeasonDao
    abstract fun episodeDao(): EpisodeDao
    abstract fun uploaderDao(): UploaderDao
    abstract fun releaseGroupDao(): ReleaseGroupDao
    abstract fun releaseDao(): ReleaseDao
    abstract fun releaseEpisodeDao(): ReleaseEpisodeDao
    abstract fun parserMetadataDao(): ParserMetadataDao

    abstract fun collectionDao(): CollectionDao
    abstract fun savedSearchDao(): SavedSearchDao
    abstract fun profileDao(): ProfileDao
    abstract fun ruleDao(): RuleDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun preferenceDao(): PreferenceDao

    abstract fun downloadPlanDao(): DownloadPlanDao
    abstract fun downloadPlanItemDao(): DownloadPlanItemDao
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun downloadFileDao(): DownloadFileDao
    abstract fun downloadSegmentDao(): DownloadSegmentDao
    abstract fun downloadHistoryDao(): DownloadHistoryDao

    abstract fun libraryDao(): LibraryDao
    abstract fun providerCacheDao(): ProviderCacheDao
    abstract fun providerRequestDao(): ProviderRequestDao

    // v2 Platform Integration DAOs
    abstract fun animeExternalIdDao(): AnimeExternalIdDao
    abstract fun episodeMappingDao(): EpisodeMappingDao
    abstract fun malSyncDao(): MalSyncDao
    abstract fun releaseMatchDao(): ReleaseMatchDao
    abstract fun mediaTrackDao(): MediaTrackDao
    abstract fun syncEventDao(): SyncEventDao

    companion object {
        const val DATABASE_NAME = "aniflow.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `anime_external_ids` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `anime_id` TEXT NOT NULL,
                        `source` TEXT NOT NULL,
                        `external_id` TEXT NOT NULL,
                        `verified_at` INTEGER NOT NULL,
                        FOREIGN KEY(`anime_id`) REFERENCES `anime`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_anime_external_ids_source_external_id` ON `anime_external_ids` (`source`, `external_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_anime_external_ids_anime_id` ON `anime_external_ids` (`anime_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `episode_mappings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `anime_id` TEXT NOT NULL,
                        `season_number` INTEGER NOT NULL,
                        `cour_number` INTEGER,
                        `external_episode_start` INTEGER NOT NULL,
                        `mal_episode_offset` INTEGER NOT NULL,
                        `media_kind` TEXT NOT NULL,
                        `is_manual_override` INTEGER NOT NULL,
                        FOREIGN KEY(`anime_id`) REFERENCES `anime`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_episode_mappings_anime_id_season_number_external_episode_start` ON `episode_mappings` (`anime_id`, `season_number`, `external_episode_start`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_episode_mappings_anime_id` ON `episode_mappings` (`anime_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mal_sync_jobs` (
                        `job_id` TEXT NOT NULL,
                        `idempotency_key` TEXT NOT NULL,
                        `direction` TEXT NOT NULL,
                        `conflict_policy` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `attempts` INTEGER NOT NULL,
                        `last_error` TEXT,
                        `next_retry_at` INTEGER,
                        `created_at` INTEGER NOT NULL,
                        `updated_at` INTEGER NOT NULL,
                        PRIMARY KEY(`job_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_mal_sync_jobs_idempotency_key` ON `mal_sync_jobs` (`idempotency_key`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mal_sync_jobs_status` ON `mal_sync_jobs` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mal_sync_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `timestamp_ms` INTEGER NOT NULL,
                        `direction` TEXT NOT NULL,
                        `mal_id` INTEGER,
                        `action` TEXT NOT NULL,
                        `success` INTEGER NOT NULL,
                        `detail` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mal_sync_logs_timestamp_ms` ON `mal_sync_logs` (`timestamp_ms`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_mal_sync_logs_mal_id` ON `mal_sync_logs` (`mal_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `release_matches` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `release_id` TEXT NOT NULL,
                        `anime_id` TEXT NOT NULL,
                        `info_hash` TEXT,
                        `confidence_tier` TEXT NOT NULL,
                        `quality_score` INTEGER NOT NULL,
                        `matched_season` INTEGER,
                        `matched_episode` INTEGER,
                        `is_manual_verified` INTEGER NOT NULL,
                        `matched_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_release_matches_release_id_anime_id` ON `release_matches` (`release_id`, `anime_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_release_matches_info_hash` ON `release_matches` (`info_hash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_release_matches_anime_id` ON `release_matches` (`anime_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_subtitles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `library_file_id` TEXT NOT NULL,
                        `language` TEXT,
                        `format` TEXT NOT NULL,
                        `is_external` INTEGER NOT NULL,
                        `uri_or_track_id` TEXT NOT NULL,
                        FOREIGN KEY(`library_file_id`) REFERENCES `library_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_subtitles_library_file_id` ON `media_subtitles` (`library_file_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `media_audio_tracks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `library_file_id` TEXT NOT NULL,
                        `language` TEXT,
                        `codec` TEXT,
                        `channels` INTEGER,
                        `is_external` INTEGER NOT NULL,
                        `uri_or_track_id` TEXT NOT NULL,
                        FOREIGN KEY(`library_file_id`) REFERENCES `library_files`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_audio_tracks_library_file_id` ON `media_audio_tracks` (`library_file_id`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_sessions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `media_key` TEXT NOT NULL,
                        `anilist_id` INTEGER,
                        `mal_id` INTEGER,
                        `episode_number` INTEGER NOT NULL,
                        `position_ms` INTEGER NOT NULL,
                        `duration_ms` INTEGER NOT NULL,
                        `completed_percent` REAL NOT NULL,
                        `device_label` TEXT NOT NULL,
                        `started_at` INTEGER NOT NULL,
                        `ended_at` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_sessions_media_key` ON `watch_sessions` (`media_key`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_sessions_mal_id` ON `watch_sessions` (`mal_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_watch_sessions_started_at` ON `watch_sessions` (`started_at`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_events` (
                        `event_id` TEXT NOT NULL,
                        `event_type` TEXT NOT NULL,
                        `aggregate_id` TEXT NOT NULL,
                        `payload_json` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `attempts` INTEGER NOT NULL,
                        `created_at` INTEGER NOT NULL,
                        PRIMARY KEY(`event_id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_events_status` ON `sync_events` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_events_created_at` ON `sync_events` (`created_at`)")
            }
        }

        @Volatile
        private var instance: AniFlowDatabase? = null

        fun getInstance(context: Context): AniFlowDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AniFlowDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }

        fun createInMemory(context: Context): AniFlowDatabase {
            return Room.inMemoryDatabaseBuilder(
                context.applicationContext,
                AniFlowDatabase::class.java
            )
                .allowMainThreadQueries()
                .build()
        }
    }
}

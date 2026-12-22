package com.aniflow.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.aniflow.core.database.entity.AnimeExternalIdEntity
import com.aniflow.core.database.entity.EpisodeMappingEntity
import com.aniflow.core.database.entity.MalSyncJobEntity
import com.aniflow.core.database.entity.MalSyncLogEntity
import com.aniflow.core.database.entity.MediaAudioTrackEntity
import com.aniflow.core.database.entity.MediaSubtitleEntity
import com.aniflow.core.database.entity.ReleaseMatchEntity
import com.aniflow.core.database.entity.SyncEventEntity
import com.aniflow.core.database.entity.WatchSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AnimeExternalIdDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(mapping: AnimeExternalIdEntity)

    @Query("SELECT * FROM anime_external_ids WHERE source = :source AND external_id = :externalId LIMIT 1")
    suspend fun findByExternal(source: String, externalId: String): AnimeExternalIdEntity?

    @Query("SELECT * FROM anime_external_ids WHERE anime_id = :animeId")
    suspend fun findForAnime(animeId: String): List<AnimeExternalIdEntity>
}

@Dao
interface EpisodeMappingDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(mapping: EpisodeMappingEntity)

    @Query("SELECT * FROM episode_mappings WHERE anime_id = :animeId ORDER BY season_number ASC, external_episode_start ASC")
    suspend fun listForAnime(animeId: String): List<EpisodeMappingEntity>

    @Query("DELETE FROM episode_mappings WHERE anime_id = :animeId AND is_manual_override = 0")
    suspend fun clearAutoMappings(animeId: String)
}

@Dao
interface MalSyncDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: MalSyncJobEntity)

    @Query("SELECT * FROM mal_sync_jobs WHERE status IN ('QUEUED','RETRYING','FAILED') ORDER BY updated_at ASC")
    suspend fun pendingJobs(): List<MalSyncJobEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertLog(log: MalSyncLogEntity)

    @Query("SELECT * FROM mal_sync_logs ORDER BY timestamp_ms DESC LIMIT :limit")
    fun observeRecentLogs(limit: Int = 100): Flow<List<MalSyncLogEntity>>
}

@Dao
interface ReleaseMatchDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(match: ReleaseMatchEntity)

    @Query("SELECT * FROM release_matches WHERE anime_id = :animeId ORDER BY quality_score DESC")
    fun observeMatchesForAnime(animeId: String): Flow<List<ReleaseMatchEntity>>

    @Query("SELECT * FROM release_matches WHERE info_hash = :infoHash LIMIT 1")
    suspend fun findByInfoHash(infoHash: String): ReleaseMatchEntity?
}

@Dao
interface MediaTrackDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubtitles(items: List<MediaSubtitleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAudioTracks(items: List<MediaAudioTrackEntity>)

    @Query("SELECT * FROM media_subtitles WHERE library_file_id = :fileId")
    suspend fun getSubtitles(fileId: String): List<MediaSubtitleEntity>

    @Query("SELECT * FROM media_audio_tracks WHERE library_file_id = :fileId")
    suspend fun getAudioTracks(fileId: String): List<MediaAudioTrackEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertWatchSession(session: WatchSessionEntity)

    @Query("SELECT * FROM watch_sessions WHERE media_key = :mediaKey ORDER BY ended_at DESC LIMIT 1")
    suspend fun latestSession(mediaKey: String): WatchSessionEntity?
}

@Dao
interface SyncEventDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(event: SyncEventEntity)

    @Query("SELECT * FROM sync_events WHERE status = 'PENDING' ORDER BY created_at ASC LIMIT :limit")
    suspend fun pendingEvents(limit: Int = 50): List<SyncEventEntity>

    @Query("UPDATE sync_events SET status = :status, attempts = :attempts WHERE event_id = :eventId")
    suspend fun updateStatus(eventId: String, status: String, attempts: Int)
}

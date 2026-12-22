package com.aniflow.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Table: anime_external_ids
 * Maps unified internal anime IDs to external catalogs (MAL, AniList, Kitsu, etc.).
 */
@Entity(
    tableName = "anime_external_ids",
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["anime_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["source", "external_id"], unique = true),
        Index(value = ["anime_id"])
    ]
)
data class AnimeExternalIdEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "anime_id")
    val animeId: String,
    val source: String, // "mal", "anilist"
    @ColumnInfo(name = "external_id")
    val externalId: String,
    @ColumnInfo(name = "verified_at")
    val verifiedAt: Long = System.currentTimeMillis()
)

/**
 * Table: episode_mappings
 * Explicit season/cour/episode offset table supporting split cours, OVAs, ONAs, specials, and manual overrides.
 */
@Entity(
    tableName = "episode_mappings",
    foreignKeys = [
        ForeignKey(
            entity = AnimeEntity::class,
            parentColumns = ["id"],
            childColumns = ["anime_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["anime_id", "season_number", "external_episode_start"], unique = true),
        Index(value = ["anime_id"])
    ]
)
data class EpisodeMappingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "anime_id")
    val animeId: String,
    @ColumnInfo(name = "season_number")
    val seasonNumber: Int,
    @ColumnInfo(name = "cour_number")
    val courNumber: Int? = null,
    @ColumnInfo(name = "external_episode_start")
    val externalEpisodeStart: Int,
    @ColumnInfo(name = "mal_episode_offset")
    val malEpisodeOffset: Int,
    @ColumnInfo(name = "media_kind")
    val mediaKind: String,
    @ColumnInfo(name = "is_manual_override")
    val isManualOverride: Boolean
)

/**
 * Table: mal_sync_jobs
 * Persistent idempotent queue of MAL synchronization jobs with retry/backoff status.
 */
@Entity(
    tableName = "mal_sync_jobs",
    indices = [
        Index(value = ["idempotency_key"], unique = true),
        Index(value = ["status"])
    ]
)
data class MalSyncJobEntity(
    @PrimaryKey
    @ColumnInfo(name = "job_id")
    val jobId: String,
    @ColumnInfo(name = "idempotency_key")
    val idempotencyKey: String,
    val direction: String,
    @ColumnInfo(name = "conflict_policy")
    val conflictPolicy: String,
    val status: String,
    val attempts: Int,
    @ColumnInfo(name = "last_error")
    val lastError: String?,
    @ColumnInfo(name = "next_retry_at")
    val nextRetryAt: Long?,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long
)

/**
 * Table: mal_sync_logs
 * Immutable audit log of MAL sync operations (never stores tokens or passwords).
 */
@Entity(
    tableName = "mal_sync_logs",
    indices = [
        Index(value = ["timestamp_ms"]),
        Index(value = ["mal_id"])
    ]
)
data class MalSyncLogEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "timestamp_ms")
    val timestampMs: Long,
    val direction: String,
    @ColumnInfo(name = "mal_id")
    val malId: Int?,
    val action: String,
    val success: Boolean,
    val detail: String
)

/**
 * Table: release_matches
 * Stores verified/candidate links between indexed torrent releases and canonical anime identities.
 */
@Entity(
    tableName = "release_matches",
    indices = [
        Index(value = ["release_id", "anime_id"], unique = true),
        Index(value = ["info_hash"]),
        Index(value = ["anime_id"])
    ]
)
data class ReleaseMatchEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "release_id")
    val releaseId: String,
    @ColumnInfo(name = "anime_id")
    val animeId: String,
    @ColumnInfo(name = "info_hash")
    val infoHash: String?,
    @ColumnInfo(name = "confidence_tier")
    val confidenceTier: String,
    @ColumnInfo(name = "quality_score")
    val qualityScore: Int,
    @ColumnInfo(name = "matched_season")
    val matchedSeason: Int?,
    @ColumnInfo(name = "matched_episode")
    val matchedEpisode: Int?,
    @ColumnInfo(name = "is_manual_verified")
    val isManualVerified: Boolean,
    @ColumnInfo(name = "matched_at")
    val matchedAt: Long
)

/**
 * Table: media_subtitles
 * Subtitle tracks (embedded or sidecar SRT/ASS/SSA/VTT) linked to local library files.
 */
@Entity(
    tableName = "media_subtitles",
    foreignKeys = [
        ForeignKey(
            entity = LibraryFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["library_file_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["library_file_id"])
    ]
)
data class MediaSubtitleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "library_file_id")
    val libraryFileId: String,
    val language: String?,
    val format: String,
    @ColumnInfo(name = "is_external")
    val isExternal: Boolean,
    @ColumnInfo(name = "uri_or_track_id")
    val uriOrTrackId: String
)

/**
 * Table: media_audio_tracks
 * Audio tracks discovered inside or alongside local library video files.
 */
@Entity(
    tableName = "media_audio_tracks",
    foreignKeys = [
        ForeignKey(
            entity = LibraryFileEntity::class,
            parentColumns = ["id"],
            childColumns = ["library_file_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["library_file_id"])
    ]
)
data class MediaAudioTrackEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "library_file_id")
    val libraryFileId: String,
    val language: String?,
    val codec: String?,
    val channels: Int?,
    @ColumnInfo(name = "is_external")
    val isExternal: Boolean,
    @ColumnInfo(name = "uri_or_track_id")
    val uriOrTrackId: String
)

/**
 * Table: watch_sessions
 * Detailed playback intelligence log (timestamp, duration, completion %, device).
 */
@Entity(
    tableName = "watch_sessions",
    indices = [
        Index(value = ["media_key"]),
        Index(value = ["mal_id"]),
        Index(value = ["started_at"])
    ]
)
data class WatchSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "media_key")
    val mediaKey: String,
    @ColumnInfo(name = "anilist_id")
    val anilistId: Int?,
    @ColumnInfo(name = "mal_id")
    val malId: Int?,
    @ColumnInfo(name = "episode_number")
    val episodeNumber: Int,
    @ColumnInfo(name = "position_ms")
    val positionMs: Long,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "completed_percent")
    val completedPercent: Float,
    @ColumnInfo(name = "device_label")
    val deviceLabel: String,
    @ColumnInfo(name = "started_at")
    val startedAt: Long,
    @ColumnInfo(name = "ended_at")
    val endedAt: Long
)

/**
 * Table: sync_events
 * Outbox/event log for reliable background retries and dead-letter tracking.
 */
@Entity(
    tableName = "sync_events",
    indices = [
        Index(value = ["status"]),
        Index(value = ["created_at"])
    ]
)
data class SyncEventEntity(
    @PrimaryKey
    @ColumnInfo(name = "event_id")
    val eventId: String,
    @ColumnInfo(name = "event_type")
    val eventType: String,
    @ColumnInfo(name = "aggregate_id")
    val aggregateId: String,
    @ColumnInfo(name = "payload_json")
    val payloadJson: String,
    val status: String,
    val attempts: Int,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)

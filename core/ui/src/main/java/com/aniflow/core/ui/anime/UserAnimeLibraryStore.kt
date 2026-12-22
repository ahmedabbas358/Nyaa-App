package com.aniflow.core.ui.anime

import android.content.Context
import com.aniflow.core.common.anime.AnimeCatalogItem
import com.aniflow.core.common.anime.AnimeFormat
import com.aniflow.core.common.anime.AnimeListStatus
import com.aniflow.core.common.anime.AnimeStatsEngine
import com.aniflow.core.common.anime.AnimeUserStatsSummary
import com.aniflow.core.common.anime.StatsAnimeInput
import com.aniflow.core.common.anime.TrackedAnimeSignal
import com.aniflow.core.common.anime.WatchEventInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class TrackedAnimeEntry(
    val anilistId: Int,
    val malId: Int? = null,
    val title: String,
    val nativeTitle: String? = null,
    val coverUrl: String? = null,
    val bannerUrl: String? = null,
    val format: AnimeFormat = AnimeFormat.TV,
    val totalEpisodes: Int? = null,
    val episodeDurationMinutes: Int = 24,
    val averageScore: Int? = null,
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val status: AnimeListStatus = AnimeListStatus.PLAN_TO_WATCH,
    val watchedEpisodes: Int = 0,
    val watchedEpisodeNumbers: Set<Int> = emptySet(),
    val personalScore: Int? = null, // 1..10
    val isFavorite: Boolean = false,
    val notifyNewEpisodes: Boolean = false,
    val rewatchCount: Int = 0,
    val startedAtMs: Long? = null,
    val completedAtMs: Long? = null,
    val notes: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val malDirty: Boolean = false,
    val malLastSyncedAtMs: Long? = null
) {
    val remainingEpisodes: Int?
        get() = totalEpisodes?.let { (it - watchedEpisodes).coerceAtLeast(0) }

    val progressFraction: Float
        get() {
            val total = totalEpisodes ?: return if (status == AnimeListStatus.COMPLETED) 1f else 0f
            return (watchedEpisodes.toFloat() / total.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        }

    fun toSignal(): TrackedAnimeSignal = TrackedAnimeSignal(
        anilistId = anilistId,
        status = status,
        personalScore = personalScore,
        isFavorite = isFavorite,
        genres = genres,
        studios = studios,
        format = format
    )

    fun toStatsInput(): StatsAnimeInput = StatsAnimeInput(
        anilistId = anilistId,
        status = status,
        watchedEpisodes = watchedEpisodes,
        episodeDurationMinutes = episodeDurationMinutes,
        personalScore = personalScore,
        isFavorite = isFavorite,
        rewatchCount = rewatchCount,
        genres = genres
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("anilistId", anilistId)
        malId?.let { put("malId", it) }
        put("title", title)
        nativeTitle?.let { put("nativeTitle", it) }
        coverUrl?.let { put("coverUrl", it) }
        bannerUrl?.let { put("bannerUrl", it) }
        put("format", format.apiValue)
        totalEpisodes?.let { put("totalEpisodes", it) }
        put("episodeDurationMinutes", episodeDurationMinutes)
        averageScore?.let { put("averageScore", it) }
        put("genres", JSONArray(genres))
        put("studios", JSONArray(studios))
        put("status", status.storageKey)
        put("watchedEpisodes", watchedEpisodes)
        put("watchedEpisodeNumbers", JSONArray(watchedEpisodeNumbers.sorted()))
        personalScore?.let { put("personalScore", it) }
        put("isFavorite", isFavorite)
        put("notifyNewEpisodes", notifyNewEpisodes)
        put("rewatchCount", rewatchCount)
        startedAtMs?.let { put("startedAtMs", it) }
        completedAtMs?.let { put("completedAtMs", it) }
        put("notes", notes)
        put("updatedAtMs", updatedAtMs)
        put("malDirty", malDirty)
        malLastSyncedAtMs?.let { put("malLastSyncedAtMs", it) }
    }

    fun toMalSnapshot(): com.aniflow.core.common.anime.MalLocalEntrySnapshot =
        com.aniflow.core.common.anime.MalLocalEntrySnapshot(
            anilistId = anilistId,
            malId = malId,
            title = title,
            totalEpisodes = totalEpisodes,
            status = status,
            watchedEpisodes = watchedEpisodes,
            personalScore = personalScore,
            rewatchCount = rewatchCount,
            notes = notes,
            updatedAtMs = updatedAtMs,
            malDirty = malDirty
        )

    companion object {
        fun fromCatalog(item: AnimeCatalogItem, status: AnimeListStatus = AnimeListStatus.PLAN_TO_WATCH): TrackedAnimeEntry =
            TrackedAnimeEntry(
                anilistId = item.anilistId,
                malId = item.malId,
                title = item.displayTitle,
                nativeTitle = item.titleNative,
                coverUrl = item.coverUrl,
                bannerUrl = item.bannerUrl,
                format = item.format,
                totalEpisodes = item.episodes,
                episodeDurationMinutes = item.durationMinutes ?: 24,
                averageScore = item.averageScore,
                genres = item.genres,
                studios = item.studios,
                status = status,
                startedAtMs = if (status == AnimeListStatus.WATCHING) System.currentTimeMillis() else null
            )

        fun fromJson(obj: JSONObject): TrackedAnimeEntry? {
            val id = obj.optInt("anilistId", -1)
            if (id <= 0) return null
            val genres = readStringList(obj.optJSONArray("genres"))
            val studios = readStringList(obj.optJSONArray("studios"))
            val epNums = buildSet {
                val arr = obj.optJSONArray("watchedEpisodeNumbers")
                if (arr != null) {
                    for (i in 0 until arr.length()) add(arr.optInt(i))
                }
            }
            return TrackedAnimeEntry(
                anilistId = id,
                malId = obj.optInt("malId", -1).takeIf { it > 0 },
                title = obj.optString("title", "Anime #$id"),
                nativeTitle = obj.optString("nativeTitle").takeIf { it.isNotBlank() && it != "null" },
                coverUrl = obj.optString("coverUrl").takeIf { it.isNotBlank() && it != "null" },
                bannerUrl = obj.optString("bannerUrl").takeIf { it.isNotBlank() && it != "null" },
                format = AnimeFormat.fromApi(obj.optString("format")),
                totalEpisodes = obj.optInt("totalEpisodes", -1).takeIf { it > 0 },
                episodeDurationMinutes = obj.optInt("episodeDurationMinutes", 24).coerceIn(1, 240),
                averageScore = obj.optInt("averageScore", -1).takeIf { it > 0 },
                genres = genres,
                studios = studios,
                status = AnimeListStatus.fromKey(obj.optString("status")) ?: AnimeListStatus.PLAN_TO_WATCH,
                watchedEpisodes = obj.optInt("watchedEpisodes", 0).coerceAtLeast(0),
                watchedEpisodeNumbers = epNums,
                personalScore = obj.optInt("personalScore", -1).takeIf { it in 1..10 },
                isFavorite = obj.optBoolean("isFavorite", false),
                notifyNewEpisodes = obj.optBoolean("notifyNewEpisodes", false),
                rewatchCount = obj.optInt("rewatchCount", 0).coerceAtLeast(0),
                startedAtMs = obj.optLong("startedAtMs", 0L).takeIf { it > 0L },
                completedAtMs = obj.optLong("completedAtMs", 0L).takeIf { it > 0L },
                notes = obj.optString("notes", ""),
                updatedAtMs = obj.optLong("updatedAtMs", 0L),
                malDirty = obj.optBoolean("malDirty", false),
                malLastSyncedAtMs = obj.optLong("malLastSyncedAtMs", 0L).takeIf { it > 0L }
            )
        }
    }
}

data class CustomAnimeList(
    val id: String,
    val name: String,
    val description: String = "",
    val animeIds: List<Int> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("description", description)
        put("animeIds", JSONArray(animeIds))
        put("createdAtMs", createdAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): CustomAnimeList? {
            val id = obj.optString("id").takeIf { it.isNotBlank() } ?: return null
            val name = obj.optString("name").takeIf { it.isNotBlank() } ?: return null
            val ids = buildList {
                val arr = obj.optJSONArray("animeIds")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val v = arr.optInt(i, -1)
                        if (v > 0) add(v)
                    }
                }
            }
            return CustomAnimeList(
                id = id,
                name = name,
                description = obj.optString("description", ""),
                animeIds = ids.distinct(),
                createdAtMs = obj.optLong("createdAtMs", 0L)
            )
        }
    }
}

data class EpisodePlaybackProgress(
    val mediaKey: String,
    val anilistId: Int? = null,
    val episodeNumber: Int = 1,
    val title: String,
    val coverUrl: String? = null,
    val sourceUri: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val progressFraction: Float
        get() = if (durationMs <= 0L) 0f else (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    val remainingMinutes: Int
        get() = ((durationMs - positionMs).coerceAtLeast(0L) / 60_000L).toInt()

    fun toJson(): JSONObject = JSONObject().apply {
        put("mediaKey", mediaKey)
        anilistId?.let { put("anilistId", it) }
        put("episodeNumber", episodeNumber)
        put("title", title)
        coverUrl?.let { put("coverUrl", it) }
        put("sourceUri", sourceUri)
        put("positionMs", positionMs)
        put("durationMs", durationMs)
        put("updatedAtMs", updatedAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): EpisodePlaybackProgress? {
            val key = obj.optString("mediaKey").takeIf { it.isNotBlank() } ?: return null
            val uri = obj.optString("sourceUri").takeIf { it.isNotBlank() } ?: return null
            return EpisodePlaybackProgress(
                mediaKey = key,
                anilistId = obj.optInt("anilistId", -1).takeIf { it > 0 },
                episodeNumber = obj.optInt("episodeNumber", 1).coerceAtLeast(1),
                title = obj.optString("title", "Episode"),
                coverUrl = obj.optString("coverUrl").takeIf { it.isNotBlank() && it != "null" },
                sourceUri = uri,
                positionMs = obj.optLong("positionMs", 0L).coerceAtLeast(0L),
                durationMs = obj.optLong("durationMs", 0L).coerceAtLeast(0L),
                updatedAtMs = obj.optLong("updatedAtMs", 0L)
            )
        }
    }
}

data class WatchActivityRecord(
    val anilistId: Int,
    val animeTitle: String,
    val episodeNumber: Int,
    val durationMinutes: Int = 24,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("anilistId", anilistId)
        put("animeTitle", animeTitle)
        put("episodeNumber", episodeNumber)
        put("durationMinutes", durationMinutes)
        put("timestampMs", timestampMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): WatchActivityRecord? {
            val id = obj.optInt("anilistId", -1)
            if (id <= 0) return null
            return WatchActivityRecord(
                anilistId = id,
                animeTitle = obj.optString("animeTitle", "Anime #$id"),
                episodeNumber = obj.optInt("episodeNumber", 1),
                durationMinutes = obj.optInt("durationMinutes", 24),
                timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
            )
        }
    }
}

data class LocalUserProfile(
    val displayName: String = "Otaku Explorer",
    val handle: String = "@nyaaflow_user",
    val bio: String = "",
    val isPrivate: Boolean = false,
    val notifyNewEpisodesEnabled: Boolean = true,
    val notifyRemindersEnabled: Boolean = true,
    val notifySystemEnabled: Boolean = true,
    val preferredNotifyHour: Int = 18
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("displayName", displayName)
        put("handle", handle)
        put("bio", bio)
        put("isPrivate", isPrivate)
        put("notifyNewEpisodesEnabled", notifyNewEpisodesEnabled)
        put("notifyRemindersEnabled", notifyRemindersEnabled)
        put("notifySystemEnabled", notifySystemEnabled)
        put("preferredNotifyHour", preferredNotifyHour)
    }

    companion object {
        fun fromJson(obj: JSONObject?): LocalUserProfile {
            if (obj == null) return LocalUserProfile()
            return LocalUserProfile(
                displayName = obj.optString("displayName", "Otaku Explorer").ifBlank { "Otaku Explorer" },
                handle = obj.optString("handle", "@nyaaflow_user").ifBlank { "@nyaaflow_user" },
                bio = obj.optString("bio", ""),
                isPrivate = obj.optBoolean("isPrivate", false),
                notifyNewEpisodesEnabled = obj.optBoolean("notifyNewEpisodesEnabled", true),
                notifyRemindersEnabled = obj.optBoolean("notifyRemindersEnabled", true),
                notifySystemEnabled = obj.optBoolean("notifySystemEnabled", true),
                preferredNotifyHour = obj.optInt("preferredNotifyHour", 18).coerceIn(0, 23)
            )
        }
    }
}

data class UserAnimeLibrarySnapshot(
    val entries: Map<Int, TrackedAnimeEntry> = emptyMap(),
    val customLists: List<CustomAnimeList> = emptyList(),
    val playbackProgress: List<EpisodePlaybackProgress> = emptyList(),
    val watchEvents: List<WatchActivityRecord> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val profile: LocalUserProfile = LocalUserProfile(),
    val lastNotifiedScheduleIds: Set<Int> = emptySet()
) {
    val allEntriesSorted: List<TrackedAnimeEntry>
        get() = entries.values.sortedByDescending { it.updatedAtMs }

    val favoriteEntries: List<TrackedAnimeEntry>
        get() = entries.values.filter { it.isFavorite }.sortedByDescending { it.updatedAtMs }

    val followedAiringIds: Set<Int>
        get() = entries.values.filter { it.notifyNewEpisodes }.map { it.anilistId }.toSet()

    fun statsSummary(): AnimeUserStatsSummary = AnimeStatsEngine.compute(
        entries = entries.values.map { it.toStatsInput() },
        events = watchEvents.map { WatchEventInput(it.anilistId, it.episodeNumber, it.durationMinutes, it.timestampMs) }
    )
}

private fun readStringList(arr: JSONArray?): List<String> = buildList {
    if (arr != null) {
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) add(s)
        }
    }
}

/**
 * Local-first persisted personal anime platform store with real JSON backup/restore.
 * Zero destructive migration risk on existing v5.x Room databases.
 */
class UserAnimeLibraryStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<UserAnimeLibrarySnapshot> = _state.asStateFlow()

    @Volatile
    var onEntryMutatedListener: ((TrackedAnimeEntry) -> Unit)? = null

    private fun load(): UserAnimeLibrarySnapshot {
        val entries = linkedMapOf<Int, TrackedAnimeEntry>()
        runCatching {
            val arr = JSONArray(prefs.getString(KEY_ENTRIES, "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { TrackedAnimeEntry.fromJson(it) }?.let { e ->
                    entries[e.anilistId] = e
                }
            }
        }
        val lists = runCatching {
            val arr = JSONArray(prefs.getString(KEY_CUSTOM_LISTS, "[]") ?: "[]")
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { CustomAnimeList.fromJson(it) }?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())

        val progress = runCatching {
            val arr = JSONArray(prefs.getString(KEY_PROGRESS, "[]") ?: "[]")
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { EpisodePlaybackProgress.fromJson(it) }?.let { add(it) }
                }
            }.sortedByDescending { it.updatedAtMs }
        }.getOrDefault(emptyList())

        val events = runCatching {
            val arr = JSONArray(prefs.getString(KEY_EVENTS, "[]") ?: "[]")
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { WatchActivityRecord.fromJson(it) }?.let { add(it) }
                }
            }.sortedByDescending { it.timestampMs }
        }.getOrDefault(emptyList())

        val history = runCatching {
            readStringList(JSONArray(prefs.getString(KEY_SEARCH_HISTORY, "[]") ?: "[]"))
        }.getOrDefault(emptyList())

        val profile = runCatching {
            LocalUserProfile.fromJson(JSONObject(prefs.getString(KEY_PROFILE, "{}") ?: "{}"))
        }.getOrDefault(LocalUserProfile())

        val notified = runCatching {
            val arr = JSONArray(prefs.getString(KEY_NOTIFIED_SCHED, "[]") ?: "[]")
            buildSet {
                for (i in 0 until arr.length()) add(arr.optInt(i))
            }
        }.getOrDefault(emptySet())

        return UserAnimeLibrarySnapshot(
            entries = entries,
            customLists = lists,
            playbackProgress = progress,
            watchEvents = events,
            searchHistory = history,
            profile = profile,
            lastNotifiedScheduleIds = notified
        )
    }

    private fun persist(next: UserAnimeLibrarySnapshot) {
        val entriesArr = JSONArray().apply { next.entries.values.forEach { put(it.toJson()) } }
        val listsArr = JSONArray().apply { next.customLists.forEach { put(it.toJson()) } }
        val progArr = JSONArray().apply { next.playbackProgress.take(60).forEach { put(it.toJson()) } }
        val eventsArr = JSONArray().apply { next.watchEvents.take(400).forEach { put(it.toJson()) } }
        val histArr = JSONArray(next.searchHistory.take(25))
        val notifiedArr = JSONArray(next.lastNotifiedScheduleIds.toList().takeLast(300))

        prefs.edit()
            .putString(KEY_ENTRIES, entriesArr.toString())
            .putString(KEY_CUSTOM_LISTS, listsArr.toString())
            .putString(KEY_PROGRESS, progArr.toString())
            .putString(KEY_EVENTS, eventsArr.toString())
            .putString(KEY_SEARCH_HISTORY, histArr.toString())
            .putString(KEY_PROFILE, next.profile.toJson().toString())
            .putString(KEY_NOTIFIED_SCHED, notifiedArr.toString())
            .apply()
        _state.value = next
    }

    fun getEntry(anilistId: Int): TrackedAnimeEntry? = _state.value.entries[anilistId]

    fun setStatus(item: AnimeCatalogItem, status: AnimeListStatus) {
        val current = _state.value
        val existing = current.entries[item.anilistId] ?: TrackedAnimeEntry.fromCatalog(item, status)
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            malId = item.malId ?: existing.malId,
            title = item.displayTitle,
            nativeTitle = item.titleNative ?: existing.nativeTitle,
            coverUrl = item.coverUrl ?: existing.coverUrl,
            bannerUrl = item.bannerUrl ?: existing.bannerUrl,
            totalEpisodes = item.episodes ?: existing.totalEpisodes,
            episodeDurationMinutes = item.durationMinutes ?: existing.episodeDurationMinutes,
            genres = item.genres.ifEmpty { existing.genres },
            studios = item.studios.ifEmpty { existing.studios },
            averageScore = item.averageScore ?: existing.averageScore,
            status = status,
            watchedEpisodes = if (status == AnimeListStatus.COMPLETED && existing.totalEpisodes != null) {
                existing.totalEpisodes
            } else existing.watchedEpisodes,
            startedAtMs = existing.startedAtMs ?: if (status == AnimeListStatus.WATCHING) now else null,
            completedAtMs = if (status == AnimeListStatus.COMPLETED) now else existing.completedAtMs,
            updatedAtMs = now,
            malDirty = true
        )
        persist(current.copy(entries = current.entries + (item.anilistId to updated)))
        onEntryMutatedListener?.invoke(updated)
    }

    fun updateEntryStatus(anilistId: Int, status: AnimeListStatus) {
        val current = _state.value
        val existing = current.entries[anilistId] ?: return
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            status = status,
            watchedEpisodes = if (status == AnimeListStatus.COMPLETED && existing.totalEpisodes != null) {
                existing.totalEpisodes
            } else existing.watchedEpisodes,
            startedAtMs = existing.startedAtMs ?: if (status == AnimeListStatus.WATCHING) now else null,
            completedAtMs = if (status == AnimeListStatus.COMPLETED) now else existing.completedAtMs,
            updatedAtMs = now,
            malDirty = true
        )
        persist(current.copy(entries = current.entries + (anilistId to updated)))
        onEntryMutatedListener?.invoke(updated)
    }

    fun removeEntry(anilistId: Int) {
        val current = _state.value
        persist(
            current.copy(
                entries = current.entries - anilistId,
                customLists = current.customLists.map { list ->
                    list.copy(animeIds = list.animeIds.filterNot { it == anilistId })
                }
            )
        )
    }

    fun toggleFavorite(item: AnimeCatalogItem): Boolean {
        val current = _state.value
        val existing = current.entries[item.anilistId] ?: TrackedAnimeEntry.fromCatalog(item)
        val nextFav = !existing.isFavorite
        val updated = existing.copy(isFavorite = nextFav, updatedAtMs = System.currentTimeMillis())
        persist(current.copy(entries = current.entries + (item.anilistId to updated)))
        return nextFav
    }

    fun toggleNotifyEpisodes(item: AnimeCatalogItem): Boolean {
        val current = _state.value
        val existing = current.entries[item.anilistId] ?: TrackedAnimeEntry.fromCatalog(item)
        val nextNotify = !existing.notifyNewEpisodes
        val updated = existing.copy(notifyNewEpisodes = nextNotify, updatedAtMs = System.currentTimeMillis())
        persist(current.copy(entries = current.entries + (item.anilistId to updated)))
        return nextNotify
    }

    fun incrementEpisode(anilistId: Int) {
        val current = _state.value
        val existing = current.entries[anilistId] ?: return
        val nextEp = (existing.watchedEpisodes + 1).let { ep ->
            existing.totalEpisodes?.let { ep.coerceAtMost(it) } ?: ep
        }
        val completed = existing.totalEpisodes != null && nextEp >= existing.totalEpisodes
        val now = System.currentTimeMillis()
        val updated = existing.copy(
            watchedEpisodes = nextEp,
            watchedEpisodeNumbers = existing.watchedEpisodeNumbers + nextEp,
            status = when {
                completed && existing.status != AnimeListStatus.REWATCHING -> AnimeListStatus.COMPLETED
                existing.status == AnimeListStatus.PLAN_TO_WATCH -> AnimeListStatus.WATCHING
                else -> existing.status
            },
            startedAtMs = existing.startedAtMs ?: now,
            completedAtMs = if (completed) now else existing.completedAtMs,
            updatedAtMs = now,
            malDirty = true
        )
        val newEvent = WatchActivityRecord(
            anilistId = anilistId,
            animeTitle = existing.title,
            episodeNumber = nextEp,
            durationMinutes = existing.episodeDurationMinutes,
            timestampMs = now
        )
        persist(
            current.copy(
                entries = current.entries + (anilistId to updated),
                watchEvents = listOf(newEvent) + current.watchEvents
            )
        )
        onEntryMutatedListener?.invoke(updated)
    }

    fun toggleEpisodeWatched(item: AnimeCatalogItem, episodeNumber: Int) {
        val current = _state.value
        val existing = current.entries[item.anilistId] ?: TrackedAnimeEntry.fromCatalog(item, AnimeListStatus.WATCHING)
        val already = episodeNumber in existing.watchedEpisodeNumbers
        val nextSet = if (already) {
            existing.watchedEpisodeNumbers - episodeNumber
        } else {
            existing.watchedEpisodeNumbers + episodeNumber
        }
        val nextCount = nextSet.size
        val now = System.currentTimeMillis()
        val completed = existing.totalEpisodes != null && nextCount >= existing.totalEpisodes
        val updated = existing.copy(
            malId = item.malId ?: existing.malId,
            watchedEpisodeNumbers = nextSet,
            watchedEpisodes = nextCount,
            status = if (completed) AnimeListStatus.COMPLETED else if (existing.status == AnimeListStatus.PLAN_TO_WATCH && nextCount > 0) AnimeListStatus.WATCHING else existing.status,
            startedAtMs = existing.startedAtMs ?: now,
            completedAtMs = if (completed) now else existing.completedAtMs,
            updatedAtMs = now,
            malDirty = true
        )
        val nextEvents = if (!already) {
            listOf(WatchActivityRecord(item.anilistId, item.displayTitle, episodeNumber, existing.episodeDurationMinutes, now)) + current.watchEvents
        } else current.watchEvents
        persist(
            current.copy(
                entries = current.entries + (item.anilistId to updated),
                watchEvents = nextEvents
            )
        )
        onEntryMutatedListener?.invoke(updated)
    }

    /**
     * Called automatically by Media3VideoPlayerScreen when playback reaches >=85% completion.
     * Creates/updates tracked entry, logs watch event, and fires MAL auto-sync callback.
     */
    fun markEpisodeWatchedById(anilistId: Int, title: String, episodeNumber: Int, coverUrl: String? = null) {
        if (anilistId <= 0 || episodeNumber <= 0) return
        val current = _state.value
        val existing = current.entries[anilistId] ?: TrackedAnimeEntry(
            anilistId = anilistId,
            title = title,
            coverUrl = coverUrl,
            status = AnimeListStatus.WATCHING
        )
        if (episodeNumber in existing.watchedEpisodeNumbers && existing.watchedEpisodes >= episodeNumber) return
        val now = System.currentTimeMillis()
        val nextSet = existing.watchedEpisodeNumbers + episodeNumber
        val nextCount = maxOf(existing.watchedEpisodes, episodeNumber, nextSet.size).let { c ->
            existing.totalEpisodes?.let { c.coerceAtMost(it) } ?: c
        }
        val completed = existing.totalEpisodes != null && nextCount >= existing.totalEpisodes
        val updated = existing.copy(
            watchedEpisodeNumbers = nextSet,
            watchedEpisodes = nextCount,
            status = when {
                completed && existing.status != AnimeListStatus.REWATCHING -> AnimeListStatus.COMPLETED
                existing.status == AnimeListStatus.PLAN_TO_WATCH -> AnimeListStatus.WATCHING
                else -> existing.status
            },
            startedAtMs = existing.startedAtMs ?: now,
            completedAtMs = if (completed) now else existing.completedAtMs,
            updatedAtMs = now,
            malDirty = true
        )
        val newEvent = WatchActivityRecord(
            anilistId = anilistId,
            animeTitle = existing.title,
            episodeNumber = episodeNumber,
            durationMinutes = existing.episodeDurationMinutes,
            timestampMs = now
        )
        persist(
            current.copy(
                entries = current.entries + (anilistId to updated),
                watchEvents = listOf(newEvent) + current.watchEvents
            )
        )
        onEntryMutatedListener?.invoke(updated)
    }

    fun setPersonalScore(item: AnimeCatalogItem, score1to10: Int?) {
        val current = _state.value
        val existing = current.entries[item.anilistId] ?: TrackedAnimeEntry.fromCatalog(item)
        val updated = existing.copy(
            malId = item.malId ?: existing.malId,
            personalScore = score1to10?.coerceIn(1, 10),
            updatedAtMs = System.currentTimeMillis(),
            malDirty = true
        )
        persist(current.copy(entries = current.entries + (item.anilistId to updated)))
        onEntryMutatedListener?.invoke(updated)
    }

    fun setNotes(item: AnimeCatalogItem, notes: String) {
        val current = _state.value
        val existing = current.entries[item.anilistId] ?: TrackedAnimeEntry.fromCatalog(item)
        val updated = existing.copy(
            malId = item.malId ?: existing.malId,
            notes = notes,
            updatedAtMs = System.currentTimeMillis(),
            malDirty = true
        )
        persist(current.copy(entries = current.entries + (item.anilistId to updated)))
        onEntryMutatedListener?.invoke(updated)
    }

    fun incrementRewatch(anilistId: Int) {
        val current = _state.value
        val existing = current.entries[anilistId] ?: return
        val updated = existing.copy(
            rewatchCount = existing.rewatchCount + 1,
            status = AnimeListStatus.REWATCHING,
            updatedAtMs = System.currentTimeMillis(),
            malDirty = true
        )
        persist(current.copy(entries = current.entries + (anilistId to updated)))
        onEntryMutatedListener?.invoke(updated)
    }

    /**
     * Merges a pulled MyAnimeList entry cleanly into local storage without losing favorites/custom lists.
     * Uses resolved [anilistId] when available, otherwise falls back to a stable synthetic negative-collision-free ID `(1_000_000_000 + malId)`.
     */
    fun applyMalRemoteEntry(
        remote: com.aniflow.core.common.anime.MalListEntry,
        resolvedAnilistId: Int? = null
    ) {
        val current = _state.value
        val existingByMal = current.entries.values.firstOrNull { it.malId == remote.malId }
        val targetKey = existingByMal?.anilistId
            ?: resolvedAnilistId?.takeIf { it > 0 }
            ?: (SYNTHETIC_MAL_KEY_OFFSET + remote.malId)
        val now = System.currentTimeMillis()
        val watchedSet = if (remote.watchedEpisodes > 0) {
            ((existingByMal?.watchedEpisodeNumbers ?: emptySet()) + (1..remote.watchedEpisodes.coerceAtMost(500)).toSet())
        } else {
            existingByMal?.watchedEpisodeNumbers ?: emptySet()
        }
        val merged = (existingByMal ?: TrackedAnimeEntry(
            anilistId = targetKey,
            malId = remote.malId,
            title = remote.englishTitle?.takeIf { it.isNotBlank() } ?: remote.title
        )).copy(
            malId = remote.malId,
            title = existingByMal?.title?.takeIf { it.isNotBlank() }
                ?: remote.englishTitle?.takeIf { it.isNotBlank() }
                ?: remote.title,
            coverUrl = existingByMal?.coverUrl ?: remote.coverUrl,
            format = existingByMal?.format ?: com.aniflow.core.common.anime.UnifiedCategoryBridge.formatFromMalMediaType(remote.mediaType),
            totalEpisodes = remote.totalEpisodes ?: existingByMal?.totalEpisodes,
            averageScore = remote.averageScore ?: existingByMal?.averageScore,
            genres = existingByMal?.genres?.ifEmpty { remote.genres } ?: remote.genres,
            studios = existingByMal?.studios?.ifEmpty { remote.studios } ?: remote.studios,
            status = remote.localStatus,
            watchedEpisodes = remote.watchedEpisodes,
            watchedEpisodeNumbers = watchedSet,
            personalScore = remote.personalScore ?: existingByMal?.personalScore,
            rewatchCount = maxOf(remote.rewatchCount, existingByMal?.rewatchCount ?: 0),
            notes = remote.comments.ifBlank { existingByMal?.notes.orEmpty() },
            updatedAtMs = maxOf(remote.updatedAtMs, now),
            malDirty = false,
            malLastSyncedAtMs = now
        )
        persist(current.copy(entries = current.entries + (targetKey to merged)))
    }

    fun markMalSynced(anilistIds: Collection<Int>, syncedAtMs: Long = System.currentTimeMillis()) {
        if (anilistIds.isEmpty()) return
        val current = _state.value
        val idSet = anilistIds.toSet()
        val updatedEntries = current.entries.mapValues { (id, entry) ->
            if (id in idSet) entry.copy(malDirty = false, malLastSyncedAtMs = syncedAtMs) else entry
        }
        persist(current.copy(entries = updatedEntries))
    }

    fun updateEntryMalId(anilistId: Int, malId: Int) {
        if (malId <= 0) return
        val current = _state.value
        val existing = current.entries[anilistId] ?: return
        if (existing.malId == malId) return
        persist(current.copy(entries = current.entries + (anilistId to existing.copy(malId = malId))))
    }

    fun isSyntheticMalEntry(anilistId: Int): Boolean = anilistId >= SYNTHETIC_MAL_KEY_OFFSET

    /**
     * Merges a pulled AniList entry without triggering outbound sync loops or losing favorites/custom lists.
     */
    fun applyAniListRemoteEntry(remote: TrackedAnimeEntry) {
        if (remote.anilistId <= 0) return
        val current = _state.value
        val existing = current.entries[remote.anilistId]
        val mergedWatchedSet = if (remote.watchedEpisodes > 0) {
            (existing?.watchedEpisodeNumbers ?: emptySet()) + (1..remote.watchedEpisodes.coerceAtMost(500)).toSet()
        } else {
            existing?.watchedEpisodeNumbers ?: emptySet()
        }
        val merged = (existing ?: remote).copy(
            malId = remote.malId ?: existing?.malId,
            title = existing?.title?.takeIf { it.isNotBlank() } ?: remote.title,
            nativeTitle = existing?.nativeTitle ?: remote.nativeTitle,
            coverUrl = existing?.coverUrl ?: remote.coverUrl,
            bannerUrl = existing?.bannerUrl ?: remote.bannerUrl,
            totalEpisodes = remote.totalEpisodes ?: existing?.totalEpisodes,
            averageScore = remote.averageScore ?: existing?.averageScore,
            genres = existing?.genres?.ifEmpty { remote.genres } ?: remote.genres,
            studios = existing?.studios?.ifEmpty { remote.studios } ?: remote.studios,
            status = remote.status,
            watchedEpisodes = maxOf(remote.watchedEpisodes, existing?.watchedEpisodes ?: 0),
            watchedEpisodeNumbers = mergedWatchedSet,
            personalScore = remote.personalScore ?: existing?.personalScore,
            rewatchCount = maxOf(remote.rewatchCount, existing?.rewatchCount ?: 0),
            updatedAtMs = maxOf(remote.updatedAtMs, existing?.updatedAtMs ?: System.currentTimeMillis())
        )
        persist(current.copy(entries = current.entries + (remote.anilistId to merged)))
    }

    fun createCustomList(name: String, description: String = ""): CustomAnimeList? {
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val current = _state.value
        val list = CustomAnimeList(
            id = "list_${UUID.randomUUID().toString().take(8)}",
            name = clean,
            description = description.trim()
        )
        persist(current.copy(customLists = listOf(list) + current.customLists))
        return list
    }

    fun deleteCustomList(listId: String) {
        val current = _state.value
        persist(current.copy(customLists = current.customLists.filterNot { it.id == listId }))
    }

    fun toggleAnimeInCustomList(listId: String, anilistId: Int) {
        val current = _state.value
        val updated = current.customLists.map { list ->
            if (list.id != listId) list
            else {
                val ids = if (anilistId in list.animeIds) list.animeIds - anilistId else list.animeIds + anilistId
                list.copy(animeIds = ids)
            }
        }
        persist(current.copy(customLists = updated))
    }

    fun savePlaybackProgress(progress: EpisodePlaybackProgress) {
        val current = _state.value
        val deduped = current.playbackProgress.filterNot { it.mediaKey == progress.mediaKey }
        persist(current.copy(playbackProgress = listOf(progress) + deduped))
    }

    fun getPlaybackProgress(mediaKey: String): EpisodePlaybackProgress? =
        _state.value.playbackProgress.firstOrNull { it.mediaKey == mediaKey }

    fun removePlaybackProgress(mediaKey: String) {
        val current = _state.value
        persist(current.copy(playbackProgress = current.playbackProgress.filterNot { it.mediaKey == mediaKey }))
    }

    fun addSearchHistory(query: String) {
        val clean = query.trim()
        if (clean.length < 2) return
        val current = _state.value
        val next = listOf(clean) + current.searchHistory.filterNot { it.equals(clean, ignoreCase = true) }
        persist(current.copy(searchHistory = next.take(25)))
    }

    fun clearSearchHistory() {
        persist(_state.value.copy(searchHistory = emptyList()))
    }

    fun updateProfile(profile: LocalUserProfile) {
        persist(_state.value.copy(profile = profile))
    }

    fun markScheduleNotified(scheduleIds: Collection<Int>) {
        if (scheduleIds.isEmpty()) return
        val current = _state.value
        persist(current.copy(lastNotifiedScheduleIds = current.lastNotifiedScheduleIds + scheduleIds))
    }

    /**
     * Full local backup JSON export (portable across devices & ready for future AccountSyncAdapter).
     */
    fun exportBackupJson(): String {
        val snap = _state.value
        return JSONObject().apply {
            put("schemaVersion", 1)
            put("exportedAtMs", System.currentTimeMillis())
            put("profile", snap.profile.toJson())
            put("entries", JSONArray().apply { snap.entries.values.forEach { put(it.toJson()) } })
            put("customLists", JSONArray().apply { snap.customLists.forEach { put(it.toJson()) } })
            put("playbackProgress", JSONArray().apply { snap.playbackProgress.forEach { put(it.toJson()) } })
            put("watchEvents", JSONArray().apply { snap.watchEvents.forEach { put(it.toJson()) } })
        }.toString(2)
    }

    /**
     * Restores a backup JSON created by [exportBackupJson], merging safely with existing data.
     */
    fun importBackupJson(rawJson: String): Result<Int> {
        return runCatching {
            val root = JSONObject(rawJson)
            val current = _state.value
            val mergedEntries = current.entries.toMutableMap()
            var importedCount = 0
            root.optJSONArray("entries")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { TrackedAnimeEntry.fromJson(it) }?.let { entry ->
                        val prev = mergedEntries[entry.anilistId]
                        if (prev == null || entry.updatedAtMs >= prev.updatedAtMs) {
                            mergedEntries[entry.anilistId] = entry
                        }
                        importedCount++
                    }
                }
            }
            val mergedLists = (current.customLists + buildList {
                root.optJSONArray("customLists")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { CustomAnimeList.fromJson(it) }?.let { add(it) }
                    }
                }
            }).distinctBy { it.id }

            val mergedProgress = (current.playbackProgress + buildList {
                root.optJSONArray("playbackProgress")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { EpisodePlaybackProgress.fromJson(it) }?.let { add(it) }
                    }
                }
            }).distinctBy { it.mediaKey }.sortedByDescending { it.updatedAtMs }

            val mergedEvents = (current.watchEvents + buildList {
                root.optJSONArray("watchEvents")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { WatchActivityRecord.fromJson(it) }?.let { add(it) }
                    }
                }
            }).distinctBy { "${it.anilistId}_${it.episodeNumber}_${it.timestampMs}" }
                .sortedByDescending { it.timestampMs }

            val importedProfile = root.optJSONObject("profile")?.let { LocalUserProfile.fromJson(it) } ?: current.profile
            persist(
                current.copy(
                    entries = mergedEntries,
                    customLists = mergedLists,
                    playbackProgress = mergedProgress,
                    watchEvents = mergedEvents,
                    profile = importedProfile
                )
            )
            importedCount
        }
    }

    companion object {
        const val SYNTHETIC_MAL_KEY_OFFSET = 1_000_000_000
        private const val PREFS_NAME = "nyaaflow_anime_library_v1"
        private const val KEY_ENTRIES = "entries"
        private const val KEY_CUSTOM_LISTS = "custom_lists"
        private const val KEY_PROGRESS = "playback_progress"
        private const val KEY_EVENTS = "watch_events"
        private const val KEY_SEARCH_HISTORY = "search_history"
        private const val KEY_PROFILE = "local_profile"
        private const val KEY_NOTIFIED_SCHED = "notified_schedule_ids"

        @Volatile
        private var instance: UserAnimeLibraryStore? = null

        fun getInstance(context: Context): UserAnimeLibraryStore {
            return instance ?: synchronized(this) {
                instance ?: UserAnimeLibraryStore(context).also { instance = it }
            }
        }
    }
}

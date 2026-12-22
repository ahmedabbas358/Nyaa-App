package com.aniflow.core.ui.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class SavedFavoriteRelease(
    val releaseId: String,
    val title: String,
    val animeTitle: String,
    val uploader: String,
    val resolution: String,
    val sizeFormatted: String,
    val magnetUrl: String? = null,
    val torrentUrl: String? = null,
    val addedAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("releaseId", releaseId)
        put("title", title)
        put("animeTitle", animeTitle)
        put("uploader", uploader)
        put("resolution", resolution)
        put("sizeFormatted", sizeFormatted)
        magnetUrl?.let { put("magnetUrl", it) }
        torrentUrl?.let { put("torrentUrl", it) }
        put("addedAtMs", addedAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): SavedFavoriteRelease = SavedFavoriteRelease(
            releaseId = obj.optString("releaseId"),
            title = obj.optString("title"),
            animeTitle = obj.optString("animeTitle"),
            uploader = obj.optString("uploader"),
            resolution = obj.optString("resolution"),
            sizeFormatted = obj.optString("sizeFormatted"),
            magnetUrl = obj.optString("magnetUrl").takeIf { it.isNotBlank() },
            torrentUrl = obj.optString("torrentUrl").takeIf { it.isNotBlank() },
            addedAtMs = obj.optLong("addedAtMs", 0L)
        )
    }
}

data class PersistedSavedSearch(
    val id: String,
    val name: String,
    val query: String,
    val categoryCode: String = "0_0",
    val filterMode: String = "0",
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("query", query)
        put("categoryCode", categoryCode)
        put("filterMode", filterMode)
        put("createdAtMs", createdAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): PersistedSavedSearch = PersistedSavedSearch(
            id = obj.optString("id"),
            name = obj.optString("name"),
            query = obj.optString("query"),
            categoryCode = obj.optString("categoryCode", "0_0"),
            filterMode = obj.optString("filterMode", "0"),
            createdAtMs = obj.optLong("createdAtMs", 0L)
        )
    }
}

data class UserCollectionsSnapshot(
    val favoriteReleases: List<SavedFavoriteRelease> = emptyList(),
    val pinnedUploaders: List<String> = emptyList(),
    val savedSearches: List<PersistedSavedSearch> = emptyList()
)

/**
 * Persisted cross-screen store connecting Home, Search, Release Detail, Favorites, and Saved Searches.
 */
class UserCollectionsStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<UserCollectionsSnapshot> = _state.asStateFlow()

    private fun load(): UserCollectionsSnapshot {
        val favs = runCatching {
            val arr = JSONArray(prefs.getString(KEY_FAVORITES, "[]") ?: "[]")
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(SavedFavoriteRelease.fromJson(it)) }
                }
            }
        }.getOrDefault(emptyList())

        val uploaders = runCatching {
            val arr = JSONArray(prefs.getString(KEY_UPLOADERS, "[]") ?: "[]")
            buildList {
                for (i in 0 until arr.length()) {
                    val u = arr.optString(i).trim()
                    if (u.isNotBlank()) add(u)
                }
            }
        }.getOrDefault(emptyList())

        val searches = runCatching {
            val arr = JSONArray(prefs.getString(KEY_SAVED_SEARCHES, "[]") ?: "[]")
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { add(PersistedSavedSearch.fromJson(it)) }
                }
            }
        }.getOrDefault(emptyList())

        return UserCollectionsSnapshot(
            favoriteReleases = favs.distinctBy { it.releaseId }.sortedByDescending { it.addedAtMs },
            pinnedUploaders = uploaders.distinct(),
            savedSearches = searches.distinctBy { it.id }.sortedByDescending { it.createdAtMs }
        )
    }

    private fun persist(next: UserCollectionsSnapshot) {
        val favArr = JSONArray().apply { next.favoriteReleases.forEach { put(it.toJson()) } }
        val upArr = JSONArray().apply { next.pinnedUploaders.forEach { put(it) } }
        val srchArr = JSONArray().apply { next.savedSearches.forEach { put(it.toJson()) } }
        prefs.edit()
            .putString(KEY_FAVORITES, favArr.toString())
            .putString(KEY_UPLOADERS, upArr.toString())
            .putString(KEY_SAVED_SEARCHES, srchArr.toString())
            .apply()
        _state.value = next
    }

    fun isFavorite(releaseId: String): Boolean =
        _state.value.favoriteReleases.any { it.releaseId == releaseId }

    fun isUploaderPinned(name: String): Boolean =
        _state.value.pinnedUploaders.any { it.equals(name.trim(), ignoreCase = true) }

    fun toggleFavoriteRelease(item: SavedFavoriteRelease): Boolean {
        val current = _state.value
        val exists = current.favoriteReleases.any { it.releaseId == item.releaseId }
        val updated = if (exists) {
            current.favoriteReleases.filterNot { it.releaseId == item.releaseId }
        } else {
            listOf(item) + current.favoriteReleases.filterNot { it.releaseId == item.releaseId }
        }
        persist(current.copy(favoriteReleases = updated))
        return !exists
    }

    fun removeFavoriteRelease(releaseId: String) {
        val current = _state.value
        persist(current.copy(favoriteReleases = current.favoriteReleases.filterNot { it.releaseId == releaseId }))
    }

    fun togglePinnedUploader(name: String): Boolean {
        val clean = name.trim()
        if (clean.isBlank()) return false
        val current = _state.value
        val exists = current.pinnedUploaders.any { it.equals(clean, ignoreCase = true) }
        val updated = if (exists) {
            current.pinnedUploaders.filterNot { it.equals(clean, ignoreCase = true) }
        } else {
            listOf(clean) + current.pinnedUploaders
        }
        persist(current.copy(pinnedUploaders = updated))
        return !exists
    }

    fun addSavedSearch(
        query: String,
        categoryCode: String = "0_0",
        filterMode: String = "0",
        name: String? = null
    ): PersistedSavedSearch? {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return null
        val current = _state.value
        val deduped = current.savedSearches.filterNot {
            it.query.equals(cleanQuery, ignoreCase = true) &&
                it.categoryCode == categoryCode &&
                it.filterMode == filterMode
        }
        val entry = PersistedSavedSearch(
            id = "ss_${UUID.randomUUID().toString().take(8)}",
            name = name?.trim()?.ifBlank { null } ?: cleanQuery,
            query = cleanQuery,
            categoryCode = categoryCode,
            filterMode = filterMode,
            createdAtMs = System.currentTimeMillis()
        )
        persist(current.copy(savedSearches = listOf(entry) + deduped))
        return entry
    }

    fun removeSavedSearch(id: String) {
        val current = _state.value
        persist(current.copy(savedSearches = current.savedSearches.filterNot { it.id == id }))
    }

    fun exportToJson(): JSONObject {
        val snap = _state.value
        return JSONObject().apply {
            put("favoriteReleases", JSONArray().apply { snap.favoriteReleases.forEach { put(it.toJson()) } })
            put("pinnedUploaders", JSONArray().apply { snap.pinnedUploaders.forEach { put(it) } })
            put("savedSearches", JSONArray().apply { snap.savedSearches.forEach { put(it.toJson()) } })
        }
    }

    fun importFromJson(obj: JSONObject): Int {
        val current = _state.value
        val favs = buildList {
            val arr = obj.optJSONArray("favoriteReleases")
            if (arr != null) for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { add(SavedFavoriteRelease.fromJson(it)) }
        }
        val uploaders = buildList {
            val arr = obj.optJSONArray("pinnedUploaders")
            if (arr != null) for (i in 0 until arr.length()) arr.optString(i).trim().takeIf { it.isNotBlank() }?.let(::add)
        }
        val searches = buildList {
            val arr = obj.optJSONArray("savedSearches")
            if (arr != null) for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { add(PersistedSavedSearch.fromJson(it)) }
        }
        persist(
            UserCollectionsSnapshot(
                favoriteReleases = (favs + current.favoriteReleases).distinctBy { it.releaseId }.sortedByDescending { it.addedAtMs },
                pinnedUploaders = (uploaders + current.pinnedUploaders).distinct(),
                savedSearches = (searches + current.savedSearches).distinctBy { it.id }.sortedByDescending { it.createdAtMs }
            )
        )
        return favs.size + searches.size + uploaders.size
    }

    companion object {
        private const val PREFS_NAME = "nyaaflow_user_collections_v1"
        private const val KEY_FAVORITES = "favorite_releases"
        private const val KEY_UPLOADERS = "pinned_uploaders"
        private const val KEY_SAVED_SEARCHES = "saved_searches"

        @Volatile
        private var instance: UserCollectionsStore? = null

        fun getInstance(context: Context): UserCollectionsStore {
            return instance ?: synchronized(this) {
                instance ?: UserCollectionsStore(context).also { instance = it }
            }
        }
    }
}

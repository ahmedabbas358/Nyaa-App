package com.aniflow.core.ui.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Categories for unified app activity & notification history.
 */
enum class ActivityCategory {
    SEARCH,
    DOWNLOAD,
    RELAY,
    PORTAL,
    SYSTEM
}

/**
 * Persisted activity entry powering HistoryScreen and NotificationsScreen with real telemetry.
 */
data class AppActivityEntry(
    val id: String,
    val category: ActivityCategory,
    val title: String,
    val subtitle: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val route: String? = null,
    val isRead: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("category", category.name)
        put("title", title)
        put("subtitle", subtitle)
        put("timestampMs", timestampMs)
        route?.let { put("route", it) }
        put("isRead", isRead)
    }

    companion object {
        fun fromJson(obj: JSONObject): AppActivityEntry? {
            val id = obj.optString("id").trim()
            val title = obj.optString("title").trim()
            if (id.isBlank() || title.isBlank()) return null
            val cat = runCatching {
                ActivityCategory.valueOf(obj.optString("category", ActivityCategory.SYSTEM.name))
            }.getOrDefault(ActivityCategory.SYSTEM)
            return AppActivityEntry(
                id = id,
                category = cat,
                title = title,
                subtitle = obj.optString("subtitle"),
                timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                route = obj.optString("route").takeIf { it.isNotBlank() },
                isRead = obj.optBoolean("isRead", false)
            )
        }
    }
}

/**
 * Persistent ring-buffered activity store backed by SharedPreferences (up to 150 entries).
 */
class AppActivityLogStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<List<AppActivityEntry>> = _state.asStateFlow()

    private fun load(): List<AppActivityEntry> {
        return runCatching {
            val arr = JSONArray(prefs.getString(KEY_ENTRIES, "[]") ?: "[]")
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let(AppActivityEntry::fromJson)?.let(::add)
                }
            }.sortedByDescending { it.timestampMs }.take(MAX_ENTRIES)
        }.getOrDefault(emptyList())
    }

    private fun persist(entries: List<AppActivityEntry>) {
        val capped = entries.take(MAX_ENTRIES)
        val arr = JSONArray().apply { capped.forEach { put(it.toJson()) } }
        prefs.edit().putString(KEY_ENTRIES, arr.toString()).apply()
        _state.value = capped
    }

    @Synchronized
    fun record(
        category: ActivityCategory,
        title: String,
        subtitle: String,
        route: String? = null
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        val entry = AppActivityEntry(
            id = "act_${UUID.randomUUID().toString().take(8)}",
            category = category,
            title = cleanTitle.take(160),
            subtitle = subtitle.trim().take(240),
            timestampMs = System.currentTimeMillis(),
            route = route?.takeIf { it.isNotBlank() },
            isRead = false
        )
        persist(listOf(entry) + _state.value)
    }

    @Synchronized
    fun markRead(id: String) {
        persist(_state.value.map { if (it.id == id) it.copy(isRead = true) else it })
    }

    @Synchronized
    fun markAllRead() {
        persist(_state.value.map { it.copy(isRead = true) })
    }

    @Synchronized
    fun dismiss(id: String) {
        persist(_state.value.filterNot { it.id == id })
    }

    @Synchronized
    fun clearCategory(category: ActivityCategory) {
        persist(_state.value.filterNot { it.category == category })
    }

    @Synchronized
    fun clearAll() {
        persist(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "nyaaflow_activity_log_v1"
        private const val KEY_ENTRIES = "entries"
        private const val MAX_ENTRIES = 150

        @Volatile
        private var instance: AppActivityLogStore? = null

        fun getInstance(context: Context): AppActivityLogStore {
            return instance ?: synchronized(this) {
                instance ?: AppActivityLogStore(context).also { instance = it }
            }
        }
    }
}

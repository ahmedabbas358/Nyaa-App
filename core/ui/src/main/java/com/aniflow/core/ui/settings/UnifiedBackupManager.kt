package com.aniflow.core.ui.settings

import android.content.Context
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import org.json.JSONObject

/**
 * Exports and restores a single unified JSON backup covering:
 * - Tracked anime library, custom lists, profile, and watch history
 * - Favorite releases, pinned uploaders, and saved searches
 * - Non-secret user preferences (strictly excludes API keys, tokens, and passwords)
 */
object UnifiedBackupManager {

    private const val SCHEMA_ID = "nyaaflow_unified_backup_v1"

    fun exportFullBackupJson(context: Context): String {
        val libraryJson = runCatching {
            JSONObject(UserAnimeLibraryStore.getInstance(context).exportBackupJson())
        }.getOrElse { JSONObject() }
        val collectionsJson = UserCollectionsStore.getInstance(context).exportToJson()
        val prefsJson = AppBrokerPreferences.getInstance(context).exportNonSecretPreferencesJson()

        return JSONObject().apply {
            put("schema", SCHEMA_ID)
            put("exportedAtMs", System.currentTimeMillis())
            put("library", libraryJson)
            put("collections", collectionsJson)
            put("preferences", prefsJson)
        }.toString(2)
    }

    fun importFullBackupJson(context: Context, rawJson: String): Result<String> = runCatching {
        val root = JSONObject(rawJson)
        val libStore = UserAnimeLibraryStore.getInstance(context)
        if (root.optString("schema") == SCHEMA_ID) {
            val libCount = root.optJSONObject("library")?.let {
                libStore.importBackupJson(it.toString()).getOrDefault(0)
            } ?: 0
            val colCount = root.optJSONObject("collections")?.let {
                UserCollectionsStore.getInstance(context).importFromJson(it)
            } ?: 0
            root.optJSONObject("preferences")?.let {
                AppBrokerPreferences.getInstance(context).importNonSecretPreferencesJson(it)
            }
            "Restored $libCount anime, $colCount collection items & preferences"
        } else {
            val legacyCount = libStore.importBackupJson(rawJson).getOrThrow()
            "Restored $legacyCount anime entries (legacy backup)"
        }
    }
}

package com.aniflow.core.ui.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.aniflow.core.common.util.SemVerComparator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val changelog: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long?,
    val publishedAt: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val release: GitHubReleaseInfo,
        val currentVersion: String
    ) : UpdateCheckResult

    data class UpToDate(
        val currentVersion: String,
        val latestTag: String?
    ) : UpdateCheckResult

    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Checks GitHub Releases API for newer NyaaFlow builds and opens GitHub / LinkedIn links safely.
 */
object GitHubUpdateChecker {

    const val GITHUB_OWNER = "ahmedabbas358"
    const val GITHUB_REPO = "Nyaa-App"
    const val GITHUB_PROFILE_URL = "https://github.com/ahmedabbas358"
    const val GITHUB_REPO_URL = "https://github.com/ahmedabbas358/Nyaa-App"
    const val LINKEDIN_URL = "https://www.linkedin.com/in/ahmed-abbas-049141248/"
    const val DEVELOPER_AVATAR_URL = "https://avatars.githubusercontent.com/u/112281004?v=4"
    const val DEVELOPER_NAME = "Ahmed Abbas"
    const val DEVELOPER_ROLE = "Android & Mobile Systems Engineer"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    @Suppress("DEPRECATION")
    fun getInstalledVersionName(context: Context): String {
        return runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            (info.versionName ?: "2.3.0").removeSuffix("-debug").trim()
        }.getOrDefault("2.3.0")
    }

    suspend fun checkForUpdate(context: Context): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = getInstalledVersionName(context)
        val endpoint = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"
        try {
            val req = Request.Builder()
                .url(endpoint)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "NyaaFlow/$currentVersion (Android)")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("GitHub API HTTP ${resp.code}")
                }
                val body = resp.body?.string()
                    ?: return@withContext UpdateCheckResult.Error("Empty response from GitHub")
                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                if (tagName.isBlank()) {
                    return@withContext UpdateCheckResult.Error("No release tag found")
                }

                var apkUrl: String? = null
                var apkSize: Long? = null
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                            apkSize = asset.optLong("size", 0L).takeIf { it > 0L }
                            break
                        }
                    }
                }

                val release = GitHubReleaseInfo(
                    tagName = tagName,
                    releaseName = json.optString("name").ifBlank { "NyaaFlow $tagName" },
                    changelog = json.optString("body").trim().ifBlank { "Bug fixes and improvements." },
                    htmlUrl = json.optString("html_url").ifBlank { "$GITHUB_REPO_URL/releases/tag/$tagName" },
                    apkDownloadUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    publishedAt = json.optString("published_at").take(10)
                )

                if (SemVerComparator.isNewer(tagName, currentVersion)) {
                    UpdateCheckResult.UpdateAvailable(release = release, currentVersion = currentVersion)
                } else {
                    UpdateCheckResult.UpToDate(currentVersion = currentVersion, latestTag = tagName)
                }
            }
        } catch (t: Throwable) {
            UpdateCheckResult.Error(t.message ?: "Network error while checking GitHub")
        }
    }

    fun openExternalUrl(context: Context, url: String) {
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (!launched) {
            Toast.makeText(context, "No browser found to open $url", Toast.LENGTH_SHORT).show()
        }
    }
}

package com.aniflow.core.ui.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.aniflow.core.common.anime.AnimeCatalogItem
import com.aniflow.core.common.torrent.ParsedMediaEpisodeInfo
import com.aniflow.core.common.torrent.TorrentFileEpisodeMatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LocalMediaFile(
    val uriString: String,
    val displayName: String,
    val relativePath: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val dateAddedSec: Long,
    val parsed: ParsedMediaEpisodeInfo,
    val subtitleUriString: String? = null
)

/**
 * Indexes locally downloaded anime video files (MediaStore + app Downloads/NyaaFlow folder)
 * and matches them to MyAnimeList/AniList entries, episode numbers, and sidecar subtitles.
 */
object LocalMediaResolver {

    private val VIDEO_EXTS = setOf("mkv", "mp4", "webm", "avi", "mov", "m4v", "ts")
    private val SUB_EXTS = setOf("srt", "vtt", "ass", "ssa")

    fun hasVideoPermission(context: Context): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun scanAllVideos(context: Context): List<LocalMediaFile> = withContext(Dispatchers.IO) {
        val results = linkedMapOf<String, LocalMediaFile>()
        val subtitleFilesByStem = mutableMapOf<String, String>()

        // 1. Always scan app-specific Downloads/NyaaFlow directory (zero permission required!)
        val appDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        if (appDir != null && appDir.exists()) {
            val allFiles = appDir.walkTopDown().maxDepth(5).filter { it.isFile }.toList()
            val allPaths = allFiles.map { it.absolutePath }
            allFiles.forEach { file ->
                val ext = file.extension.lowercase()
                if (ext in SUB_EXTS) {
                    subtitleFilesByStem[file.nameWithoutExtension.lowercase()] = Uri.fromFile(file).toString()
                }
            }
            allFiles.forEach { file ->
                val ext = file.extension.lowercase()
                if (ext in VIDEO_EXTS &&
                    file.length() > 128_000L &&
                    !com.aniflow.core.common.torrent.StorageSafetyGuard.isPartialFile(file.name) &&
                    !com.aniflow.core.common.torrent.StorageSafetyGuard.isDangerousFile(file.name)
                ) {
                    val allCandidateSubPaths = allPaths.filter { p ->
                        p.substringAfterLast('.', "").lowercase() in SUB_EXTS
                    }
                    val stemLower = file.nameWithoutExtension.lowercase()
                    val preferArabic = com.aniflow.core.ui.settings.AppBrokerPreferences.getInstance(context)
                        .current.preferredSubtitleLanguage.equals("ar", ignoreCase = true)
                    val arabicSubPath = if (preferArabic) {
                        allCandidateSubPaths.firstOrNull { subP ->
                            val subName = File(subP).nameWithoutExtension.lowercase()
                            (subName.startsWith(stemLower) || subName.contains(stemLower.take(18))) &&
                                (subName.endsWith(".ar") || subName.endsWith(".ara") || subName.contains("arabic"))
                        }
                    } else null
                    val subPath = arabicSubPath
                        ?: TorrentFileEpisodeMatcher.findMatchingSubtitlePath(file.absolutePath, allPaths)
                    val subUri = subPath?.let { Uri.fromFile(File(it)).toString() }
                    val uriStr = Uri.fromFile(file).toString()
                    results[file.name.lowercase()] = LocalMediaFile(
                        uriString = uriStr,
                        displayName = file.name,
                        relativePath = file.parentFile?.name.orEmpty(),
                        sizeBytes = file.length(),
                        durationMs = 0L,
                        dateAddedSec = file.lastModified() / 1000L,
                        parsed = TorrentFileEpisodeMatcher.parseFilename(file.name),
                        subtitleUriString = subUri
                    )
                    com.aniflow.core.common.platform.PlatformEventBus.shared.emit(
                        com.aniflow.core.common.platform.PlatformEvent.MediaFileDetected(
                            uriString = uriStr,
                            fileName = file.name,
                            sizeBytes = file.length()
                        )
                    )
                }
            }
        }

        // 2. Scan MediaStore.Video.Media when permission is granted (finds 1DM, Flud, LibreTorrent, ADM downloads!)
        if (hasVideoPermission(context)) {
            runCatching {
                val projection = arrayOf(
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.SIZE,
                    MediaStore.Video.Media.DURATION,
                    MediaStore.Video.Media.DATE_ADDED,
                    MediaStore.Video.Media.RELATIVE_PATH
                )
                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    "${MediaStore.Video.Media.SIZE} > ?",
                    arrayOf("500000"),
                    "${MediaStore.Video.Media.DATE_ADDED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                    val relCol = cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)

                    var count = 0
                    while (cursor.moveToNext() && count < 400) {
                        val id = cursor.getLong(idCol)
                        val name = cursor.getString(nameCol) ?: continue
                        if (com.aniflow.core.common.torrent.StorageSafetyGuard.isPartialFile(name) ||
                            com.aniflow.core.common.torrent.StorageSafetyGuard.isDangerousFile(name)
                        ) continue
                        val size = cursor.getLong(sizeCol)
                        val dur = cursor.getLong(durCol)
                        val date = cursor.getLong(dateCol)
                        val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                        val stem = name.substringBeforeLast('.').lowercase()

                        if (!results.containsKey(name.lowercase())) {
                            results[name.lowercase()] = LocalMediaFile(
                                uriString = uri.toString(),
                                displayName = name,
                                relativePath = rel,
                                sizeBytes = size,
                                durationMs = dur,
                                dateAddedSec = date,
                                parsed = TorrentFileEpisodeMatcher.parseFilename(name),
                                subtitleUriString = subtitleFilesByStem[stem]
                            )
                        }
                        count++
                    }
                }
            }
        }

        results.values.sortedByDescending { it.dateAddedSec }
    }

    /**
     * Generates a safe, path-traversal-proof relative destination inside Anime Library:
     * `<Anime Title>/Season <XX>/Episode <YY>.<ext>`
     */
    fun buildOrganizedRelativePath(
        animeTitle: String,
        seasonNumber: Int?,
        episodeNumber: Int?,
        fileName: String
    ): String {
        val ext = fileName.substringAfterLast('.', "mkv").lowercase().ifBlank { "mkv" }
        val safeTitle = com.aniflow.core.common.sanitization.PathSanitizer.sanitizeFilename(animeTitle, "Anime")
        val seasonDir = "Season ${(seasonNumber ?: 1).coerceAtLeast(1).toString().padStart(2, '0')}"
        val epName = if (episodeNumber != null && episodeNumber > 0) {
            "Episode ${episodeNumber.toString().padStart(2, '0')}.$ext"
        } else {
            com.aniflow.core.common.sanitization.PathSanitizer.sanitizeFilename(fileName, "video.$ext")
        }
        return "$safeTitle/$seasonDir/$epName"
    }

    /**
     * Finds a matching sidecar external audio track (.mka/.flac/.aac/.opus/.ac3) in the same directory.
     */
    fun findExternalAudioPath(videoPath: String, siblingPaths: List<String>): String? {
        val audioExts = setOf("mka", "flac", "aac", "opus", "ac3")
        val videoDir = videoPath.substringBeforeLast('/', "")
        val videoStem = videoPath.substringAfterLast('/').substringBeforeLast('.')
        return siblingPaths.firstOrNull { path ->
            val ext = path.substringAfterLast('.', "").lowercase()
            ext in audioExts &&
                path.substringBeforeLast('/', "") == videoDir &&
                path.substringAfterLast('/').substringBeforeLast('.').startsWith(videoStem, ignoreCase = true)
        }
    }

    fun candidateTitlesFor(item: AnimeCatalogItem): List<String> = buildList {
        item.titleEnglish?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (item.titleRomaji.isNotBlank()) add(item.titleRomaji)
        item.titleNative?.takeIf { it.isNotBlank() }?.let { add(it) }
        addAll(item.synonyms.filter { it.isNotBlank() })
    }.distinct()

    fun findVideosForAnime(files: List<LocalMediaFile>, item: AnimeCatalogItem): Map<Int, LocalMediaFile> {
        val titles = candidateTitlesFor(item)
        val matched = mutableMapOf<Int, LocalMediaFile>()
        files.forEach { file ->
            if (TorrentFileEpisodeMatcher.matchTitleScore(file.parsed.cleanTitle, titles) >= 0.55) {
                val ep = file.parsed.episodeNumber ?: 1
                // Prefer higher resolution / larger file if duplicate exists
                val prev = matched[ep]
                if (prev == null || file.sizeBytes > prev.sizeBytes) {
                    matched[ep] = file
                }
            }
        }
        return matched
    }

    fun findNextEpisodeVideo(
        files: List<LocalMediaFile>,
        animeTitle: String,
        currentEpisode: Int
    ): LocalMediaFile? {
        val targetEp = currentEpisode + 1
        return files.firstOrNull { file ->
            file.parsed.episodeNumber == targetEp &&
                TorrentFileEpisodeMatcher.matchTitleScore(file.parsed.cleanTitle, listOf(animeTitle)) >= 0.55
        }
    }
}

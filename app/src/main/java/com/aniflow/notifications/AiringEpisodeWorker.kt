package com.aniflow.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aniflow.MainActivity
import com.aniflow.core.ui.anime.AnimeCatalogRepository
import com.aniflow.core.ui.anime.UserAnimeLibraryStore
import java.util.concurrent.TimeUnit

/**
 * Periodic WorkManager worker checking AniList `airingSchedules` for anime where the user
 * enabled episode notifications, posting real Android notifications when permitted.
 */
class AiringEpisodeWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val store = UserAnimeLibraryStore.getInstance(applicationContext)
        val snap = store.state.value
        if (!snap.profile.notifyNewEpisodesEnabled) return Result.success()
        val followedIds = snap.followedAiringIds
        if (followedIds.isEmpty()) return Result.success()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val nowSec = System.currentTimeMillis() / 1000L
        val fromSec = nowSec - (6 * 3600L)
        val toSec = nowSec + (2 * 3600L)
        val res = AnimeCatalogRepository.fetchAiringSchedule(fromSec, toSec)
        val entries = res.getOrNull() ?: return Result.retry()

        ensureChannel(applicationContext)
        val newlyNotified = mutableListOf<Int>()
        val manager = NotificationManagerCompat.from(applicationContext)
        val launchIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        entries
            .filter { it.anime.anilistId in followedIds && it.scheduleId !in snap.lastNotifiedScheduleIds }
            .forEach { entry ->
                val openAnimeIntent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_OPEN_ANILIST_ID, entry.anime.anilistId)
                }
                val openAnimePi = PendingIntent.getActivity(
                    applicationContext,
                    entry.scheduleId,
                    openAnimeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val searchIntent = Intent(applicationContext, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(MainActivity.EXTRA_SEARCH_NYAA_QUERY, "${entry.anime.displayTitle} ${entry.episode}")
                }
                val searchPi = PendingIntent.getActivity(
                    applicationContext,
                    entry.scheduleId + 100_000,
                    searchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("${entry.anime.displayTitle} — EP ${entry.episode}")
                    .setContentText("New episode airing now • Tap to open or search Nyaa")
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .setContentIntent(openAnimePi)
                    .addAction(
                        android.R.drawable.ic_menu_search,
                        applicationContext.getString(com.aniflow.core.ui.R.string.notif_action_find_nyaa),
                        searchPi
                    )
                    .build()
                runCatching {
                    manager.notify(entry.scheduleId, notification)
                    newlyNotified += entry.scheduleId
                }
            }

        if (newlyNotified.isNotEmpty()) {
            store.markScheduleNotified(newlyNotified)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "nyaaflow_airing_episode_alerts"
        const val CHANNEL_ID = "nyaaflow_airing_episodes"

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val ch = NotificationChannel(
                        CHANNEL_ID,
                        "Airing Episode Alerts",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Notifies when followed anime air a new episode"
                    }
                    nm.createNotificationChannel(ch)
                }
            }
        }

        fun schedule(context: Context) {
            ensureChannel(context)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<AiringEpisodeWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}

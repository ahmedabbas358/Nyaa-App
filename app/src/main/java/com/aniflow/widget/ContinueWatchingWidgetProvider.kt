package com.aniflow.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.aniflow.MainActivity
import com.aniflow.R
import com.aniflow.core.ui.anime.UserAnimeLibraryStore

/**
 * Home-screen Android Widget resuming the user's most recently played episode directly inside NyaaFlow.
 */
class ContinueWatchingWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val latest = UserAnimeLibraryStore.getInstance(context)
            .state.value.playbackProgress
            .maxByOrNull { it.updatedAtMs }

        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_continue_watching)
            views.setTextViewText(
                R.id.cw_widget_header,
                context.getString(com.aniflow.core.ui.R.string.widget_continue_title)
            )
            if (latest == null) {
                views.setTextViewText(
                    R.id.cw_widget_title,
                    context.getString(com.aniflow.core.ui.R.string.widget_continue_empty)
                )
                views.setViewVisibility(R.id.cw_widget_subtitle, View.GONE)
                views.setViewVisibility(R.id.cw_widget_progress, View.GONE)
            } else {
                views.setTextViewText(R.id.cw_widget_title, latest.title)
                val sub = "EP ${latest.episodeNumber} • " +
                    context.getString(com.aniflow.core.ui.R.string.widget_continue_remaining, latest.remainingMinutes)
                views.setTextViewText(R.id.cw_widget_subtitle, sub)
                views.setViewVisibility(R.id.cw_widget_subtitle, View.VISIBLE)
                views.setProgressBar(R.id.cw_widget_progress, 100, (latest.progressFraction * 100).toInt().coerceIn(0, 100), false)
                views.setViewVisibility(R.id.cw_widget_progress, View.VISIBLE)
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                latest?.let { putExtra(MainActivity.EXTRA_RESUME_MEDIA_KEY, it.mediaKey) }
            }
            val pi = PendingIntent.getActivity(
                context,
                7000 + widgetId,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.cw_widget_root, pi)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}

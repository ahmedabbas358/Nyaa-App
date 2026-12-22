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
import com.aniflow.core.common.anime.AnimeListStatus
import com.aniflow.core.ui.anime.UserAnimeLibraryStore

/**
 * Home-screen Android Widget displaying the user's top currently-watching anime & next episodes.
 * Tapping any row opens that anime's detail page directly inside NyaaFlow.
 */
class TodayAiringWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val store = UserAnimeLibraryStore.getInstance(context)
        val watching = store.state.value.allEntriesSorted
            .filter { it.status == AnimeListStatus.WATCHING || it.status == AnimeListStatus.REWATCHING }
            .take(4)

        val rowIds = intArrayOf(
            R.id.widget_row_1,
            R.id.widget_row_2,
            R.id.widget_row_3,
            R.id.widget_row_4
        )

        appWidgetIds.forEach { widgetId ->
            val views = RemoteViews(context.packageName, R.layout.widget_today_airing)
            val rootIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val rootPi = PendingIntent.getActivity(
                context,
                widgetId,
                rootIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, rootPi)
            views.setTextViewText(R.id.widget_header, context.getString(com.aniflow.core.ui.R.string.widget_today_title))
            views.setTextViewText(R.id.widget_empty, context.getString(com.aniflow.core.ui.R.string.widget_today_empty))

            if (watching.isEmpty()) {
                views.setViewVisibility(R.id.widget_empty, View.VISIBLE)
                rowIds.forEach { views.setViewVisibility(it, View.GONE) }
            } else {
                views.setViewVisibility(R.id.widget_empty, View.GONE)
                rowIds.forEachIndexed { idx, rowId ->
                    val entry = watching.getOrNull(idx)
                    if (entry == null) {
                        views.setViewVisibility(rowId, View.GONE)
                    } else {
                        val total = entry.totalEpisodes?.toString() ?: "?"
                        views.setTextViewText(rowId, "▸ ${entry.title}  •  EP ${entry.watchedEpisodes}/$total")
                        views.setViewVisibility(rowId, View.VISIBLE)
                        if (entry.anilistId in 1..999_999_999) {
                            val itemIntent = Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                putExtra(MainActivity.EXTRA_OPEN_ANILIST_ID, entry.anilistId)
                            }
                            val itemPi = PendingIntent.getActivity(
                                context,
                                5000 + widgetId * 10 + idx,
                                itemIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                            )
                            views.setOnClickPendingIntent(rowId, itemPi)
                        }
                    }
                }
            }

            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}

package com.byterdevs.rsswidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
import android.widget.RemoteViews
import android.util.Log
import androidx.core.net.toUri
import com.byterdevs.rsswidget.ThemeUtils.setBgTransparency
import androidx.work.WorkManager
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import java.util.Date
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlin.math.min

class RssWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray
    ) {
        Log.d("RssWidgetProvider", "onUpdate: ids=${appWidgetIds.joinToString()}")
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
            if (context.getWidgetPrefs(appWidgetId).urls.isNotEmpty()) {
                enqueuePeriodicUpdate(context, appWidgetId)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        Log.d("RssWidgetProvider", "onDeleted: ids=${appWidgetIds.joinToString()}")
        for (appWidgetId in appWidgetIds) {
            // Cancel workers
            WorkManager.getInstance(context).cancelUniqueWork("rss_widget_update_$appWidgetId")
            
            // Clear items from DB
            val db = com.byterdevs.rsswidget.room.RssDatabase.getInstance(context)
            val dao = db.rssItemDao()
            @OptIn(DelicateCoroutinesApi::class)
            GlobalScope.launch(Dispatchers.IO) {
                dao.clearItemsForWidget(appWidgetId)
            }

            // Clear preferences
            context.deleteWidgetPrefs(appWidgetId)

            // Clear cached images
            RssWidgetUpdateWorker.clearAllImagesForWidget(context, appWidgetId)

            // Clear logs
            WidgetLogStore.clear(context, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        Log.d("RssWidgetProvider", "onReceive: action=${intent.action}")

        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, RssWidgetProvider::class.java))
            Log.d("RssWidgetProvider", "onReceive: ${intent.action} refreshing widgets ${ids.joinToString()}")
            for (appWidgetId in ids) {
                updateAppWidget(context, appWidgetManager, appWidgetId)
                scheduleWidgetWork(context, appWidgetId)
            }
        } else if (intent.action == "com.byterdevs.rsswidget.ACTION_REFRESH") {
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
            )
            Log.d("RssWidgetProvider", "onReceive: ACTION_REFRESH id=$appWidgetId")
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val prefs = context.getWidgetPrefs(appWidgetId)
                if (prefs.lastError != null || prefs.lastUpdated != 0L) {
                    context.setWidgetPrefs(appWidgetId, prefs.copy(lastError = null, lastUpdated = 0L))
                }
                updateAppWidget(context, AppWidgetManager.getInstance(context), appWidgetId)
                val workRequest = OneTimeWorkRequestBuilder<RssWidgetUpdateWorker>()
                    .addTag("rss_widget_manual_refresh_$appWidgetId")
                    .setInputData(
                        Data.Builder().putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId).putBoolean("hardRefresh", true).build()
                    )
                    .build()
                WorkManager.getInstance(context).enqueue(workRequest)
                enqueuePeriodicUpdate(context, appWidgetId)
                Log.d("RssWidgetProvider", "onReceive: Enqueued worker for refresh")
            }
        } else if (intent.action == ACTION_TOGGLE_BOOKMARKS) {
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
            )
            Log.d("RssWidgetProvider", "onReceive: ACTION_TOGGLE_BOOKMARKS id=$appWidgetId")
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val prefs = context.getWidgetPrefs(appWidgetId)
                val updatedPrefs = prefs.copy(bookmarksOnly = !prefs.bookmarksOnly)
                context.setWidgetPrefs(appWidgetId, updatedPrefs)
                updateAppWidget(context, AppWidgetManager.getInstance(context), appWidgetId)
                AppWidgetManager.getInstance(context).notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_list)
            }
        } else if (intent.action == ACTION_TOGGLE_READ_FILTER) {
            val appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
            )
            Log.d("RssWidgetProvider", "onReceive: ACTION_TOGGLE_READ_FILTER id=$appWidgetId")
            if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val prefs = context.getWidgetPrefs(appWidgetId)
                val nextMode = when (prefs.readFilterMode) {
                    ReadFilterMode.SHOW -> ReadFilterMode.DIM
                    ReadFilterMode.DIM -> ReadFilterMode.HIDE
                    ReadFilterMode.HIDE -> ReadFilterMode.SHOW
                }
                val updatedPrefs = prefs.copy(readFilterMode = nextMode)
                context.setWidgetPrefs(appWidgetId, updatedPrefs)
                updateAppWidget(context, AppWidgetManager.getInstance(context), appWidgetId)
                AppWidgetManager.getInstance(context).notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_list)
            }
        }
    }

    companion object {
        const val ACTION_TOGGLE_READ_FILTER = "com.byterdevs.rsswidget.ACTION_TOGGLE_READ_FILTER"
        const val ACTION_TOGGLE_BOOKMARKS = "com.byterdevs.rsswidget.ACTION_TOGGLE_BOOKMARKS"

        fun updateAppWidget(
            context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int
        ) {
            val prefs = context.getWidgetPrefs(appWidgetId)
            Log.d("RssWidgetProvider", "updateAppWidget: id=$appWidgetId, compact=${prefs.compactMode}, theme=${prefs.themeMode}")
            
            val layoutRes = if (prefs.compactMode) R.layout.widget_rss_compact else R.layout.widget_rss
            Log.d("RssWidgetProvider", "updateAppWidget: layout=${context.resources.getResourceEntryName(layoutRes)}")

            val views = setBgTransparency(
                context,
                RemoteViews(context.packageName, layoutRes),
                R.id.widget_rss,
                prefs.transparency,
                prefs.themeMode,
                prefs.compactMode
            )

            val showHeader = prefs.showHeaderBar
            val titleText = if (prefs.fontFamily.isNotEmpty() && prefs.fontFamily != "sans-serif") {
                android.text.SpannableString(prefs.title).apply {
                    setSpan(
                        android.text.style.TypefaceSpan(prefs.fontFamily),
                        0,
                        length,
                        android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
            } else {
                prefs.title
            }
            views.setTextViewText(R.id.widget_title, titleText)
            if (prefs.titleColor != null) {
                views.setTextColor(R.id.widget_title, prefs.titleColor)
            }
            views.setTextViewTextSize(R.id.widget_title, TypedValue.COMPLEX_UNIT_SP, 16f * prefs.fontScale)
            views.setTextViewTextSize(R.id.empty_text, TypedValue.COMPLEX_UNIT_SP, 16f * prefs.fontScale)
            val emptyText = when {
                prefs.lastError == RssWidgetUpdateWorker.ERROR_BATTERY_SAVER ->
                    context.getString(R.string.feed_load_error_battery_saver)
                prefs.lastError == RssWidgetUpdateWorker.ERROR_BACKGROUND_RESTRICTED ->
                    context.getString(R.string.feed_load_error_background_restricted)
                prefs.lastError != null -> context.getString(R.string.feed_load_error, prefs.lastError)
                prefs.lastUpdated > 0L -> context.getString(R.string.no_articles)
                else -> context.getString(R.string.loading)
            }
            views.setTextViewText(R.id.empty_text, emptyText)

            Log.d("RssWidgetProvider", "updateAppWidget: lastUpdated=${prefs.lastUpdated}")
            if (showHeader && prefs.lastUpdated > 0) {
                val dateStr = DateUtils.formatDate(Date(prefs.lastUpdated), "absolute", prefs.use24HourTime)
                Log.d("RssWidgetProvider", "updateAppWidget: dateStr=$dateStr")
                if (dateStr.isNotEmpty()) {
                    Log.d("RssWidgetProvider", "updateAppWidget: dateStr=$dateStr")
                    views.setTextViewText(R.id.widget_last_updated, "Updated $dateStr")
                    views.setTextViewTextSize(R.id.widget_last_updated, TypedValue.COMPLEX_UNIT_SP, min(13f, 10f * prefs.fontScale))
                    views.setViewVisibility(R.id.widget_last_updated, android.view.View.VISIBLE)
                } else {
                    views.setViewVisibility(R.id.widget_last_updated, android.view.View.GONE)
                }
            } else {
                views.setViewVisibility(R.id.widget_last_updated, android.view.View.GONE)
            }

            views.setViewVisibility(R.id.control_bar, if (showHeader) android.view.View.VISIBLE else android.view.View.GONE)
            views.setViewVisibility(R.id.widget_title, if (showHeader) android.view.View.VISIBLE else android.view.View.GONE)
            views.setViewVisibility(R.id.header_divider, if (showHeader) android.view.View.VISIBLE else android.view.View.GONE)
            views.setViewVisibility(R.id.btn_refresh, if (showHeader && prefs.showRefreshButton) android.view.View.VISIBLE else android.view.View.GONE)

            val intent = Intent(context, RssRemoteViewsService::class.java)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            intent.data = intent.toUri(Intent.URI_INTENT_SCHEME).toUri()
            views.setRemoteAdapter(R.id.widget_list, intent)
            views.setEmptyView(R.id.widget_list, R.id.empty_text)

            // Set up click and refresh intents
            val clickIntent = Intent(context, BrowserLauncherActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                clickIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.widget_list, pendingIntent)

            val refreshIntent = Intent(context, RssWidgetProvider::class.java).apply {
                action = "com.byterdevs.rsswidget.ACTION_REFRESH"
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val refreshPendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_refresh, refreshPendingIntent)

            views.setImageViewResource(
                R.id.btn_bookmarks,
                if (prefs.bookmarksOnly) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline
            )
            views.setContentDescription(
                R.id.btn_bookmarks,
                context.getString(if (prefs.bookmarksOnly) R.string.bookmarks_show else R.string.bookmarks_hide)
            )
            views.setViewVisibility(
                R.id.btn_bookmarks,
                if (showHeader) android.view.View.VISIBLE else android.view.View.GONE
            )
            val bookmarksIntent = Intent(context, RssWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_BOOKMARKS
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val bookmarksPendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId + 300000,
                bookmarksIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_bookmarks, bookmarksPendingIntent)

            val (readFilterIcon, readFilterDesc) = when (prefs.readFilterMode) {
                ReadFilterMode.SHOW -> Pair(R.drawable.ic_read_show, R.string.read_filter_show)
                ReadFilterMode.DIM -> Pair(R.drawable.ic_read_dim, R.string.read_filter_dim)
                ReadFilterMode.HIDE -> Pair(R.drawable.ic_read_hide, R.string.read_filter_hide)
            }
            views.setImageViewResource(R.id.btn_read_filter, readFilterIcon)
            views.setContentDescription(R.id.btn_read_filter, context.getString(readFilterDesc))
            views.setViewVisibility(R.id.btn_read_filter, if (showHeader) android.view.View.VISIBLE else android.view.View.GONE)
            val readFilterAlpha = if (prefs.readFilterMode == ReadFilterMode.DIM) 90 else 255
            views.setInt(R.id.btn_read_filter, "setImageAlpha", readFilterAlpha)

            val readFilterIntent = Intent(context, RssWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE_READ_FILTER
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val readFilterPendingIntent = PendingIntent.getBroadcast(
                context,
                appWidgetId + 200000,
                readFilterIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_read_filter, readFilterPendingIntent)

            val settingsIntent = Intent(context, RssWidgetConfigureActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val settingsPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId + 20000,
                settingsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_settings, settingsPendingIntent)

            views.setViewVisibility(R.id.btn_debug, if (showHeader && prefs.enableLogs) android.view.View.VISIBLE else android.view.View.GONE)
            val logsIntent = Intent(context, RssWidgetLogsActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val logsPendingIntent = PendingIntent.getActivity(
                context,
                appWidgetId + 400000,
                logsIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setOnClickPendingIntent(R.id.btn_debug, logsPendingIntent)

            ThemeUtils.applyThemeToWidget(context, views, prefs.themeMode)

            Log.d("RssWidgetProvider", "updateAppWidget: updating widget")
            appWidgetManager.updateAppWidget(appWidgetId, views)

            Thread.sleep(150)

            Log.d("RssWidgetProvider", "updateAppWidget: notifying data change")
            appWidgetManager.notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_list)
        }

        private fun scheduleWidgetWork(context: Context, appWidgetId: Int) {
            val prefs = context.getWidgetPrefs(appWidgetId)
            if (prefs.urls.isEmpty()) return
            enqueuePeriodicUpdate(context, appWidgetId)
            enqueueImmediateRefresh(context, appWidgetId)
        }

        private fun enqueueImmediateRefresh(context: Context, appWidgetId: Int) {
            val workRequest = OneTimeWorkRequestBuilder<RssWidgetUpdateWorker>()
                .addTag("rss_widget_immediate_refresh_$appWidgetId")
                .setInputData(
                    Data.Builder()
                        .putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                        .putBoolean("hardRefresh", false)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "rss_widget_immediate_refresh_$appWidgetId",
                ExistingWorkPolicy.KEEP,
                workRequest
            )
        }

        private fun enqueuePeriodicUpdate(context: Context, appWidgetId: Int) {
            val prefs = context.getWidgetPrefs(appWidgetId)
            if (prefs.updateInterval == 0) {
                WorkManager.getInstance(context).cancelUniqueWork("rss_widget_update_$appWidgetId")
                return
            }

            val workRequest = PeriodicWorkRequestBuilder<RssWidgetUpdateWorker>(
                prefs.updateInterval.toLong(), TimeUnit.MINUTES
            ).addTag("rss_widget_update_$appWidgetId").setInputData(
                Data.Builder().putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId).build()
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "rss_widget_update_$appWidgetId", ExistingPeriodicWorkPolicy.UPDATE, workRequest
            )
        }
    }

}

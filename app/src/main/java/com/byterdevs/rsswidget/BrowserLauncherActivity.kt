package com.byterdevs.rsswidget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import android.util.Log
import android.view.WindowManager
import android.graphics.Color
import com.byterdevs.rsswidget.webview.BottomSheetWebView
import androidx.core.net.toUri
import androidx.core.graphics.drawable.toDrawable

class BrowserLauncherActivity : AppCompatActivity() {
    private fun isWebLink(link: String): Boolean {
        val uri = link.toUri()
        return (uri.scheme == "https" || uri.scheme == "http") && !uri.host.isNullOrBlank()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val widgetPrefs = applicationContext.getWidgetPrefs(widgetId)
            delegate.localNightMode = when (widgetPrefs.themeMode) {
                ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
                ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        }
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        window.decorView.setBackgroundColor(Color.TRANSPARENT)
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        supportActionBar?.hide()
        Log.d("RssWidgetProvider", "BrowserLauncherActivity onCreate called.")
        val link = intent.getStringExtra("EXTRA_LINK")
        if (link.isNullOrEmpty()) return

        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        if(appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        ReadItemsStore.markRead(this, appWidgetId, link)
        val prefs = applicationContext.getWidgetPrefs(appWidgetId)
        if (prefs.readFilterMode != ReadFilterMode.SHOW) {
            AppWidgetManager.getInstance(this).notifyAppWidgetViewDataChanged(appWidgetId, R.id.widget_list)
        }
        val readerType = prefs.readerType

        when (readerType) {
            ReaderType.INTERNAL -> openInternal(appWidgetId, link, false)
            ReaderType.READER -> openInternal(appWidgetId, link, true)
            ReaderType.EXTERNAL -> openExternal(appWidgetId, link)
        }
    }

    fun openInternal(appWidgetId: Int, link: String, readerable: Boolean) {
        // This exported activity can also receive URLs from outside the widget.
        if (!isWebLink(link)) {
            finish()
            return
        }
        val date = if (intent.hasExtra("EXTRA_DATE")) intent.getLongExtra("EXTRA_DATE", 0L) else null
        val bookmark = Bookmark(
            title = intent.getStringExtra("EXTRA_TITLE") ?: link,
            link = link,
            description = intent.getStringExtra("EXTRA_DESCRIPTION").orEmpty(),
            source = intent.getStringExtra("EXTRA_SOURCE").orEmpty(),
            date = date,
            image = intent.getStringExtra("EXTRA_IMAGE"),
            feedUrl = intent.getStringExtra("EXTRA_FEED_URL").orEmpty()
        )
        val bottomSheetWebView = BottomSheetWebView(this, this, readerable, bookmark, appWidgetId)
        bottomSheetWebView.showWithUrl(link)
    }

    fun openExternal(appWidgetId: Int, link: String) {
        Log.d("RssWidgetProvider", "Received link extra: $link")

        if (link.isNotEmpty()) {

            val browserIntent = Intent(Intent.ACTION_VIEW, link.toUri())
            browserIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                Log.d("RssWidgetProvider", "Attempting to start browser with link: $link")
                startActivity(browserIntent)
            } catch (e: Exception) {
                Log.e("RssWidgetProvider", "Failed to start browser", e)
            }
        }

        finish()
    }
}

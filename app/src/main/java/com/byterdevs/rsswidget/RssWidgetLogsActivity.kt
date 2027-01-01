package com.byterdevs.rsswidget

import android.appwidget.AppWidgetManager
import android.graphics.Color
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class RssWidgetLogsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val widgetPrefs = applicationContext.getWidgetPrefs(widgetId)
            delegate.localNightMode = when (widgetPrefs.themeMode) {
                ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                ThemeMode.DARK -> AppCompatDelegate.MODE_NIGHT_YES
                ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        }
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_rss_widget_logs)

        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val logsView = findViewById<TextView>(R.id.logs_text)
        val titleView = findViewById<TextView>(R.id.logs_title)

        titleView.text = getString(R.string.widget_logs_title)

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            logsView.text = getString(R.string.widget_logs_empty)
            return
        }

        val entries = WidgetLogStore.get(applicationContext, appWidgetId)
        if (entries.isEmpty()) {
            logsView.text = getString(R.string.widget_logs_empty)
            return
        }

        val formatter = SimpleDateFormat("HH:mm:ss", Locale.US)
        val builder = SpannableStringBuilder()
        entries.forEachIndexed { index, entry ->
            val line = "${formatter.format(Date(entry.timestamp))}  ${entry.level.name.padEnd(5)}  ${entry.message}"
            val start = builder.length
            builder.append(line)
            val color = when (entry.level) {
                WidgetLogLevel.ERROR -> Color.parseColor("#EF5350")
                WidgetLogLevel.WARN -> Color.parseColor("#FFB74D")
                WidgetLogLevel.INFO -> Color.parseColor("#9E9E9E")
            }
            builder.setSpan(
                ForegroundColorSpan(color),
                start,
                builder.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            if (index < entries.lastIndex) builder.append("\n")
        }
        logsView.text = builder
        logsView.setTextIsSelectable(true)
    }
}

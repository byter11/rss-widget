package com.byterdevs.rsswidget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class WidgetLogLevel {
    INFO,
    WARN,
    ERROR
}

data class WidgetLogEntry(
    val timestamp: Long,
    val level: WidgetLogLevel,
    val message: String
)

object WidgetLogStore {
    private const val PREFS_NAME = "com.byterdevs.rsswidget.WidgetLogs"
    private const val MAX_ENTRIES = 200

    @Synchronized
    fun info(context: Context, appWidgetId: Int, message: String) {
        add(context, appWidgetId, WidgetLogLevel.INFO, message)
    }

    @Synchronized
    fun warn(context: Context, appWidgetId: Int, message: String) {
        add(context, appWidgetId, WidgetLogLevel.WARN, message)
    }

    @Synchronized
    fun error(context: Context, appWidgetId: Int, message: String) {
        add(context, appWidgetId, WidgetLogLevel.ERROR, message)
    }

    @Synchronized
    private fun add(context: Context, appWidgetId: Int, level: WidgetLogLevel, message: String) {
        val entries = get(context, appWidgetId).toMutableList()
        entries.add(
            WidgetLogEntry(
                timestamp = System.currentTimeMillis(),
                level = level,
                message = message.take(2000)
            )
        )
        while (entries.size > MAX_ENTRIES) {
            entries.removeAt(0)
        }
        save(context, appWidgetId, entries)
    }

    @Synchronized
    fun get(context: Context, appWidgetId: Int): List<WidgetLogEntry> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(key(appWidgetId), null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val level = runCatching {
                        WidgetLogLevel.valueOf(obj.optString("level", "INFO"))
                    }.getOrDefault(WidgetLogLevel.INFO)
                    add(
                        WidgetLogEntry(
                            timestamp = obj.optLong("timestamp", 0L),
                            level = level,
                            message = obj.optString("message", "")
                        )
                    )
                }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun clear(context: Context, appWidgetId: Int) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(key(appWidgetId))
            .apply()
    }

    private fun save(context: Context, appWidgetId: Int, entries: List<WidgetLogEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject().apply {
                    put("timestamp", entry.timestamp)
                    put("level", entry.level.name)
                    put("message", entry.message)
                }
            )
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key(appWidgetId), array.toString())
            .apply()
    }

    private fun key(appWidgetId: Int): String = "logs_$appWidgetId"
}

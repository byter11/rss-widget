package com.byterdevs.rsswidget

import org.json.JSONArray
import org.json.JSONObject

data class FeedBackup(
    val title: String,
    val urls: List<String>,
    val feedColors: Map<String, Int?>,
    val settings: WidgetPrefs? = null,
    val bookmarks: List<Bookmark>? = null
)

object FeedBackupManager {
    private const val VERSION = 2

    fun toJson(prefs: WidgetPrefs, bookmarks: List<Bookmark>): String {
        val root = JSONObject().apply {
            put("version", VERSION)
            put("title", prefs.title)
            put("feeds", JSONArray().apply { prefs.urls.forEach { put(it) } })
            put("colors", JSONObject().apply {
                prefs.feedColors.forEach { (url, color) -> if (color != null) put(url, color) }
            })
            put("settings", settingsToJson(prefs))
            put("bookmarks", BookmarkStore.toJsonArray(bookmarks))
        }
        return root.toString(2)
    }

    fun fromJson(json: String): FeedBackup {
        val root = JSONObject(json)
        val feedsArray = root.optJSONArray("feeds") ?: JSONArray()
        val urls = buildList {
            for (i in 0 until feedsArray.length()) {
                val url = feedsArray.optString(i).trim()
                if (url.isNotEmpty()) add(url)
            }
        }.distinct()
        if (urls.isEmpty()) {
            throw IllegalArgumentException("Backup does not contain any feeds")
        }
        val colorsObject = root.optJSONObject("colors") ?: JSONObject()
        val colors = buildMap<String, Int?> {
            urls.forEach { url ->
                if (colorsObject.has(url)) {
                    put(url, colorsObject.optInt(url))
                }
            }
        }
        val title = root.optString("title", "HomeFeed")
        val settings = root.optJSONObject("settings")?.let {
            settingsFromJson(it, title, urls, colors)
        }
        val bookmarks = root.optJSONArray("bookmarks")?.let {
            BookmarkStore.fromJsonArray(it)
        }
        return FeedBackup(
            title = title,
            urls = urls,
            feedColors = colors,
            settings = settings,
            bookmarks = bookmarks
        )
    }

    private fun settingsToJson(prefs: WidgetPrefs): JSONObject {
        return JSONObject().apply {
            put("maxItems", prefs.maxItems)
            put("showDescription", prefs.showDescription)
            put("showImages", prefs.showImages)
            put("imageOnRight", prefs.imageOnRight)
            put("descriptionLength", prefs.descriptionLength)
            put("transparency", prefs.transparency.toDouble())
            put("fontScale", prefs.fontScale.toDouble())
            put("showSource", prefs.showSource)
            put("dateFormat", prefs.dateFormat)
            put("use24HourTime", prefs.use24HourTime)
            put("boldTitles", prefs.boldTitles)
            put("useFeedTitleAsSource", prefs.useFeedTitleAsSource)
            put("updateInterval", prefs.updateInterval)
            put("dimReadItems", prefs.dimReadItems)
            put("readerType", prefs.readerType.name)
            put("showHeaderBar", prefs.showHeaderBar)
            put("themeMode", prefs.themeMode.name)
            put("compactMode", prefs.compactMode)
            put("fontFamily", prefs.fontFamily)
            put("titleColor", prefs.titleColor ?: JSONObject.NULL)
            put("descColor", prefs.descColor ?: JSONObject.NULL)
            put("showRefreshButton", prefs.showRefreshButton)
            put("readFilterMode", prefs.readFilterMode.name)
            put("activeHoursStart", prefs.activeHoursStart)
            put("activeHoursEnd", prefs.activeHoursEnd)
            put("bookmarksOnly", prefs.bookmarksOnly)
            put("enableLogs", prefs.enableLogs)
        }
    }

    private fun settingsFromJson(
        obj: JSONObject,
        title: String,
        urls: List<String>,
        feedColors: Map<String, Int?>
    ): WidgetPrefs {
        val readFilterMode = enumOrNull<ReadFilterMode>(
            obj.optString("readFilterMode"),
            if (obj.optBoolean("dimReadItems", false)) ReadFilterMode.DIM else ReadFilterMode.SHOW
        )
        return WidgetPrefs(
            urls = urls.toSet(),
            title = title,
            maxItems = obj.optInt("maxItems", 20),
            showDescription = obj.optBoolean("showDescription", false),
            showImages = obj.optBoolean("showImages", false),
            imageOnRight = obj.optBoolean("imageOnRight", false),
            descriptionLength = obj.optInt("descriptionLength", -1),
            transparency = obj.optDouble("transparency", 100.0).toFloat(),
            fontScale = obj.optDouble("fontScale", 1.0).toFloat(),
            showSource = obj.optBoolean("showSource", urls.size > 1),
            dateFormat = obj.optString("dateFormat", "relative").ifBlank { "relative" },
            use24HourTime = obj.optBoolean("use24HourTime", false),
            boldTitles = obj.optBoolean("boldTitles", true),
            useFeedTitleAsSource = obj.optBoolean("useFeedTitleAsSource", false),
            updateInterval = obj.optInt("updateInterval", 30),
            dimReadItems = obj.optBoolean("dimReadItems", readFilterMode == ReadFilterMode.DIM),
            readerType = enumOrNull(obj.optString("readerType"), ReaderType.INTERNAL),
            showHeaderBar = obj.optBoolean("showHeaderBar", true),
            themeMode = enumOrNull(obj.optString("themeMode"), ThemeMode.SYSTEM),
            compactMode = obj.optBoolean("compactMode", false),
            lastUpdated = 0L,
            feedColors = feedColors,
            fontFamily = obj.optString("fontFamily", "sans-serif").ifBlank { "sans-serif" },
            titleColor = nullableInt(obj, "titleColor"),
            descColor = nullableInt(obj, "descColor"),
            showRefreshButton = obj.optBoolean("showRefreshButton", true),
            readFilterMode = readFilterMode,
            activeHoursStart = obj.optInt("activeHoursStart", -1),
            activeHoursEnd = obj.optInt("activeHoursEnd", -1),
            lastError = null,
            bookmarksOnly = obj.optBoolean("bookmarksOnly", false),
            enableLogs = obj.optBoolean("enableLogs", true)
        )
    }

    private fun nullableInt(obj: JSONObject, key: String): Int? {
        return if (obj.has(key) && !obj.isNull(key)) obj.optInt(key) else null
    }

    private inline fun <reified T : Enum<T>> enumOrNull(value: String?, default: T): T {
        if (value.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(value) }.getOrDefault(default)
    }
}

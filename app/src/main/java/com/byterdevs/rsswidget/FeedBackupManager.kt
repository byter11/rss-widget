package com.byterdevs.rsswidget

import org.json.JSONArray
import org.json.JSONObject

data class FeedBackup(
    val title: String,
    val urls: List<String>,
    val feedColors: Map<String, Int?>
)

object FeedBackupManager {
    private const val VERSION = 1

    fun toJson(title: String, urls: Collection<String>, feedColors: Map<String, Int?>): String {
        val root = JSONObject().apply {
            put("version", VERSION)
            put("title", title)
            put("feeds", JSONArray().apply { urls.forEach { put(it) } })
            put("colors", JSONObject().apply {
                feedColors.forEach { (url, color) -> if (color != null) put(url, color) }
            })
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
        return FeedBackup(
            title = root.optString("title", "HomeFeed"),
            urls = urls,
            feedColors = colors
        )
    }
}

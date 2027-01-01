package com.byterdevs.rsswidget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Bookmark(
    val title: String,
    val link: String,
    val description: String = "",
    val source: String = "",
    val date: Long? = null,
    val image: String? = null,
    val feedUrl: String = ""
)

object BookmarkStore {
    private const val PREFS_NAME = "com.byterdevs.rsswidget.Bookmarks"
    private const val KEY_BOOKMARKS = "bookmarks"
    private const val KEY_TITLE = "title"
    private const val KEY_LINK = "link"
    private const val KEY_DESCRIPTION = "description"
    private const val KEY_SOURCE = "source"
    private const val KEY_DATE = "date"
    private const val KEY_IMAGE = "image"
    private const val KEY_FEED_URL = "feedUrl"

    fun getBookmarks(context: Context): List<Bookmark> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return try {
            fromJsonArray(JSONArray(raw))
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun isBookmarked(context: Context, link: String): Boolean {
        return getBookmarks(context).any { it.link == link }
    }

    fun toggle(context: Context, bookmark: Bookmark): Boolean {
        val bookmarks = getBookmarks(context).toMutableList()
        val existingIndex = bookmarks.indexOfFirst { it.link == bookmark.link }
        val isNowBookmarked = if (existingIndex >= 0) {
            bookmarks.removeAt(existingIndex)
            false
        } else {
            bookmarks.add(0, bookmark)
            true
        }
        save(context, bookmarks)
        return isNowBookmarked
    }

    fun replaceAll(context: Context, bookmarks: List<Bookmark>) {
        save(context, bookmarks.distinctBy { it.link })
    }

    internal fun toJsonArray(bookmarks: List<Bookmark>): JSONArray {
        val array = JSONArray()
        bookmarks.forEach { bookmark ->
            array.put(
                JSONObject().apply {
                    put(KEY_TITLE, bookmark.title)
                    put(KEY_LINK, bookmark.link)
                    put(KEY_DESCRIPTION, bookmark.description)
                    put(KEY_SOURCE, bookmark.source)
                    put(KEY_DATE, bookmark.date ?: JSONObject.NULL)
                    put(KEY_IMAGE, bookmark.image ?: JSONObject.NULL)
                    put(KEY_FEED_URL, bookmark.feedUrl)
                }
            )
        }
        return array
    }

    internal fun fromJsonArray(array: JSONArray): List<Bookmark> {
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val link = item.optString(KEY_LINK)
                if (link.isBlank()) continue
                add(
                    Bookmark(
                        title = item.optString(KEY_TITLE),
                        link = link,
                        description = item.optString(KEY_DESCRIPTION),
                        source = item.optString(KEY_SOURCE),
                        date = if (item.has(KEY_DATE) && !item.isNull(KEY_DATE)) item.optLong(KEY_DATE) else null,
                        image = if (item.has(KEY_IMAGE) && !item.isNull(KEY_IMAGE)) {
                            item.optString(KEY_IMAGE).takeIf { it.isNotBlank() }
                        } else null,
                        feedUrl = item.optString(KEY_FEED_URL)
                    )
                )
            }
        }
    }

    private fun save(context: Context, bookmarks: List<Bookmark>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_BOOKMARKS, toJsonArray(bookmarks).toString())
            .apply()
    }
}

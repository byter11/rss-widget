package com.byterdevs.rsswidget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Parcelable
import android.util.Log
import android.util.TypedValue
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import android.content.pm.PackageManager
import com.byterdevs.rsswidget.ThemeUtils.getThemedContextForWidget
import com.byterdevs.rsswidget.ThemeUtils.setBgTransparency
import kotlinx.parcelize.Parcelize
import com.byterdevs.rsswidget.widget.WidgetThumbnailProvider
import com.byterdevs.rsswidget.room.RssDatabase
import java.io.File
import java.util.Date
import kotlinx.coroutines.*

@ColorInt
fun Context.getColorResCompat(@AttrRes id: Int): Int {
    val resolvedAttr = TypedValue()
    this.theme.resolveAttribute(id, resolvedAttr, true)
    val colorRes = resolvedAttr.run { if (resourceId != 0) resourceId else data }
    return ContextCompat.getColor(this, colorRes)
}

private fun applyFont(text: CharSequence, fontFamily: String): CharSequence {
    if (fontFamily.isEmpty() || fontFamily == "sans-serif") return text
    return android.text.SpannableString(text).apply {
        setSpan(
            android.text.style.TypefaceSpan(fontFamily),
            0,
            length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }
}

private fun applyTitleFont(text: String, fontFamily: String, bold: Boolean): CharSequence {
    val spannable = android.text.SpannableString(text)
    if (fontFamily.isNotEmpty() && fontFamily != "sans-serif" && text.isNotEmpty()) {
        spannable.setSpan(
            android.text.style.TypefaceSpan(fontFamily),
            0,
            text.length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }
    if (bold && text.isNotEmpty()) {
        spannable.setSpan(
            android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
            0,
            text.length,
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        )
    }
    return spannable
}

class RssRemoteViewsFactory(
    private val context: Context,
    private val appWidgetId: Int
) : RemoteViewsService.RemoteViewsFactory {
    private var items = mutableListOf<RssItem>()
    private lateinit var prefs: WidgetPrefs
    private var error: Boolean = false
    private var isRefreshing = false
    private val refreshLock = Any()

    override fun onCreate() {
        prefs = context.getWidgetPrefs(appWidgetId)
    }

    fun loadItems() = runBlocking {
        val db = com.byterdevs.rsswidget.room.RssDatabase.getInstance(context)
        val dao = db.rssItemDao()
        try {
            val loadedItems = if (prefs.bookmarksOnly) {
                val bookmarks = BookmarkStore.getBookmarks(context).map { bookmark ->
                    RssItem(
                        title = bookmark.title.ifBlank { bookmark.link },
                        description = bookmark.description,
                        link = bookmark.link,
                        date = bookmark.date?.let { d -> Date(d) },
                        source = bookmark.source,
                        image = bookmark.image,
                        feedUrl = bookmark.feedUrl
                    )
                }
                val filteredBookmarks = if (prefs.readFilterMode == ReadFilterMode.HIDE) {
                    bookmarks.filter { !ReadItemsStore.isRead(context, appWidgetId, it.link) }
                } else {
                    bookmarks
                }
                if (filteredBookmarks.isEmpty()) {
                    listOf(RssItem(title = context.getString(R.string.no_bookmarks), description = "", link = ""))
                } else {
                    filteredBookmarks
                }
            } else {
                val entities = dao.getItemsForWidget(appWidgetId)
                val filteredEntities = if (prefs.readFilterMode == ReadFilterMode.HIDE) {
                    entities.filter { !ReadItemsStore.isRead(context, appWidgetId, it.link) }
                } else {
                    entities
                }
                filteredEntities.map {
                    RssItem(
                        title = it.title,
                        description = it.description,
                        link = it.link,
                        date = it.date?.let { d -> Date(d) },
                        source = it.source,
                        image = it.image,
                        feedUrl = it.feedUrl
                    )
                }
            }
            withContext(Dispatchers.Main) {
                Log.d("RssRemoteViewsFactory", "Loaded ${loadedItems.size} items")
                items.clear()
                items.addAll(loadedItems)
            }
        } catch (e: Exception) {
            Log.e("RssRemoteViewsFactory", "Failed to load items from DB", e)
            withContext(Dispatchers.Main) {
                error = true
                items.clear()
                items.add(RssItem("Failed to load RSS feed", "Verify the URL and add the widget again.", ""))
            }
        } finally {
            isRefreshing = false
        }
    }

    override fun onDataSetChanged() {
        Log.d("RssRemoteViewsFactory", "onDataSetChanged start: id=$appWidgetId")
        synchronized(refreshLock) {
            if (isRefreshing) {
                Log.d("RssRemoteViewsFactory", "Refresh already in progress, ignoring this request.")
                return
            }
            isRefreshing = true
        }
        prefs = context.getWidgetPrefs(appWidgetId)
        Log.d("RssRemoteViewsFactory", "onDataSetChanged: prefs reloaded, compact=${prefs.compactMode}")
        error = false

        loadItems()
    }

    override fun getCount(): Int {
        Log.d("RssRemoteViewsFactory", "getCount: ${items.size}")
        return items.size
    }

    override fun getViewTypeCount(): Int = 3

    override fun getViewAt(position: Int): RemoteViews {
        if (position >= items.size) return getLoadingView()
        Log.d("RssRemoteViewsFactory", "getViewAt: pos=$position, compact=${prefs.compactMode}")
        val item = items[position]
        if (item.link.isBlank()) {
            val placeholder = RemoteViews(context.packageName, if (prefs.compactMode) R.layout.widget_rss_item_compact else R.layout.widget_rss_item)
            placeholder.setTextViewText(R.id.item_title, item.title)
            placeholder.setTextColor(R.id.item_title, prefs.titleColor ?: getThemedContextForWidget(context, prefs.themeMode).getColorResCompat(android.R.attr.colorForeground))
            placeholder.setViewVisibility(R.id.item_description, android.view.View.GONE)
            placeholder.setViewVisibility(R.id.item_image, android.view.View.GONE)
            placeholder.setViewVisibility(R.id.item_date, android.view.View.GONE)
            placeholder.setViewVisibility(R.id.item_source, android.view.View.GONE)
            placeholder.setViewVisibility(R.id.item_color_bar, android.view.View.GONE)
            return placeholder
        }
        val layoutRes = if (prefs.compactMode) {
            if (prefs.imageOnRight) R.layout.widget_rss_item_compact_right else R.layout.widget_rss_item_compact
        } else {
            R.layout.widget_rss_item
        }
        val views = RemoteViews(context.packageName, layoutRes)
        
        val themedContext = getThemedContextForWidget(context, prefs.themeMode)
        val colorTitle = themedContext.getColorResCompat(android.R.attr.colorForeground)
        val colorDesc = themedContext.getColorResCompat(android.R.attr.textColorPrimary)
        val colorSecondary = themedContext.getColorResCompat(android.R.attr.colorSecondary)
        val colorTextSecondary = themedContext.getColorResCompat(android.R.attr.textColorSecondary)

        views.setTextViewText(R.id.item_title, applyTitleFont(item.title, prefs.fontFamily, prefs.boldTitles))
        views.setTextColor(R.id.item_title, prefs.titleColor ?: colorTitle)
        
        val titleSize = if (prefs.compactMode) 13f else 15f
        views.setTextViewTextSize(R.id.item_title, TypedValue.COMPLEX_UNIT_SP, titleSize * prefs.fontScale)

        if((prefs.showDescription || error) && item.description.isNotEmpty()) {
            views.setViewVisibility(R.id.item_description, android.view.View.VISIBLE)
            views.setTextViewText(R.id.item_description, applyFont(item.description, prefs.fontFamily))
            views.setTextColor(R.id.item_description, prefs.descColor ?: colorDesc)
            
            val descSize = if (prefs.compactMode) 11f else 12f
            views.setTextViewTextSize(R.id.item_description, TypedValue.COMPLEX_UNIT_SP, descSize * prefs.fontScale)
        } else {
            views.setViewVisibility(R.id.item_description, android.view.View.GONE)
        }

        // Show image if available
        if (!item.image.isNullOrEmpty()) {
            views.setViewVisibility(R.id.item_image, android.view.View.VISIBLE)
            try {
                if (item.image.startsWith("content://")) {
                    views.setImageViewUri(R.id.item_image, item.image.toUri())
                } else {
                    val file = File(item.image)
                    if (file.exists()) {
                        val uri = WidgetThumbnailProvider.uriFor(context, file.name)
                        views.setImageViewUri(R.id.item_image, uri)
                    } else {
                        views.setViewVisibility(R.id.item_image, android.view.View.GONE)
                    }
                }
            } catch (e: Exception) {
                Log.e("RssRemoteViewsFactory", "Failed to set image URI for ${item.image}", e)
                views.setViewVisibility(R.id.item_image, android.view.View.GONE)
            }
        } else {
            views.setViewVisibility(R.id.item_image, android.view.View.GONE)
        }

        val formattedDate = DateUtils.formatDate(item.date, prefs.dateFormat, prefs.use24HourTime)
        if (formattedDate.isNotEmpty()) {
            views.setViewVisibility(R.id.item_date, android.view.View.VISIBLE)
            views.setTextViewText(R.id.item_date, applyFont(formattedDate, prefs.fontFamily))
            views.setTextColor(R.id.item_date, colorSecondary)
            
            val dateSize = if (prefs.compactMode) 9f else 10f
            views.setTextViewTextSize(R.id.item_date, TypedValue.COMPLEX_UNIT_SP, dateSize * prefs.fontScale)
        } else {
            views.setViewVisibility(R.id.item_date, android.view.View.GONE)
        }
        
        if (prefs.showSource && item.source.isNotEmpty()) {
            views.setViewVisibility(R.id.item_source, android.view.View.VISIBLE)
            views.setTextViewText(R.id.item_source, applyFont(item.source, prefs.fontFamily))
            views.setTextColor(R.id.item_source, colorTextSecondary)
            
            val sourceSize = if (prefs.compactMode) 10f else 12f
            views.setTextViewTextSize(R.id.item_source, TypedValue.COMPLEX_UNIT_SP, sourceSize * prefs.fontScale)
        } else {
            views.setViewVisibility(R.id.item_source, android.view.View.GONE)
        }

        val color = prefs.feedColors[item.feedUrl]
        if (color != null) {
            views.setViewVisibility(R.id.item_color_bar, android.view.View.VISIBLE)
            views.setInt(R.id.item_color_bar, "setBackgroundColor", color)
        } else {
            views.setViewVisibility(R.id.item_color_bar, android.view.View.GONE)
        }

        if (prefs.readFilterMode == ReadFilterMode.DIM) {
            val isRead = ReadItemsStore.isRead(context, appWidgetId, item.link)
            if (isRead) {
                val dimColor = context.getColor(com.google.android.material.R.color.material_dynamic_neutral50)
                views.setTextColor(R.id.item_title, dimColor)
                views.setTextColor(R.id.item_description, dimColor)
                views.setTextColor(R.id.item_date, dimColor)
                views.setTextColor(R.id.item_source, dimColor)
            }
        }

        val fillInIntent = Intent()
        fillInIntent.data = item.link.toUri()
        fillInIntent.putExtra("EXTRA_LINK", item.link)
        fillInIntent.putExtra("EXTRA_TITLE", item.title)
        fillInIntent.putExtra("EXTRA_DESCRIPTION", item.description)
        fillInIntent.putExtra("EXTRA_SOURCE", item.source)
        fillInIntent.putExtra("EXTRA_FEED_URL", item.feedUrl)
        fillInIntent.putExtra("EXTRA_IMAGE", item.image)
        item.date?.let { fillInIntent.putExtra("EXTRA_DATE", it.time) }
        fillInIntent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        views.setOnClickFillInIntent(R.id.item_title, fillInIntent)
        views.setOnClickFillInIntent(R.id.item_description, fillInIntent)
        views.setOnClickFillInIntent(R.id.item_date, fillInIntent)
        views.setOnClickFillInIntent(R.id.widget_rss_item, fillInIntent)

        return views
    }

    override fun getLoadingView(): RemoteViews {
        return setBgTransparency(context, RemoteViews(context.packageName, R.layout.widget_rss_loading), R.id.widget_rss_loading, prefs.transparency, prefs.themeMode)
    }

    override fun getItemId(position: Int): Long = position.toLong()
    override fun hasStableIds(): Boolean = true
    override fun onDestroy() {
        items.clear()
    }

    @Parcelize
    data class RssItem(
        val title: String,
        val description: String,
        val link: String,
        val date: Date? = null,
        val source: String = "",
        val image: String? = null,
        val feedUrl: String = ""
    ): Parcelable
}

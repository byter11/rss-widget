package com.byterdevs.rsswidget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedBackupManagerTest {

    private fun samplePrefs(): WidgetPrefs = WidgetPrefs(
        urls = setOf("https://example.com/feed.xml", "https://example.org/rss"),
        title = "My HomeFeed",
        maxItems = 42,
        showDescription = true,
        showImages = true,
        imageOnRight = true,
        descriptionLength = 120,
        transparency = 60f,
        fontScale = 1.3f,
        showSource = true,
        dateFormat = "absolute",
        use24HourTime = true,
        boldTitles = false,
        useFeedTitleAsSource = true,
        updateInterval = 60,
        dimReadItems = true,
        readerType = ReaderType.READER,
        showHeaderBar = true,
        themeMode = ThemeMode.DARK,
        compactMode = true,
        lastUpdated = 0L,
        feedColors = mapOf("https://example.com/feed.xml" to -65536),
        fontFamily = "serif",
        titleColor = -65536,
        descColor = -16776961,
        showRefreshButton = false,
        readFilterMode = ReadFilterMode.HIDE,
        activeHoursStart = 8,
        activeHoursEnd = 20,
        bookmarksOnly = true,
        enableLogs = false
    )

    private fun sampleBookmarks(): List<Bookmark> = listOf(
        Bookmark(
            title = "Bookmarked Story",
            link = "https://example.com/story",
            description = "A saved story",
            source = "Example",
            date = 1767225600000L,
            image = "https://example.com/image.jpg",
            feedUrl = "https://example.com/feed.xml"
        ),
        Bookmark(
            title = "Second Story",
            link = "https://example.org/second",
            source = "Example Org",
            feedUrl = "https://example.org/rss"
        )
    )

    @Test
    fun roundTripsSettingsFeedsAndBookmarks() {
        val prefs = samplePrefs()
        val bookmarks = sampleBookmarks()

        val json = FeedBackupManager.toJson(prefs, bookmarks)
        val restored = FeedBackupManager.fromJson(json)

        assertEquals(prefs, restored.settings)
        assertEquals(prefs.title, restored.title)
        assertEquals(prefs.urls, restored.urls.toSet())
        assertEquals(prefs.feedColors, restored.feedColors)
        assertEquals(bookmarks, restored.bookmarks)
    }

    @Test
    fun exportsEmptyBookmarksAsPresentList() {
        val json = FeedBackupManager.toJson(samplePrefs(), emptyList())
        val restored = FeedBackupManager.fromJson(json)

        assertNotNull(restored.bookmarks)
        assertTrue(restored.bookmarks!!.isEmpty())
    }

    @Test
    fun restoresLegacyFeedOnlyBackup() {
        val legacy = """
            {
              "version": 1,
              "title": "Legacy",
              "feeds": ["https://legacy.example/rss"],
              "colors": {"https://legacy.example/rss": -12345}
            }
        """.trimIndent()

        val restored = FeedBackupManager.fromJson(legacy)

        assertEquals("Legacy", restored.title)
        assertEquals(listOf("https://legacy.example/rss"), restored.urls)
        assertEquals(mapOf("https://legacy.example/rss" to -12345), restored.feedColors)
        assertNull(restored.settings)
        assertNull(restored.bookmarks)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsBackupWithoutFeeds() {
        FeedBackupManager.fromJson("""{"version":2,"feeds":[]}""")
    }
}

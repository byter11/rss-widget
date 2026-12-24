package com.byterdevs.rsswidget.webview

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.byterdevs.rsswidget.BrowserLauncherActivity
import com.byterdevs.rsswidget.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class BottomSheetWebViewTest {
    @Test
    fun internalViewRunsImageScriptDuringInitialNavigation() {
        val url = "https://article.test/story"
        val html = """
            <!doctype html><body><script>
                localStorage.setItem('image', 'cover');
                const image = new Image();
                image.id = localStorage.getItem('image');
                image.src = 'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw==';
                document.body.appendChild(image);
            </script></body>
        """.trimIndent()
        val done = CountDownLatch(1)
        var width: String? = null
        lateinit var sheet: BottomSheetWebView
        ActivityScenario.launch(BrowserLauncherActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                sheet = BottomSheetWebView(activity, activity, readerable = false)
                val webView = sheet.findViewById<WebView>(R.id.webView)
                val client = webView.webViewClient
                webView.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView, request: WebResourceRequest
                    ): WebResourceResponse {
                        val body = if (request.isForMainFrame) html else ""
                        return WebResourceResponse("text/html", "UTF-8", body.byteInputStream())
                    }

                    override fun onPageFinished(view: WebView, loaded: String) {
                        client.onPageFinished(view, loaded)
                        if (loaded == url) {
                            view.evaluateJavascript("document.getElementById('cover').naturalWidth") {
                                width = it
                                done.countDown()
                            }
                        }
                    }
                }
                sheet.showWithUrl(url)
            }
            val finished = done.await(10, TimeUnit.SECONDS)
            scenario.onActivity { sheet.close() }
            assertTrue("Article did not finish loading", finished)
            assertEquals("1", width)
        }
    }

    @Test
    fun readerViewStartsWithPageScriptsDisabled() {
        ActivityScenario.launch(BrowserLauncherActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val sheet = BottomSheetWebView(activity, activity, readerable = true)
                val webView = sheet.findViewById<WebView>(R.id.webView)
                assertFalse(webView.settings.javaScriptEnabled)
                sheet.close()
            }
        }
    }
}

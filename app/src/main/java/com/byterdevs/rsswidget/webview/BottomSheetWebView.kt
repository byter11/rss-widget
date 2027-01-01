package com.byterdevs.rsswidget.webview

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ContextThemeWrapper
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.Toast
import android.content.Intent
import android.content.ActivityNotFoundException
import android.os.Build
import com.byterdevs.rsswidget.Bookmark
import com.byterdevs.rsswidget.BookmarkStore
import com.byterdevs.rsswidget.R
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDragHandleView

class BottomSheetWebView(
    context: Context,
    activity: Activity,
    readerable: Boolean,
    bookmark: Bookmark? = null,
    appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
) : FrameLayout(context) {

    private val mBottomSheetDialog: BottomSheetDialog = BottomSheetDialog(context, R.style.ModalBottomSheetDialog)
    private var mCurrentWebViewScrollY = 0
    private var mDragHandleActive = false
    private var mDismissed = false
    private var mReaderModeApplied = false
    private var mReaderModeEnabled = readerable
    private var mInvertColors = false
    private var mArticleBookmark: Bookmark? = bookmark
    private val mAppWidgetId = appWidgetId
    private var mSourceHost: String? = null
    private var mAllowedCrossSiteUrl: String? = null
    private var mCrossSiteDialogShowing = false
    private lateinit var mBookmarkButton: ImageButton
    private lateinit var mReaderButton: ImageButton
    private lateinit var mInvertButton: ImageButton
    private lateinit var mProgressBar: LinearLayout

    init {
        inflateLayout(context)
        setupBottomSheetBehaviour()
        setupWebView(readerable)
        setupListeners(activity)
        setupSheetActions(activity)
        setupToolbar(activity)
    }

    private fun inflateLayout(context: Context) {
        inflate(context, R.layout.bottom_sheet_webview, this)

        mBottomSheetDialog.setContentView(this)

        mBottomSheetDialog.window?.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            ?.setBackgroundResource(android.R.color.transparent)
    }

    private fun setupBottomSheetBehaviour() {
        val dragHandle = findViewById<BottomSheetDragHandleView>(R.id.drag_handle)
        @SuppressLint("ClickableViewAccessibility")
        dragHandle.setOnTouchListener(object : OnTouchListener {
            override fun onTouch(v: View?, event: MotionEvent?): Boolean {
                when (event?.action) {
                    MotionEvent.ACTION_DOWN -> {
                        mDragHandleActive = true
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        mDragHandleActive = false
                        v?.performClick()
                        return true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        mDragHandleActive = false
                        return false
                    }
                }
                return false
            }
        })

        (parent as? View)?.let { view ->
            BottomSheetBehavior.from(view).let { behaviour ->
                behaviour.addBottomSheetCallback(object :
                    BottomSheetBehavior.BottomSheetCallback() {
                    override fun onSlide(bottomSheet: View, slideOffset: Float) {
                    }

                    override fun onStateChanged(bottomSheet: View, newState: Int) {
                        if (newState == BottomSheetBehavior.STATE_DRAGGING && mCurrentWebViewScrollY > 0 && !mDragHandleActive) {
                            behaviour.setState(BottomSheetBehavior.STATE_EXPANDED)
                        } else if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                            close()
                        }
                    }
                })
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView(readerable: Boolean) {
        val progressBar = findViewById<LinearLayout>(R.id.reader_progress)
        mProgressBar = progressBar
        val webView = findViewById<ObservableWebView>(R.id.webView)
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }
        // Page scripts must run during parsing. Reader view waits for extraction instead.
        webView.settings.apply {
            javaScriptEnabled = !mReaderModeEnabled
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
        }

        mReaderModeApplied = false

        val isDarkTheme = (context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        webView.setBackgroundColor(if (isDarkTheme) Color.rgb(18, 18, 18) else Color.WHITE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            webView.settings.isAlgorithmicDarkeningAllowed = isDarkTheme
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            webView.settings.forceDark = if (isDarkTheme) WebSettings.FORCE_DARK_ON else WebSettings.FORCE_DARK_OFF
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url ?: return false
                if (url.scheme != "http" && url.scheme != "https") return false
                val urlString = url.toString()
                if (mAllowedCrossSiteUrl == urlString) {
                    mAllowedCrossSiteUrl = null
                    return false
                }
                val currentHost = view?.url?.let { Uri.parse(it).host } ?: mSourceHost
                if (isSameSiteHost(currentHost, url.host)) {
                    return false
                }
                showCrossSiteWarning(url, currentHost, view)
                return true
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                mReaderModeApplied = false
                mProgressBar.visibility = VISIBLE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)

                if (mReaderModeEnabled && !mReaderModeApplied) {
                    webView.settings.javaScriptEnabled = true
                    val js = context.resources.openRawResource(R.raw.readability)
                        .bufferedReader().use { it.readText() }
                    view?.evaluateJavascript(js, null)
                    mReaderModeApplied = true
                } else if (!mReaderModeEnabled) {
                    webView.settings.javaScriptEnabled = true
                }
                if (mInvertColors) {
                    applyInvertColors(true)
                }

                progressBar.visibility = GONE
                updateBookmarkIcon()
                updateControlStates()
            }
        }

        webView.onScrollChangedCallback = object : ObservableWebView.OnScrollChangeListener {
            override fun onScrollChanged(currentHorizontalScroll: Int, currentVerticalScroll: Int,
                                         oldHorizontalScroll: Int, oldcurrentVerticalScroll: Int) {
                mCurrentWebViewScrollY = currentVerticalScroll
            }
        }
    }

    private fun showCrossSiteWarning(url: Uri, currentHost: String?, webView: WebView?) {
        if (mCrossSiteDialogShowing) return
        mCrossSiteDialogShowing = true
        val targetHost = url.host ?: url.toString()
        AlertDialog.Builder(ContextThemeWrapper(context, R.style.Theme_RSSWidget))
            .setTitle(R.string.cross_site_warning_title)
            .setMessage(
                context.getString(
                    R.string.cross_site_warning_message,
                    targetHost,
                    currentHost ?: "this site"
                )
            )
            .setPositiveButton(R.string.open_here) { _, _ ->
                mCrossSiteDialogShowing = false
                mAllowedCrossSiteUrl = url.toString()
                webView?.loadUrl(url.toString())
            }
            .setNeutralButton(R.string.open_in_browser) { _, _ ->
                mCrossSiteDialogShowing = false
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url))
                } catch (e: ActivityNotFoundException) {
                    // No browser available
                }
            }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                mCrossSiteDialogShowing = false
            }
            .setOnCancelListener {
                mCrossSiteDialogShowing = false
            }
            .show()
    }

    private fun setupToolbar(activity: Activity) {
        mReaderButton = findViewById(R.id.btn_reader)
        mInvertButton = findViewById(R.id.btn_invert)

        findViewById<ImageButton>(R.id.btn_back).setOnClickListener {
            val webView = findViewById<ObservableWebView>(R.id.webView)
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                mBottomSheetDialog.dismiss()
            }
        }

        findViewById<ImageButton>(R.id.btn_refresh).setOnClickListener {
            val webView = findViewById<ObservableWebView>(R.id.webView)
            mProgressBar.visibility = VISIBLE
            webView.reload()
        }

        findViewById<ImageButton>(R.id.btn_open_browser).setOnClickListener {
            val url = currentArticleUrl() ?: return@setOnClickListener
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (e: ActivityNotFoundException) {
                // No browser available
            }
        }

        mReaderButton.setOnClickListener { toggleReaderMode() }
        mInvertButton.setOnClickListener { toggleInvertColors() }
        updateControlStates()
    }

    private fun setupSheetActions(activity: Activity) {
        mBookmarkButton = findViewById(R.id.btn_bookmark)
        val shareButton = findViewById<ImageButton>(R.id.btn_share)

        mBookmarkButton.setOnClickListener {
            val bookmark = buildCurrentBookmark() ?: return@setOnClickListener
            val bookmarked = BookmarkStore.toggle(context, bookmark)
            updateBookmarkIcon()
            Toast.makeText(
                context,
                if (bookmarked) R.string.bookmark_added else R.string.bookmark_removed,
                Toast.LENGTH_SHORT
            ).show()
            if (mAppWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                AppWidgetManager.getInstance(context)
                    .notifyAppWidgetViewDataChanged(mAppWidgetId, R.id.widget_list)
            }
        }

        shareButton.setOnClickListener {
            val bookmark = buildCurrentBookmark() ?: return@setOnClickListener
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, bookmark.title)
                putExtra(Intent.EXTRA_TEXT, bookmark.link)
            }
            try {
                activity.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.share_via)))
            } catch (e: ActivityNotFoundException) {
                // No share target available
            }
        }
        updateBookmarkIcon()
    }

    private fun toggleReaderMode() {
        val webView = findViewById<ObservableWebView>(R.id.webView)
        val url = currentArticleUrl() ?: return
        mReaderModeEnabled = !mReaderModeEnabled
        mReaderModeApplied = false
        mProgressBar.visibility = VISIBLE
        webView.settings.javaScriptEnabled = !mReaderModeEnabled
        webView.loadUrl(url)
        updateControlStates()
    }

    private fun toggleInvertColors() {
        mInvertColors = !mInvertColors
        updateControlStates()
        applyInvertColors(mInvertColors)
    }

    private fun applyInvertColors(enabled: Boolean) {
        val webView = findViewById<ObservableWebView>(R.id.webView)
        val js = if (enabled) {
            """
            (function() {
                var id = 'homefeed-invert-style';
                if (document.getElementById(id)) return;
                var style = document.createElement('style');
                style.id = id;
                style.textContent = 'html{filter:invert(1) hue-rotate(180deg)!important;background:#111!important}img,video,picture,canvas,svg{filter:invert(1) hue-rotate(180deg)!important}';
                document.documentElement.appendChild(style);
            })();
            """.trimIndent()
        } else {
            """
            (function() {
                var element = document.getElementById('homefeed-invert-style');
                if (element) element.remove();
            })();
            """.trimIndent()
        }
        webView.evaluateJavascript(js, null)
    }

    private fun updateControlStates() {
        if (::mReaderButton.isInitialized) {
            mReaderButton.alpha = if (mReaderModeEnabled) 1f else 0.5f
        }
        if (::mInvertButton.isInitialized) {
            mInvertButton.alpha = if (mInvertColors) 1f else 0.5f
        }
    }

    private fun currentArticleUrl(): String? {
        val webView = findViewById<ObservableWebView>(R.id.webView)
        val current = webView.url
        return if (!current.isNullOrBlank() && !current.startsWith("about:")) {
            current
        } else {
            mArticleBookmark?.link
        }
    }

    private fun buildCurrentBookmark(): Bookmark? {
        val url = currentArticleUrl() ?: return null
        val webView = findViewById<ObservableWebView>(R.id.webView)
        val currentTitle = webView.title?.takeIf { it.isNotBlank() }
        val base = mArticleBookmark
        return if (base != null && base.link == url) {
            base.copy(title = currentTitle ?: base.title.ifBlank { url })
        } else {
            Bookmark(title = currentTitle ?: url, link = url)
        }
    }

    private fun updateBookmarkIcon() {
        if (!::mBookmarkButton.isInitialized) return
        val link = currentArticleUrl()
        val bookmarked = link != null && BookmarkStore.isBookmarked(context, link)
        mBookmarkButton.setImageResource(
            if (bookmarked) R.drawable.ic_bookmark_filled else R.drawable.ic_bookmark_outline
        )
    }

    private fun setupListeners(activity: Activity) {
        mBottomSheetDialog.setOnDismissListener {
            Log.d("BottomSheetWebView", "finish")
            close()
            activity.finish()
        }
    }

    fun showWithUrl(url: String) {
        if (mArticleBookmark == null) {
            mArticleBookmark = Bookmark(title = url, link = url)
        }
        mSourceHost = Uri.parse(url).host
        mAllowedCrossSiteUrl = null
        findViewById<ObservableWebView>(R.id.webView).loadUrl(url)
        mBottomSheetDialog.show()
        updateBookmarkIcon()
        updateControlStates()
    }

    fun close() {
        if (mDismissed) {
            return
        }

        Log.d("BottomSheetWebView", "closed")
        val webView = findViewById<ObservableWebView>(R.id.webView)
        webView.stopLoading()
        webView.destroy()
        (parent as? ViewGroup)?.removeView(this)
        mBottomSheetDialog.dismiss()
        mDismissed = true
    }
}

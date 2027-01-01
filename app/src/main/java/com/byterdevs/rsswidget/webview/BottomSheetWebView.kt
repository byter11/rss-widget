package com.byterdevs.rsswidget.webview

import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.content.Intent
import android.content.ActivityNotFoundException
import android.net.Uri
import android.webkit.CookieManager
import android.os.Build
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.Toast
import androidx.annotation.RequiresApi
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
    private var readabilityDoneOnce = false
    private var mArticleBookmark: Bookmark? = bookmark
    private val mAppWidgetId = appWidgetId
    private lateinit var mBookmarkButton: ImageButton
    private var mSourceHost: String? = null
    private var mSourceUrl: String? = null
    private var mAllowSameSiteNavigation = false
    private lateinit var mProgressBar: LinearLayout

    init {
        inflateLayout(context)
        setupBottomSheetBehaviour()
        setupWebView(readerable)
        setupSourceButton()
        setupListeners(activity)
        setupSheetActions(activity)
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
        dragHandle.setOnTouchListener(object: OnTouchListener {
            override fun onTouch(v: View?, event: MotionEvent?): Boolean {
                when (event?.action) {
                    MotionEvent.ACTION_DOWN -> {
                        mDragHandleActive = true
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        mDragHandleActive = false
                        // Call performClick() to handle the click action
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
                            // this is where we check if webview can scroll up or not and based on that we let BottomSheet close on scroll down
                            behaviour.setState(BottomSheetBehavior.STATE_EXPANDED);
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
            javaScriptEnabled = !readerable
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
        }

        readabilityDoneOnce = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            webView.settings.isAlgorithmicDarkeningAllowed = true
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val url = request?.url ?: return false
                if (url.scheme == "http" || url.scheme == "https") {
                    if (shouldKeepNavigationInWebView(mAllowSameSiteNavigation, mSourceHost, url.host)) {
                        return false
                    }
                    val context = view?.context ?: return false
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, url))
                    } catch (e: ActivityNotFoundException) {
                        // no app available to open the link
                    }
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)

                if (readerable && !readabilityDoneOnce) {
                    webView.settings.javaScriptEnabled = true
                    val js = context.resources.openRawResource(R.raw.readability)
                        .bufferedReader().use { it.readText() }
                    view?.evaluateJavascript(js, null)
                    readabilityDoneOnce = true
                }

                progressBar.visibility = GONE
                updateBookmarkIcon()
            }
        }

        webView.onScrollChangedCallback = object : ObservableWebView.OnScrollChangeListener {
            override fun onScrollChanged(currentHorizontalScroll: Int, currentVerticalScroll: Int,
                                         oldHorizontalScroll: Int, oldcurrentVerticalScroll: Int) {
                mCurrentWebViewScrollY = currentVerticalScroll
            }
        }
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


    private fun setupSourceButton() {
        findViewById<View>(R.id.btn_open_source).setOnClickListener {
            val sourceUrl = mSourceUrl ?: return@setOnClickListener
            mAllowSameSiteNavigation = true
            mProgressBar.visibility = VISIBLE
            findViewById<ObservableWebView>(R.id.webView).loadUrl(sourceUrl)
        }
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
        val uri = Uri.parse(url)
        mSourceHost = uri.host
        mSourceUrl = "${uri.scheme}://${uri.authority}/"
        mAllowSameSiteNavigation = false
        findViewById<ObservableWebView>(R.id.webView).loadUrl(url)
        mBottomSheetDialog.show()
        updateBookmarkIcon()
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

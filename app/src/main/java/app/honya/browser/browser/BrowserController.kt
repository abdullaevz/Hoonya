package app.honya.browser.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebIconDatabase
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import app.honya.browser.R
import app.honya.browser.data.AppLocale
import app.honya.browser.history.ReadingHistory
import app.honya.browser.history.pageOf

/** Owns the WebView, so the page survives a visit to the settings. */
class BrowserController(private val activity: Activity, private val bridge: PageBridge, private val history: ReadingHistory) {
    init { history.currentTitle = { created?.title } }

    var url by mutableStateOf<String?>(null)
        private set
    var title by mutableStateOf("")
        private set
    var progress by mutableIntStateOf(100)
        private set
    var canGoForward by mutableStateOf(false)
        private set
    var showsPage by mutableStateOf(false)
        private set

    /** Set while the page did not open. Shown instead of the WebView's own error page. */
    var failure by mutableStateOf<PageFailure?>(null)
        private set

    /** The reader is on the way from a failed page to another one, or trying the same one again. */
    private var isLeavingFailure = false
    private var created by mutableStateOf<WebView?>(null)

    /** Starting a WebView is slow, so it waits until the first page is opened. */
    val webView get() = created ?: createWebView().also { created = it }

    /** The reader scrolls down, so nothing should lie over the page. */
    var isReadingOn by mutableStateOf(false)
        private set
    private var travelled = 0
    private val trail = BackTrail()

    /** The next page comes from [trail]. What the WebView visited since lies ahead of it, not behind. */
    private var startsHistory = false

    val canTranslate = bridgeSupported()

    fun open(address: String) {
        url = address
        // A failure from before stays only while its page is still on the screen.
        if (!showsPage) failure = null
        isLeavingFailure = true
        showsPage = true
        // With a # the WebView would only move within the page it still holds, and start nothing.
        if ('#' in address && pageOf(address) == webView.url?.let(::pageOf)) webView.reload() else webView.loadUrl(address)
    }

    /** Returns false when there is nothing left to go back to. */
    fun goBack(): Boolean {
        when {
            !showsPage -> return false
            created?.canGoBack() == true -> {
                isLeavingFailure = true
                webView.goBack()
            }
            // Pages from before the WebView was lost.
            else -> trail.takeLast()?.let { before ->
                open(before)
                startsHistory = true
            } ?: goToStart()
        }
        return true
    }

    fun goForward() {
        isLeavingFailure = true
        webView.goForward()
    }

    fun reload() {
        isLeavingFailure = true
        // After the page has stopped there is a new WebView, which has nothing to reload yet.
        if (created?.url == null) webView.loadUrl(url ?: return) else webView.reload()
    }

    fun stop() { created?.stopLoading() }

    fun goToStart() {
        history.onLeft()
        trail.clear()
        startsHistory = false
        showsPage = false
        failure = null
        created?.stopLoading()
        created?.onPause()
    }

    fun onResume() { if (showsPage) created?.onResume() }
    fun onPause() { created?.onPause() }

    fun share() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url ?: return)
        activity.startActivity(Intent.createChooser(send, null))
    }

    fun openElsewhere() {
        val view = Intent(Intent.ACTION_VIEW, (url ?: return).toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        activity.startActivity(Intent.createChooser(view, null))
    }

    fun clearData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        destroy()
        trail.clear()
        webView.clearCache(true)
        showsPage = false
        failure = null
        url = null
    }

    fun destroy() {
        history.onLeft()
        bridge.reset()
        created?.destroy()
        created = null
    }

    private fun onScroll(to: Int, from: Int) {
        val step = to - from
        // Small movements back and forth of a resting finger do not count.
        travelled = if (step > 0 == travelled > 0) travelled + step else step
        val enough = 24 * activity.resources.displayMetrics.density
        if (to <= 0 || travelled < -enough) isReadingOn = false else if (travelled > enough) isReadingOn = true
    }

    @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
    private fun createWebView() = WebView(activity).apply {
        askForIcons()
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        webViewClient = Client()
        webChromeClient = Chrome()
        setOnScrollChangeListener { _, _, y, _, oldY -> onScroll(y, oldY) }
        setDownloadListener { _, _, _, _, _ -> toast(R.string.no_downloads) }
        if (bridgeSupported()) {
            WebViewCompat.addWebMessageListener(this, "honyaBridge", setOf("*")) { _, message, origin, isMainFrame, proxy ->
                // The WebView's error page is a page too, but there is nothing to translate on it.
                if (failure == null) bridge.onMessage(message.data, origin.toString(), isMainFrame, proxy)
            }
            // The braces keep the files out of the page's own global names.
            val script = listOf("links.js", "comics.js", "honya.js").joinToString("\n", "{\n", "\n}") { name ->
                activity.assets.open(name).bufferedReader().use { it.readText() }
            }
            WebViewCompat.addDocumentStartJavaScript(this, script, setOf("*"))
        }
        // On older phones the first WebView puts the phone's language back.
        AppLocale.restore(activity)
    }

    /** The database does nothing any more, but without opening it the WebView never loads the icon of a site. */
    @Suppress("DEPRECATION")
    private fun askForIcons() = WebIconDatabase.getInstance().open(activity.cacheDir.path)

    private fun bridgeSupported() =
        WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)

    private fun toast(text: Int) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()

    private inner class Client : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val target = request.url
            if (target.scheme.equals("http", true) || target.scheme.equals("https", true)) return false
            // Pages must not launch other apps on their own, only after a tap.
            if (request.hasGesture()) openInApp(target)
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            bridge.reset()
            // For a page that failed this can also arrive after the error.
            if (isLeavingFailure || url != failure?.url) failure = null
            isLeavingFailure = false
            isReadingOn = false
            progress = 0
            this@BrowserController.url = url
            if (showsPage && failure == null) history.onOpened(url)
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            // Pictures and ads fail all the time without harming the page.
            if (!request.isForMainFrame) return
            bridge.reset()
            history.onLeft()
            isLeavingFailure = false
            val address = request.url.toString()
            url = address
            val isOnline = activity.getSystemService(ConnectivityManager::class.java).activeNetwork != null
            failure = PageFailure(address, pageProblemOf(error.errorCode, isOnline), error.description.toString())
        }

        override fun onPageFinished(view: WebView, url: String) {
            progress = 100
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            this@BrowserController.url = url
            canGoForward = view.canGoForward()
            history.onAddress(url)
            if (startsHistory) view.clearHistory()
            startsHistory = false
            val list = view.copyBackForwardList()
            trail.onVisited((0..list.currentIndex).map { list.getItemAtIndex(it).url })
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            val last = url
            destroy()
            trail.onLost(last)
            canGoForward = false
            isLeavingFailure = false
            isReadingOn = false
            progress = 100
            url = last
            // Loading a page that crashes the renderer again would loop, so that is left to the reader.
            // On the start page nothing is lost, and a page that had failed before still says why.
            if (showsPage && last != null && failure == null) {
                failure = PageFailure(last, if (detail.didCrash()) PageProblem.Crashed else PageProblem.OutOfMemory, "")
            }
            return true
        }

        private fun openInApp(target: Uri) {
            if (target.scheme == "intent") {
                val fallback = runCatching {
                    Intent.parseUri(target.toString(), Intent.URI_INTENT_SCHEME).getStringExtra("browser_fallback_url")
                }.getOrNull()
                if (fallback?.startsWith("https://") == true) webView.loadUrl(fallback) else toast(R.string.no_app)
                return
            }
            if (target.scheme !in setOf("mailto", "tel", "sms", "geo", "market")) return
            try {
                activity.startActivity(Intent(Intent.ACTION_VIEW, target).addCategory(Intent.CATEGORY_BROWSABLE))
            } catch (_: ActivityNotFoundException) {
                toast(R.string.no_app)
            }
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            progress = newProgress
        }

        override fun onReceivedIcon(view: WebView, icon: Bitmap?) {
            icon?.let(history::onIcon)
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            this@BrowserController.title = title.orEmpty()
            history.onTitle(title.orEmpty())
        }
    }
}

package app.honya.browser.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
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

/** Owns the WebView, so the page survives switching between the two tabs. */
class BrowserController(private val activity: Activity, private val bridge: PageBridge) {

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
    var webView by mutableStateOf(createWebView())
        private set

    val canTranslate = bridgeSupported()

    fun open(address: String) {
        url = address
        showsPage = true
        webView.loadUrl(address)
    }

    /** Returns false when there is nothing left to go back to. */
    fun goBack(): Boolean {
        when {
            !showsPage -> return false
            webView.canGoBack() -> webView.goBack()
            else -> goToStart()
        }
        return true
    }

    fun goForward() = webView.goForward()
    fun reload() = webView.reload()
    fun stop() = webView.stopLoading()

    fun goToStart() {
        showsPage = false
        webView.stopLoading()
        webView.onPause()
    }

    fun onResume() { if (showsPage) webView.onResume() }
    fun onPause() = webView.onPause()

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
        webView = createWebView().apply { clearCache(true) }
        showsPage = false
        url = null
    }

    fun destroy() {
        bridge.reset()
        webView.destroy()
    }

    @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
    private fun createWebView() = WebView(activity).apply {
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
        setDownloadListener { _, _, _, _, _ -> toast(R.string.no_downloads) }
        if (bridgeSupported()) {
            WebViewCompat.addWebMessageListener(this, "honyaBridge", setOf("*")) { _, message, origin, isMainFrame, proxy ->
                bridge.onMessage(message.data, origin.toString(), isMainFrame, proxy)
            }
            // The braces keep the files out of the page's own global names.
            val script = listOf("links.js", "comics.js", "honya.js").joinToString("\n", "{\n", "\n}") { name ->
                activity.assets.open(name).bufferedReader().use { it.readText() }
            }
            WebViewCompat.addDocumentStartJavaScript(this, script, setOf("*"))
        }
    }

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
            progress = 0
            this@BrowserController.url = url
        }

        override fun onPageFinished(view: WebView, url: String) {
            progress = 100
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            this@BrowserController.url = url
            canGoForward = view.canGoForward()
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            val last = url
            destroy()
            webView = createWebView()
            // Loading a page that crashes the renderer again would loop, so leave that to the reader.
            showsPage = false
            url = last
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

        override fun onReceivedTitle(view: WebView, title: String?) {
            this@BrowserController.title = title.orEmpty()
        }
    }
}

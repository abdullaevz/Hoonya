package app.honya.browser.browser

import android.webkit.WebViewClient

/** Why a page did not open, in the terms that matter to the reader. */
enum class PageProblem { Offline, NotFound, NoAnswer, TooSlow, Insecure, Other }

/** The page at [url] did not open. [detail] is the browser's own error name, for searching or reporting. */
data class PageFailure(val url: String, val problem: PageProblem, val detail: String)

/** [code] is one of the ERROR_ values of [WebViewClient]. */
fun pageProblemOf(code: Int, isOnline: Boolean): PageProblem = when {
    !isOnline -> PageProblem.Offline
    code == WebViewClient.ERROR_HOST_LOOKUP -> PageProblem.NotFound
    code == WebViewClient.ERROR_CONNECT || code == WebViewClient.ERROR_IO -> PageProblem.NoAnswer
    code == WebViewClient.ERROR_TIMEOUT -> PageProblem.TooSlow
    code == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE -> PageProblem.Insecure
    else -> PageProblem.Other
}

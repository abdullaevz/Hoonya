package app.honya.browser.browser

import android.webkit.WebViewClient

/** Why a page did not open, or stopped, in the terms that matter to the reader. */
enum class PageProblem { Offline, NotFound, NoAnswer, TooSlow, Insecure, Other, Crashed, OutOfMemory }

/** The page at [url] did not open. [detail] is the browser's own error name, for searching or reporting, and can be empty. */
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

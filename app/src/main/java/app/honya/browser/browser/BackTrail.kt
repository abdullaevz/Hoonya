package app.honya.browser.browser

/**
 * The pages behind the open one, for when the WebView is lost. A new WebView starts without a history,
 * so the way back has to be remembered here.
 */
class BackTrail {
    private var earlier = emptyList<String>()
    private var current = emptyList<String>()

    /** [pages] are the WebView's own pages up to the open one, oldest first. */
    fun onVisited(pages: List<String>) {
        current = pages.filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
    }

    /** The WebView is gone while [open] was on the screen. */
    fun onLost(open: String?) {
        earlier = (earlier + current).dropLastWhile { it == open }.takeLast(MOST)
        current = emptyList()
    }

    /** The page before the first one of the present WebView, once. */
    fun takeLast(): String? = earlier.lastOrNull()?.also { earlier = earlier.dropLast(1) }

    fun clear() {
        earlier = emptyList()
        current = emptyList()
    }

    private companion object {
        const val MOST = 50
    }
}

package app.honya.browser.browser

import app.honya.browser.data.SearchEngine
import java.net.URLEncoder

private val HAS_WEB_SCHEME = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
private val LOCAL = Regex("^(localhost|\\d{1,3}(\\.\\d{1,3}){3})(:\\d+)?([/?#]\\S*)?$", RegexOption.IGNORE_CASE)
private val DOMAIN = Regex("^([\\p{L}\\p{N}_-]+\\.)+\\p{L}{2,}\\.?(:\\d+)?([/?#]\\S*)?$")

/** Turns what was typed into an address, or into a search when it is not one. */
fun resolveAddress(input: String, engine: SearchEngine): String? {
    val text = input.trim()
    return when {
        text.isEmpty() -> null
        HAS_WEB_SCHEME.matches(text) -> text
        LOCAL.matches(text) -> "http://$text"
        DOMAIN.matches(text) -> "https://$text"
        else -> engine.prefix + URLEncoder.encode(text, "UTF-8")
    }
}

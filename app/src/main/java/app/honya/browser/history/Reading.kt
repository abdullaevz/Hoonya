package app.honya.browser.history

import org.json.JSONArray
import org.json.JSONObject

/** A comic page the reader opened. [title] is empty while the page has none. [time] is in milliseconds since 1970. */
data class Reading(val url: String, val title: String, val time: Long) {
    /** The same page keeps one entry, whatever follows the # in its address. */
    val page get() = pageOf(url)
    val site get() = siteOf(url)
}

const val MOST_READINGS = 100
private const val MOST_TITLE = 300

fun pageOf(url: String) = url.substringBefore('#')

/** The name of the site in an address, without the www. */
fun siteOf(url: String) = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
    .substringAfter('@').removePrefix("www.").ifEmpty { url }

/** The address stands in for a title that is missing, and that is no title to show. */
fun titleOf(title: String?, url: String): String {
    val text = title.orEmpty().trim().take(MOST_TITLE)
    fun String.bare() = substringAfter("://").removePrefix("www.").trimEnd('/')
    return if (text.bare() == url.bare() || text == "about:blank") "" else text
}

/** The list with the newest entry first. A page that is already in it moves up. */
fun List<Reading>.with(new: Reading) = (listOf(new) + filter { it.page != new.page }).take(MOST_READINGS)

fun List<Reading>.without(old: Reading) = filter { it.page != old.page }

/** Puts a removed entry back in its place, unless the page was read again since. */
fun List<Reading>.restored(old: Reading) =
    if (any { it.page == old.page }) this else (this + old).sortedByDescending { it.time }.take(MOST_READINGS)

fun List<Reading>.titled(url: String, title: String) =
    if (title.isEmpty()) this else map { if (it.page == pageOf(url)) it.copy(title = title) else it }

fun List<Reading>.toJson() = JSONArray().also { list ->
    forEach { list.put(JSONObject().put("url", it.url).put("title", it.title).put("time", it.time)) }
}.toString()

fun readingsOf(json: String?): List<Reading> = runCatching {
    val list = JSONArray(json ?: return emptyList())
    (0 until list.length()).map { i -> list.getJSONObject(i).let { Reading(it.getString("url"), it.optString("title"), it.getLong("time")) } }
}.getOrDefault(emptyList())

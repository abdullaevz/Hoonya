package app.honya.browser.history

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

private val Context.readings by preferencesDataStore("reading_history")

/** The comics the reader opened. They are kept on the phone only. */
class ReadingHistory(context: Context, private val scope: CoroutineScope, private val isOn: () -> Boolean) {
    private val store = context.applicationContext.readings

    /** Newest first. Null until the saved list is read. */
    val list = store.data.map { readingsOf(it[LIST]) }.stateIn(scope, SharingStarted.Eagerly, null)

    private val siteIcons = SiteIcons(File(context.applicationContext.filesDir, "site_icons"), scope)

    /** By the name of the site, see [Reading.site]. */
    val icons = siteIcons.all
    private var icon: Bitmap? = null

    init {
        scope.launch { siteIcons.load(list.filterNotNull().first().map { it.site }.toSet()) }
    }

    /** Asks the open page for its title. */
    var currentTitle: () -> String? = { null }

    private val tracker = ReadingTracker({ System.nanoTime() / 1_000_000 }, isOn) { url ->
        // A name that comes with the next chapter is often set just before the address, so it is read only now.
        icon?.let { siteIcons.keep(siteOf(url), it) }
        change { it.with(Reading(url, titleOf(currentTitle(), url), System.currentTimeMillis())) }
    }
    val watcher: PictureWatcher = tracker
    private var url: String? = null
    private var waiting: Job? = null
    private var naming: Job? = null

    fun onOpened(address: String) = arrive(address) { tracker.onOpened(address) }

    fun onAddress(address: String) {
        val now = url ?: return
        if (pageOf(now) == pageOf(address)) tracker.onAddress(address) else arrive(address) { tracker.onAddress(address) }
    }

    fun onLeft() {
        url = null
        waiting?.cancel()
        naming?.cancel()
        tracker.onLeft()
    }

    /** Titles can come late, or change while the page is open. */
    fun onTitle(title: String) {
        val address = url ?: return
        naming?.cancel()
        naming = scope.launch {
            // If the address changes right after it, the title belongs to the next page.
            delay(1000)
            val name = titleOf(title, address)
            if (isOn() && list.value?.any { it.page == pageOf(address) } == true) change { it.titled(address, name) }
        }
    }

    /** Sites that are not in the list leave no trace, so until then the icon only waits here. */
    fun onIcon(new: Bitmap) {
        val address = url ?: return
        if (new.width >= (icon?.width ?: 0)) icon = new
        if (isOn() && list.value?.any { it.site == siteOf(address) } == true) siteIcons.keep(siteOf(address), new)
    }

    fun remove(reading: Reading) = change { it.without(reading) }
    fun restore(reading: Reading) = change { it.restored(reading) }
    fun clear() {
        change { emptyList() }
        siteIcons.clear()
    }

    private fun arrive(address: String, tell: () -> Unit) {
        if (url?.let(::siteOf) != siteOf(address)) icon = null
        url = address
        naming?.cancel()
        waiting?.cancel()
        tell()
        waiting = scope.launch {
            delay(ReadingTracker.OPEN_FOR + 50)
            tracker.check()
        }
    }

    private fun change(edit: (List<Reading>) -> List<Reading>) {
        scope.launch {
            try {
                store.edit { it[LIST] = edit(readingsOf(it[LIST])).toJson() }
            } catch (e: IOException) {
                // A full phone must not end the reading over a missing entry.
                Log.w("Honya", "reading history not saved", e)
            }
        }
    }

    private companion object {
        val LIST = stringPreferencesKey("list")
    }
}

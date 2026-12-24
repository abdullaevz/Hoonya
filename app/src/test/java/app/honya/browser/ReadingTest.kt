package app.honya.browser

import app.honya.browser.history.Reading
import app.honya.browser.history.ReadingTracker
import app.honya.browser.history.readingsOf
import app.honya.browser.history.restored
import app.honya.browser.history.titleOf
import app.honya.browser.history.titled
import app.honya.browser.history.toJson
import app.honya.browser.history.with
import app.honya.browser.history.without
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadingTest {
    private var now = 0L
    private var isOn = true
    private val read = mutableListOf<String>()
    private val tracker = ReadingTracker({ now }, { isOn }) { read += it }
    private val one = "https://manga.example/one/1"
    private val two = "https://manga.example/one/2"

    private fun ReadingTracker.pages(count: Int, ratio: Double = 1.5, name: String = "p", touches: Boolean = false) =
        repeat(count) { onPicture("$name$it.jpg", ratio, touches) }

    private fun later(time: Long = 5000) { now += time; tracker.check() }

    @Test fun threePagesAndFiveSecondsMakeAComic() {
        tracker.onOpened(one)
        tracker.pages(3)
        later(4999)
        assertEquals(emptyList<String>(), read)
        later(1)
        later()
        assertEquals(listOf(one), read)
    }

    @Test fun picturesMayComeAfterTheFiveSeconds() {
        tracker.onOpened(one)
        later()
        tracker.pages(2)
        assertEquals(emptyList<String>(), read)
        tracker.pages(3)
        assertEquals(listOf(one), read)
    }

    @Test fun bannersAndPhotosAreNoComic() {
        tracker.onOpened("https://news.example/")
        tracker.pages(10, ratio = 0.6)
        tracker.onPicture("poster.jpg", 1.5, false)
        repeat(5) { tracker.onPicture("poster.jpg", 1.5, false) }
        later()
        assertEquals(emptyList<String>(), read)
    }

    @Test fun oneLongStripIsEnoughAndSoAreFlatSlices() {
        tracker.onOpened(one)
        tracker.onPicture("strip.jpg", 14.0, false)
        later()
        tracker.onOpened(two)
        tracker.pages(3, ratio = 0.4, touches = true)
        later()
        assertEquals(listOf(one, two), read)
    }

    @Test fun aRedirectThatLeavesSoonIsNotRead() {
        tracker.onOpened("https://ad.example/")
        tracker.pages(3)
        now += 3000
        tracker.onOpened("https://shop.example/")
        later()
        tracker.onOpened(one)
        tracker.pages(3)
        tracker.onLeft()
        later()
        assertEquals(emptyList<String>(), read)
    }

    @Test fun theNextChapterCountsWhenOnlyTheAddressChanges() {
        tracker.onOpened(one)
        tracker.onPicturesLeft(20)
        tracker.pages(20)
        later()
        // Its pictures were asked for before the address changed.
        tracker.onAddress(two)
        tracker.onPicturesLeft(25)
        later()
        assertEquals(listOf(one, two), read)
        // Back to the list of chapters: the pictures go away.
        tracker.onAddress("https://manga.example/one")
        tracker.onPicturesLeft(0)
        later()
        assertEquals(listOf(one, two), read)
        // Another chapter from there brings its own.
        tracker.onAddress("https://manga.example/one/3")
        tracker.pages(3, name = "new")
        later()
        assertEquals("https://manga.example/one/3", read.last())
    }

    @Test fun aPlaceOnThePageIsNoOtherPage() {
        tracker.onOpened(one)
        tracker.pages(3)
        later()
        tracker.onAddress("$one#page-4")
        later()
        assertEquals(listOf(one), read)
        val list = listOf(Reading(two, "Two", 2), Reading(one, "One", 1)).with(Reading("$one#page-4", "One again", 3))
        assertEquals(listOf("One again", "Two"), list.map { it.title })
    }

    @Test fun writesNothingWhileItIsSwitchedOff() {
        isOn = false
        tracker.onOpened(one)
        tracker.pages(5)
        later()
        assertEquals(emptyList<String>(), read)
    }

    @Test fun keepsTheHundredNewest() {
        var list = emptyList<Reading>()
        repeat(120) { list = list.with(Reading("https://a.example/$it", "", it.toLong())) }
        assertEquals(100, list.size)
        assertEquals(119L, list.first().time)
        assertEquals(20L, list.last().time)
    }

    @Test fun aRemovedEntryComesBackToItsPlace() {
        val list = (5 downTo 1).map { Reading("https://a.example/$it", "$it", it.toLong()) }
        val without = list.without(list[2])
        assertEquals(listOf("5", "4", "2", "1"), without.map { it.title })
        assertEquals(list, without.restored(list[2]))
        // Read again in the meantime, so the old entry would be a second one.
        val again = without.with(Reading(list[2].url, "new", 9))
        assertEquals(again, again.restored(list[2]))
    }

    @Test fun lateTitlesAndTheStoredList() {
        assertEquals("", titleOf("manga.example/one/1", one))
        assertEquals("Chapter 1", titleOf("  Chapter 1 ", one))
        val list = listOf(Reading(one, "", 7))
        assertEquals("manga.example", list[0].site)
        assertEquals("Chapter \"1\"", list.titled("$one#x", "Chapter \"1\"")[0].title)
        assertEquals(list, list.titled(one, ""))
        assertEquals(list, readingsOf(list.toJson()))
        assertEquals(emptyList<Reading>(), readingsOf("broken"))
    }
}

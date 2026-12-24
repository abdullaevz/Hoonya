package app.honya.browser.history

/** What the page tells about its comic pictures. */
interface PictureWatcher {
    /** [ratio] is the height for a width of 1. [touches] means that another picture continues it without a gap. */
    fun onPicture(url: String, ratio: Double, touches: Boolean)

    /** How many parts of comic pictures the page holds now. */
    fun onPicturesLeft(count: Int)
}

/**
 * Decides when an open page counts as read: it is a comic, and it stayed open for [OPEN_FOR].
 *
 * A comic has [ENOUGH_PICTURES] different pictures that are upright or continue each other. Fewer are enough
 * when together they are at least [ENOUGH_LENGTH] times as long as wide, like a webtoon in one strip. Banners
 * and the photos of a news site are wide and stand alone, so they do not count.
 */
class ReadingTracker(private val clock: () -> Long, private val isOn: () -> Boolean = { true }, private val onRead: (String) -> Unit) : PictureWatcher {
    private var url: String? = null
    private var since = 0L
    private var isRecorded = false
    private val pictures = mutableMapOf<String, Double>()

    // A site can change its address while the next chapter is already on the page and asked for long ago.
    private var hasComicFromBefore = false
    private var left = 0

    private val isComic get() = pictures.size >= ENOUGH_PICTURES || pictures.values.sum() >= ENOUGH_LENGTH

    /** Another page was loaded. */
    fun onOpened(address: String) {
        begin(address)
        hasComicFromBefore = false
        left = 0
    }

    /** The address changed. Without a new page before it, the site did that by itself. */
    fun onAddress(address: String) {
        val now = url
        if (now == null || pageOf(now) == pageOf(address)) {
            if (now != null) url = address
            return
        }
        hasComicFromBefore = (isComic || hasComicFromBefore) && left > 0
        begin(address)
    }

    /** The page failed, or the reader left it. */
    fun onLeft() {
        url = null
        pictures.clear()
        hasComicFromBefore = false
    }

    override fun onPicture(url: String, ratio: Double, touches: Boolean) {
        if (url.isEmpty() || !(ratio >= UPRIGHT || touches)) return
        pictures[url] = if (ratio.isFinite() && ratio > 0) ratio else 0.0
        check()
    }

    override fun onPicturesLeft(count: Int) {
        // The old pictures went away, so this is another page now and not the next chapter below.
        if (count < left) hasComicFromBefore = false
        left = count
    }

    /** Call it again once [OPEN_FOR] has passed. */
    fun check() {
        val address = url ?: return
        if (!isOn() || isRecorded || clock() - since < OPEN_FOR || !(isComic || hasComicFromBefore)) return
        isRecorded = true
        onRead(address)
    }

    private fun begin(address: String) {
        url = address
        since = clock()
        isRecorded = false
        pictures.clear()
    }

    companion object {
        const val OPEN_FOR = 5000L
        const val ENOUGH_PICTURES = 3
        const val ENOUGH_LENGTH = 6.0
        const val UPRIGHT = 1.2
    }
}

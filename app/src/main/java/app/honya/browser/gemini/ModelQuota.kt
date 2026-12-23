package app.honya.browser.gemini

/** Remembers how often a model was asked and until when it must be left alone. */
class ModelQuota(private val perMinute: Int = 14) {
    private val asked = ArrayDeque<Long>()
    private var restsUntil = NEVER

    /** Milliseconds until the model may be asked again, 0 for now. */
    @Synchronized
    fun waitAt(now: Long): Long {
        while (asked.isNotEmpty() && asked.first() <= now - MINUTE) asked.removeFirst()
        val full = if (asked.size >= perMinute) asked.first() + MINUTE - now else 0
        return maxOf(full, restsUntil - now, 0)
    }

    @Synchronized
    fun askedAt(now: Long) { asked.addLast(now) }

    @Synchronized
    fun restUntil(time: Long) { restsUntil = maxOf(restsUntil, time) }

    @Synchronized
    fun forget() {
        asked.clear()
        restsUntil = NEVER
    }

    companion object {
        const val MINUTE = 60_000L
        private const val NEVER = Long.MIN_VALUE / 2

        /** Google says how long to wait. A used up day is asked about again after an hour. */
        fun restAfterLimit(body: String): Long =
            if (body.contains("PerDay", ignoreCase = true)) 60 * MINUTE
            else (Regex("\"retryDelay\":\\s*\"(\\d+)").find(body)?.groupValues?.get(1)?.toLong() ?: 60L) * 1000
    }
}

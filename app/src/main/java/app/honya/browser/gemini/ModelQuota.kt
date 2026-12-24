package app.honya.browser.gemini

/** Which of the free limits of a model is used up. */
enum class LimitKind { Minute, Day }

/** Remembers how often a model was asked and until when it must be left alone. */
class ModelQuota(private val perMinute: Int) {
    private val asked = ArrayDeque<Long>()
    private var restsUntil = NEVER
    private var reason: LimitKind? = null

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
    fun restUntil(time: Long, limit: LimitKind? = null) {
        if (time < restsUntil) return
        restsUntil = time
        reason = limit
    }

    /** The limit that keeps the model from being asked now. Null when it is free or rests for another reason. */
    @Synchronized
    fun limitAt(now: Long): LimitKind? = when {
        waitAt(now) == 0L -> null
        restsUntil > now -> reason
        else -> LimitKind.Minute
    }

    @Synchronized
    fun forget() {
        asked.clear()
        restsUntil = NEVER
        reason = null
    }

    companion object {
        const val MINUTE = 60_000L
        private const val NEVER = Long.MIN_VALUE / 2

        fun limitIn(body: String) = if (body.contains("PerDay", ignoreCase = true)) LimitKind.Day else LimitKind.Minute

        /** Google says how long to wait. A used up day is asked about again after an hour. */
        fun restAfterLimit(body: String): Long =
            if (limitIn(body) == LimitKind.Day) 60 * MINUTE
            else (Regex("\"retryDelay\":\\s*\"(\\d+)").find(body)?.groupValues?.get(1)?.toLong() ?: 60L) * 1000
    }
}

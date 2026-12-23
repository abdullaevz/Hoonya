package app.honya.browser.engine

import java.util.Locale

/** The report as plain text, to be pasted into a message. */
fun summaryOf(report: SpeedReport): String = with(report) {
    fun Double.short() = String.format(Locale.ROOT, "%.2f", this)
    listOfNotNull(
        "Hoonya Hy-MT3" + if (isPartial) ", STOPPED EARLY" else "",
        phone,
        processor,
        "balloon: ${balloonSeconds.short()} s (${tokensPerSecond.short()} tokens/s), ${laps.size} balloons in ${minutes.short()} min",
        "first minute: ${firstMinute.short()} s, last minute: ${lastMinute.short()} s",
        "page of $pageSize: ${pageSeconds.short()} s, $pageKept numbers kept",
        "threads: " + threadSpeeds.joinToString { (threads, seconds) -> "$threads = ${seconds.short()} s" },
        "temperature: ${before.temperature} -> ${after.temperature} C, highest $hottest, thermal status $worstThermal" +
            if (stoppedByHeat) ", STOPPED BY HEAT" else "",
        "battery: ${before.percent} -> ${after.percent} %" + (usedCharge?.let { ", ${it.toDouble().short()} mAh" } ?: ""),
        "memory: $memoryMb MB, loading: ${loadSeconds.short()} s",
    ).joinToString("\n")
}

package app.honya.browser.engine

/** Calls into engine.cpp. The names must match jni.cpp. */
internal object NativeEngine {
    external fun prepare(libraryFolder: ByteArray)
    external fun processor(): ByteArray
    external fun avoidFastestCores(needed: Int): Int
    external fun open(path: ByteArray, threads: Int): Long
    external fun setThreads(handle: Long, threads: Int)
    external fun ask(handle: Long, prompt: ByteArray, maxTokens: Int, numbers: LongArray): ByteArray?
    external fun cancel(handle: Long)
    external fun close(handle: Long)
}

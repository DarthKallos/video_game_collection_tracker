package com.example.cartfolio.lookup

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Spaces out requests so that no more than [max] are sent in any [windowMs]. */
internal class Pacer(
    private val max: Int,
    private val windowMs: Long,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val sent = ArrayDeque<Long>()
    private val mutex = Mutex()

    /** Waits for a free slot and takes it. [onWait] gets the seconds left, once a second. */
    suspend fun take(onWait: (Int) -> Unit) = mutex.withLock {
        while (true) {
            val time = now()
            // A time in the future means the clock was changed
            sent.removeAll { it > time || time - it >= windowMs }
            if (sent.size < max) break
            countDown(sent.first() + windowMs - time, onWait)
        }
        sent.addLast(now())
    }
}

/** Waits [ms], reporting the seconds left as it goes. */
internal suspend fun countDown(ms: Long, onWait: (Int) -> Unit) {
    var left = ms
    while (left > 0) {
        onWait(((left + 999) / 1000).toInt())
        val step = minOf(left, 1000L)
        delay(step)
        left -= step
    }
}

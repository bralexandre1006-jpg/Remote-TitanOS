package be.titanremote.app

import kotlinx.coroutines.runBlocking
import java.util.Timer
import kotlin.concurrent.schedule

/** Minuteur d'extinction : tourne tant que l'app est ouverte (même réduite). */
object Sleep {
    private var timer: Timer? = null

    fun set(@Suppress("UNUSED_PARAMETER") ctx: Any?, at: Long) {
        val store = Store()
        store.sleepAt = at; store.sleepTotal = (at - System.currentTimeMillis()).coerceAtLeast(1)
        arm(at)
    }

    fun arm(at: Long) {
        timer?.cancel()
        timer = Timer(true).apply {
            schedule(maxOf(0L, at - System.currentTimeMillis())) {
                val store = Store(); store.sleepAt = 0
                val tv = Tv(store)
                runBlocking { runCatching { tv.powerOff() } }
                tv.close()
            }
        }
    }

    fun cancel(@Suppress("UNUSED_PARAMETER") ctx: Any?) { Store().sleepAt = 0; timer?.cancel(); timer = null }
}

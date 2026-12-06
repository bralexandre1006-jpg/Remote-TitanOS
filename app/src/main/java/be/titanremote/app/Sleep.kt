package be.titanremote.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.runBlocking

object Sleep {
    private fun pi(ctx: Context) = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, SleepReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun set(ctx: Context, at: Long) {
        val store = Store(ctx)
        store.sleepAt = at; store.sleepTotal = (at - System.currentTimeMillis()).coerceAtLeast(1)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx))
    }

    fun cancel(ctx: Context) {
        Store(ctx).sleepAt = 0
        ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx))
    }
}

class SleepReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val res = goAsync()
        Thread {
            try {
                val store = Store(ctx)
                store.sleepAt = 0
                val tv = Tv(store)
                runBlocking { runCatching { tv.powerOff() } }
                tv.close()
            } finally { res.finish() }
        }.start()
    }
}

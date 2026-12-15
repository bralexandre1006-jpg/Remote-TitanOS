package be.titanremote.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

object HapticFeedbackConstants {
    const val KEYBOARD_TAP = 0; const val CLOCK_TICK = 1; const val CONFIRM = 2
    const val LONG_PRESS = 3; const val VIRTUAL_KEY = 4
}

class NoHaptics { fun performHapticFeedback(@Suppress("UNUSED_PARAMETER") t: Int) = true }
val LocalView = staticCompositionLocalOf { NoHaptics() }

object Context
val LocalContext = staticCompositionLocalOf { Context }

object Toaster {
    var message by mutableStateOf<String?>(null)
    var stamp by mutableStateOf(0L)
}

object Toast {
    const val LENGTH_SHORT = 0
    const val LENGTH_LONG = 1
    class Msg(private val text: String) { fun show() { Toaster.message = text; Toaster.stamp = System.nanoTime() } }
    fun makeText(@Suppress("UNUSED_PARAMETER") c: Any?, text: CharSequence, @Suppress("UNUSED_PARAMETER") d: Int) = Msg(text.toString())
}

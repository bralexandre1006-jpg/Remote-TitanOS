package be.titanremote.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import android.view.HapticFeedbackConstants
import kotlin.math.pow

private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun easeInOut(x: Float) = if (x < .5f) 4 * x * x * x else 1 - (-2 * x + 2).pow(3) / 2
private fun easeOut(x: Float) = 1 - (1 - x).pow(3)
private fun backOut(x: Float): Float { val c1 = 1.70158f * 1.3f; val c3 = c1 + 1; return 1 + c3 * (x - 1).pow(3) + c1 * (x - 1).pow(2) }
private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

private val Red = Color(0xFFE50914)

@Composable
fun Splash(onReveal: () -> Unit, onDone: () -> Unit) {
    val t = remember { Animatable(0f) }
    val view = LocalView.current
    LaunchedEffect(Unit) {
        var revealed = false; var buzzed = false
        t.animateTo(2200f, tween(2200, easing = LinearEasing)) {
            if (!buzzed && value >= 560f) { buzzed = true; view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
            if (!revealed && value >= 1600f) { revealed = true; onReveal() }
        }
        onDone()
    }
    val ms = t.value

    val lw = easeInOut(seg(ms, 80f, 80f + 520 * .55f))
    val lh = easeInOut(seg(ms, 80f + 520 * .55f, 600f))
    val burst = seg(ms, 520f, 1220f)
    val logoP = seg(ms, 560f, 1460f)
    val out = easeOut(seg(ms, 1650f, 2100f))

    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = 1 - out; scaleX = 1 + .25f * out; scaleY = 1 + .25f * out }
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        if (burst > 0f) {
            val a = if (burst < .3f) burst / .3f else lerp(1f, .25f, (burst - .3f) / .7f)
            val sc = lerp(.2f, 1.1f, easeOut(burst))
            Box(Modifier.size(420.dp).graphicsLayer { scaleX = sc; scaleY = sc; alpha = a }
                .background(Brush.radialGradient(
                    0f to Color.White.copy(alpha = .9f), .35f to Red.copy(alpha = .35f), .65f to Color.Transparent, 1f to Color.Transparent)))
        }
        if (ms in 80f..600f) {
            Box(Modifier
                .size(width = (300 * lw).dp, height = lerp(3f, 190f, lh).dp)
                .graphicsLayer { alpha = 1 - lh }
                .shadow(18.dp, RoundedCornerShape(lerp(3f, 24f, lh).dp), ambientColor = Red, spotColor = Color.White)
                .background(Color.White, RoundedCornerShape(lerp(3f, 24f, lh).dp)))
        }
        if (logoP > 0f) {
            val sc = lerp(.55f, 1f, backOut(logoP))
            val glow = if (logoP < .6f) logoP / .6f else lerp(1f, .6f, (logoP - .6f) / .4f)
            Box(Modifier.size(320.dp).graphicsLayer { alpha = glow * logoP.coerceAtMost(.6f) / .6f; scaleX = sc; scaleY = sc }
                .background(Brush.radialGradient(listOf(Red.copy(alpha = .55f), Color.Transparent))))
            Image(painterResource(R.drawable.tv_logo), null,
                Modifier.width(230.dp)
                    .graphicsLayer { scaleX = sc; scaleY = sc; alpha = (logoP / .6f).coerceAtMost(1f) }
                    .blur((6 * (1 - (logoP / .6f).coerceAtMost(1f))).dp))
        }
        val scan = seg(ms, 520f, 1420f)
        if (scan in 0.001f..0.999f) {
            val a = if (scan < .3f) scan / .3f else 1 - (scan - .3f) / .7f
            Canvas(Modifier.fillMaxSize()) {
                var y = 0f
                while (y < size.height) {
                    drawLine(Color.White.copy(alpha = .06f * a), Offset(0f, y), Offset(size.width, y), 1f); y += 3 * density
                }
            }
        }
    }
}

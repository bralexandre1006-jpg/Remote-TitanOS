package be.titanremote.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.abs

private val WInk = Color(0xFFF2F2F4)
private val WRed = Color(0xFFD10F17)

/** Widget rectangle : pavé tactile à gauche, grille 3×3 à droite (base 372×194 dp). */
@Composable
fun WidgetRemote(store: Store, tv: Tv, black: Boolean = false) {
    val scope = rememberCoroutineScope()
    var lastUse by remember { mutableLongStateOf(System.currentTimeMillis()) }
    fun act(block: suspend () -> Unit) { lastUse = System.currentTimeMillis(); scope.launch { runCatching { block() } } }
    var on by remember { mutableStateOf(true) }
    var lockUntil by remember { mutableLongStateOf(0L) }
    var wifiOk by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        tv.connect()
        while (true) withContext(Dispatchers.IO) {
            wifiOk = onHomeWifi(Context, store.ip)
            val active = System.currentTimeMillis() - lastUse < 60_000
            if (active && System.currentTimeMillis() > lockUntil && !tv.passive) on = tv.isOn
            delay(3000)
            if (active) tv.keepWarm() else if (tv.isOn) tv.close()
        }
    }
    val youtube = DEFAULT_APPS.first { it.code == "youtube" }

    Box(Modifier.fillMaxSize().background(if (black) Color.Black else Color(0xFF0B0B0C)), Alignment.Center) {
        if (!store.paired) {
            Text("Ouvre l'app Philips pour appairer la TV", color = WInk, fontSize = 14.sp)
            return@Box
        }
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TouchPad(
                onDir = { act { tv.key(it) } }, onOk = { act { tv.key(TitanClient.KEY_OK) } },
                onBack = { act { tv.key(TitanClient.KEY_BACK) } }, onPlayPause = { act { tv.key(TitanClient.KEY_PLAYPAUSE) } },
                modifier = Modifier.size(162.dp)
            )
            Column(Modifier.size(162.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(46.dp), Alignment.Center) {
                        Box(Modifier.requiredSize(76.dp).graphicsLayer { scaleX = 46f / 76f; scaleY = 46f / 76f }) {
                            PowerButton(if (!wifiOk) 2 else if (on) 0 else 1) {
                                if (!wifiOk) return@PowerButton
                                if (on) { on = false; act { tv.powerOff() } } else { on = true; act { tv.powerOn() } }
                                lockUntil = System.currentTimeMillis() + 12000
                            }
                        }
                    }
                    Pressable({ act { tv.launch(youtube) } }, Modifier.size(46.dp).neu(CircleShape, 8.dp), CircleShape) {
                        Image(painterResource("logo_youtube.png"), null, Modifier.height(17.dp))
                    }
                    Pressable({ act { tv.mute() } }, Modifier.size(46.dp).neu(CircleShape, 8.dp), CircleShape) {
                        Icon(Icons.Default.VolumeOff, null, tint = WInk, modifier = Modifier.size(20.dp))
                    }
                }
                HVolume(onUp = { act { tv.volUp() } }, onDown = { act { tv.volDown() } })
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Pressable({ act { tv.key(TitanClient.KEY_BACK) } }, Modifier.size(46.dp).neu(CircleShape, 8.dp), CircleShape) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = WInk, modifier = Modifier.size(20.dp))
                    }
                    Pressable({ act { tv.key(TitanClient.KEY_HOME) } }, Modifier.size(46.dp).neu(CircleShape, 8.dp), CircleShape) {
                        Icon(Icons.Default.Home, null, tint = WInk, modifier = Modifier.size(22.dp))
                    }
                    Pressable({ act { tv.ambiance() } }, Modifier.size(46.dp).neu(CircleShape, 8.dp), CircleShape) {
                        Image(painterResource("logo_moon.png"), null, Modifier.size(20.dp))
                    }
                }
            }
        }
    }
}

/** Volume tactile horizontal : glisser vers la droite = +, vers la gauche = −, tap à droite/gauche. */
@Composable
private fun HVolume(onUp: () -> Unit, onDown: () -> Unit) {
    val shape = RoundedCornerShape(23.dp)
    val scope = rememberCoroutineScope()
    var finger by remember { mutableStateOf<Offset?>(null) }
    var last by remember { mutableStateOf(Offset.Zero) }
    finger?.let { last = it }
    val touchA by animateFloatAsState(if (finger != null) 1f else 0f, tween(if (finger != null) 80 else 350), label = "ta")
    val edge = remember { Animatable(0f) }
    var edgeUp by remember { mutableStateOf(true) }
    fun step(up: Boolean) {
        if (up) onUp() else onDown()
        edgeUp = up
        scope.launch { edge.snapTo(1f); edge.animateTo(0f, tween(380, easing = FastOutSlowInEasing)) }
    }
    Box(Modifier.fillMaxWidth().height(46.dp).clip(shape)
        .background(Brush.linearGradient(listOf(Color(0xFF141517), Color(0xFF1B1C20))), shape)
        .border(1.5.dp, Brush.verticalGradient(listOf(Color.Black.copy(alpha = .8f), Color.Transparent, Color.White.copy(alpha = .06f))), shape)
        .pointerInput(Unit) {
            val stepPx = 16.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown()
                var anchor = down.position.x
                var moved = false
                val t0 = System.currentTimeMillis()
                finger = down.position
                while (true) {
                    val ev = awaitPointerEvent()
                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) break
                    finger = ch.position
                    val dx = ch.position.x - anchor
                    if (abs(dx) > stepPx) { step(dx > 0); anchor = ch.position.x; moved = true }
                    else if (abs(ch.position.x - down.position.x) > 6.dp.toPx()) moved = true
                    ch.consume()
                }
                if (!moved && System.currentTimeMillis() - t0 < 400) step(down.position.x > size.width / 2f)
                finger = null
            }
        }, Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val g = 10.dp.toPx()
            var y = g / 2 + (size.height % g) / 2
            while (y < size.height) {
                var x = g / 2
                while (x < size.width) {
                    val near = (1 - kotlin.math.hypot(x - last.x, y - last.y) / (40.dp.toPx())).coerceIn(0f, 1f) * touchA
                    drawCircle(if (near > 0f) WRed.copy(alpha = .15f + .75f * near) else Color.White.copy(alpha = .07f),
                        (1.1f + near) * density, Offset(x, y))
                    x += g
                }
                y += g
            }
            if (edge.value > 0f) {
                val w = 50.dp.toPx(); val e = edge.value
                drawRect(if (edgeUp) Brush.horizontalGradient(listOf(Color.Transparent, WRed.copy(alpha = .45f * e)), size.width - w, size.width)
                         else Brush.horizontalGradient(listOf(WRed.copy(alpha = .45f * e), Color.Transparent), 0f, w))
            }
            if (touchA > 0f) drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .8f * touchA), Color.Transparent), last, 12.dp.toPx()), 12.dp.toPx(), last)
        }
        Icon(Icons.Default.VolumeDown, null, tint = WInk.copy(alpha = .85f), modifier = Modifier.size(20.dp))
    }
}

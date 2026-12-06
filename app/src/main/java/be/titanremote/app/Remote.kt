package be.titanremote.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot

private val BgTop = Color(0xFF1F2024)
private val BgMid = Color(0xFF121214)
private val BgBot = Color(0xFF0B0B0C)
private val NeuA = Color(0xFF26272B)
private val NeuB = Color(0xFF18191C)
private val Ink = Color(0xFFF2F2F4)
private val RedA = Color(0xFFFF4D4D)
private val RedB = Color(0xFFD10F17)
private val RedC = Color(0xFF9C070D)
private val GreenA = Color(0xFF5BE584)
private val GreenB = Color(0xFF22B14C)
private val GreenC = Color(0xFF117A31)

fun Modifier.neu(shape: Shape, elevation: Dp = 14.dp) = this
    .shadow(elevation, shape, ambientColor = Color.Black, spotColor = Color.Black)
    .background(Brush.linearGradient(listOf(NeuA, NeuB)), shape)
    .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .08f), Color.Transparent, Color.Black.copy(alpha = .35f))), shape)

@Composable
fun Pressable(onClick: () -> Unit, modifier: Modifier = Modifier,
              shape: Shape = RoundedCornerShape(18.dp),
              onLongClick: (() -> Unit)? = null,
              pressedScale: Float = 0.9f,
              content: @Composable BoxScope.() -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f,
        spring(dampingRatio = 0.45f, stiffness = if (pressed) 1400f else 380f), label = "s")
    val dim by animateFloatAsState(if (pressed) .82f else 1f, tween(120), label = "d")
    val view = LocalView.current
    Box(
        modifier.graphicsLayer { scaleX = scale; scaleY = scale; alpha = dim }.clip(shape).pointerInput(onLongClick) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    tryAwaitRelease(); pressed = false
                },
                onTap = { onClick() },
                onLongPress = onLongClick?.let { cb -> { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); cb() } }
            )
        }, contentAlignment = Alignment.Center, content = content
    )
}

@Composable
private fun Modifier.appear(started: Boolean, index: Int): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(started) {
        if (started) { delay(index * 55L); p.animateTo(1f, spring(dampingRatio = .62f, stiffness = 220f)) }
    }
    return graphicsLayer {
        val v = p.value
        alpha = v.coerceIn(0f, 1f); translationY = (1 - v) * 60f * density
        scaleX = .9f + .1f * v; scaleY = .9f + .1f * v
    }
}

private fun openLetterboxd(ctx: Context) {
    val pkg = "com.letterboxd.letterboxd"
    val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
    try {
        if (i != null) ctx.startActivity(i)
        else ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")))
    } catch (e: Exception) {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://letterboxd.com")))
    }
}

@Composable
fun RemoteScreen(store: Store, tv: Tv, started: Boolean, onReset: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    fun act(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (e: Exception) {
            Toast.makeText(ctx, "${e.javaClass.simpleName}: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    var on by remember { mutableStateOf(true) }
    var lockUntil by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        tv.connect()
        while (true) {
            if (System.currentTimeMillis() > lockUntil) on = tv.isOn
            delay(3000); tv.keepWarm()
        }
    }

    var recCode by remember { mutableStateOf<String?>(null) }
    val recBuf = remember { mutableStateListOf<Int>() }
    fun sendKey(code: Int) {
        if (recCode != null) recBuf.add(code)
        act { tv.key(code) }
    }
    fun launchApp(app: TvApp) {
        if (recCode != null) return
        act {
            val ok = tv.launch(app)
            if (!ok) Toast.makeText(ctx, when (app.method) {
                Method.SOURCE -> "Sources ouvertes — choisis avec les flèches"
                Method.MACRO -> "${app.label} : appui long pour apprendre le chemin"
                else -> "${app.label} indisponible"
            }, Toast.LENGTH_SHORT).show()
        }
    }
    fun learn(app: TvApp) {
        if (recCode == app.code) {
            store.setMacro(app.code, recBuf.joinToString(","))
            recCode = null
            Toast.makeText(ctx, "Chemin ${app.label} enregistré (${recBuf.size} étapes)", Toast.LENGTH_SHORT).show()
        } else {
            recBuf.clear(); recCode = app.code
            act { tv.key(TitanClient.KEY_HOME) }
            Toast.makeText(ctx, "Navigue jusqu'à ${app.label} + OK, puis ré-appui long", Toast.LENGTH_LONG).show()
        }
    }
    val apps = DEFAULT_APPS.associateBy { it.code }

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(BgTop, BgMid, BgBot)))
            .systemBarsPadding()
    ) {
        val f = minOf(1f, maxWidth.value / 390f, maxHeight.value / 790f)
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density * f, d.fontScale)) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 26.dp),
                verticalArrangement = Arrangement.Center
            ) {
                recCode?.let {
                    Box(Modifier.fillMaxWidth().background(RedB.copy(alpha = .18f), RoundedCornerShape(16.dp)).padding(12.dp)) {
                        Text("Apprentissage : navigue (flèches + OK) jusqu'à l'app puis ré-appui long sur IPTV. Étapes : ${recBuf.size}",
                            color = Ink, fontSize = 13.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                }

                Row(Modifier.fillMaxWidth().appear(started, 0), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    PowerButton(on) {
                        if (on) { on = false; act { tv.powerOff() } } else { on = true; act { tv.powerOn() } }
                        lockUntil = System.currentTimeMillis() + 12000
                    }
                    Pressable({ openLetterboxd(ctx) }, Modifier.size(76.dp).neu(CircleShape), CircleShape) {
                        Image(painterResource(R.drawable.logo_lbxd), null, Modifier.width(46.dp))
                    }
                    Pressable({ act { tv.mute() } }, Modifier.size(76.dp).neu(CircleShape), CircleShape) {
                        Icon(Icons.Default.VolumeOff, null, tint = Ink, modifier = Modifier.size(32.dp))
                    }
                }
                Spacer(Modifier.height(24.dp))

                val pill = RoundedCornerShape(24.dp)
                Row(Modifier.fillMaxWidth().appear(started, 1), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    AppPill(R.drawable.logo_netflix, 32.dp, Modifier.weight(1f)) { launchApp(apps.getValue("netflix")) }
                    AppPill(R.drawable.logo_youtube, 46.dp, Modifier.weight(1f)) { launchApp(apps.getValue("youtube")) }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().appear(started, 2), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    val iptv = apps.getValue("smartone_iptv")
                    AppPill(R.drawable.logo_iptv, 34.dp, Modifier.weight(1f), onLong = { learn(iptv) }) { launchApp(iptv) }
                    AppPill(R.drawable.logo_usb, 44.dp, Modifier.weight(1f)) { launchApp(apps.getValue("usb")) }
                }
                Spacer(Modifier.height(28.dp))

                Box(Modifier.fillMaxWidth().appear(started, 3), Alignment.Center) {
                    DPad(
                        onDir = { sendKey(it) },
                        onOk = { sendKey(TitanClient.KEY_OK) },
                    )
                }
                Spacer(Modifier.height(26.dp))

                Row(Modifier.fillMaxWidth().appear(started, 4), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Rocker(onUp = { act { tv.volUp() } }, onDown = { act { tv.volDown() } }) {
                        Icon(Icons.Default.VolumeDown, null, tint = Ink, modifier = Modifier.size(28.dp))
                    }
                    Pressable({ sendKey(TitanClient.KEY_HOME) }, Modifier.size(86.dp).neu(CircleShape), CircleShape,
                        onLongClick = onReset) {
                        Icon(Icons.Default.Home, null, tint = Ink, modifier = Modifier.size(38.dp))
                    }
                    Rocker(onUp = { sendKey(TitanClient.KEY_BACK) }, onDown = { sendKey(TitanClient.KEY_PLAYPAUSE) },
                        top = Icons.AutoMirrored.Rounded.ArrowBack, bottom = Icons.Rounded.PlayArrow) {
                        Box(Modifier.size(22.dp, 2.dp).background(Ink.copy(alpha = .18f), CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun PowerButton(on: Boolean, onClick: () -> Unit) {
    val a by animateColorAsState(if (on) RedA else GreenA, tween(500), label = "a")
    val b by animateColorAsState(if (on) RedB else GreenB, tween(500), label = "b")
    val c by animateColorAsState(if (on) RedC else GreenC, tween(500), label = "c")
    val pulse = rememberInfiniteTransition(label = "p")
    val glow by pulse.animateFloat(.55f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "g")
    Box(Modifier.size(76.dp), Alignment.Center) {
        Box(Modifier.size(96.dp).graphicsLayer { alpha = glow }
            .background(Brush.radialGradient(listOf(b.copy(alpha = .55f), Color.Transparent)), CircleShape))
        Pressable(onClick, Modifier.size(76.dp)
            .shadow(16.dp, CircleShape, ambientColor = b, spotColor = b)
            .background(Brush.radialGradient(listOf(a, b, c), center = Offset(70f, 55f), radius = 230f), CircleShape)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent)), CircleShape),
            CircleShape, pressedScale = .86f) {
            Icon(Icons.Default.PowerSettingsNew, null, tint = Color.White, modifier = Modifier.size(38.dp))
        }
    }
}

@Composable
private fun AppPill(res: Int, h: Dp, modifier: Modifier, onLong: (() -> Unit)? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Pressable(onClick, modifier.height(70.dp).neu(shape), shape, onLongClick = onLong, pressedScale = .93f) {
        Image(painterResource(res), null, Modifier.height(h))
    }
}

@Composable
private fun Rocker(onUp: () -> Unit, onDown: () -> Unit,
                   top: ImageVector = Icons.Rounded.Add, bottom: ImageVector = Icons.Rounded.Remove,
                   mid: @Composable () -> Unit) {
    val shape = RoundedCornerShape(41.dp)
    Column(Modifier.size(82.dp, 150.dp).neu(shape).clip(shape), horizontalAlignment = Alignment.CenterHorizontally) {
        Pressable(onUp, Modifier.fillMaxWidth().weight(1f), RoundedCornerShape(0.dp), pressedScale = .8f) {
            Icon(top, null, tint = Ink, modifier = Modifier.size(30.dp).offset(y = 2.dp))
        }
        Box(Modifier.height(28.dp), Alignment.Center) { mid() }
        Pressable(onDown, Modifier.fillMaxWidth().weight(1f), RoundedCornerShape(0.dp), pressedScale = .8f) {
            Icon(bottom, null, tint = Ink, modifier = Modifier.size(30.dp).offset(y = (-2).dp))
        }
    }
}

@Composable
private fun DPad(onDir: (Int) -> Unit, onOk: () -> Unit) {
    var pressed by remember { mutableIntStateOf(-1) }
    val hl by animateFloatAsState(if (pressed >= 0) 1f else 0f, tween(if (pressed >= 0) 60 else 260), label = "h")
    var lastDir by remember { mutableIntStateOf(0) }
    if (pressed >= 0) lastDir = pressed
    val view = LocalView.current
    val keys = intArrayOf(TitanClient.KEY_RIGHT, TitanClient.KEY_DOWN, TitanClient.KEY_LEFT, TitanClient.KEY_UP)
    val nudge by animateFloatAsState(if (pressed >= 0) 1f else 0f,
        spring(dampingRatio = .4f, stiffness = if (pressed >= 0) 1500f else 400f), label = "n")

    Box(Modifier.size(286.dp), Alignment.Center) {
        Box(Modifier.fillMaxSize()
            .graphicsLayer {
                val dx = when (lastDir) { 0 -> 1f; 2 -> -1f; else -> 0f }
                val dy = when (lastDir) { 1 -> 1f; 3 -> -1f; else -> 0f }
                rotationY = dx * 6f * nudge; rotationX = -dy * 6f * nudge
                cameraDistance = 12f * density
            }
            .neu(CircleShape, 18.dp)
            .pointerInput(Unit) {
                detectTapGestures(onPress = { o ->
                    val cx = size.width / 2f; val cy = size.height / 2f
                    val dx = o.x - cx; val dy = o.y - cy
                    if (hypot(dx, dy) < size.width * 0.23f) return@detectTapGestures
                    var ang = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
                    if (ang < 0) ang += 360f
                    val q = (((ang + 45f) % 360f) / 90f).toInt()
                    pressed = q
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    onDir(keys[q])
                    tryAwaitRelease(); pressed = -1
                })
            }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                drawArc(Color.White.copy(alpha = .05f), 225f, 90f, true)
                drawArc(Color.White.copy(alpha = .09f * hl), lastDir * 90f - 45f, 90f, true)
                val c = center
                for (k in 0 until 4) {
                    val a = Math.toRadians(45.0 + k * 90.0)
                    val e = Offset(c.x + (r * kotlin.math.cos(a)).toFloat(), c.y + (r * kotlin.math.sin(a)).toFloat())
                    drawLine(Color.Black.copy(alpha = .75f), c, e, 1.6f * density)
                    drawLine(Color.White.copy(alpha = .05f), c + Offset(0f, 1.2f * density), e + Offset(0f, 1.2f * density), 1f * density)
                }
                drawCircle(Color(0xFF0D0D0F), 66.dp.toPx())
                drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = .9f), Color.Transparent), c, 70.dp.toPx()), 66.dp.toPx())
            }
            Arrow(Icons.Default.ArrowDropUp, Alignment.TopCenter, pressed == 3)
            Arrow(Icons.Default.ArrowDropDown, Alignment.BottomCenter, pressed == 1)
            Arrow(Icons.Default.ArrowLeft, Alignment.CenterStart, pressed == 2)
            Arrow(Icons.Default.ArrowRight, Alignment.CenterEnd, pressed == 0)
        }
        Pressable(onOk, Modifier.size(116.dp).neu(CircleShape, 10.dp), CircleShape, pressedScale = .9f) {
            Text("OK", color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun BoxScope.Arrow(icon: ImageVector, align: Alignment, active: Boolean) {
    val s by animateFloatAsState(if (active) .78f else 1f, spring(.4f, if (active) 1500f else 450f), label = "a")
    val col by animateColorAsState(if (active) Color.White else Ink.copy(alpha = .92f), label = "c")
    Box(Modifier.align(align).padding(18.dp).size(48.dp), Alignment.Center) {
        Icon(icon, null, tint = col, modifier = Modifier.size(48.dp).graphicsLayer { scaleX = s; scaleY = s })
    }
}

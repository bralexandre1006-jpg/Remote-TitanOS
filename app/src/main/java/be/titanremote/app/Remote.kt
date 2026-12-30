package be.titanremote.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.*
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import kotlin.math.abs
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
import androidx.compose.material.icons.automirrored.rounded.Send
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
            if (e.message == "commande périmée") return@launch
            Toast.makeText(ctx, "${e.javaClass.simpleName}: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    var on by remember { mutableStateOf(true) }
    var lockUntil by remember { mutableLongStateOf(0L) }
    var epoch by remember { mutableIntStateOf(0) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        var stoppedAt = 0L
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) { stoppedAt = System.currentTimeMillis(); tv.passive = true; Thread { tv.close() }.start() }
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START) tv.passive = false
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START && stoppedAt > 0 &&
                System.currentTimeMillis() - stoppedAt > 1_500) { tv.reset(); epoch++ }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(epoch) {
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
        var typing by remember { mutableStateOf(false) }
    var showAmb by remember { mutableStateOf(false) }
    var showTimer by remember { mutableStateOf(false) }
    var sleepAt by remember { mutableLongStateOf(store.sleepAt) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); sleepAt = store.sleepAt; delay(1000) } }
    var wifiOk by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { while (true) { wifiOk = onHomeWifi(ctx, store.ip); delay(2000) } }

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
                    PowerButton(if (!wifiOk) 2 else if (on) 0 else 1) {
                        if (!wifiOk) { Toast.makeText(ctx, "Connecte-toi au Wi-Fi de la maison", Toast.LENGTH_SHORT).show(); return@PowerButton }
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

                Box(Modifier.fillMaxWidth().appear(started, 3)) {
                    TouchPad(onDir = { sendKey(it) }, onOk = { sendKey(TitanClient.KEY_OK) },
                        onBack = { sendKey(TitanClient.KEY_BACK) }, onPlayPause = { sendKey(TitanClient.KEY_PLAYPAUSE) })
                }
                Spacer(Modifier.height(26.dp))

                Row(Modifier.fillMaxWidth().appear(started, 4), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom) {
                    VolumeStrip(onUp = { act { tv.volUp() } }, onDown = { act { tv.volDown() } })
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Pressable({
                                act { if (!tv.ambiance()) Toast.makeText(ctx, "Vidéo : " + (Dial.lastError ?: "échec"), Toast.LENGTH_LONG).show() }
                            }, Modifier.size(52.dp).neu(CircleShape, 10.dp), CircleShape, onLongClick = { showAmb = true }) {
                                Image(painterResource(R.drawable.logo_moon), null, Modifier.size(26.dp))
                            }
                            Pressable({ showTimer = true }, Modifier.size(52.dp).neu(CircleShape, 10.dp), CircleShape) {
                                TimerIcon(sleepAt, store.sleepTotal, now)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Pressable({ sendKey(TitanClient.KEY_HOME) }, Modifier.size(86.dp).neu(CircleShape), CircleShape,
                            onLongClick = onReset) {
                            Icon(Icons.Default.Home, null, tint = Ink, modifier = Modifier.size(38.dp))
                        }
                    }
                    Rocker(onUp = { sendKey(TitanClient.KEY_BACK) }, onDown = { typing = true },
                        top = Icons.AutoMirrored.Rounded.ArrowBack, bottom = Icons.Default.Keyboard) {
                        Box(Modifier.size(22.dp, 2.dp).background(Ink.copy(alpha = .18f), CircleShape))
                    }
                }
            }
        }
        AnimatedVisibility(typing, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(spring(.8f, 400f)) { it } + fadeIn(),
            exit = slideOutVertically(tween(180)) { it } + fadeOut()) {
            KeyboardBar(
                onSend = { str -> act { str.forEach { tv.type(it) } } },
                onClose = { typing = false })
        }
        Sheet(showAmb, { showAmb = false }) { AmbianceSheet(store) { showAmb = false; act { tv.ambiance() } } }
        Sheet(showTimer, { showTimer = false }) {
            TimerSheet(sleepAt > now, onPick = { at -> Sleep.set(ctx, at); sleepAt = at; showTimer = false
                Toast.makeText(ctx, "La TV s'éteindra à " + java.text.SimpleDateFormat("HH:mm").format(java.util.Date(at)), Toast.LENGTH_SHORT).show() },
                onCancel = { Sleep.cancel(ctx); sleepAt = 0; showTimer = false })
        }
    }
}

fun onHomeWifi(ctx: Context, tvIp: String): Boolean {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val prefix = tvIp.substringBeforeLast(".", "")
    @Suppress("DEPRECATION")
    return cm.allNetworks.any { net ->
        val caps = cm.getNetworkCapabilities(net) ?: return@any false
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return@any false
        val addrs = cm.getLinkProperties(net)?.linkAddresses ?: return@any true
        prefix.isEmpty() || addrs.any { it.address.hostAddress?.substringBeforeLast(".") == prefix }
    }
}

@Composable
private fun KeyboardBar(onSend: (String) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val fr = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    LaunchedEffect(Unit) { fr.requestFocus(); kb?.show() }
    fun send() {
        if (text.isEmpty()) return
        onSend(text); text = ""
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
    val shape = RoundedCornerShape(30.dp)
    Row(
        Modifier.fillMaxWidth().imePadding().padding(16.dp).height(60.dp).neu(shape, 18.dp)
            .pointerInput(Unit) { detectTapGestures { fr.requestFocus() } }.padding(start = 8.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Pressable({ kb?.hide(); onClose() }, Modifier.size(44.dp), CircleShape) {
            Icon(Icons.Default.Close, null, tint = Ink.copy(alpha = .7f), modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(6.dp))
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) Text("Écris puis envoie sur la TV", color = Ink.copy(alpha = .35f), fontSize = 16.sp)
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = TextStyle(color = Ink, fontSize = 17.sp),
                cursorBrush = SolidColor(RedB),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(); kb?.hide(); onClose() }),
                modifier = Modifier.fillMaxWidth().focusRequester(fr)
            )
        }
        val on = text.isNotEmpty()
        val sc by animateFloatAsState(if (on) 1f else .6f, spring(.5f, 500f), label = "sb")
        Pressable({ send() }, Modifier.size(44.dp).graphicsLayer { scaleX = sc; scaleY = sc; alpha = if (on) 1f else .35f }
            .background(Brush.radialGradient(listOf(RedA, RedB, RedC)), CircleShape), CircleShape) {
            Icon(Icons.AutoMirrored.Rounded.Send, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun TouchPad(onDir: (Int) -> Unit, onOk: () -> Unit, onBack: () -> Unit, onPlayPause: () -> Unit) {
    var pendingTap by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var finger by remember { mutableStateOf<Offset?>(null) }
    val trail = remember { mutableStateListOf<Offset>() }
    val ring = remember { Animatable(0f) }
    var ringAt by remember { mutableStateOf(Offset.Zero) }
    val edge = remember { Animatable(0f) }
    var edgeDir by remember { mutableIntStateOf(0) }
    val outer = RoundedCornerShape(46.dp)
    val inner = RoundedCornerShape(38.dp)
    val touchA by animateFloatAsState(if (finger != null) 1f else 0f, tween(if (finger != null) 80 else 350), label = "t")
    val press by animateFloatAsState(if (finger != null) .985f else 1f, spring(.5f, 600f), label = "p")
    var lastFinger by remember { mutableStateOf(Offset.Zero) }
    finger?.let { lastFinger = it }

    fun step(dir: Int) {
        onDir(dirKey(dir)); view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        edgeDir = dir
        scope.launch { edge.snapTo(1f); edge.animateTo(0f, tween(420, easing = FastOutSlowInEasing)) }
    }

    Box(
        Modifier.fillMaxWidth().height(300.dp)
            .graphicsLayer { scaleX = press; scaleY = press }
            .neu(outer, 16.dp).padding(9.dp)
    ) {
        Box(
            Modifier.fillMaxSize().clip(inner)
                .background(Brush.linearGradient(listOf(Color(0xFF141517), Color(0xFF1B1C20))), inner)
                .border(1.5.dp, Brush.verticalGradient(listOf(Color.Black.copy(alpha = .8f), Color.Transparent, Color.White.copy(alpha = .06f))), inner)
                .pointerInput(Unit) {
                    val firstPx = 28.dp.toPx(); val nextPx = 150.dp.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val t0 = System.currentTimeMillis()
                        var anchor = down.position
                        var moved = false
                        var lastDir = -1
                        var lastStepAt = 0L
                        var longDone = false
                        val hist = ArrayDeque<Pair<Long, Offset>>()
                        finger = down.position; trail.clear(); trail.add(down.position)
                        while (true) {
                            val ev = withTimeoutOrNull(60) { awaitPointerEvent() }
                            val now = System.currentTimeMillis()
                            if (ev != null) {
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val p = ch.position
                                finger = p
                                hist.addLast(now to p); while (hist.size > 1 && now - hist.first().first > 90) hist.removeFirst()
                                trail.add(p); if (trail.size > 16) trail.removeAt(0)
                                val dx = p.x - anchor.x; val dy = p.y - anchor.y
                                val need = if (lastDir < 0) firstPx else nextPx
                                if (abs(dx) > need || abs(dy) > need) {
                                    val dir = if (abs(dx) > abs(dy)) (if (dx > 0) 0 else 2) else (if (dy > 0) 1 else 3)
                                    step(dir); anchor = p; moved = true; lastDir = dir; lastStepAt = now
                                } else if (hypot(dx, dy) > 12.dp.toPx()) moved = true
                                ch.consume()
                            } else {
                                if (!moved && !longDone && now - t0 > 500) {
                                    longDone = true; onBack()
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    ringAt = down.position
                                    scope.launch { ring.snapTo(0f); ring.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
                                }
                                if (lastDir >= 0 && now - lastStepAt > 800) { step(lastDir); lastStepAt = now - 550 }
                                if (trail.size > 1) trail.removeAt(0)
                            }
                        }
                        val now = System.currentTimeMillis()
                        if (longDone) {
                        } else if (!moved && now - t0 < 350) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            if (pendingTap?.isActive == true) {
                                pendingTap?.cancel(); pendingTap = null; onPlayPause()
                                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            } else pendingTap = scope.launch { delay(250); onOk() }
                            ringAt = down.position
                            scope.launch { ring.snapTo(0f); ring.animateTo(1f, tween(500, easing = FastOutSlowInEasing)) }
                        } else if (lastDir >= 0 && hist.size > 1) {
                            val (ta, pa) = hist.first(); val (tb, pb) = hist.last()
                            val dt = (tb - ta).coerceAtLeast(1)
                            val v = hypot(pb.x - pa.x, pb.y - pa.y) / dt / density
                            val extra = 0
                            if (extra > 0 && now - tb < 80) scope.launch {
                                repeat(extra) { i -> delay(70L + i * 30L); step(lastDir) }
                            }
                        }
                        finger = null; trail.clear()
                    }
                }
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val g = 22.dp.toPx()
                val glowR = 90.dp.toPx()
                var y = g / 2
                while (y < size.height) {
                    var x = g / 2
                    while (x < size.width) {
                        val d = hypot(x - lastFinger.x, y - lastFinger.y)
                        val near = (1 - d / glowR).coerceIn(0f, 1f) * touchA
                        drawCircle(lerpColor(Color.White.copy(alpha = .07f), RedA.copy(alpha = .9f), near), (1.3f + 1.2f * near) * density, Offset(x, y))
                        x += g
                    }
                    y += g
                }
                if (edge.value > 0f) {
                    val e = edge.value; val w = 70.dp.toPx()
                    val br = when (edgeDir) {
                        0 -> Brush.horizontalGradient(listOf(Color.Transparent, RedB.copy(alpha = .45f * e)), size.width - w, size.width)
                        2 -> Brush.horizontalGradient(listOf(RedB.copy(alpha = .45f * e), Color.Transparent), 0f, w)
                        1 -> Brush.verticalGradient(listOf(Color.Transparent, RedB.copy(alpha = .45f * e)), size.height - w, size.height)
                        else -> Brush.verticalGradient(listOf(RedB.copy(alpha = .45f * e), Color.Transparent), 0f, w)
                    }
                    drawRect(br)
                }
                for (i in 1 until trail.size) {
                    val f = i / trail.size.toFloat()
                    drawLine(RedB.copy(alpha = .6f * f), trail[i - 1], trail[i], (3 + 11 * f) * density, StrokeCap.Round)
                }
                if (touchA > 0f) {
                    drawCircle(Brush.radialGradient(listOf(RedB.copy(alpha = .45f * touchA), Color.Transparent), lastFinger, 48.dp.toPx()), 48.dp.toPx(), lastFinger)
                    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .95f * touchA), Color.White.copy(alpha = .3f * touchA), Color.Transparent), lastFinger, 17.dp.toPx()), 17.dp.toPx(), lastFinger)
                }
                if (ring.value in 0.001f..0.999f) {
                    val r = ring.value
                    drawCircle(Color.White.copy(alpha = .55f * (1 - r)), (12 + 60 * r) * density, ringAt, style = Stroke((3 - 2 * r) * density))
                    drawCircle(RedB.copy(alpha = .25f * (1 - r)), (12 + 30 * r) * density, ringAt)
                }
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, f: Float) = Color(
    a.red + (b.red - a.red) * f, a.green + (b.green - a.green) * f, a.blue + (b.blue - a.blue) * f, a.alpha + (b.alpha - a.alpha) * f)

private fun dirKey(d: Int) = when (d) {
    0 -> TitanClient.KEY_RIGHT; 1 -> TitanClient.KEY_DOWN; 2 -> TitanClient.KEY_LEFT; else -> TitanClient.KEY_UP
}

@Composable
private fun PowerButton(state: Int, onClick: () -> Unit) {
    val a by animateColorAsState(listOf(RedA, GreenA, Color(0xFF5A5B60))[state], tween(500), label = "a")
    val b by animateColorAsState(listOf(RedB, GreenB, Color(0xFF3A3B40))[state], tween(500), label = "b")
    val c by animateColorAsState(listOf(RedC, GreenC, Color(0xFF26272B))[state], tween(500), label = "c")
    val glowOn by animateFloatAsState(if (state == 2) 0f else 1f, tween(500), label = "go")
    val pulse = rememberInfiniteTransition(label = "p")
    val glow by pulse.animateFloat(.55f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "g")
    Box(Modifier.size(76.dp), Alignment.Center) {
        Box(Modifier.size(96.dp).graphicsLayer { alpha = glow * glowOn }
            .background(Brush.radialGradient(listOf(b.copy(alpha = .55f), Color.Transparent)), CircleShape))
        Pressable(onClick, Modifier.size(76.dp)
            .shadow(16.dp, CircleShape, ambientColor = b, spotColor = b)
            .background(Brush.radialGradient(listOf(a, b, c), center = Offset(70f, 55f), radius = 230f), CircleShape)
            .border(1.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = .35f), Color.Transparent)), CircleShape),
            CircleShape, pressedScale = .86f) {
            Icon(Icons.Default.PowerSettingsNew, null, tint = if (state == 2) Color(0xFF8D8E94) else Color.White, modifier = Modifier.size(38.dp))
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

@Composable
private fun TimerIcon(sleepAt: Long, total: Long, now: Long) {
    val active = sleepAt > now
    val target = if (active) ((sleepAt - now).toFloat() / total).coerceIn(0f, 1f) else 1f
    val prog by animateFloatAsState(target, tween(900), label = "tp")
    Canvas(Modifier.size(28.dp)) {
        val sw = 2.4.dp.toPx()
        val r = size.minDimension / 2 - sw
        val c = Offset(size.width / 2, size.height / 2 + 1.5.dp.toPx())
        drawLine(RedB, Offset(c.x - 3.dp.toPx(), sw / 2), Offset(c.x + 3.dp.toPx(), sw / 2), sw, StrokeCap.Round)
        val rr = r - 1.dp.toPx()
        drawCircle(Color(0xFF3A3B40), rr, c, style = Stroke(sw))
        drawArc(RedB, -90f, 360f * prog, false, Offset(c.x - rr, c.y - rr), androidx.compose.ui.geometry.Size(rr * 2, rr * 2), style = Stroke(sw, cap = StrokeCap.Round))
        drawLine(Ink, c, Offset(c.x, c.y - rr * .55f), sw, StrokeCap.Round)
    }
}

@Composable
private fun BoxScope.Sheet(visible: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible, Modifier.matchParentSize(), enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .55f)).pointerInput(Unit) { detectTapGestures { onDismiss() } })
    }
    AnimatedVisibility(visible, Modifier.align(Alignment.BottomCenter),
        enter = slideInVertically(spring(.8f, 380f)) { it }, exit = slideOutVertically(tween(200)) { it }) {
        Column(
            Modifier.fillMaxWidth()
                .shadow(30.dp, RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF25262A), NeuB)), RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .navigationBarsPadding().padding(horizontal = 22.dp).padding(top = 14.dp, bottom = 26.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(40.dp, 5.dp).background(Color(0xFF3A3B40), CircleShape))
            Spacer(Modifier.height(18.dp))
            content()
        }
    }
}

@Composable
private fun SheetBtn(text: String, modifier: Modifier, accent: Boolean = false, color: Color = Ink, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val m = if (accent) modifier.height(54.dp).shadow(12.dp, shape, spotColor = RedB).background(Brush.linearGradient(listOf(RedA, Color(0xFFB00C13))), shape)
            else modifier.height(54.dp).neu(shape, 8.dp)
    Pressable(onClick, m, shape, pressedScale = .94f) {
        Text(text, color = if (accent) Color.White else color, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TimerSheet(active: Boolean, onPick: (Long) -> Unit, onCancel: () -> Unit) {
    val view = LocalView.current
    var atMode by remember { mutableStateOf(false) }
    val cal = remember { java.util.Calendar.getInstance().apply { add(java.util.Calendar.MINUTE, 30) } }
    var dh by remember { mutableIntStateOf(0) }
    var dm by remember { mutableIntStateOf(30) }
    var ah by remember { mutableIntStateOf(cal.get(java.util.Calendar.HOUR_OF_DAY)) }
    var am by remember { mutableIntStateOf(cal.get(java.util.Calendar.MINUTE)) }

    Row(Modifier.fillMaxWidth().height(40.dp).background(Color(0xFF141517), RoundedCornerShape(12.dp)).padding(3.dp)) {
        listOf("Dans" to false, "À" to true).forEach { (l, v) ->
            val sel = atMode == v
            val bg by animateColorAsState(if (sel) Color(0xFF2E2F34) else Color.Transparent, label = "seg")
            Box(Modifier.weight(1f).fillMaxHeight().background(bg, RoundedCornerShape(10.dp))
                .pointerInput(v) { detectTapGestures { if (!sel) { atMode = v; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) } } },
                Alignment.Center) {
                Text(l, color = if (sel) Ink else Color(0xFF8A8B90), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(220.dp), Alignment.Center) {
        Box(Modifier.fillMaxWidth().height(44.dp).background(Color.White.copy(alpha = .07f), RoundedCornerShape(12.dp)))
        Crossfade(atMode, label = "wm") { at ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (!at) {
                    Wheel(24, dh, { "$it" }, { dh = it }, Modifier.width(70.dp))
                    Text("h", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(44.dp))
                    Wheel(60, dm, { "$it" }, { dm = it }, Modifier.width(70.dp))
                    Text("min", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(44.dp))
                } else {
                    Wheel(24, ah, { "%02d".format(it) }, { ah = it }, Modifier.width(80.dp))
                    Text(":", color = Ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Wheel(60, am, { "%02d".format(it) }, { am = it }, Modifier.width(80.dp))
                }
            }
        }
    }
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (active) SheetBtn("Annuler", Modifier.weight(1f), color = Color(0xFFFF5A5A)) { onCancel() }
        SheetBtn("Démarrer", Modifier.weight(1f), accent = true) {
            val at = if (!atMode) {
                if (dh == 0 && dm == 0) return@SheetBtn
                System.currentTimeMillis() + (dh * 60L + dm) * 60_000L
            } else java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, ah); set(java.util.Calendar.MINUTE, am); set(java.util.Calendar.SECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(java.util.Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            onPick(at)
        }
    }
}

@Composable
private fun Wheel(n: Int, value: Int, label: (Int) -> String, onChange: (Int) -> Unit, modifier: Modifier) {
    val itemH = 44.dp
    val loops = 400
    val state = rememberLazyListState(initialFirstVisibleItemIndex = n * (loops / 2) + value)
    val fling = rememberSnapFlingBehavior(state)
    val view = LocalView.current
    val itemPx = with(LocalDensity.current) { itemH.toPx() }
    LaunchedEffect(state) {
        snapshotFlow {
            val info = state.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2f - center) }?.index ?: 0
        }.collect { idx -> onChange(idx % n); view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
    LazyColumn(
        modifier.height(itemH * 5), state = state, flingBehavior = fling,
        contentPadding = PaddingValues(vertical = itemH * 2), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        items(n * loops) { i ->
            Box(Modifier.height(itemH).fillMaxWidth().graphicsLayer {
                val info = state.layoutInfo
                val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                val it = info.visibleItemsInfo.firstOrNull { v -> v.index == i }
                val d = if (it == null) 2.5f else ((it.offset + it.size / 2f - center) / itemPx)
                val ad = abs(d).coerceAtMost(2.5f)
                alpha = (1f - .32f * ad).coerceIn(.1f, 1f)
                rotationX = -d * 22f
                scaleX = 1f - .07f * ad; scaleY = scaleX
                cameraDistance = 8f * density
            }, contentAlignment = Alignment.Center) {
                Text(label(i % n), color = Ink, fontSize = 24.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun AmbianceSheet(store: Store, onLaunch: () -> Unit) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val list = remember { mutableStateListOf<String>().apply { addAll(store.ambianceList) } }
    var sel by remember { mutableStateOf(store.ambiance) }
    val titles = remember { mutableStateMapOf<String, String>() }
    val imgs = remember { mutableStateMapOf<String, androidx.compose.ui.graphics.ImageBitmap>() }
    list.forEach { id ->
        LaunchedEffect(id) {
            if (titles[id] != null) return@LaunchedEffect
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Dial.oembedTitle(id)?.let { titles[id] = it }
                Dial.thumb(id)?.let { b -> android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()?.let { imgs[id] = it } }
            }
        }
    }
    Text("Vidéos Ambiance", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
    Spacer(Modifier.height(4.dp))
    Text("Touche une vidéo pour la lancer · la lune lance celle en rouge", color = Color(0xFF8A8B90), fontSize = 13.sp)
    Spacer(Modifier.height(14.dp))
    Column(Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        list.forEach { id ->
            key(id) {
                val on = id == sel
                val bc by animateColorAsState(if (on) RedB else Color.Transparent, label = "bc")
                Pressable({
                    sel = id; store.ambiance = id; onLaunch()
                }, Modifier.fillMaxWidth().background(Color(0xFF141517), RoundedCornerShape(18.dp))
                    .border(1.5.dp, bc, RoundedCornerShape(18.dp)), RoundedCornerShape(18.dp), pressedScale = .97f) {
                    Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(88.dp, 50.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF26272B))) {
                            imgs[id]?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(titles[id] ?: "…", color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        if (list.size > 1) Pressable({
                            list.remove(id); store.ambianceList = list.toList()
                            if (sel == id) { sel = list.first(); store.ambiance = sel }
                            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        }, Modifier.size(38.dp), CircleShape) {
                            Icon(Icons.Default.Close, null, tint = Color(0xFF8A8B90), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    SheetBtn("+ Ajouter le lien copié", Modifier.fillMaxWidth(), accent = true) {
        val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
        val txt = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
        val v = Dial.videoId(txt)
        when {
            v == null -> Toast.makeText(ctx, "Copie d'abord un lien YouTube", Toast.LENGTH_SHORT).show()
            v in list -> Toast.makeText(ctx, "Déjà dans la liste", Toast.LENGTH_SHORT).show()
            else -> { list.add(v); store.ambianceList = list.toList(); sel = v; store.ambiance = v
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM) }
        }
    }
}

@Composable
private fun VolumeStrip(onUp: () -> Unit, onDown: () -> Unit) {
    val outer = RoundedCornerShape(41.dp)
    val inner = RoundedCornerShape(35.dp)
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var finger by remember { mutableStateOf<Offset?>(null) }
    var last by remember { mutableStateOf(Offset.Zero) }
    finger?.let { last = it }
    val touchA by animateFloatAsState(if (finger != null) 1f else 0f, tween(if (finger != null) 80 else 350), label = "ta")
    val edge = remember { Animatable(0f) }
    var edgeUp by remember { mutableStateOf(true) }
    fun step(up: Boolean) {
        if (up) onUp() else onDown()
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        edgeUp = up
        scope.launch { edge.snapTo(1f); edge.animateTo(0f, tween(380, easing = FastOutSlowInEasing)) }
    }

    Box(Modifier.size(82.dp, 150.dp).neu(outer).padding(6.dp)) {
        Box(Modifier.fillMaxSize().clip(inner)
            .background(Brush.linearGradient(listOf(Color(0xFF141517), Color(0xFF1B1C20))), inner)
            .border(1.5.dp, Brush.verticalGradient(listOf(Color.Black.copy(alpha = .8f), Color.Transparent, Color.White.copy(alpha = .06f))), inner)
            .pointerInput(Unit) {
                val stepPx = 16.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var anchor = down.position.y
                    var moved = false
                    val t0 = System.currentTimeMillis()
                    finger = down.position
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        finger = ch.position
                        val dy = ch.position.y - anchor
                        if (abs(dy) > stepPx) { step(dy < 0); anchor = ch.position.y; moved = true }
                        else if (abs(ch.position.y - down.position.y) > 8.dp.toPx()) moved = true
                        ch.consume()
                    }
                    if (!moved && System.currentTimeMillis() - t0 < 400) step(down.position.y < size.height / 2f)
                    finger = null
                }
            }, Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val g = 14.dp.toPx()
                val glowR = 50.dp.toPx()
                var y = g / 2
                while (y < size.height) {
                    var x = g / 2 + (size.width % g) / 2
                    while (x < size.width) {
                        val near = (1 - hypot(x - last.x, y - last.y) / glowR).coerceIn(0f, 1f) * touchA
                        drawCircle(lerpColor(Color.White.copy(alpha = .07f), RedA.copy(alpha = .9f), near), (1.2f + 1f * near) * density, Offset(x, y))
                        x += g
                    }
                    y += g
                }
                if (edge.value > 0f) {
                    val w = 45.dp.toPx(); val e = edge.value
                    drawRect(if (edgeUp) Brush.verticalGradient(listOf(RedB.copy(alpha = .45f * e), Color.Transparent), 0f, w)
                             else Brush.verticalGradient(listOf(Color.Transparent, RedB.copy(alpha = .45f * e)), size.height - w, size.height))
                }
                if (touchA > 0f) {
                    drawCircle(Brush.radialGradient(listOf(RedB.copy(alpha = .45f * touchA), Color.Transparent), last, 36.dp.toPx()), 36.dp.toPx(), last)
                    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = .9f * touchA), Color.White.copy(alpha = .25f * touchA), Color.Transparent), last, 13.dp.toPx()), 13.dp.toPx(), last)
                }
            }
            Icon(Icons.Default.VolumeDown, null, tint = Ink.copy(alpha = .85f), modifier = Modifier.size(28.dp))
        }
    }
}

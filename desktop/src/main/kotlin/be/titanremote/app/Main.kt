package be.titanremote.app

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val prefs = java.util.prefs.Preferences.userRoot().node("be/titanremote/philips")
private const val RATIO = 780f / 360f
private const val WRATIO = 194f / 372f

/** Certains runtimes Java ratent le fuseau Windows (UTC au lieu de Bruxelles) : on le corrige. */
private fun fixTimeZone() {
    if (!System.getProperty("os.name", "").startsWith("Windows")) return
    runCatching {
        val p = ProcessBuilder("powershell", "-NoProfile", "-Command", "(Get-TimeZone).Id; (Get-Date).ToString('zzz')")
            .redirectErrorStream(true).start()
        val lines = p.inputStream.bufferedReader().readLines().map { it.trim() }.filter { it.isNotEmpty() }
        p.waitFor()
        val off = lines.lastOrNull { Regex("^[+-]\\d\\d:\\d\\d$").matches(it) } ?: return
        val ms = (if (off[0] == '-') -1 else 1) * (off.substring(1, 3).toInt() * 3_600_000 + off.substring(4, 6).toInt() * 60_000)
        val now = System.currentTimeMillis()
        if (java.util.TimeZone.getDefault().getOffset(now) == ms) return
        val iana = mapOf(
            "Romance Standard Time" to "Europe/Brussels", "W. Europe Standard Time" to "Europe/Berlin",
            "GMT Standard Time" to "Europe/London", "Central Europe Standard Time" to "Europe/Budapest",
            "Central European Standard Time" to "Europe/Warsaw", "E. Europe Standard Time" to "Europe/Chisinau",
        )[lines.first()]
        val tz = iana?.let { java.util.TimeZone.getTimeZone(it) }?.takeIf { it.getOffset(now) == ms }
            ?: java.util.SimpleTimeZone(ms, "Local")
        java.util.TimeZone.setDefault(tz)
    }
}

private val isWindows = System.getProperty("os.name", "").startsWith("Windows")
private const val MAIN_PORT = 47830
private const val WIDGET_PORT = 47831

private fun exePath(): String? = ProcessHandle.current().info().command().orElse(null)

/** Le widget se relance tout seul à l'ouverture de session Windows. */
private fun setAutostart(on: Boolean) {
    if (!isWindows) return
    val exe = exePath() ?: return
    val key = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    val cmd = if (on) listOf("reg", "add", key, "/v", "PhilipsRemoteWidget", "/t", "REG_SZ", "/d", "\"$exe\" --widget", "/f")
              else listOf("reg", "delete", key, "/v", "PhilipsRemoteWidget", "/f")
    runCatching { ProcessBuilder(cmd).redirectErrorStream(true).start().waitFor() }
}

/** Coins arrondis sans fenêtre transparente (beaucoup plus léger sous Windows). */
private fun roundWindow(w: java.awt.Window, r: Float) {
    runCatching { w.shape = java.awt.geom.RoundRectangle2D.Double(0.0, 0.0, w.width.toDouble(), w.height.toDouble(), r * 2.0, r * 2.0) }
}

private fun portBusy(port: Int) = runCatching {
    java.net.Socket().use { it.connect(java.net.InetSocketAddress(java.net.InetAddress.getLoopbackAddress(), port), 150); true }
}.getOrDefault(false)

private fun startWidgetProcess() {
    val exe = exePath() ?: return
    runCatching { ProcessBuilder(exe, "--widget").start() }
}

fun main(args: Array<String>) {
    TitanClient.idSuffix = if ("--widget" in args) "pcw" else "pc"
    Thread { fixTimeZone() }.start()
    if (prefs.getBoolean("widgetOn", false)) Thread {
        setAutostart(true)
        if ("--widget" !in args && !portBusy(WIDGET_PORT)) startWidgetProcess()
    }.start()
    if ("--widget" in args) runWidget() else runApp()
}

/* ------------------------------------------------------------------ APP PRINCIPALE */
private fun runApp() {
    val guard = runCatching { java.net.ServerSocket(MAIN_PORT, 5, java.net.InetAddress.getLoopbackAddress()) }.getOrNull()
    Thread { while (guard != null) runCatching { guard.accept().close() } }.apply { isDaemon = true }.start()
    application {
        val w0 = prefs.getFloat("winW", 320f)
        val state = rememberWindowState(size = DpSize(w0.dp, (w0 * RATIO).dp), position = WindowPosition(Alignment.Center))
        val store = remember { Store() }
        val tv = remember { Tv(store) }
        var panel by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { if (store.sleepAt > System.currentTimeMillis()) Sleep.arm(store.sleepAt) }
        Window(
            onCloseRequest = { exitApplication() }, state = state, title = "Philips",
            undecorated = true, transparent = false, resizable = false, icon = painterResource("icon.png")
        ) {
            val k = state.size.width.value / 320f
            val shape = RoundedCornerShape((46 * k).dp)
            LaunchedEffect(state.size) { window.background = java.awt.Color.BLACK; roundWindow(window, 46 * k) }
            Box(Modifier.fillMaxSize().background(Color.Black).clip(shape).background(Color.Black)) {
                App(store, tv)
                WindowDraggableArea(Modifier.fillMaxWidth().height((34 * k).dp)) { Box(Modifier.fillMaxSize()) }
                Box(Modifier.align(Alignment.TopCenter).padding(top = (10 * k).dp).size((48 * k).dp, (5 * k).dp)
                    .background(Color.White.copy(alpha = .14f), CircleShape))
                Row(Modifier.align(Alignment.TopEnd).padding(top = (14 * k).dp, end = (26 * k).dp),
                    horizontalArrangement = Arrangement.spacedBy((8 * k).dp)) {
                    MacDot((13 * k).dp, Color(0xFF28C840), Color(0xFF1AAB29)) { panel = !panel }
                    MacDot((13 * k).dp, Color(0xFFFEBC2E), Color(0xFFDEA123)) { state.isMinimized = true }
                    MacDot((13 * k).dp, Color(0xFFFF5F57), Color(0xFFE0443E)) { exitApplication() }
                }
                ResizeGrip(Modifier.align(Alignment.BottomEnd)) { dx ->
                    val nw = (state.size.width.value + dx).coerceIn(220f, 460f)
                    state.size = DpSize(nw.dp, (nw * RATIO).dp)
                    prefs.putFloat("winW", nw)
                }
                WidgetPanel(panel, k, Modifier.align(Alignment.TopCenter)) { panel = false }
                ToastHost(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

@Composable
private fun WidgetPanel(visible: Boolean, k: Float, modifier: Modifier, onClose: () -> Unit) {
    var on by remember { mutableStateOf(prefs.getBoolean("widgetOn", false)) }
    var lock by remember { mutableStateOf(prefs.getBoolean("widgetLock", false)) }
    var black by remember { mutableStateOf(prefs.getBoolean("widgetBlack", false)) }
    AnimatedVisibility(visible, modifier.padding(top = (40 * k).dp, start = (18 * k).dp, end = (18 * k).dp),
        enter = fadeIn() + scaleIn(initialScale = .9f), exit = fadeOut() + scaleOut(targetScale = .9f)) {
        val shape = RoundedCornerShape((22 * k).dp)
        Column(Modifier.fillMaxWidth().neu(shape, 20.dp).padding((16 * k).dp),
            verticalArrangement = Arrangement.spacedBy((12 * k).dp)) {
            Text("Widget de bureau", color = Color(0xFFF2F2F4), fontSize = (17 * k).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold)
            ToggleRow("Afficher sur le bureau", on, k) {
                on = it; prefs.putBoolean("widgetOn", it); prefs.flush()
                Thread { setAutostart(it); if (it && !portBusy(WIDGET_PORT)) startWidgetProcess() }.start()
            }
            ToggleRow("Verrouiller la position", lock, k) { lock = it; prefs.putBoolean("widgetLock", it); prefs.flush() }
            ToggleRow("Fond noir", black, k) { black = it; prefs.putBoolean("widgetBlack", it); prefs.flush() }
            Text("Le widget reste sur le bureau même app fermée et se relance au démarrage du PC.",
                color = Color(0xFF8A8B90), fontSize = (12 * k).sp)
            Pressable(onClose, Modifier.align(Alignment.End), RoundedCornerShape(10.dp)) {
                Text("OK", color = Color(0xFFFF4D4D), fontSize = (15 * k).sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, value: Boolean, k: Float, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color(0xFFF2F2F4), fontSize = (14 * k).sp, modifier = Modifier.weight(1f))
        val bg by animateColorAsState(if (value) Color(0xFFE50914) else Color(0xFF3A3B40), label = "tg")
        val x by animateDpAsState(if (value) (20 * k).dp else 0.dp, spring(.6f, 500f), label = "tx")
        Box(Modifier.size((46 * k).dp, (26 * k).dp).clip(CircleShape).background(bg)
            .pointerInput(value) { detectTapGestures { onChange(!value) } }.padding((3 * k).dp)) {
            Box(Modifier.offset(x = x).size((20 * k).dp).background(Color.White, CircleShape))
        }
    }
}

/* ------------------------------------------------------------------ WIDGET (process séparé) */
private fun runWidget() {
    val guard = runCatching { java.net.ServerSocket(WIDGET_PORT, 5, java.net.InetAddress.getLoopbackAddress()) }.getOrNull() ?: return
    Thread { while (true) runCatching { guard.accept().close() } }.apply { isDaemon = true }.start()
    if (!prefs.getBoolean("widgetOn", false)) return
    javax.swing.SwingUtilities.invokeLater {
        val store = Store()
        val tv = Tv(store)
        val win = androidx.compose.ui.awt.ComposeWindow()
        win.type = java.awt.Window.Type.UTILITY
        win.isUndecorated = true
        win.background = java.awt.Color.BLACK
        win.addComponentListener(object : java.awt.event.ComponentAdapter() {
            override fun componentResized(e: java.awt.event.ComponentEvent) { roundWindow(win, 30f * win.width / 372f) }
        })
        win.title = "Philips widget"
        val ww = prefs.getFloat("widgetW2", 320f)
        win.setSize(ww.toInt(), (ww * WRATIO).toInt())
        val wState = mutableFloatStateOf(ww)
        val scr = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
        win.setLocation(prefs.getInt("wX", scr.x + scr.width - ww.toInt() - 40), prefs.getInt("wY", scr.y + 60))
        win.addComponentListener(object : java.awt.event.ComponentAdapter() {
            override fun componentMoved(e: java.awt.event.ComponentEvent) { prefs.putInt("wX", win.x); prefs.putInt("wY", win.y) }
        })
        win.setContent {
            var locked by remember { mutableStateOf(prefs.getBoolean("widgetLock", false)) }
            var black by remember { mutableStateOf(prefs.getBoolean("widgetBlack", false)) }
            LaunchedEffect(Unit) {
                while (true) withContext(Dispatchers.IO) {
                    runCatching { prefs.sync() }
                    if (!prefs.getBoolean("widgetOn", false)) { tv.close(); kotlin.system.exitProcess(0) }
                    locked = prefs.getBoolean("widgetLock", false)
                    black = prefs.getBoolean("widgetBlack", false)
                    val mainOpen = portBusy(MAIN_PORT)
                    if (mainOpen && !tv.passive) { tv.passive = true; tv.close() } else if (!mainOpen) tv.passive = false
                    delay(1500)
                }
            }
            val k = wState.value / 372f
            val shape = RoundedCornerShape((30 * k).dp)
            Box(Modifier.fillMaxSize().background(Color.Black).clip(shape).background(Color.Black)) {
                val d = androidx.compose.ui.platform.LocalDensity.current
                CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * k, d.fontScale)) {
                    WidgetRemote(store, tv, black)
                }
                if (!locked) {
                    WindowDraggableArea(Modifier.fillMaxWidth().height((14 * k).dp)) { Box(Modifier.fillMaxSize()) }
                    Box(Modifier.align(Alignment.TopCenter).padding(top = (5 * k).dp).size((40 * k).dp, (4 * k).dp)
                        .background(Color.White.copy(alpha = .14f), CircleShape))
                    ResizeGrip(Modifier.align(Alignment.BottomEnd)) { dx ->
                        val nw = (wState.value + dx).coerceIn(220f, 640f)
                        win.setSize(nw.toInt(), (nw * WRATIO).toInt())
                        wState.value = nw; prefs.putFloat("widgetW2", nw)
                    }
                }
                ToastHost(Modifier.align(Alignment.BottomCenter))
            }
        }
        win.isVisible = true
        roundWindow(win, 30f * win.width / 372f)
    }
}

@Composable
private fun MacDot(size: androidx.compose.ui.unit.Dp, fill: Color, rim: Color, onClick: () -> Unit) {
    Pressable(onClick, Modifier.size(size).background(fill, CircleShape).border(.5.dp, rim, CircleShape), CircleShape,
        pressedScale = .8f) {}
}

@Composable
private fun ResizeGrip(modifier: Modifier, onDrag: (Float) -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current.density
    Box(modifier.padding(end = 14.dp, bottom = 14.dp).size(26.dp)
        .pointerHoverIcon(PointerIcon(java.awt.Cursor(java.awt.Cursor.SE_RESIZE_CURSOR)))
        .pointerInput(Unit) { detectDragGestures { ch, drag -> ch.consume(); onDrag((drag.x + drag.y) / 2f / d) } })
}

@Composable
private fun ToastHost(modifier: Modifier) {
    var shown by remember { mutableStateOf<String?>(null) }
    val stamp = Toaster.stamp
    LaunchedEffect(stamp) {
        val m = Toaster.message ?: return@LaunchedEffect
        shown = m; delay(2600); shown = null
    }
    AnimatedVisibility(shown != null, modifier.padding(bottom = 30.dp, start = 20.dp, end = 20.dp),
        enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        Text(shown ?: "", color = Color.White, fontSize = 13.sp,
            modifier = Modifier.background(Color(0xEE2A2B30), RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 10.dp))
    }
}

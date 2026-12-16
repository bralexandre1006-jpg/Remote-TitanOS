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

private val prefs = java.util.prefs.Preferences.userRoot().node("be/titanremote/philips")
private const val RATIO = 780f / 360f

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

/** Lance l'app en mode widget à l'ouverture de session Windows. */
private fun setAutostart(on: Boolean) {
    if (!System.getProperty("os.name", "").startsWith("Windows")) return
    val exe = ProcessHandle.current().info().command().orElse(null) ?: return
    val key = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    val cmd = if (on) listOf("reg", "add", key, "/v", "PhilipsRemote", "/t", "REG_SZ", "/d", "\"$exe\" --widget", "/f")
              else listOf("reg", "delete", key, "/v", "PhilipsRemote", "/f")
    runCatching { ProcessBuilder(cmd).redirectErrorStream(true).start().waitFor() }
}

fun main() {
    Thread { fixTimeZone() }.start()
    runApp()
}

private fun runApp() = application {
    var widget by remember { mutableStateOf(prefs.getBoolean("widget", false)) }
    fun w() = if (widget) prefs.getFloat("widgetW", 160f) else prefs.getFloat("winW", 320f)
    val px = prefs.getFloat("posX", Float.NaN); val py = prefs.getFloat("posY", Float.NaN)
    val state = rememberWindowState(size = DpSize(w().dp, (w() * RATIO).dp),
        position = if (px.isNaN()) WindowPosition(Alignment.Center) else WindowPosition(px.dp, py.dp))
    LaunchedEffect(Unit) {
        snapshotFlow { state.position }.collect { p ->
            if (p is WindowPosition.Absolute) { prefs.putFloat("posX", p.x.value); prefs.putFloat("posY", p.y.value) }
        }
    }
    fun setWidget(on: Boolean) {
        widget = on; prefs.putBoolean("widget", on)
        state.size = DpSize(w().dp, (w() * RATIO).dp)
        Thread { setAutostart(on) }.start()
    }
    val store = remember { Store() }
    val tv = remember { Tv(store) }
    LaunchedEffect(Unit) { if (store.sleepAt > System.currentTimeMillis()) Sleep.arm(store.sleepAt) }
    Window(
        onCloseRequest = { tv.close(); exitApplication() }, state = state, title = "Philips",
        undecorated = true, transparent = true, resizable = false, icon = painterResource("icon.png")
    ) {
        val k = state.size.width.value / 320f
        val shape = RoundedCornerShape((46 * k).dp)
        Box(Modifier.fillMaxSize().padding(2.dp).clip(shape).background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = .08f), shape)) {
            App(store, tv)
            WindowDraggableArea(Modifier.fillMaxWidth().height((34 * k).dp)) {
                Box(Modifier.fillMaxSize().pointerInput(widget) {
                    detectTapGestures(onDoubleTap = { if (widget) setWidget(false) })
                })
            }
            Box(Modifier.align(Alignment.TopCenter).padding(top = (10 * k).dp).size((48 * k).dp, (5 * k).dp)
                .background(Color.White.copy(alpha = .14f), CircleShape))
            if (!widget) Row(Modifier.align(Alignment.TopEnd).padding(top = (14 * k).dp, end = (26 * k).dp),
                horizontalArrangement = Arrangement.spacedBy((8 * k).dp)) {
                MacDot((13 * k).dp, Color(0xFF28C840), Color(0xFF1AAB29)) { setWidget(true) }
                MacDot((13 * k).dp, Color(0xFFFEBC2E), Color(0xFFDEA123)) { state.isMinimized = true }
                MacDot((13 * k).dp, Color(0xFFFF5F57), Color(0xFFE0443E)) { tv.close(); exitApplication() }
            }
            ResizeGrip(Modifier.align(Alignment.BottomEnd)) { dx ->
                val nw = (state.size.width.value + dx).coerceIn(140f, 460f)
                state.size = DpSize(nw.dp, (nw * RATIO).dp)
                prefs.putFloat(if (widget) "widgetW" else "winW", nw)
            }
            ToastHost(Modifier.align(Alignment.BottomCenter))
        }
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

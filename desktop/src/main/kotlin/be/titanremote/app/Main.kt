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
import kotlinx.coroutines.delay

fun main() = application {
    val state = rememberWindowState(size = DpSize(360.dp, 780.dp), position = WindowPosition(Alignment.Center))
    val store = remember { Store() }
    val tv = remember { Tv(store) }
    LaunchedEffect(Unit) { if (store.sleepAt > System.currentTimeMillis()) Sleep.arm(store.sleepAt) }
    Window(
        onCloseRequest = { tv.close(); exitApplication() }, state = state, title = "Philips",
        undecorated = true, transparent = true, resizable = false, icon = painterResource("icon.png")
    ) {
        val shape = RoundedCornerShape(46.dp)
        Box(Modifier.fillMaxSize().padding(2.dp).clip(shape).background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = .08f), shape)) {
            App(store, tv)
            WindowDraggableArea(Modifier.fillMaxWidth().height(34.dp)) { Box(Modifier.fillMaxSize()) }
            Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(48.dp, 5.dp)
                .background(Color.White.copy(alpha = .14f), CircleShape))
            Row(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 22.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WinBtn(Icons.Rounded.Remove) { state.isMinimized = true }
                WinBtn(Icons.Rounded.Close) { tv.close(); exitApplication() }
            }
            ToastHost(Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun WinBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Pressable(onClick, Modifier.size(22.dp).background(Color.White.copy(alpha = .08f), CircleShape), CircleShape) {
        Icon(icon, null, tint = Color.White.copy(alpha = .6f), modifier = Modifier.size(14.dp))
    }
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

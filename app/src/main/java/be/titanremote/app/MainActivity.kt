package be.titanremote.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

private val Bg = Color(0xFF0B0D12)
private val Card = Color(0xFF161922)
private val CardHi = Color(0xFF1E222D)
private val TextDim = Color(0xFF8A90A0)

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        enableEdgeToEdge()
        val store = Store(this)
        val tv = Tv(store)
        setContent { App(store, tv) }
    }
}

@Composable
fun App(store: Store, tv: Tv) {
    var paired by remember { mutableStateOf(store.paired && store.ip.isNotBlank()) }
    MaterialTheme(colorScheme = darkColorScheme(primary = Color.White, background = Bg, surface = Card)) {
        Surface(Modifier.fillMaxSize(), color = Bg) {
            if (paired) RemoteScreen(store, tv) { paired = false }
            else SetupScreen(store, tv) { paired = true }
        }
    }
}

/* ----------------------------------------------------------- SETUP / PAIRING */
@Composable
fun SetupScreen(store: Store, tv: Tv, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var ip by remember { mutableStateOf(store.ip.ifBlank { "192.168.1.4" }) }
    var mac by remember { mutableStateOf(store.mac.ifBlank { "38:1b:9e:fa:3c:7a" }) }
    var pin by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<TitanClient?>(null) }
    var busy by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("TitanRemote", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text("Connexion à ta TV Philips", color = TextDim)
        Spacer(Modifier.height(32.dp))

        Field("Adresse IP de la TV", ip, { ip = it }, KeyboardType.Text)
        Spacer(Modifier.height(12.dp))
        Field("Adresse MAC (pour l'allumage)", mac, { mac = it }, KeyboardType.Text)

        Spacer(Modifier.height(20.dp))
        AnimatedVisibility(pending != null, enter = fadeIn(), exit = fadeOut()) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Un code à 4 chiffres s'affiche sur la TV", color = TextDim, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                Field("Code affiché sur la TV", pin, { pin = it }, KeyboardType.Number)
                Spacer(Modifier.height(16.dp))
            }
        }

        BigButton(if (pending == null) "Appairer" else "Valider le code", busy) {
            busy = true
            store.ip = ip.trim(); store.mac = mac.trim()
            scope.launch {
                try {
                    if (pending == null) {
                        pending = tv.pair(null, null) as TitanClient
                        Toast.makeText(ctx, "Regarde le code sur la TV", Toast.LENGTH_SHORT).show()
                    } else {
                        tv.pair(pin.trim(), pending)
                        onDone()
                    }
                } catch (e: Exception) {
                    Toast.makeText(ctx, "Échec : ${e.message}", Toast.LENGTH_LONG).show()
                    pending = null
                } finally { busy = false }
            }
        }
    }
}

/* ----------------------------------------------------------------- REMOTE */
@Composable
fun RemoteScreen(store: Store, tv: Tv, onReset: () -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var status by remember { mutableStateOf("Connexion…") }
    fun act(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (e: Exception) {
            Toast.makeText(ctx, "${e.javaClass.simpleName}: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(Unit) {
        status = tv.connect()?.let { "Hors ligne — $it" } ?: "Connecté"
        while (true) { kotlinx.coroutines.delay(3000); tv.keepWarm() }
    }

    var recCode by remember { mutableStateOf<String?>(null) }   // app en cours d'apprentissage
    val recBuf = remember { mutableStateListOf<Int>() }
    fun sendKey(code: Int) {
        if (recCode != null) recBuf.add(code)
        act { tv.key(code) }
    }
    fun onAppLong(app: TvApp) {
        if (app.method != Method.MACRO) return
        if (recCode == app.code) {                 // fin d'apprentissage
            store.setMacro(app.code, recBuf.joinToString(","))
            recCode = null
            Toast.makeText(ctx, "Chemin ${app.label} enregistré (${recBuf.size} étapes)", Toast.LENGTH_SHORT).show()
        } else {                                   // début
            recBuf.clear(); recCode = app.code
            act { tv.key(TitanClient.KEY_HOME) }
            Toast.makeText(ctx, "Depuis l'accueil, navigue jusqu'à ${app.label} + OK, puis ré-appui long", Toast.LENGTH_LONG).show()
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
            .padding(top = 48.dp, bottom = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("TitanRemote", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
                val dot = if (status == "Connecté") Color(0xFF34C759) else Color(0xFFFF9F0A)
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.pointerInput(Unit) {
                        detectTapGestures { act { status = tv.diag() } }
                    }) {
                    Box(Modifier.size(8.dp).background(dot, CircleShape))
                    Spacer(Modifier.width(6.dp))
                    Text("${store.ip} · $status", fontSize = 12.sp, color = TextDim)
                }
            }
            Pressable(onClick = { onReset() }, shape = CircleShape) {
                Box(Modifier.size(42.dp).background(Card, CircleShape), Alignment.Center) {
                    Icon(Icons.Default.Settings, null, tint = TextDim)
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        recCode?.let { rc ->
            val name = DEFAULT_APPS.firstOrNull { it.code == rc }?.label ?: rc
            Box(Modifier.fillMaxWidth().background(Color(0xFF2D9CFF).copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                .padding(14.dp)) {
                Text("Apprentissage $name : navigue (flèches + OK) jusqu'à l'app, puis ré-appui long sur la tuile. Étapes: ${recBuf.size}",
                    color = Color.White, fontSize = 13.sp)
            }
            Spacer(Modifier.height(12.dp))
        }

        // Power
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PowerBtn("Allumer", Icons.Default.PowerSettingsNew, Color(0xFF34C759), Modifier.weight(1f)) {
                act { tv.powerOn() }
            }
            PowerBtn("Éteindre", Icons.Default.PowerSettingsNew, Color(0xFFFF453A), Modifier.weight(1f)) {
                act { tv.powerOff() }
            }
        }
        Spacer(Modifier.height(14.dp))

        // Apps grid 2x2
        val apps = DEFAULT_APPS
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            apps.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { app ->
                        AppTile(app, Modifier.weight(1f), onLongClick = { onAppLong(app) }) {
                            if (recCode != null) return@AppTile
                            act {
                                val ok = tv.launch(app)
                                if (!ok) Toast.makeText(ctx,
                                    when (app.method) {
                                        Method.SOURCE -> "Sources ouvertes — choisis avec les flèches"
                                        Method.MACRO -> "${app.label} : appui long pour apprendre le chemin"
                                        else -> "${app.label} indisponible"
                                    }, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        // Volume
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CtrlBtn(Icons.Default.VolumeDown, Modifier.weight(1f)) { act { tv.volDown() } }
            CtrlBtn(Icons.Default.VolumeOff, Modifier.weight(1f)) { act { tv.mute() } }
            CtrlBtn(Icons.Default.VolumeUp, Modifier.weight(1f)) { act { tv.volUp() } }
        }
        Spacer(Modifier.height(18.dp))

        DPad(
            onUp = { sendKey(TitanClient.KEY_UP) },
            onDown = { sendKey(TitanClient.KEY_DOWN) },
            onLeft = { sendKey(TitanClient.KEY_LEFT) },
            onRight = { sendKey(TitanClient.KEY_RIGHT) },
            onOk = { sendKey(TitanClient.KEY_OK) },
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CtrlBtn(Icons.Default.ArrowBack, Modifier.weight(1f)) { sendKey(TitanClient.KEY_BACK) }
            CtrlBtn(Icons.Default.Home, Modifier.weight(1f)) { sendKey(TitanClient.KEY_HOME) }
            CtrlBtn(Icons.Default.PlayArrow, Modifier.weight(1f)) { sendKey(TitanClient.KEY_PLAYPAUSE) }
        }
    }
}

/* ------------------------------------------------------------- COMPONENTS */
@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, kb: KeyboardType) {
    OutlinedTextField(
        value = value, onValueChange = onChange,
        label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = kb),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Color.White, unfocusedBorderColor = Color(0xFF2A2F3A),
            focusedContainerColor = Card, unfocusedContainerColor = Card,
            focusedLabelColor = TextDim, unfocusedLabelColor = TextDim,
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            cursorColor = Color.White
        )
    )
}

@Composable
fun Pressable(onClick: () -> Unit, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(18.dp),
              onLongClick: (() -> Unit)? = null,
              content: @Composable BoxScope.() -> Unit) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), label = "s")
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.scale(scale).clip(shape).pointerInput(onLongClick) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    tryAwaitRelease(); pressed = false
                },
                onTap = { onClick() },
                onLongPress = onLongClick?.let { cb -> { cb() } }
            )
        }, content = content
    )
}

@Composable
fun BigButton(text: String, busy: Boolean, onClick: () -> Unit) {
    Pressable(onClick) {
        Box(Modifier.fillMaxWidth().height(54.dp).background(Color.White, RoundedCornerShape(16.dp)), Alignment.Center) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Bg, strokeWidth = 2.dp)
            else Text(text, color = Bg, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        }
    }
}

@Composable
fun PowerBtn(label: String, icon: ImageVector, accent: Color, modifier: Modifier, onClick: () -> Unit) {
    Pressable(onClick) {
        Column(
            modifier.fillMaxWidth().height(70.dp)
                .background(Brush.verticalGradient(listOf(CardHi, Card)), RoundedCornerShape(18.dp)),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(24.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun AppTile(app: TvApp, modifier: Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val accent = Color(app.accent)
    Pressable(onClick, onLongClick = onLongClick) {
        Box(
            modifier.fillMaxWidth().height(96.dp)
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.22f), Card)), RoundedCornerShape(20.dp))
        ) {
            Box(Modifier.fillMaxSize().padding(16.dp), Alignment.BottomStart) {
                Text(app.label, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            }
            Box(Modifier.align(Alignment.TopEnd).padding(14.dp).size(34.dp)
                .background(accent, CircleShape), Alignment.Center) {
                Icon(
                    when (app.method) {
                        Method.SOURCE -> Icons.Default.Usb
                        else -> Icons.Default.PlayArrow
                    }, null, tint = Color.White, modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun CtrlBtn(icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    Pressable(onClick) {
        Box(modifier.fillMaxWidth().height(56.dp).background(Card, RoundedCornerShape(16.dp)), Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
fun DPad(onUp: () -> Unit, onDown: () -> Unit, onLeft: () -> Unit, onRight: () -> Unit, onOk: () -> Unit) {
    Box(
        Modifier.size(230.dp).background(Brush.radialGradient(listOf(CardHi, Card)), CircleShape),
        Alignment.Center
    ) {
        DpadArrow(Icons.Default.KeyboardArrowUp, Alignment.TopCenter, onUp)
        DpadArrow(Icons.Default.KeyboardArrowDown, Alignment.BottomCenter, onDown)
        DpadArrow(Icons.Default.KeyboardArrowLeft, Alignment.CenterStart, onLeft)
        DpadArrow(Icons.Default.KeyboardArrowRight, Alignment.CenterEnd, onRight)
        Pressable(onOk, CircleShape) {
            Box(Modifier.size(92.dp).background(Color.White, CircleShape), Alignment.Center) {
                Text("OK", color = Bg, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        }
    }
}

@Composable
fun BoxScope.DpadArrow(icon: ImageVector, align: Alignment, onClick: () -> Unit) {
    Box(Modifier.align(align).padding(10.dp)) {
        Pressable(onClick, CircleShape) {
            Box(Modifier.size(52.dp), Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
    }
}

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
    /** Xiaomi peut router via la 5G même en Wi-Fi : on force le trafic de l'app sur le Wi-Fi (la TV est en local). */
    private fun bindToWifi() {
        val cm = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val req = android.net.NetworkRequest.Builder().addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI).build()
        runCatching {
            cm.registerNetworkCallback(req, object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(n: android.net.Network) { cm.bindProcessToNetwork(n) }
                override fun onLost(n: android.net.Network) { if (cm.boundNetworkForProcess == n) cm.bindProcessToNetwork(null) }
            })
        }
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        bindToWifi()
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
        var splash by remember { mutableStateOf(true) }
        var revealed by remember { mutableStateOf(false) }
        Surface(Modifier.fillMaxSize(), color = Color.Black) {
            if (paired) RemoteScreen(store, tv, started = revealed) { paired = false }
            else if (revealed) SetupScreen(store, tv) { paired = true }
            if (splash) Splash(onReveal = { revealed = true }) { splash = false }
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
        Text("Philips", fontSize = 34.sp, fontWeight = FontWeight.Bold, color = Color.White)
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
fun BigButton(text: String, busy: Boolean, onClick: () -> Unit) {
    Pressable(onClick) {
        Box(Modifier.fillMaxWidth().height(54.dp).background(Color.White, RoundedCornerShape(16.dp)), Alignment.Center) {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = Bg, strokeWidth = 2.dp)
            else Text(text, color = Bg, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        }
    }
}


"""Génère les sources desktop à partir de l'app Android (mêmes écrans, mêmes animations)."""
import re, os, shutil, sys

ROOT = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(ROOT, '..', 'app', 'src', 'main', 'java', 'be', 'titanremote', 'app')
OUT = os.path.join(ROOT, 'build', 'gen', 'kotlin', 'be', 'titanremote', 'app')
RES_IN = os.path.join(ROOT, '..', 'app', 'src', 'main', 'res', 'drawable-nodpi')
RES_OUT = os.path.join(ROOT, 'build', 'gen', 'resources')

def drop_imports(s, prefixes):
    return '\n'.join(l for l in s.split('\n') if not any(l.startswith('import ' + p) for p in prefixes))

def replace_fun(s, header, body):
    i = s.index(header)
    depth = 0; j = s.index('{', i)
    k = j
    while True:
        c = s[k]
        if c == '{': depth += 1
        elif c == '}':
            depth -= 1
            if depth == 0: break
        k += 1
    return s[:i] + body + s[k + 1:]

def must(s, a, b):
    if a not in s: sys.exit('port.py: motif introuvable: ' + a[:70])
    return s.replace(a, b)

ANDROID = ['android.', 'androidx.activity', 'androidx.lifecycle', 'androidx.compose.ui.platform.LocalContext',
           'androidx.compose.ui.platform.LocalView']

os.makedirs(OUT, exist_ok=True)
for f in ['TitanClient.kt', 'Tv.kt', 'Net.kt']:
    shutil.copy(os.path.join(SRC, f), OUT)

s = open(os.path.join(SRC, 'Splash.kt')).read()
s = drop_imports(s, ANDROID)
s = s.replace('painterResource(R.drawable.tv_logo)', 'painterResource("tv_logo.png")')
open(os.path.join(OUT, 'Splash.kt'), 'w').write(s)

s = open(os.path.join(SRC, 'MainActivity.kt')).read()
s = drop_imports(s, ANDROID)
s = replace_fun(s, 'class MainActivity', '')
s = s.replace('androidx.compose.ui.platform.LocalContext.current', 'LocalContext.current')
open(os.path.join(OUT, 'App.kt'), 'w').write(s)

s = open(os.path.join(SRC, 'Remote.kt')).read()
s = drop_imports(s, ANDROID)
s = re.sub(r'R\.drawable\.(\w+)', r'"\1.png"', s)
s = must(s, 'private fun AppPill(res: Int,', 'private fun AppPill(res: String,')
s = replace_fun(s, 'private fun openLetterboxd(', '''private fun openLetterboxd(ctx: Context) {
    runCatching { java.awt.Desktop.getDesktop().browse(java.net.URI("https://letterboxd.com")) }
}''')
s = replace_fun(s, 'fun onHomeWifi(', '''fun onHomeWifi(ctx: Context, tvIp: String): Boolean {
    val prefix = tvIp.substringBeforeLast(".", "")
    if (prefix.isEmpty()) return true
    return runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.any { it.hostAddress?.substringBeforeLast(".") == prefix }
    }.getOrDefault(true)
}''')
s = replace_fun(s, '    DisposableEffect(owner) {', '')
s = must(s, '    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current\n', '')
s = must(s, 'android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()',
         'runCatching { org.jetbrains.skia.Image.makeFromEncoded(b).toComposeImageBitmap() }.getOrNull()')
s = must(s, '''        val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
        val txt = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()''',
         '''        val txt = runCatching { java.awt.Toolkit.getDefaultToolkit().systemClipboard
            .getData(java.awt.datatransfer.DataFlavor.stringFlavor) as String }.getOrDefault("")''')
s = must(s, 'val firstPx = 28.dp.toPx(); val nextPx = 150.dp.toPx()', 'val firstPx = 24.dp.toPx(); val nextPx = 100000f')
s = must(s, 'now - lastStepAt > 800) { step(lastDir); lastStepAt = now - 550 }', 'now - lastStepAt > 1500) { step(lastDir); lastStepAt = now - 1200 }')
s = must(s, '''    val pulse = rememberInfiniteTransition(label = "p")
    val glow by pulse.animateFloat(.55f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "g")''', '    val glow = .8f')
s = must(s, 'private fun TouchPad(onDir: (Int) -> Unit, onOk: () -> Unit, onBack: () -> Unit, onPlayPause: () -> Unit) {',
         'internal fun TouchPad(onDir: (Int) -> Unit, onOk: () -> Unit, onBack: () -> Unit, onPlayPause: () -> Unit,\n                       modifier: Modifier = Modifier.fillMaxWidth().height(300.dp)) {')
s = must(s, '        Modifier.fillMaxWidth().height(300.dp)\n            .graphicsLayer { scaleX = press', '        modifier\n            .graphicsLayer { scaleX = press')
s = must(s, 'private fun PowerButton(', 'internal fun PowerButton(')
s = must(s, 'while (true) { wifiOk = onHomeWifi(ctx, store.ip); delay(2000) }',
         'while (true) { wifiOk = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { onHomeWifi(ctx, store.ip) }; delay(2000) }')
s = s.replace('import androidx.compose.ui.graphics.asImageBitmap', 'import androidx.compose.ui.graphics.toComposeImageBitmap')
open(os.path.join(OUT, 'Remote.kt'), 'w').write(s)

os.makedirs(RES_OUT, exist_ok=True)
for f in os.listdir(RES_IN):
    shutil.copy(os.path.join(RES_IN, f), RES_OUT)
print('port OK')

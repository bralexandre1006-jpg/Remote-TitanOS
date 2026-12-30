package be.titanremote.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

/**
 * Coordinateur : garde une connexion MQTT authentifiée ouverte et expose
 * des actions simples. DIAL et Wake-on-LAN n'ont pas besoin de MQTT.
 */
class Tv(private val store: Store) {

    @Volatile private var client: TitanClient? = null
    private var exec = Executors.newSingleThreadExecutor()
    @Volatile private var mq = exec.asCoroutineDispatcher()

    /** Repart de zéro : nouveau fil MQTT, ancienne connexion fermée en arrière-plan. */
    fun reset() {
        val old = client; client = null
        Thread { old?.close() }.start()
        exec.shutdownNow()
        exec = Executors.newSingleThreadExecutor(); mq = exec.asCoroutineDispatcher()
    }

    private fun freshClient(): TitanClient {
        client?.close()
        return TitanClient(store.ip).also {
            it.connectAuth(store.user!!, store.pass!!)
            client = it
        }
    }

    private fun mqtt(): TitanClient = client?.takeIf { it.connected } ?: freshClient()

    /** À appeler en fond régulièrement : garde la connexion chaude pour des appuis instantanés. */
    /** Mode passif : ne garde pas de connexion ouverte en fond (widget PC quand l'app principale tourne). */
    @Volatile var passive = false

    suspend fun keepWarm() = withContext(mq) {
        if (passive) return@withContext
        runCatching { if (client?.connected != true) freshClient() }
    }

    /** Exécute une action MQTT ; si ça échoue, rouvre et réessaie une fois. */
    private suspend fun <T> withMqtt(maxWait: Long = 2000, block: (TitanClient) -> T): T {
      val t0 = System.currentTimeMillis()
      return withContext(mq) {
        if (System.currentTimeMillis() - t0 > maxWait) throw IllegalStateException("commande périmée")
        try { block(mqtt()) }
        catch (e: Exception) { block(freshClient()) }
      }
    }

    /** Tente la connexion MQTT authentifiée. Retourne null si OK, sinon le message d'erreur. */
    suspend fun connect(): String? = withContext(mq) {
        if (!store.paired || store.ip.isBlank()) return@withContext "non appairé"
        try { freshClient(); null } catch (e: Exception) { "${e.javaClass.simpleName}: ${e.message}" }
    }

    /** Appaire : affiche un code sur la TV, puis valide avec le PIN. Retourne le PIN flow en 2 temps. */
    suspend fun pair(pin: String?, pending: TitanClient?): Any = withContext(Dispatchers.IO) {
        if (pending == null) {
            val c = TitanClient(store.ip)
            c.connectAnon()
            c.pairStart()
            c  // renvoyer le client en attente de PIN
        } else {
            val (u, p) = pending.pairFinish(pin!!)
            store.user = u; store.pass = p
            pending.close()
            true
        }
    }

    suspend fun key(code: Int) = withMqtt { it.key(code) }

    suspend fun diag(): String = withContext(Dispatchers.IO) {
        try { "OK reçu: " + withMqtt { it.ping() } } catch (e: Exception) { "ÉCHEC ${e.javaClass.simpleName}: ${e.message}" }
    }

    /** Veille ; si la TV ne répond pas en MQTT, c'est qu'elle dort déjà : on la réveille plutôt. */
    suspend fun powerOff() {
        repeat(3) { i ->
            try { withMqtt(15_000) { it.key(TitanClient.KEY_STANDBY) }; return } catch (_: Exception) {}
            if (i < 2) kotlinx.coroutines.delay(1000)
        }
        powerOn()
    }

    suspend fun powerOn() = withContext(Dispatchers.IO) { Wol.send(store.mac, store.ip) }
    suspend fun volUp() = key(TitanClient.KEY_VOLUP)
    suspend fun volDown() = key(TitanClient.KEY_VOLDOWN)
    suspend fun mute() = key(TitanClient.KEY_MUTE)
    suspend fun chUp() = key(TitanClient.KEY_CHUP)
    suspend fun chDown() = key(TitanClient.KEY_CHDOWN)

    suspend fun type(ch: Char) = withMqtt { it.typeChar(ch) }
    suspend fun backspace() = withMqtt { it.backspace() }

    suspend fun ambiance(): Boolean {
        val ok = withContext(Dispatchers.IO) { Dial.youtube(store.ip, store.ambiance) }
        if (ok) { kotlinx.coroutines.delay(3500); runCatching { key(TitanClient.KEY_OK) } }
        return ok
    }

    val isOn: Boolean get() = client?.connected == true

    suspend fun launch(app: TvApp): Boolean = withContext(Dispatchers.IO) {
        when (app.method) {
            Method.DIAL -> Dial.launch(store.ip, app.target)
            Method.SOURCE -> runCatching { withMqtt { it.key(TitanClient.KEY_SOURCE) } }.isSuccess
            Method.MACRO -> replayMacro(app.code)
        }
    }

    /** Rejoue le chemin appris pour cette app (Accueil puis la séquence enregistrée). */
    suspend fun replayMacro(code: String): Boolean = withContext(Dispatchers.IO) {
        val m = store.macro(code)?.split(",")?.filter { it.isNotBlank() }?.map { it.toInt() } ?: return@withContext false
        if (m.isEmpty()) return@withContext false
        runCatching {
            withMqtt { c ->
                c.key(TitanClient.KEY_HOME); Thread.sleep(2500)
                for (k in m) { c.key(k); Thread.sleep(750) }
            }
        }.isSuccess
    }

    fun close() { client?.close(); client = null }
}

enum class Method { DIAL, MACRO, SOURCE }

data class TvApp(
    val label: String,
    val code: String,
    val target: String,
    val method: Method,
    val accent: Long,   // couleur de la tuile (ARGB)
)

val DEFAULT_APPS = listOf(
    TvApp("YouTube", "youtube", "YouTube", Method.DIAL, 0xFFFF0033),
    TvApp("Netflix", "netflix", "Netflix", Method.DIAL, 0xFFE50914),
    TvApp("SmartOne", "smartone_iptv", "", Method.MACRO, 0xFF2D9CFF),
    TvApp("USB", "usb", "", Method.SOURCE, 0xFF8E8E93),
)

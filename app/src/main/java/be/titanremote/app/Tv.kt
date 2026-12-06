package be.titanremote.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Coordinateur : garde une connexion MQTT authentifiée ouverte et expose
 * des actions simples. DIAL et Wake-on-LAN n'ont pas besoin de MQTT.
 */
class Tv(private val store: Store) {

    @Volatile private var client: TitanClient? = null
    @Volatile private var lastUsed = 0L
    private val now get() = System.currentTimeMillis()

    private fun freshClient(): TitanClient {
        client?.close()
        return TitanClient(store.ip).also {
            it.connectAuth(store.user!!, store.pass!!)
            client = it
            lastUsed = now
        }
    }

    /** Réutilise la connexion si elle est vivante ET récente (<7 s), sinon rouvre. */
    private fun mqtt(): TitanClient {
        val c = client
        return if (c != null && c.connected && now - lastUsed < 7000) c else freshClient()
    }

    /** Exécute une action MQTT ; si ça échoue (socket mort), rouvre et réessaie une fois. */
    private suspend fun <T> withMqtt(block: (TitanClient) -> T): T = withContext(Dispatchers.IO) {
        try { val r = block(mqtt()); lastUsed = now; r }
        catch (e: Exception) { client = null; val r = block(freshClient()); lastUsed = now; r }
    }

    /** Tente la connexion MQTT authentifiée. Retourne null si OK, sinon le message d'erreur. */
    suspend fun connect(): String? = withContext(Dispatchers.IO) {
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

    suspend fun powerOff() = key(TitanClient.KEY_STANDBY)
    suspend fun powerOn() = withContext(Dispatchers.IO) { Wol.send(store.mac, store.ip) }
    suspend fun volUp() = key(TitanClient.KEY_VOLUP)
    suspend fun volDown() = key(TitanClient.KEY_VOLDOWN)
    suspend fun mute() = key(TitanClient.KEY_MUTE)

    suspend fun launch(app: TvApp): Boolean = withContext(Dispatchers.IO) {
        when (app.method) {
            Method.DIAL -> Dial.launch(store.ip, app.target)
            Method.SOURCE -> runCatching { withMqtt { it.key(TitanClient.KEY_SOURCE) } }.isSuccess
            Method.DEEPLINK -> runCatching { withMqtt { !it.launchDeeplink(app.code, app.target).has("error") } }
                .getOrDefault(false)
        }
    }

    fun close() { client?.close(); client = null }
}

enum class Method { DIAL, DEEPLINK, SOURCE }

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
    TvApp("SmartOne", "smartone_iptv", "http://titanos.smartoneapp.com", Method.DEEPLINK, 0xFF2D9CFF),
    TvApp("USB", "usb", "", Method.SOURCE, 0xFF8E8E93),
)

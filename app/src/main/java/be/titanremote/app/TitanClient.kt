package be.titanremote.app

import org.eclipse.paho.mqttv5.client.MqttCallback
import org.eclipse.paho.mqttv5.client.MqttClient
import org.eclipse.paho.mqttv5.client.MqttConnectionOptions
import org.eclipse.paho.mqttv5.client.MqttDisconnectResponse
import org.eclipse.paho.mqttv5.client.persist.MemoryPersistence
import org.eclipse.paho.mqttv5.common.MqttException
import org.eclipse.paho.mqttv5.common.MqttMessage
import org.eclipse.paho.mqttv5.common.packet.MqttProperties
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/**
 * Canal de contrôle Titan OS : MQTT v5 sur TLS (:8883).
 * Permet d'appairer, d'envoyer des touches télécommande et du clavier.
 */
class TitanClient(private val host: String) {

    private var client: MqttClient? = null
    private val waiters = ConcurrentHashMap<String, java.util.concurrent.CompletableFuture<String>>()

    private fun sslFactory(): javax.net.ssl.SSLSocketFactory {
        val cf = CertificateFactory.getInstance("X.509")
        val ca = cf.generateCertificate(ByteArrayInputStream(TITAN_CA.toByteArray()))
        val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null); setCertificateEntry("titanos", ca)
        }
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(ks) }
        return SSLContext.getInstance("TLS").apply { init(null, tmf.trustManagers, null) }.socketFactory
    }

    private fun connect(user: String?, pass: String?) {
        if (user != null && idSuffix.isNotEmpty() && !suffixRefused) {
            try { connectAs("eos-$user-$idSuffix", user, pass); return } catch (e: Exception) { suffixRefused = true }
        }
        connectAs("eos-" + (user ?: UUID.randomUUID().toString().replace("-", "")), user, pass)
    }

    private fun connectAs(cid: String, user: String?, pass: String?) {
        val c = MqttClient("ssl://$host:8883", cid, MemoryPersistence())
        val opts = MqttConnectionOptions().apply {
            socketFactory = sslFactory()
            isHttpsHostnameVerificationEnabled = false
            isCleanStart = true
            keepAliveInterval = 3
            connectionTimeout = 5
            isAutomaticReconnect = false
            if (user != null) {
                userName = user
                password = pass?.toByteArray()
            }
        }
        c.setCallback(object : MqttCallback {
            override fun disconnected(r: MqttDisconnectResponse?) {}
            override fun mqttErrorOccurred(e: MqttException?) {}
            override fun deliveryComplete(t: org.eclipse.paho.mqttv5.client.IMqttToken?) {}
            override fun connectComplete(reconnect: Boolean, serverURI: String?) {}
            override fun authPacketArrived(reasonCode: Int, props: MqttProperties?) {}
            override fun messageArrived(topic: String, message: MqttMessage) {
                waiters.remove(topic)?.complete(String(message.payload))
            }
        })
        c.timeToWait = 2000
        c.connect(opts)
        client = c
    }

    fun connectAnon() = connect(null, null)
    fun connectAuth(user: String, pass: String) = connect(user, pass)

    fun close() { try { client?.disconnectForcibly(500) } catch (_: Exception) {}; try { client?.close() } catch (_: Exception) {}; client = null }

    val connected: Boolean get() = client?.isConnected == true

    /** Requête topic -> réponse JSON (via ResponseTopic / CorrelationData MQTT5). */
    private fun request(topic: String, payload: String?, timeoutMs: Long = 6000): JSONObject {
        val c = client ?: throw IllegalStateException("non connecté")
        val rt = "$topic/${UUID.randomUUID()}"
        val fut = java.util.concurrent.CompletableFuture<String>()
        waiters[rt] = fut
        c.subscribe(rt, 0)
        Thread.sleep(250)
        val props = MqttProperties().apply {
            responseTopic = rt
            correlationData = rt.toByteArray()
        }
        val msg = MqttMessage((payload ?: "").toByteArray()).apply { qos = 0; properties = props }
        c.publish(topic, msg)
        val res = fut.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        return JSONObject(res)
    }

    private fun publish(topic: String, payload: String) {
        val c = client ?: throw IllegalStateException("non connecté")
        if (!qos1) { c.publish(topic, MqttMessage(payload.toByteArray()).apply { qos = 0 }); return }
        try { c.publish(topic, MqttMessage(payload.toByteArray()).apply { qos = 1 }) }
        catch (e: MqttException) {
            if (e.reasonCode == 32000 || !c.isConnected) throw e
            qos1 = false
            c.publish(topic, MqttMessage(payload.toByteArray()).apply { qos = 0 })
        }
    }

    // ------------------------------------------------------------ pairing
    private var challenge: String? = null

    fun pairStart() {
        val r = request("pairing/start", """{"type":"mobile"}""")
        challenge = r.getJSONObject("data").getString("challenge")
    }

    /** Renvoie Pair(user, pass). */
    fun pairFinish(pin: String): Pair<String, String> {
        val user = UUID.randomUUID().toString()
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(pin.toByteArray(), "HmacSHA256")) }
        val result = mac.doFinal(challenge!!.toByteArray()).joinToString("") { "%02x".format(it) }
        val r = request("pairing/finish", """{"username":"$user","challenge_result":"$result"}""")
        val data = r.getJSONObject("data")
        val u = data.optString("username", user)
        val p = data.getString("password")
        return u to p
    }

    // ------------------------------------------------------------ commandes
    fun key(code: Int) = publish("rc", """{"key_code":$code}""")

    fun typeChar(ch: Char) = publish("keyboard", JSONObject().put("opcode", 0).put("text", ch.toString()).toString())

    fun backspace() = publish("keyboard", """{"opcode":1,"text":""}""")

    fun launchDeeplink(code: String, url: String): JSONObject =
        request("deeplink", """{"app_code":"$code","url":"$url"}""")

    /** Aller-retour de test : renvoie la réponse brute (ou lève une exception). */
    fun ping(): String {
        val r = request("proxy", """{"endpoint":"/v1/me/user_apps","method":"GET","headers":{},"query_params":{"page":"1","per_page":"1"},"authenticated":true,"api":"gaea"}""", 6000)
        return r.toString().take(120)
    }

    companion object {
        /** Identifiant distinct par appareil : téléphone, logiciel PC et widget ne s'éjectent plus. */
        @Volatile var idSuffix = ""
        /** Accusé de réception (QoS 1) : une commande perdue est détectée et renvoyée. */
        @Volatile private var qos1 = true
        @Volatile private var suffixRefused = false
        const val KEY_HOME = 102
        const val KEY_OK = 352
        const val KEY_BACK = 158
        const val KEY_UP = 103
        const val KEY_DOWN = 108
        const val KEY_LEFT = 105
        const val KEY_RIGHT = 106
        const val KEY_VOLUP = 115
        const val KEY_VOLDOWN = 114
        const val KEY_MUTE = 113
        const val KEY_STANDBY = 116
        const val KEY_SOURCE = 394
        const val KEY_PLAYPAUSE = 164
        const val KEY_CHUP = 402
        const val KEY_BACKSPACE = 14
        const val KEY_ENTER = 28
        const val KEY_CHDOWN = 403

        const val TITAN_CA = """-----BEGIN CERTIFICATE-----
MIIFszCCA5ugAwIBAgIUKKf5oPbMLyZOQKygD5UL0iixNVowDQYJKoZIhvcNAQEL
BQAwYTELMAkGA1UEBhMCRVMxEjAQBgNVBAgMCUJhcmNlbG9uYTESMBAGA1UEBwwJ
QmFyY2Vsb25hMRAwDgYDVQQKDAdUaXRhbk9TMRgwFgYDVQQDDA9UaXRhbm9zIFJv
b3QgQ0EwHhcNMjQxMTE4MDg0MjM3WhcNNDYxMDE0MDg0MjM3WjBhMQswCQYDVQQG
EwJFUzESMBAGA1UECAwJQmFyY2Vsb25hMRIwEAYDVQQHDAlCYXJjZWxvbmExEDAO
BgNVBAoMB1RpdGFuT1MxGDAWBgNVBAMMD1RpdGFub3MgUm9vdCBDQTCCAiIwDQYJ
KoZIhvcNAQEBBQADggIPADCCAgoCggIBALUdzSkFl/+utLPy1TcOWo951L+ACx5J
fRu+kpso3RBu59YGFeWsj+N2VQ633qWeNB1HwawbwLmtrt5dLHQQzC8UsAf6XJnG
3ritoJV0bIA3GFYhgQ2sLYZv1Y1lWsSSxMGDbJU/y8+iWTUhvKVCN9flUSYnpoZw
VCvKBpLh7rBm53zTP2TvUCCakZmey7C2zIRXmWj/gLbHbxXqKB44xjKp1Y9Gy5Qt
vKOHxY61W+hhKOuaaSTbV+I/EitILzjm3bh8RytPP+HZsXgEdPj7izwLkzoSXKGW
b0v1qnNtu8SP7t9/tSpbAMOUmcR9hTVJ2Fl57CnT/4otFVjXirMd6RvsxRvBpdBL
qawO4h1nG+GIQdkqKaI7q8hrXqZa5pwnqttzei16T8LzUw6BxM9eJziykahfKork
kCm27u9+b1ABrTMjrPtyRXuzaN7c8Id/3ILetn+ErGzyNd2P1Ey8yTyc5sPsVFdJ
dRQ1MLN4igoDr8iVc6ODkzJq8y9pM3q2QLAwkY7rXx/UWt9CIhFBwL2aedEUBAQ1
04aJIYjo5E6QzGUu6ATKg3K8Rhnw55N9YINPOnWJS7OXIy0We4EwYHBKI0yzxSzw
QrAl7hYOxfe3RbjBDnjx8kUVUmJXVihtOXLcxvA53ZChP2HSLCieBlibxiKcFKff
zdeTwsBZWgClAgMBAAGjYzBhMB0GA1UdDgQWBBQu2FmLX8AfqTYuaCvnZEOemgSs
MjAfBgNVHSMEGDAWgBQu2FmLX8AfqTYuaCvnZEOemgSsMjAPBgNVHRMBAf8EBTAD
AQH/MA4GA1UdDwEB/wQEAwIBBjANBgkqhkiG9w0BAQsFAAOCAgEATvARxcgSy/i3
/sX0IL1sIwkvP/Orv3Hofj0rBuW/zwB/xu+g+i5n121GsTXDefgpspfUCIjcfMWg
jj4MYQKs0xwSaiWdIeHvWe6z4SWz/2r/Tly2tRsdfs71g3V62OZFlldYHAglqAS+
AmGevi2CPPqXHWoKZgvH4iuPKuwaTyHYh6BizcJlJaXsFn7FUwU7uQn8B7mZJACm
EDhtBEO/7RvqJy8uTe8q6LYkT36mfySYx3JUBjEVMRcir+YNILomqfBVxBUYLakY
9ES95o1/aUMGLekwDnBiNNCfXEyrLeZrq0RNm6Uua9h+VOTuL118DuK6QQZceeQM
oDoOCH6h52n9A2l/67VpfsEbV5AcaSxpA9xpMwd3iNy7E4XmsEyPheZnVf8gHDMi
VsAhOPGYuJD1yEsOl6LnDvtUdpHnSC/KBzYajToaWt2d4p6SRGNT0gP1qk39A3mv
t5X7NUEc1/TiZN3owYAdV35YzqhDYnJKsjSVw2Uh3UzYzY99cDdqsOUNOOKJWSWX
0b7XRSEh94j9a2zRi08pS1WJWve1VdgUuxXZLpjBb9oXIseMiLQIcdYcemUP+KCt
9AUaeZ36gOXeK5kFHEONPS01gt4+I1JPL/grmry54AyHK/CrqxsM7Tzp0UNe1NdI
MEEK6k/nerFuPlrcS37OXQVgLqKTAdY=
-----END CERTIFICATE-----"""
    }
}

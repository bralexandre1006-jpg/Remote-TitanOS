package be.titanremote.app

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.TimeUnit

/** Lancement d'apps via DIAL (:56789) — YouTube / Netflix / Prime, sans pairing. */
object Dial {
    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val origins = mapOf(
        "YouTube" to "https://www.youtube.com",
        "Netflix" to "https://www.netflix.com",
        "AmazonInstantVideo" to null,
    )

    fun youtube(host: String, videoId: String): Boolean = try {
        val b = Request.Builder().url("http://$host:56789/apps/YouTube")
            .header("Origin", "https://www.youtube.com")
            .post("v=$videoId".toRequestBody("text/plain; charset=utf-8".toMediaType()))
        http.newCall(b.build()).execute().use { it.isSuccessful || it.code == 201 }
    } catch (e: Exception) { false }

    fun oembedTitle(videoId: String): String? = try {
        http.newCall(Request.Builder().url("https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=$videoId").build())
            .execute().use { if (it.isSuccessful) org.json.JSONObject(it.body!!.string()).optString("title") else null }
    } catch (e: Exception) { null }

    fun thumb(videoId: String): ByteArray? = try {
        http.newCall(Request.Builder().url("https://i.ytimg.com/vi/$videoId/mqdefault.jpg").build())
            .execute().use { if (it.isSuccessful) it.body!!.bytes() else null }
    } catch (e: Exception) { null }

    fun videoId(link: String): String? {
        val t = link.trim()
        Regex("(?:v=|youtu\\.be/|shorts/|embed/|live/)([A-Za-z0-9_-]{11})").find(t)?.let { return it.groupValues[1] }
        return if (Regex("^[A-Za-z0-9_-]{11}$").matches(t)) t else null
    }

    fun launch(host: String, name: String): Boolean {
        return try {
            val b = Request.Builder().url("http://$host:56789/apps/$name").post("".toRequestBody())
            origins[name]?.let { b.header("Origin", it) }
            http.newCall(b.build()).execute().use { it.isSuccessful || it.code == 201 }
        } catch (e: Exception) { false }
    }
}

/** Wake-on-LAN : allume la TV depuis la veille. Envoie large (broadcast sous-réseau, IP directe, ports 7/9). */
object Wol {
    fun send(mac: String, tvIp: String) {
        val clean = mac.replace(":", "").replace("-", "")
        if (clean.length != 12) return
        val bytes = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) bytes[i] = 0xFF.toByte()
        val m = ByteArray(6) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        for (i in 0 until 16) System.arraycopy(m, 0, bytes, 6 + i * 6, 6)

        val subnet = tvIp.substringBeforeLast(".", "192.168.1") + ".255"
        val targets = listOf(subnet, "255.255.255.255", tvIp)
        val ports = listOf(9, 7)
        DatagramSocket().use { s ->
            s.broadcast = true
            repeat(3) {
                for (t in targets) for (p in ports) {
                    try { s.send(DatagramPacket(bytes, bytes.size, InetAddress.getByName(t), p)) } catch (_: Exception) {}
                }
                Thread.sleep(120)
            }
        }
    }
}

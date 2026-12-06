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

    fun youtube(host: String, videoId: String): Boolean {
        val direct = try {
            val b = Request.Builder().url("http://$host:56789/apps/YouTube")
                .header("Origin", "https://www.youtube.com")
                .post("v=$videoId".toRequestBody("text/plain; charset=utf-8".toMediaType()))
            http.newCall(b.build()).execute().use { it.isSuccessful }
        } catch (e: Exception) { false }
        if (direct) return true
        return try { Lounge.play(host, videoId) } catch (e: Exception) { false }
    }

    fun screenId(host: String): String? = try {
        http.newCall(Request.Builder().url("http://$host:56789/apps/YouTube").build()).execute().use {
            Regex("<screenId>([^<]+)</screenId>").find(it.body?.string().orEmpty())?.groupValues?.get(1)
        }
    } catch (e: Exception) { null }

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

/** YouTube Lounge : demande à l'app YouTube de la TV de lire une vidéo précise. */
object Lounge {
    private val http = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS).build()
    private const val BIND = "https://www.youtube.com/api/lounge/bc/bind"

    private fun form(vararg kv: Pair<String, String>) = okhttp3.FormBody.Builder().apply { kv.forEach { add(it.first, it.second) } }.build()

    fun play(host: String, videoId: String): Boolean {
        var sid = Dial.screenId(host)
        if (sid == null) {
            Dial.launch(host, "YouTube")
            repeat(12) { if (sid == null) { Thread.sleep(1000); sid = Dial.screenId(host) } }
        }
        val screen = sid ?: return false
        val token = http.newCall(Request.Builder().url("https://www.youtube.com/api/lounge/pairing/get_lounge_token_batch")
            .post(form("screen_ids" to screen)).build()).execute().use {
            org.json.JSONObject(it.body!!.string()).getJSONArray("screens").getJSONObject(0).getString("loungeToken")
        }
        val dev = java.util.UUID.randomUUID().toString()
        fun url(rid: Int, extra: String = "") = "$BIND?device=REMOTE_CONTROL&id=$dev&name=Philips&app=android-phone-13.14.55" +
            "&mdx-version=3&pairing_type=cast&loungeIdToken=$token&VER=8&CVER=1&RID=$rid&zx=${System.nanoTime()}$extra"
        val first = http.newCall(Request.Builder().url(url(1)).post(form("count" to "0")).build()).execute().use { it.body!!.string() }
        val s = Regex("\\[\"c\",\"([^\"]+)\"").find(first)?.groupValues?.get(1) ?: return false
        val g = Regex("\\[\"S\",\"([^\"]+)\"").find(first)?.groupValues?.get(1) ?: return false
        Thread.sleep(1500)
        return http.newCall(Request.Builder().url(url(2, "&SID=$s&gsessionid=$g")).post(form(
            "count" to "1", "ofs" to "0",
            "req0__sc" to "setPlaylist", "req0_videoId" to videoId, "req0_videoIds" to videoId,
            "req0_currentTime" to "0", "req0_currentIndex" to "-1", "req0_listId" to "",
            "req0_audioOnly" to "false", "req0_params" to "", "req0_playerParams" to "",
            "req0_prioritizeMobileSenderPlaybackStateOnConnection" to "true",
        )).build()).execute().use { it.isSuccessful }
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

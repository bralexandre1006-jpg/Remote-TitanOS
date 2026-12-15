package be.titanremote.app

import java.util.prefs.Preferences

class Store(@Suppress("UNUSED_PARAMETER") ctx: Any? = null) {
    private val p = Preferences.userRoot().node("be/titanremote/philips")
    private fun put(k: String, v: String?) { if (v == null) p.remove(k) else p.put(k, v); p.flush() }

    var ip: String
        get() = p.get("ip", "")
        set(v) = put("ip", v)
    var mac: String
        get() = p.get("mac", "")
        set(v) = put("mac", v)
    var user: String?
        get() = p.get("user", null)
        set(v) = put("user", v)
    var pass: String?
        get() = p.get("pass", null)
        set(v) = put("pass", v)
    val paired: Boolean get() = !user.isNullOrEmpty() && !pass.isNullOrEmpty()

    fun macro(code: String): String? = p.get("macro_$code", null)
    fun setMacro(code: String, v: String) = put("macro_$code", v)

    var padMode: Boolean
        get() = p.getBoolean("pad", false)
        set(v) { p.putBoolean("pad", v); p.flush() }
    var ambiance: String
        get() = p.get("amb", "AWKzr6n0ea0")
        set(v) = put("amb", v)
    var ambianceList: List<String>
        get() = (p.get("ambList", null) ?: ambiance).split(",").filter { it.isNotBlank() }
        set(v) = put("ambList", v.joinToString(","))
    var sleepAt: Long
        get() = p.getLong("sleepAt", 0L)
        set(v) { p.putLong("sleepAt", v); p.flush() }
    var sleepTotal: Long
        get() = p.getLong("sleepTotal", 1L)
        set(v) { p.putLong("sleepTotal", v); p.flush() }

    fun clearPairing() { p.remove("user"); p.remove("pass"); p.flush() }
}

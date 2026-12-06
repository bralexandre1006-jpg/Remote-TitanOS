package be.titanremote.app

import android.content.Context

class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("titan", Context.MODE_PRIVATE)

    var ip: String
        get() = p.getString("ip", "") ?: ""
        set(v) { p.edit().putString("ip", v).apply() }

    var mac: String
        get() = p.getString("mac", "") ?: ""
        set(v) { p.edit().putString("mac", v).apply() }

    var user: String?
        get() = p.getString("user", null)
        set(v) { p.edit().putString("user", v).apply() }

    var pass: String?
        get() = p.getString("pass", null)
        set(v) { p.edit().putString("pass", v).apply() }

    val paired: Boolean get() = !user.isNullOrEmpty() && !pass.isNullOrEmpty()

    fun macro(code: String): String? = p.getString("macro_$code", null)
    fun setMacro(code: String, v: String) { p.edit().putString("macro_$code", v).apply() }

    var padMode: Boolean
        get() = p.getBoolean("pad", false)
        set(v) { p.edit().putBoolean("pad", v).apply() }

    var ambiance: String
        get() = p.getString("amb", "AWKzr6n0ea0") ?: "AWKzr6n0ea0"
        set(v) { p.edit().putString("amb", v).apply() }

    var ambianceList: List<String>
        get() = (p.getString("ambList", null) ?: ambiance).split(",").filter { it.isNotBlank() }
        set(v) { p.edit().putString("ambList", v.joinToString(",")).apply() }

    var sleepAt: Long
        get() = p.getLong("sleepAt", 0L)
        set(v) { p.edit().putLong("sleepAt", v).apply() }

    var sleepTotal: Long
        get() = p.getLong("sleepTotal", 1L)
        set(v) { p.edit().putLong("sleepTotal", v).apply() }

    fun clearPairing() { p.edit().remove("user").remove("pass").apply() }
}

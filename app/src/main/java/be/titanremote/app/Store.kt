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

    fun clearPairing() { p.edit().remove("user").remove("pass").apply() }
}

package pl.lector.suplawear

import android.content.Context
import android.util.Base64
import java.security.SecureRandom

/** Ustawienia zapisane na zegarku */
class Store(ctx: Context) {
    private val p = ctx.getSharedPreferences("supla", Context.MODE_PRIVATE)

    var email: String get() = p.getString("email", "")!!; set(v) = put("email", v)
    /** Pusty = adres znajdowany na podstawie adresu e-mail */
    var server: String get() = p.getString("server", "")!!; set(v) = put("server", v)
    /** Ostatnia lista, pokazywana od razu po otwarciu, zanim nadejdzie nowa */
    var cache: String get() = p.getString("cache", "")!!; set(v) = put("cache", v)
    var foundServer: String get() = p.getString("found", "")!!; set(v) = put("found", v)
    var collapsed: Set<String> get() = p.getStringSet("collapsed", emptySet())!!; set(v) = p.edit().putStringSet("collapsed", v).apply()

    /** Tozsamosc zegarka w SUPLA, losowana raz */
    val guid get() = random("guid")
    val authKey get() = random("auth")

    fun order(key: String): List<Int> = p.getString("order_$key", "")!!.split(',').mapNotNull { it.toIntOrNull() }
    fun setOrder(key: String, ids: List<Int>) = put("order_$key", ids.joinToString(","))

    /** Odcisk klucza serwera z wlasnym (niepublicznym) certyfikatem */
    fun pin(host: String): String? = p.getString("pin_$host", null)
    fun setPin(host: String, v: String?) = p.edit().apply { if (v == null) remove("pin_$host") else putString("pin_$host", v) }.apply()

    private fun put(k: String, v: String) = p.edit().putString(k, v).apply()

    @Synchronized private fun random(k: String): ByteArray {
        p.getString(k, null)?.let { return Base64.decode(it, Base64.NO_WRAP) }
        val b = ByteArray(16).also { SecureRandom().nextBytes(it) }
        p.edit().putString(k, Base64.encodeToString(b, Base64.NO_WRAP)).commit()
        return b
    }
}

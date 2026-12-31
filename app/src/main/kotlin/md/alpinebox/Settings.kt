package md.alpinebox

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.Color
import md.alpinebox.core.ControlSet
import md.alpinebox.core.Controls

enum class Orient(val label: String) { AUTO("Auto"), PORTRAIT("Portrait"), LANDSCAPE("Landscape") }

class Wall(val id: String, val label: String, val colors: List<Color>)

/** App settings. Every value is a Compose state, so a change shows up at once; it is saved in SharedPreferences. */
object Settings {
    val accents = listOf("3584E4" to "Blue", "9141AC" to "Purple", "E66100" to "Orange", "26A269" to "Green",
        "E01B24" to "Red", "C64600" to "Brown", "63452C" to "Coffee")
    val walls = listOf(
        Wall("blue", "Blue", listOf(Color(0xFF3584E4), Color(0xFF1A5FB4), Color(0xFF0B2A5C))),
        Wall("purple", "Purple", listOf(Color(0xFF9141AC), Color(0xFF613583), Color(0xFF241F31))),
        Wall("night", "Night", listOf(Color(0xFF241F31), Color(0xFF0F0F1A), Color(0xFF000000))),
        Wall("sunset", "Sunset", listOf(Color(0xFFF66151), Color(0xFFC64600), Color(0xFF613583))),
        Wall("green", "Green", listOf(Color(0xFF33D17A), Color(0xFF26A269), Color(0xFF0B3D2E))),
    )

    private var prefs: SharedPreferences? = null
    private val map = mutableStateMapOf<String, String>()

    fun init(c: Context) {
        if (prefs != null) return
        prefs = c.applicationContext.getSharedPreferences("xorriso", Context.MODE_PRIVATE)
        prefs!!.all.forEach { (k, v) -> map[k] = v.toString() }
    }

    private fun str(k: String, d: String) = map[k] ?: d
    private fun put(k: String, v: String) { map[k] = v; prefs?.edit()?.putString(k, v)?.apply() }
    private fun bool(k: String, d: Boolean) = str(k, if (d) "1" else "0") == "1"
    private fun put(k: String, v: Boolean) = put(k, if (v) "1" else "0")
    private inline fun <reified E : Enum<E>> enumOf(k: String, d: E): E =
        runCatching { enumValueOf<E>(str(k, d.name)) }.getOrDefault(d)

    var accent: String
        get() = str("accent", "3584E4")
        set(v) = put("accent", v)
    val accentColor: Color get() = Color(0xFF000000.toInt() or (accent.toIntOrNull(16) ?: 0x3584E4))

    var wallpaper: String
        get() = str("wallpaper", "blue")
        set(v) = put("wallpaper", v)
    var wallVersion: Int
        get() = str("wallver", "0").toIntOrNull() ?: 0
        set(v) = put("wallver", v.toString())

    var radius: Float
        get() = str("radius", "14").toFloatOrNull()?.coerceIn(0f, 32f) ?: 14f
        set(v) = put("radius", v.toString())

    var panel: Boolean
        get() = bool("panel", true)
        set(v) = put("panel", v)

    var appOrient: Orient
        get() = enumOf("app_orient", Orient.AUTO)
        set(v) = put("app_orient", v.name)
    var vmOrient: Orient
        get() = enumOf("vm_orient", Orient.LANDSCAPE)
        set(v) = put("vm_orient", v.name)

    var keyboardAtStart: Boolean
        get() = bool("kb_start", false)
        set(v) = put("kb_start", v)
    var bootLog: Boolean
        get() = bool("boot_log", true)
        set(v) = put("boot_log", v)
    var keepScreenOn: Boolean
        get() = bool("keep_on", true)
        set(v) = put("keep_on", v)
    var rightClickMs: Int
        get() = str("rclick", "500").toIntOrNull()?.coerceIn(200, 1500) ?: 500
        set(v) = put("rclick", v.toString())

    // ---- on-screen keyboard layouts
    var activeSet: String
        get() = str("kb_active", "Minimal")
        set(v) = put("kb_active", v)

    var customSets: List<ControlSet>
        get() = Controls.decode(str("kb_custom", ""))
        set(v) = put("kb_custom", Controls.encode(v))

    val allSets: List<ControlSet> get() = Controls.presets + customSets
    val current: ControlSet get() = allSets.firstOrNull { it.name == activeSet } ?: Controls.presets.first()

    fun reset() {
        map.clear()
        prefs?.edit()?.clear()?.apply()
    }
}

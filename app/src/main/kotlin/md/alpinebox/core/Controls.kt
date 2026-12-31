package md.alpinebox.core

/** One on-screen key. [hex] is an XT scancode as in [Keys.fromHex]; a [latch] key stays down until tapped again. */
data class KeyDef(val label: String, val hex: String, val latch: Boolean = false)

data class ControlSet(val name: String, val rows: List<List<KeyDef>>, val preset: Boolean = false)

/** On-screen keyboard layouts: built-in presets and user layouts, saved as plain text. */
object Controls {
    private fun k(label: String, hex: String, latch: Boolean = false) = KeyDef(label, hex, latch)

    private val arrows = listOf(k("▲", "E048"), k("◄", "E04B"), k("▼", "E050"), k("►", "E04D"))

    val presets: List<ControlSet> = listOf(
        ControlSet("Minimal", listOf(
            listOf(k("Esc", "01"), k("Tab", "0F"), k("Ctrl", "1D", true), k("Alt", "38", true), k("Shift", "2A", true), k("Enter", "1C")),
        ), true),
        ControlSet("Arrows", listOf(
            arrows + listOf(k("Enter", "1C"), k("Space", "39"), k("Esc", "01"), k("⌫", "0E")),
        ), true),
        ControlSet("Installer", listOf(
            listOf(k("Y", "15"), k("N", "31"), k("Enter", "1C"), k("Esc", "01"), k("Tab", "0F"), k("F10", "44")),
            arrows + listOf(k("Space", "39"), k("Del", "E053")),
        ), true),
        ControlSet("Game WASD", listOf(
            listOf(k("W", "11"), k("A", "1E"), k("S", "1F"), k("D", "20"), k("Space", "39"), k("Shift", "2A"), k("Ctrl", "1D")),
            listOf(k("E", "12"), k("Q", "10"), k("R", "13"), k("F", "21"), k("1", "02"), k("2", "03"), k("Esc", "01")),
        ), true),
        ControlSet("Windows", listOf(
            listOf(k("Win", "E05B"), k("Ctrl", "1D", true), k("Alt", "38", true), k("Del", "E053"), k("Tab", "0F"), k("Esc", "01")),
            listOf(k("F2", "3C"), k("F5", "3F"), k("F8", "42"), k("F10", "44"), k("F11", "57"), k("F12", "58")),
        ), true),
    )

    /** Keys offered in the layout editor. */
    val catalog: List<KeyDef> = buildList {
        for (ch in "abcdefghijklmnopqrstuvwxyz1234567890") add(KeyDef(ch.uppercase(), Integer.toHexString(Keys.code(ch)!!).uppercase().padStart(2, '0')))
        for (i in 1..10) add(KeyDef("F$i", Integer.toHexString(0x3A + i).uppercase()))
        add(KeyDef("F11", "57")); add(KeyDef("F12", "58"))
        addAll(listOf(
            k("Esc", "01"), k("Tab", "0F"), k("Enter", "1C"), k("Space", "39"), k("⌫", "0E"), k("Del", "E053"), k("Ins", "E052"),
            k("Home", "E047"), k("End", "E04F"), k("PgUp", "E049"), k("PgDn", "E051"),
            k("Ctrl", "1D"), k("Alt", "38"), k("Shift", "2A"), k("Win", "E05B"), k("Menu", "E05D"), k("Caps", "3A"),
            k("▲", "E048"), k("◄", "E04B"), k("▼", "E050"), k("►", "E04D"),
            k("-", "0C"), k("=", "0D"), k("[", "1A"), k("]", "1B"), k(";", "27"), k("'", "28"), k(",", "33"), k(".", "34"), k("/", "35"), k("\\", "2B"),
        ))
    }

    /** Labels may not contain spaces or '=' (they are separators in the saved text). */
    fun cleanLabel(s: String): String = s.trim().replace(Regex("[\\s=!@]"), "_").take(8).ifEmpty { "?" }

    fun encode(sets: List<ControlSet>): String = sets.joinToString("\n") { set ->
        "@" + cleanName(set.name) + "\n" + set.rows.joinToString("\n") { row ->
            row.joinToString(" ") { "${cleanLabel(it.label)}=${it.hex}${if (it.latch) "!" else ""}" }
        }
    }

    fun cleanName(s: String): String = s.trim().replace(Regex("[\\r\\n@]"), " ").take(30).ifEmpty { "Layout" }

    fun decode(text: String): List<ControlSet> {
        val out = mutableListOf<ControlSet>()
        var name: String? = null
        var rows = mutableListOf<List<KeyDef>>()
        fun flush() { name?.let { out.add(ControlSet(it, rows.toList())) }; rows = mutableListOf() }
        for (line in text.lines()) {
            if (line.startsWith("@")) { flush(); name = line.substring(1).trim().ifEmpty { "Layout" }; continue }
            if (name == null) continue
            val keys = line.trim().split(' ').filter { it.isNotEmpty() }.mapNotNull { token ->
                val i = token.lastIndexOf('=')
                if (i <= 0) return@mapNotNull null
                val latch = token.endsWith("!")
                val hex = token.substring(i + 1).removeSuffix("!")
                if (!Regex("(E0)?[0-9A-Fa-f]{2}").matches(hex)) null else KeyDef(token.substring(0, i), hex.uppercase(), latch)
            }
            if (keys.isNotEmpty()) rows.add(keys)
        }
        flush()
        return out
    }

    /** A free name: "Name", "Name 2", ... */
    fun uniqueName(base: String, taken: Collection<String>): String {
        val b = cleanName(base)
        if (b !in taken) return b
        var n = 2
        while ("$b $n" in taken) n++
        return "$b $n"
    }
}
